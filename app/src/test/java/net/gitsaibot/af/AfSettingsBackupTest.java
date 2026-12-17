package net.gitsaibot.af;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AfSettingsBackupTest {

	private static Map<String, Object> samplePreferences() {
		Map<String, Object> prefs = new HashMap<>();
		prefs.put("wind_enabled_bool", true);
		prefs.put("wind_threshold_string", "45");
		prefs.put("wind_color_int", 0xFF2EC990);
		prefs.put("background_color_int", 0xC8222222);
		prefs.put("global_temp_provider_string", "1");
		prefs.put("global_temp_wifi_only_bool", false);
		// Not backed up
		prefs.put("global_temp_dp_calibrationPortraitDimension_string", "100x200");
		prefs.put("global_provider_string", "1");
		prefs.put("backup_wind_color_int", 0xFF000000);
		prefs.put("exact_dimension_long", 12L);
		prefs.put("no_type_suffix", "x");
		return prefs;
	}

	@Test
	public void keepsWidgetAndChosenGlobalSettings() throws JSONException {
		JSONObject json = AfSettingsBackup.settingsToJson(samplePreferences());
		assertTrue(json.has("wind_enabled_bool"));
		assertTrue(json.has("wind_threshold_string"));
		assertTrue(json.has("wind_color_int"));
		assertTrue(json.has("global_temp_provider_string"));
		assertTrue(json.has("global_temp_wifi_only_bool"));
		assertFalse(json.has("global_temp_dp_calibrationPortraitDimension_string"));
		assertFalse(json.has("global_provider_string"));
		assertFalse(json.has("backup_wind_color_int"));
		assertFalse(json.has("exact_dimension_long"));
		assertFalse(json.has("no_type_suffix"));
	}

	@Test
	public void roundTripKeepsValuesAndTypes() throws JSONException {
		JSONObject json = AfSettingsBackup.settingsToJson(samplePreferences());
		Map<String, Object> restored = AfSettingsBackup.settingsFromJson(new JSONObject(json.toString()));
		assertEquals(Boolean.TRUE, restored.get("wind_enabled_bool"));
		assertEquals("45", restored.get("wind_threshold_string"));
		assertEquals(0xFF2EC990, restored.get("wind_color_int"));
		assertEquals(0xC8222222, restored.get("background_color_int"));
		assertEquals("1", restored.get("global_temp_provider_string"));
		assertEquals(6, restored.size());
	}

	@Test(expected = JSONException.class)
	public void rejectsOtherFiles() throws JSONException {
		AfSettingsBackup.checkFormat("{\"hello\":\"world\"}");
	}

	@Test
	public void acceptsBackupFiles() throws JSONException {
		JSONObject root = AfSettingsBackup.checkFormat("{\"format\":\"af-wind-settings\",\"version\":1}");
		assertEquals(1, root.getInt("version"));
	}

	/* ---------- Error details: no name and no position of a place ---------- */

	private static List<String> privateTextsOf(String json) throws JSONException {
		List<String> texts = new ArrayList<>();
		AfSettingsBackup.collectPrivateTexts(new JSONObject(json), texts);
		return texts;
	}

	private static final String INVENTED_PLACES = "{\"format\":\"af-wind-settings\",\"locations\":["
			+ "{\"title\":\"Port-Imaginaire\",\"title_detailed\":\"Port-Imaginaire, Bretagne, France\","
			+ "\"latitude\":47.1234,\"longitude\":-3.4567}],"
			+ "\"selected_location\":{\"title\":\"Port-Imaginaire\",\"latitude\":47.1234,\"longitude\":-3.4567}}";

	@Test
	public void errorDetailsHidePlaceNamesAndPositions() throws JSONException {
		List<String> privateTexts = privateTextsOf(INVENTED_PLACES);
		String scrubbed = AfSettingsBackup.scrub(
				"Cannot add Port-Imaginaire, Bretagne, France (Port-Imaginaire) at 47.1234,-3.4567", privateTexts);
		assertFalse(scrubbed.contains("Imaginaire"));
		assertFalse(scrubbed.contains("Bretagne"));
		assertFalse(scrubbed.contains("47.1234"));
		assertFalse(scrubbed.contains("3.4567"));
		assertTrue(scrubbed.startsWith("Cannot add "));
	}

	@Test
	public void errorDetailsKeepOrdinaryNumbers() {
		String scrubbed = AfSettingsBackup.scrub("row 12 of table aixlocations (code 1.5)", new ArrayList<>());
		assertEquals("row 12 of table aixlocations (code 1.5)", scrubbed);
	}

	@Test
	public void errorDetailsAreShortened() {
		StringBuilder longMessage = new StringBuilder();
		for (int i = 0; i < 100; i++) longMessage.append("long message ");
		String scrubbed = AfSettingsBackup.scrub(longMessage.toString(), new ArrayList<>());
		assertEquals(AfSettingsBackup.MAX_MESSAGE_LENGTH + 1, scrubbed.length());
	}

	@Test
	public void describesTheErrorItsCauseAndWhereItHappened() throws JSONException {
		Exception failure = new IllegalStateException("Could not add Port-Imaginaire",
				new IllegalArgumentException("bad value 47.1234"));
		String text = AfSettingsBackup.describeFailure(failure, privateTextsOf(INVENTED_PLACES));
		assertTrue(text.startsWith("IllegalStateException\nCould not add " + AfSettingsBackup.HIDDEN));
		assertTrue(text.contains("Cause: IllegalArgumentException"));
		assertTrue(text.contains("AfSettingsBackupTest"));
		assertFalse(text.contains("Imaginaire"));
		assertFalse(text.contains("47.1234"));
	}

	@Test
	public void resultRemembersOnlyTheFirstFailure() {
		AfSettingsBackup.RestoreResult result = new AfSettingsBackup.RestoreResult();
		assertTrue(result.isComplete());
		result.fail(AfSettingsBackup.Step.LOCATION, 3, new IllegalStateException("first"));
		result.fail(AfSettingsBackup.Step.SELECTED_LOCATION, 0, new IllegalStateException("second"));
		assertFalse(result.isComplete());
		assertEquals(AfSettingsBackup.Step.LOCATION, result.failedStep);
		assertEquals(3, result.failedIndex);
		assertTrue(result.describeFailure().contains("first"));
	}

	/* ---------- Reading the file ---------- */

	/** A file that reads well but fails when closed, as some cloud or synced folders do. */
	static InputStream failsWhenClosed(String content) {
		return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)) {
			@Override
			public void close() throws IOException {
				throw new IOException("Simulated failure when closing the file");
			}
		};
	}

	@Test
	public void readsAFileThatFailsWhenClosed() throws IOException {
		StringBuilder longText = new StringBuilder("{\"format\":\"af-wind-settings\",\"note\":\"");
		for (int i = 0; i < 500; i++) longText.append("Pyrénées ");
		longText.append("\"}");
		assertEquals(longText.toString(), AfSettingsBackup.readAll(failsWhenClosed(longText.toString())));
	}

	@Test(expected = IOException.class)
	public void reportsAFileThatCannotBeRead() throws IOException {
		AfSettingsBackup.readAll(new InputStream() {
			@Override
			public int read() throws IOException {
				throw new IOException("Simulated failure when reading the file");
			}
		});
	}
}
