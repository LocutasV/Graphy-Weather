package net.gitsaibot.af.data;

import net.gitsaibot.af.AfUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parser for the "getForecasts" answer of the KMI / IRM (Royal Meteorological
 * Institute of Belgium) app API, as documented by the irm-kmi-api project:
 * https://github.com/jdejaegh/irm-kmi-api/wiki/API-documentation
 *
 * Only plain Java, org.json and java.time are used so that it can be unit
 * tested on the JVM with the recorded answers of the irm-kmi-api project.
 *
 * The hourly forecast ("for.hourly") only gives the local hour ("hour": "07")
 * of each item. The date is rebuilt from the observation time ("obs.timestamp"),
 * the "dateShow" field (dd/MM) present on the first hour of each day, and the
 * order of the items (the list is chronological, about 48 items).
 */
public final class KmiForecastParser {

	/** All times of the KMI API are Belgian local times. */
	public static final ZoneId KMI_ZONE = ZoneId.of("Europe/Brussels");

	/**
	 * City names returned by KMI when the coordinates are outside of the Benelux:
	 * the answer then contains the forecast of Brussels, which would be misleading.
	 * (List from the irm-kmi-ha project.)
	 */
	static final Set<String> OUT_OF_BENELUX = Set.of(
			"außerhalb der Benelux (Brussels)",
			"Hors de Belgique (Bxl)",
			"Outside the Benelux (Brussels)",
			"Buiten de Benelux (Brussel)");

	private static final long HOUR_MS = 3600_000L;

	/** One hour of forecast. Values are null when KMI does not give them. */
	public static final class Hour {
		/** Start of the hour, epoch milliseconds (UTC). */
		public long time;
		public Float temperature;       // °C
		public Float precipitation;     // mm during the hour starting at 'time'
		public Integer precipChance;    // %
		public Float windSpeed;         // km/h
		public Float windGust;          // km/h (often null when no gusts are expected)
		public Float windDirection;     // degrees, direction the wind comes FROM (meteorological)
		public Float pressure;          // hPa
		public Integer ww;              // KMI weather code 0..27
		public Boolean isDay;           // from "dayNight"

		@Override
		public String toString() {
			return String.format(Locale.US, "Hour(%s, T=%s, rr=%s, ff=%s, fx=%s, dd=%s, ww=%s)",
					Instant.ofEpochMilli(time), temperature, precipitation, windSpeed, windGust, windDirection, ww);
		}
	}

	public static final class Result {
		public String cityName;
		public String country;
		public List<Hour> hours = new ArrayList<>();
		public boolean outOfBenelux;
	}

	private KmiForecastParser() { }

	/**
	 * @param json        the getForecasts answer
	 * @param fallbackNow time used when the answer has no usable "obs.timestamp"
	 */
	public static Result parse(String json, long fallbackNow) throws JSONException {
		JSONObject root = new JSONObject(json);
		Result result = new Result();
		result.cityName = root.optString("cityName", null);
		result.country = root.optString("country", null);
		result.outOfBenelux = result.cityName != null && OUT_OF_BENELUX.contains(result.cityName.trim());

		ZonedDateTime reference = Instant.ofEpochMilli(fallbackNow).atZone(KMI_ZONE);
		JSONObject obs = root.optJSONObject("obs");
		if (obs != null) {
			String ts = obs.optString("timestamp", null);
			if (ts != null && !ts.isEmpty()) {
				try {
					reference = OffsetDateTime.parse(ts).atZoneSameInstant(KMI_ZONE);
				} catch (DateTimeParseException ignored) {
					// keep the fallback
				}
			}
		}

		JSONObject forecasts = root.optJSONObject("for");
		JSONArray hourly = forecasts != null ? forecasts.optJSONArray("hourly") : null;
		if (hourly == null) {
			return result;
		}

		LocalDate date = null;
		int previousHour = -1;
		long previousTime = Long.MIN_VALUE;

		for (int i = 0; i < hourly.length(); i++) {
			JSONObject f = hourly.optJSONObject(i);
			if (f == null) continue;

			Integer hourOfDay = parseInteger(f.opt("hour"));
			if (hourOfDay == null || hourOfDay < 0 || hourOfDay > 23) continue;

			LocalDate shownDate = parseDateShow(f.optString("dateShow", null), reference.toLocalDate());

			if (shownDate != null) {
				date = shownDate;
			} else if (date == null) {
				// First item: normally the current hour of the observation day.
				date = reference.toLocalDate();
				int refHour = reference.getHour();
				if (hourOfDay < refHour - 12) {
					date = date.plusDays(1);     // e.g. observation 23:50, first item "00"
				} else if (hourOfDay > refHour + 12) {
					date = date.minusDays(1);    // e.g. observation 00:10, first item "23"
				}
			} else if (hourOfDay < previousHour) {
				date = date.plusDays(1);         // passed midnight without "dateShow"
			}

			LocalDateTime local = LocalDateTime.of(date, java.time.LocalTime.of(hourOfDay, 0));
			long time = ZonedDateTime.ofLocal(local, KMI_ZONE, null).toInstant().toEpochMilli();

			// Autumn DST change: the local hour "02" appears twice. Keep the items in order.
			if (previousTime != Long.MIN_VALUE && time <= previousTime) {
				time = previousTime + HOUR_MS;
			}

			Hour h = new Hour();
			h.time = time;
			h.temperature = parseFloat(f.opt("temp"));
			h.precipitation = parseFloat(f.opt("precipQuantity"));
			h.precipChance = parseInteger(f.opt("precipChance"));
			h.windSpeed = parseFloat(f.opt("windSpeedKm"));
			h.windGust = parseFloat(f.opt("windPeakSpeedKm"));
			h.pressure = parseFloat(f.opt("pressure"));
			h.ww = parseInteger(f.opt("ww"));

			String dayNight = f.optString("dayNight", null);
			if ("d".equals(dayNight)) h.isDay = Boolean.TRUE;
			else if ("n".equals(dayNight)) h.isDay = Boolean.FALSE;

			// KMI gives the direction the wind blows TO; the origin is (value + 180) mod 360.
			// "VAR" means variable direction.
			JSONObject dirText = f.optJSONObject("windDirectionText");
			boolean variable = dirText != null && "VAR".equalsIgnoreCase(dirText.optString("en", ""));
			Float dir = parseFloat(f.opt("windDirection"));
			if (dir != null && !variable) {
				h.windDirection = (float) ((dir + 180.0) % 360.0);
			}

			result.hours.add(h);

			previousHour = hourOfDay;
			previousTime = time;
		}

		Collections.sort(result.hours, (a, b) -> Long.compare(a.time, b.time));
		return result;
	}

	/** "dd/MM" with the year closest to the reference date (handles new year). */
	static LocalDate parseDateShow(String dateShow, LocalDate reference) {
		if (dateShow == null) return null;
		String[] parts = dateShow.trim().split("/");
		if (parts.length < 2) return null;
		try {
			int day = Integer.parseInt(parts[0].trim());
			int month = Integer.parseInt(parts[1].trim());
			LocalDate best = null;
			long bestDistance = Long.MAX_VALUE;
			for (int year = reference.getYear() - 1; year <= reference.getYear() + 1; year++) {
				try {
					LocalDate candidate = LocalDate.of(year, month, day);
					long distance = Math.abs(candidate.toEpochDay() - reference.toEpochDay());
					if (distance < bestDistance) {
						best = candidate;
						bestDistance = distance;
					}
				} catch (java.time.DateTimeException ignored) {
					// e.g. 29/02 in a non leap year
				}
			}
			return best;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Numbers come either as JSON numbers or as strings ("0", "999"); null and "" mean no value. */
	static Float parseFloat(Object value) {
		if (value == null || value == JSONObject.NULL) return null;
		if (value instanceof Number) {
			double d = ((Number) value).doubleValue();
			return Double.isNaN(d) ? null : (float) d;
		}
		String s = value.toString().trim().replace(',', '.');
		if (s.isEmpty() || s.equalsIgnoreCase("null")) return null;
		try {
			double d = Double.parseDouble(s);
			return Double.isNaN(d) ? null : (float) d;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	static Integer parseInteger(Object value) {
		Float f = parseFloat(value);
		return f != null ? Math.round(f) : null;
	}

	/**
	 * Maps the KMI weather code ("ww", 0..27, see the icon table of the
	 * irm-kmi-api documentation) to the widget's weather symbols.
	 */
	public static int mapWeatherCode(Integer ww) {
		if (ww == null) return 0;
		return switch (ww) {
			case 0 -> AfUtils.WEATHER_ICON_CLEARSKY;
			case 1 -> AfUtils.WEATHER_ICON_FAIR;
			case 2 -> AfUtils.WEATHER_ICON_RAINSHOWERANDTHUNDER;
			case 3, 14 -> AfUtils.WEATHER_ICON_PARTLYCLOUD;
			case 4 -> AfUtils.WEATHER_ICON_RAINSHOWERS;
			case 5 -> AfUtils.WEATHER_ICON_RAINSHOWERANDTHUNDER;
			case 6 -> AfUtils.WEATHER_ICON_HEAVYRAINSHOWERS;
			case 7 -> AfUtils.WEATHER_ICON_HEAVYRAINSHOWERSANDTHUNDER;
			case 8 -> AfUtils.WEATHER_ICON_LIGHTSLEETSHOWERS;
			case 9 -> AfUtils.WEATHER_ICON_SLEETSHOWERS;
			case 10 -> AfUtils.WEATHER_ICON_SLEETSHOWERSANDTHUNDER;
			case 11 -> AfUtils.WEATHER_ICON_LIGHTSNOWSHOWERS;
			case 12 -> AfUtils.WEATHER_ICON_SNOWSHOWERS;
			case 13 -> AfUtils.WEATHER_ICON_SNOWSHOWERSANDTHUNDER;
			case 15 -> AfUtils.WEATHER_ICON_CLOUDY;
			case 16, 18 -> AfUtils.WEATHER_ICON_RAIN;
			case 17 -> AfUtils.WEATHER_ICON_RAINANDTHUNDER;
			case 19 -> AfUtils.WEATHER_ICON_HEAVYRAIN;
			case 20, 21 -> AfUtils.WEATHER_ICON_SLEET;   // 21: freezing rain / glaze
			case 22 -> AfUtils.WEATHER_ICON_LIGHTSNOW;
			case 23 -> AfUtils.WEATHER_ICON_SNOW;
			case 24, 25, 26, 27 -> AfUtils.WEATHER_ICON_FOG;
			default -> 0;
		};
	}
}
