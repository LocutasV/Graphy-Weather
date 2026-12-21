package net.gitsaibot.af.data;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.text.format.DateUtils;
import android.util.Log;

import net.gitsaibot.af.AfProvider.AfIntervalDataForecastColumns;
import net.gitsaibot.af.AfProvider.AfIntervalDataForecasts;
import net.gitsaibot.af.AfProvider.AfPointDataForecastColumns;
import net.gitsaibot.af.AfProvider.AfPointDataForecasts;
import net.gitsaibot.af.AfUpdate;
import net.gitsaibot.af.R;
import net.gitsaibot.af.util.AfLocationInfo;

import java.util.ArrayList;

/**
 * Weather data from the KMI / IRM (Royal Meteorological Institute of Belgium),
 * through the API of its mobile app. Covers Belgium, the Netherlands and
 * Luxembourg, with about 48 hours of hourly forecast: temperature,
 * precipitation, mean wind and gusts.
 *
 * Interpretation of the hourly values: each item describes the hour that
 * starts at its "hour" (the first item is the current hour). Precipitation is
 * stored as the interval [hour, hour + 1h).
 */
public class AfKmiData implements AfDataSource {

	public static final String TAG = "AfKmiData";

	private final Context mContext;
	private final AfUpdate mAfUpdate;

	private AfKmiData(Context context, AfUpdate afUpdate) {
		mContext = context;
		mAfUpdate = afUpdate;
	}

	public static AfKmiData build(Context context, AfUpdate afUpdate) {
		return new AfKmiData(context, afUpdate);
	}

	@Override
	public void update(AfLocationInfo afLocationInfo, long currentUtcTime) throws AfDataUpdateException {
		Log.d(TAG, "update(): Started KMI update. (afLocationInfo=" + afLocationInfo + ")");

		mAfUpdate.updateWidgetRemoteViews(mContext.getString(R.string.widget_downloading), false);

		String json;
		try {
			json = KmiApi.getForecasts(mContext, afLocationInfo.getKmiCityId(),
					afLocationInfo.getLatitude(), afLocationInfo.getLongitude());
		} catch (AfDataUpdateException e) {
			throw e;
		} catch (Exception e) {
			Log.e(TAG, "download failed", e);
			throw new AfDataUpdateException(e.toString());
		}

		mAfUpdate.updateWidgetRemoteViews(mContext.getString(R.string.widget_parsing), false);

		KmiForecastParser.Result result;
		try {
			result = KmiForecastParser.parse(json, currentUtcTime);
		} catch (Exception e) {
			Log.e(TAG, "parse failed", e);
			throw new AfDataUpdateException("KMI: " + e.getMessage(), AfDataUpdateException.Reason.PARSE_ERROR);
		}

		if (result.outOfBenelux) {
			throw new AfDataUpdateException(mContext.getString(R.string.kmi_out_of_benelux),
					AfDataUpdateException.Reason.UNSUPPORTED_LOCATION);
		}

		ArrayList<ContentValues> pointDataValues = new ArrayList<>(result.hours.size());
		ArrayList<ContentValues> intervalDataValues = new ArrayList<>(result.hours.size());
		long lastTime = -1;

		for (KmiForecastParser.Hour h : result.hours) {
			lastTime = Math.max(lastTime, h.time);

			if (h.temperature != null) {
				ContentValues cv = new ContentValues();
				cv.put(AfPointDataForecastColumns.LOCATION, afLocationInfo.getId());
				cv.put(AfPointDataForecastColumns.TIME_ADDED, currentUtcTime);
				cv.put(AfPointDataForecastColumns.TIME, h.time);
				cv.put(AfPointDataForecastColumns.TEMPERATURE, h.temperature);
				putIfNotNull(cv, AfPointDataForecastColumns.PRESSURE, h.pressure);
				putIfNotNull(cv, AfPointDataForecastColumns.WIND_SPEED, h.windSpeed);
				putIfNotNull(cv, AfPointDataForecastColumns.WIND_GUST, h.windGust);
				putIfNotNull(cv, AfPointDataForecastColumns.WIND_DIRECTION, h.windDirection);
				pointDataValues.add(cv);
			}

			if (h.precipitation != null || h.ww != null) {
				ContentValues cv = new ContentValues();
				cv.put(AfIntervalDataForecastColumns.LOCATION, afLocationInfo.getId());
				cv.put(AfIntervalDataForecastColumns.TIME_ADDED, currentUtcTime);
				cv.put(AfIntervalDataForecastColumns.TIME_FROM, h.time);
				cv.put(AfIntervalDataForecastColumns.TIME_TO, h.time + DateUtils.HOUR_IN_MILLIS);

				float rain = h.precipitation != null ? Math.max(0.0f, h.precipitation) : 0.0f;
				cv.put(AfIntervalDataForecastColumns.RAIN_VALUE, rain);
				cv.put(AfIntervalDataForecastColumns.RAIN_MINVAL, rain);
				cv.put(AfIntervalDataForecastColumns.RAIN_MAXVAL, rain);

				int icon = KmiForecastParser.mapWeatherCode(h.ww);
				if (icon != 0) {
					cv.put(AfIntervalDataForecastColumns.WEATHER_ICON, icon);
				}
				intervalDataValues.add(cv);
			}
		}

		if (pointDataValues.size() < 2) {
			throw new AfDataUpdateException("KMI: no usable hourly forecast in the answer.");
		}

		// KMI times are Belgian local times; use that zone if the location has none yet.
		String tz = afLocationInfo.getTimeZone();
		if (tz == null || tz.trim().isEmpty() || tz.equalsIgnoreCase("null")) {
			afLocationInfo.setTimeZone(KmiForecastParser.KMI_ZONE.getId());
		}

		ContentResolver resolver = mContext.getContentResolver();
		resolver.bulkInsert(AfPointDataForecasts.CONTENT_URI, pointDataValues.toArray(new ContentValues[0]));
		resolver.bulkInsert(AfIntervalDataForecasts.CONTENT_URI, intervalDataValues.toArray(new ContentValues[0]));
		resolver.update(AfPointDataForecasts.CONTENT_URI, null, null, null);
		resolver.update(AfIntervalDataForecasts.CONTENT_URI, null, null, null);

		Log.d(TAG, String.format("update(): %d point entries, %d interval entries.",
				pointDataValues.size(), intervalDataValues.size()));

		// The KMI forecast is refreshed several times a day; refresh hourly like the other sources.
		afLocationInfo.setLastForecastUpdate(currentUtcTime);
		afLocationInfo.setForecastValidTo(lastTime > 0 ? lastTime : currentUtcTime + DateUtils.DAY_IN_MILLIS);
		afLocationInfo.setNextForecastUpdate(currentUtcTime + DateUtils.HOUR_IN_MILLIS);
		afLocationInfo.commit(mContext);
	}

	private static void putIfNotNull(ContentValues cv, String key, Float value) {
		if (value != null) cv.put(key, value);
	}
}
