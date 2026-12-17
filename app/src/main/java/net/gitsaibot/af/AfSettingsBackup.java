package net.gitsaibot.af;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;

import androidx.preference.PreferenceManager;

import net.gitsaibot.af.AfProvider.AfLocations;
import net.gitsaibot.af.AfProvider.AfLocationsColumns;
import net.gitsaibot.af.util.AfLocationInfo;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Backup and restore of the settings of the widget being configured, plus the saved locations,
 * as a small JSON file the user picks (Downloads, Google Drive...).
 *
 * While the configuration screen is open, the settings being edited live in the default
 * SharedPreferences: widget settings without prefix, app-wide settings as "global_temp_*".
 * A restore writes them back there, so they only take effect when "Apply changes" is pressed.
 */
public final class AfSettingsBackup {

	/** Ancien nom de l'app (AF Wind) : à ne pas changer, sinon les sauvegardes déjà faites ne se restaurent plus. */
	static final String FORMAT = "af-wind-settings";
	static final int VERSION = 1;

	/** App-wide settings included in a backup (the screen calibration is device specific). */
	static final String[] GLOBAL_KEYS = {
			"global_temp_provider_string",
			"global_temp_update_rate_string",
			"global_temp_awake_only_bool",
			"global_temp_wifi_only_bool" };

	private AfSettingsBackup() { }

	/** Steps of a restore, to tell which one failed. */
	public enum Step { READ_FILE, CHECK_FORMAT, SETTINGS, LOCATION, SELECTED_LOCATION, SHOW_RESULT }

	/**
	 * What a restore did. A restore keeps everything that works: when a step fails, the others
	 * still run, and the first failure is remembered here so the screen can show it.
	 */
	public static class RestoreResult {
		public int numSettings;
		public int numLocationsAdded;
		public int numLocationsFailed;
		public AfLocationInfo selectedLocation;

		/** First step that failed, or null when everything was restored. */
		public Step failedStep;
		/** For Step.LOCATION: position of the place in the file, starting at 1. */
		public int failedIndex;
		public Throwable failure;

		/** Names of the places in the file: hidden in the error details. */
		final List<String> privateTexts = new ArrayList<>();

		public boolean isComplete() {
			return failure == null;
		}

		/** Remembers the first failure only: it is the one that explains the others. */
		public void fail(Step step, int index, Throwable e) {
			if (failure != null) return;
			failedStep = step;
			failedIndex = index;
			failure = e;
		}

		/** Error type, message and where it happened, without the names or positions of the places. */
		public String describeFailure() {
			return AfSettingsBackup.describeFailure(failure, privateTexts);
		}
	}

	/* ---------- Pure part (unit tested) ---------- */

	static boolean isBackedUpKey(String key) {
		if (key == null) return false;
		for (String globalKey : GLOBAL_KEYS) {
			if (globalKey.equals(key)) return true;
		}
		if (key.startsWith("global") || key.startsWith("backup") || key.startsWith("exact")) {
			return false;
		}
		return key.endsWith("bool") || key.endsWith("int") || key.endsWith("long") || key.endsWith("string");
	}

	/** Settings to JSON; the value type follows the key suffix, as in AfSettings. */
	static JSONObject settingsToJson(Map<String, ?> preferences) throws JSONException {
		JSONObject settings = new JSONObject();
		for (Map.Entry<String, ?> entry : preferences.entrySet()) {
			String key = entry.getKey();
			Object value = entry.getValue();
			if (!isBackedUpKey(key) || value == null) continue;

			if (key.endsWith("bool") && value instanceof Boolean) {
				settings.put(key, (boolean) (Boolean) value);
			} else if (key.endsWith("int") && value instanceof Integer) {
				settings.put(key, (int) (Integer) value);
			} else if (key.endsWith("long") && value instanceof Long) {
				settings.put(key, (long) (Long) value);
			} else if (key.endsWith("string") && value instanceof String) {
				settings.put(key, value);
			}
		}
		return settings;
	}

	/** JSON to settings with the right Java types; unknown or badly typed entries are skipped. */
	static Map<String, Object> settingsFromJson(JSONObject settings) {
		Map<String, Object> result = new HashMap<>();
		if (settings == null) return result;

		Iterator<String> keys = settings.keys();
		while (keys.hasNext()) {
			String key = keys.next();
			if (!isBackedUpKey(key)) continue;
			try {
				if (key.endsWith("bool")) {
					result.put(key, settings.getBoolean(key));
				} else if (key.endsWith("int")) {
					result.put(key, settings.getInt(key));
				} else if (key.endsWith("long")) {
					result.put(key, settings.getLong(key));
				} else if (key.endsWith("string")) {
					result.put(key, settings.getString(key));
				}
			} catch (JSONException e) {
				// Skip this entry
			}
		}
		return result;
	}

	/**
	 * Reads a whole backup file, then closes it. Files kept in a cloud or on a synced folder can
	 * fail when they are closed: once everything is read, that does not matter, so it is ignored.
	 */
	static String readAll(InputStream in) throws IOException {
		try {
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			byte[] buffer = new byte[4096];
			int n;
			while ((n = in.read(buffer)) != -1) {
				bytes.write(buffer, 0, n);
			}
			return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
		} finally {
			try {
				in.close();
			} catch (IOException | RuntimeException ignored) {
				// Everything is read, or the reading error is already on its way
			}
		}
	}

	static JSONObject checkFormat(String json) throws JSONException {
		JSONObject root = new JSONObject(json);
		if (!FORMAT.equals(root.optString("format"))) {
			throw new JSONException("Not a Gust Busters settings file");
		}
		return root;
	}

	static final String HIDDEN = "\u2022\u2022\u2022";
	static final int MAX_MESSAGE_LENGTH = 300;
	static final int MAX_STACK_LINES = 8;

	/** Names of the places of a backup (hidden in error details; positions are hidden by their shape). */
	static void collectPrivateTexts(JSONObject root, List<String> texts) {
		JSONArray locations = root.optJSONArray("locations");
		for (int i = 0; locations != null && i < locations.length(); i++) {
			JSONObject location = locations.optJSONObject(i);
			if (location == null) continue;
			addPrivateText(texts, location.optString("title", ""));
			addPrivateText(texts, location.optString("title_detailed", ""));
		}
		JSONObject selected = root.optJSONObject("selected_location");
		if (selected != null) addPrivateText(texts, selected.optString("title", ""));
	}

	private static void addPrivateText(List<String> texts, String text) {
		if (text != null && text.trim().length() >= 3 && !texts.contains(text)) texts.add(text);
	}

	/** Hides the names of the places and anything that looks like a position (47.1234). */
	static String scrub(String message, List<String> privateTexts) {
		if (message == null) return "";
		List<String> longestFirst = new ArrayList<>(privateTexts);
		longestFirst.sort((a, b) -> b.length() - a.length());
		for (String text : longestFirst) {
			message = message.replace(text, HIDDEN);
		}
		message = message.replaceAll("-?\\d+[.,]\\d{3,}", HIDDEN);
		if (message.length() > MAX_MESSAGE_LENGTH) {
			message = message.substring(0, MAX_MESSAGE_LENGTH) + "\u2026";
		}
		return message;
	}

	/**
	 * Error type and message (with its causes), then where it happened: the first lines of the
	 * deepest cause, and the lines of this app below them.
	 */
	static String describeFailure(Throwable failure, List<String> privateTexts) {
		if (failure == null) return "";
		StringBuilder text = new StringBuilder();
		Throwable deepest = failure;
		int depth = 0;
		for (Throwable t = failure; t != null && depth < 3; t = t.getCause(), depth++) {
			if (depth > 0) text.append("\nCause: ");
			text.append(t.getClass().getSimpleName());
			String message = scrub(t.getMessage(), privateTexts);
			if (!message.isEmpty()) text.append("\n").append(message);
			deepest = t;
		}
		StackTraceElement[] stack = deepest.getStackTrace();
		int lines = 0;
		for (int i = 0; stack != null && i < stack.length && lines < MAX_STACK_LINES; i++) {
			boolean ownCode = stack[i].getClassName().startsWith("net.gitsaibot.af");
			if (i < 3 || ownCode) {
				// Class, method and line only: in the APK the file name is replaced by a long code
				text.append("\n\u2192 ").append(stack[i].getClassName()).append('.')
						.append(stack[i].getMethodName()).append(':').append(stack[i].getLineNumber());
				lines++;
			}
		}
		return text.toString();
	}

	/* ---------- Android part ---------- */

	public static String buildBackup(Context context, AfLocationInfo currentLocation) throws JSONException {
		SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);

		JSONObject root = new JSONObject();
		root.put("format", FORMAT);
		root.put("version", VERSION);
		root.put("created", System.currentTimeMillis());
		root.put("settings", settingsToJson(prefs.getAll()));

		JSONArray locations = new JSONArray();
		Cursor c = context.getContentResolver().query(AfLocations.CONTENT_URI, null, null, null, null);
		if (c != null) {
			try {
				while (c.moveToNext()) {
					JSONObject location = new JSONObject();
					location.put("title", getString(c, AfLocationsColumns.TITLE));
					location.put("title_detailed", getString(c, AfLocationsColumns.TITLE_DETAILED));
					location.put("latitude", getDouble(c, AfLocationsColumns.LATITUDE));
					location.put("longitude", getDouble(c, AfLocationsColumns.LONGITUDE));
					location.put("time_zone", getString(c, AfLocationsColumns.TIME_ZONE));
					locations.put(location);
				}
			} finally {
				c.close();
			}
		}
		root.put("locations", locations);

		if (currentLocation != null && currentLocation.getLatitude() != null && currentLocation.getLongitude() != null) {
			JSONObject selected = new JSONObject();
			selected.put("title", currentLocation.getTitle());
			selected.put("latitude", currentLocation.getLatitude());
			selected.put("longitude", currentLocation.getLongitude());
			root.put("selected_location", selected);
		}

		return root.toString(2);
	}

	/**
	 * Restores a backup. Never throws: every step runs on its own, what works is kept, and the
	 * first step that failed is described in the result.
	 */
	public static RestoreResult restoreBackup(Context context, String json) {
		RestoreResult result = new RestoreResult();

		JSONObject root;
		try {
			root = checkFormat(json);
		} catch (Exception e) {
			result.fail(Step.CHECK_FORMAT, 0, e);
			return result;
		}
		collectPrivateTexts(root, result.privateTexts);

		// Settings: written to the editing state, applied with "Apply changes"
		try {
			result.numSettings = restoreSettings(context, root.optJSONObject("settings"));
		} catch (Exception e) {
			result.fail(Step.SETTINGS, 0, e);
		}

		// Locations: add the ones that are missing, one by one
		ContentResolver resolver = context.getContentResolver();
		JSONArray locations = root.optJSONArray("locations");
		for (int i = 0; locations != null && i < locations.length(); i++) {
			try {
				if (restoreLocation(resolver, locations.optJSONObject(i))) {
					result.numLocationsAdded++;
				}
			} catch (Exception e) {
				result.numLocationsFailed++;
				result.fail(Step.LOCATION, i + 1, e);
			}
		}

		// Location shown by the widget when the backup was made
		try {
			JSONObject selected = root.optJSONObject("selected_location");
			if (selected != null && selected.has("latitude") && selected.has("longitude")) {
				Uri locationUri = findLocation(resolver, selected.getDouble("latitude"), selected.getDouble("longitude"));
				if (locationUri != null) {
					result.selectedLocation = AfLocationInfo.build(context, locationUri);
				}
			}
		} catch (Exception e) {
			result.fail(Step.SELECTED_LOCATION, 0, e);
		}

		return result;
	}

	private static int restoreSettings(Context context, JSONObject json) throws IOException {
		Map<String, Object> settings = settingsFromJson(json);
		SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(context).edit();
		for (Map.Entry<String, Object> entry : settings.entrySet()) {
			Object value = entry.getValue();
			if (value instanceof Boolean) editor.putBoolean(entry.getKey(), (Boolean) value);
			else if (value instanceof Integer) editor.putInt(entry.getKey(), (Integer) value);
			else if (value instanceof Long) editor.putLong(entry.getKey(), (Long) value);
			else if (value instanceof String) editor.putString(entry.getKey(), (String) value);
		}
		if (!editor.commit()) {
			throw new IOException("The settings could not be written to the phone");
		}
		return settings.size();
	}

	/** Adds a place of the backup; returns false when there is nothing to add (already there, or no position). */
	private static boolean restoreLocation(ContentResolver resolver, JSONObject location) throws JSONException {
		if (location == null || !location.has("latitude") || !location.has("longitude")) return false;

		double latitude = location.getDouble("latitude");
		double longitude = location.getDouble("longitude");
		if (findLocation(resolver, latitude, longitude) != null) return false;

		ContentValues values = new ContentValues();
		values.put(AfLocationsColumns.TITLE, location.optString("title", ""));
		values.put(AfLocationsColumns.TITLE_DETAILED, location.optString("title_detailed", ""));
		values.put(AfLocationsColumns.LATITUDE, latitude);
		values.put(AfLocationsColumns.LONGITUDE, longitude);
		String timeZone = location.optString("time_zone", "");
		if (!timeZone.isEmpty() && !timeZone.equals("null")) {
			values.put(AfLocationsColumns.TIME_ZONE, timeZone);
		}
		if (resolver.insert(AfLocations.CONTENT_URI, values) == null) {
			throw new IllegalStateException("The place was not added to the database");
		}
		return true;
	}

	private static Uri findLocation(ContentResolver resolver, double latitude, double longitude) {
		Cursor c = resolver.query(AfLocations.CONTENT_URI, null, null, null, null);
		if (c == null) return null;
		try {
			while (c.moveToNext()) {
				Double lat = getDouble(c, AfLocationsColumns.LATITUDE);
				Double lon = getDouble(c, AfLocationsColumns.LONGITUDE);
				if (lat != null && lon != null
						&& Math.abs(lat - latitude) < 0.001 && Math.abs(lon - longitude) < 0.001) {
					long id = c.getLong(c.getColumnIndexOrThrow(AfLocations._ID));
					return ContentUris.withAppendedId(AfLocations.CONTENT_URI, id);
				}
			}
		} finally {
			c.close();
		}
		return null;
	}

	private static String getString(Cursor c, String column) {
		int i = c.getColumnIndex(column);
		return (i == -1 || c.isNull(i)) ? null : c.getString(i);
	}

	private static Double getDouble(Cursor c, String column) {
		int i = c.getColumnIndex(column);
		return (i == -1 || c.isNull(i)) ? null : c.getDouble(i);
	}
}
