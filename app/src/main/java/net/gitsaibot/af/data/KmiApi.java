package net.gitsaibot.af.data;

import android.content.Context;

import net.gitsaibot.af.AfUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Minimal client for the (unofficial) KMI / IRM app API.
 * Documentation: https://github.com/jdejaegh/irm-kmi-api/wiki/API-documentation
 *
 * The API is the one used by the official KMI/IRM mobile app. It is not a
 * public, documented service: it may change without notice.
 */
public final class KmiApi {

	public static final String BASE_URL = "https://app.meteo.be/services/appv4/";

	private static final int TIMEOUT_MS = 30_000;

	/** A city returned by searchCities. */
	public static final class City {
		/** KMI city code ("ins"), not a postal code. */
		public final long id;
		/** E.g. "Brussels (BE)". */
		public final String name;

		public City(long id, String name) {
			this.id = id;
			this.name = name;
		}

		/** Name without the country suffix: "Brussels (BE)" -> "Brussels". */
		public String plainName() {
			return name.replaceAll("\\s*\\([A-Z]{2}\\)\\s*$", "").trim();
		}

		/** Country code from the suffix: "Brussels (BE)" -> "BE", or null. */
		public String countryCode() {
			java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\(([A-Z]{2})\\)\\s*$").matcher(name);
			return m.find() ? m.group(1) : null;
		}
	}

	private KmiApi() { }

	/** Key: MD5 hex of "r9EnW374jkJ9acc;<method>;<dd/MM/yyyy>" (Belgian date). */
	static String apiKey(String method, LocalDate date) {
		String source = "r9EnW374jkJ9acc;" + method + ";" + date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US));
		try {
			MessageDigest md5 = MessageDigest.getInstance("MD5");
			byte[] digest = md5.digest(source.getBytes(StandardCharsets.UTF_8));
			StringBuilder sb = new StringBuilder(32);
			for (byte b : digest) sb.append(String.format(Locale.US, "%02x", b));
			return sb.toString();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Language for the answer: the phone language if KMI supports it, otherwise English. */
	public static String language() {
		String lang = Locale.getDefault().getLanguage();
		return switch (lang) {
			case "fr", "nl", "de" -> lang;
			default -> "en";
		};
	}

	/** getForecasts with the KMI city code (preferred when known) or with coordinates. */
	public static String getForecasts(Context context, Long ins, Double latitude, Double longitude) throws IOException, AfDataUpdateException {
		StringBuilder q = new StringBuilder();
		q.append("s=getForecasts");
		q.append("&k=").append(apiKey("getForecasts", LocalDate.now(KmiForecastParser.KMI_ZONE)));
		if (ins != null && ins > 0) {
			q.append("&ins=").append(ins);
		} else if (latitude != null && longitude != null) {
			// Few decimals are enough, and recommended by the documentation.
			q.append(String.format(Locale.US, "&lat=%.4f&long=%.4f", latitude, longitude));
		} else {
			throw new AfDataUpdateException("Missing location: no KMI city and no coordinates");
		}
		q.append("&l=").append(language());
		return get(context, BASE_URL + "?" + q);
	}

	/** searchCities: Belgium, the Netherlands and Luxembourg. */
	public static List<City> searchCities(Context context, String query) throws Exception {
		String url = BASE_URL + "?s=searchCities"
				+ "&l=" + language()
				+ "&n=" + URLEncoder.encode(query.trim(), "UTF-8");
		String json = get(context, url);
		return parseCities(json);
	}

	static List<City> parseCities(String json) throws org.json.JSONException {
		List<City> cities = new ArrayList<>();
		if (json == null) return cities;
		String trimmed = json.trim();
		JSONArray array;
		if (trimmed.startsWith("[")) {
			array = new JSONArray(trimmed);
		} else {
			// Be tolerant if the list is ever wrapped in an object
			JSONObject o = new JSONObject(trimmed);
			array = o.optJSONArray("cities");
			if (array == null) array = new JSONArray();
		}
		for (int i = 0; i < array.length(); i++) {
			JSONObject c = array.optJSONObject(i);
			if (c == null) continue;
			Integer id = KmiForecastParser.parseInteger(c.opt("id"));
			String name = c.optString("name", "").trim();
			if (id != null && id > 0 && !name.isEmpty()) {
				cities.add(new City(id, name));
			}
		}
		return cities;
	}

	private static String get(Context context, String url) throws IOException, AfDataUpdateException {
		HttpURLConnection connection = null;
		try {
			connection = AfUtils.setupHttpClient(new URL(url), context);
			connection.setConnectTimeout(TIMEOUT_MS);
			connection.setReadTimeout(TIMEOUT_MS);
			connection.connect();
			int code = connection.getResponseCode();
			if (code == 429) {
				throw new AfDataUpdateException("KMI: too many requests", AfDataUpdateException.Reason.RATE_LIMITED);
			}
			if (code != HttpURLConnection.HTTP_OK) {
				throw new IOException("KMI: invalid response from server: " + code);
			}
			InputStream content = AfUtils.getGzipInputStream(connection);
			String body = AfUtils.convertStreamToString(content);
			if (body == null || body.isEmpty()) {
				throw new AfDataUpdateException("KMI: empty answer");
			}
			return body;
		} finally {
			if (connection != null) connection.disconnect();
		}
	}
}
