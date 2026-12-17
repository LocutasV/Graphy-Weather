package net.gitsaibot.af;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Looper;
import android.os.NetworkOnMainThreadException;
import android.view.View;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;

import net.gitsaibot.af.AfProvider.AfLocations;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowDialog;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Rejoue la restauration d'une sauvegarde dans un Android simulé (Robolectric), sur une app
 * tout juste installée : la vraie base de données, les vrais réglages, le vrai écran.
 * Les lieux de la sauvegarde sont inventés.
 */
@RunWith(RobolectricTestRunner.class)
public class AfSettingsRestoreTest {

	private static final String DEBUT = "{\n"
			+ "  \"format\": \"af-wind-settings\",\n"
			+ "  \"version\": 1,\n"
			+ "  \"created\": 1797500000000,\n"
			+ "  \"settings\": {\n"
			+ "    \"wind_enabled_bool\": true,\n"
			+ "    \"wind_threshold_string\": \"45\",\n"
			+ "    \"wind_color_int\": -13710960,\n"
			+ "    \"background_style_string\": \"semi\",\n"
			+ "    \"global_temp_provider_string\": \"1\",\n"
			+ "    \"global_temp_update_rate_string\": \"1\",\n"
			+ "    \"global_temp_wifi_only_bool\": false\n"
			+ "  },\n"
			+ "  \"locations\": [\n"
			+ "    { \"title\": \"Berlin\", \"title_detailed\": \"Berlin, Germany\", \"latitude\": 52.52439880371094, \"longitude\": 13.41049957275391 },\n"
			+ "    { \"title\": \"Oslo\", \"title_detailed\": \"Oslo, Norway\", \"latitude\": 59.94944381713867, \"longitude\": 10.75638866424561 },\n";

	private static final String FIN = "  ],\n"
			+ "  \"selected_location\": { \"title\": \"Port-Imaginaire\", \"latitude\": 47.1234, \"longitude\": -3.4567 }\n"
			+ "}\n";

	private static final String PORT_IMAGINAIRE =
			"    { \"title\": \"Port-Imaginaire\", \"title_detailed\": \"Port-Imaginaire, Bretagne, France\", \"latitude\": 47.1234, \"longitude\": -3.4567, \"time_zone\": \"Europe/Paris\" }";

	/** Une sauvegarde comme celle de « Sauvegarder » : 4 lieux, dont 2 sans fuseau horaire. */
	static final String SAUVEGARDE = DEBUT + PORT_IMAGINAIRE + ",\n"
			+ "    { \"title\": \"Cap Fictif\", \"title_detailed\": \"Cap Fictif, Provence, France\", \"latitude\": 43.2109, \"longitude\": 5.4321, \"time_zone\": \"Europe/Paris\" }\n"
			+ FIN;

	/** La même, mais le 3e lieu est illisible (sa latitude n'est pas un nombre). */
	static final String SAUVEGARDE_UN_LIEU_ABIME = DEBUT
			+ "    { \"title\": \"Cap Fictif\", \"title_detailed\": \"Cap Fictif, Provence, France\", \"latitude\": \"nord\", \"longitude\": 5.4321 },\n"
			+ PORT_IMAGINAIRE + "\n"
			+ FIN;

	private static int nombreDeLieux(Context context) {
		try (Cursor c = context.getContentResolver().query(AfLocations.CONTENT_URI, null, null, null, null)) {
			assertNotNull(c);
			return c.getCount();
		}
	}

	private static void sansErreur(AfSettingsBackup.RestoreResult resultat) {
		assertTrue("Bloqué à l'étape " + resultat.failedStep + " " + resultat.failedIndex
				+ " : " + resultat.describeFailure(), resultat.isComplete());
	}

	@Test
	public void restaureSurUneAppToutJusteInstallee() {
		Context context = ApplicationProvider.getApplicationContext();
		assertEquals("Une app neuve contient Berlin et Oslo", 2, nombreDeLieux(context));

		AfSettingsBackup.RestoreResult resultat = AfSettingsBackup.restoreBackup(context, SAUVEGARDE);

		sansErreur(resultat);
		assertEquals(7, resultat.numSettings);
		assertEquals(2, resultat.numLocationsAdded);
		assertEquals(0, resultat.numLocationsFailed);
		assertEquals(4, nombreDeLieux(context));
		assertNotNull(resultat.selectedLocation);
		assertEquals("Port-Imaginaire", resultat.selectedLocation.getTitle());
		assertEquals("Europe/Paris", resultat.selectedLocation.getTimeZone());

		SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
		assertTrue(prefs.getBoolean("wind_enabled_bool", false));
		assertEquals("45", prefs.getString("wind_threshold_string", null));
	}

	@Test
	public void restaureDeuxFoisSansDoublon() {
		Context context = ApplicationProvider.getApplicationContext();
		sansErreur(AfSettingsBackup.restoreBackup(context, SAUVEGARDE));
		AfSettingsBackup.RestoreResult resultat = AfSettingsBackup.restoreBackup(context, SAUVEGARDE);
		sansErreur(resultat);
		assertEquals(0, resultat.numLocationsAdded);
		assertEquals(4, nombreDeLieux(context));
	}

	@Test
	public void sauvegardePuisRestaure() throws Exception {
		Context context = ApplicationProvider.getApplicationContext();
		AfSettingsBackup.RestoreResult premier = AfSettingsBackup.restoreBackup(context, SAUVEGARDE);
		sansErreur(premier);
		String sauvegarde = AfSettingsBackup.buildBackup(context, premier.selectedLocation);

		// Le lieu du widget est effacé, comme sur une app réinstallée : la restauration le remet
		context.getContentResolver().delete(premier.selectedLocation.getLocationUri(), null, null);
		assertEquals(3, nombreDeLieux(context));
		AfSettingsBackup.RestoreResult second = AfSettingsBackup.restoreBackup(context, sauvegarde);
		sansErreur(second);
		assertEquals(1, second.numLocationsAdded);
		assertNotNull(second.selectedLocation);
		assertEquals("Port-Imaginaire", second.selectedLocation.getTitle());
	}

	@Test
	public void unLieuAbimeNeBloquePasLeReste() {
		Context context = ApplicationProvider.getApplicationContext();

		AfSettingsBackup.RestoreResult resultat = AfSettingsBackup.restoreBackup(context, SAUVEGARDE_UN_LIEU_ABIME);

		assertFalse(resultat.isComplete());
		assertEquals(AfSettingsBackup.Step.LOCATION, resultat.failedStep);
		assertEquals(3, resultat.failedIndex);
		assertEquals(1, resultat.numLocationsFailed);
		assertEquals(7, resultat.numSettings);
		assertEquals(1, resultat.numLocationsAdded);
		assertEquals(3, nombreDeLieux(context));
		assertNotNull(resultat.selectedLocation);
		assertFalse(resultat.describeFailure().contains("Fictif"));
	}

	@Test
	public void unAutreFichierNeChangeRien() {
		Context context = ApplicationProvider.getApplicationContext();

		AfSettingsBackup.RestoreResult resultat = AfSettingsBackup.restoreBackup(context, "{\"bonjour\":\"monde\"}");

		assertEquals(AfSettingsBackup.Step.CHECK_FORMAT, resultat.failedStep);
		assertEquals(0, resultat.numSettings);
		assertEquals(2, nombreDeLieux(context));
		assertNull(resultat.selectedLocation);
	}

	/* ---------- L'écran : « Restaurer » sur un nouveau widget, jusqu'au bandeau ---------- */

	private interface Verification {
		void verifier(AfPreferenceActivity ecran);
	}

	/** Ouvre le réglage d'un nouveau widget, restaure [sauvegarde], puis lance la vérification. */
	private static void restaurerDansLEcran(String sauvegarde, Verification verification) {
		restaurerDansLEcran(new ByteArrayInputStream(sauvegarde.getBytes(StandardCharsets.UTF_8)), verification);
	}

	private static void restaurerDansLEcran(InputStream contenu, Verification verification) {
		Context context = ApplicationProvider.getApplicationContext();
		Uri fichier = Uri.parse("content://exemple.documents/document/af-wind-settings-2026-12-17.json");
		shadowOf(context.getContentResolver()).registerInputStream(fichier, contenu);

		Intent intent = new Intent(context, AfPreferenceActivity.class)
				.setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
				.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42);

		try (ActivityScenario<AfPreferenceActivity> scenario = ActivityScenario.launch(intent)) {
			scenario.onActivity(ecran -> {
				AfPreferenceFragment reglages = (AfPreferenceFragment) ecran.getSupportFragmentManager()
						.findFragmentById(R.id.fragment_preference_activity);
				assertNotNull(reglages);
				reglages.importSettings(fichier);
				attendreLeBandeau(ecran);
				verification.verifier(ecran);
			});
		}
	}

	/** Le fichier est lu en arrière-plan : on laisse l'écran travailler jusqu'à l'arrivée du bandeau. */
	private static void attendreLeBandeau(AfPreferenceActivity ecran) {
		long fin = System.currentTimeMillis() + 10_000;
		while (System.currentTimeMillis() < fin) {
			shadowOf(Looper.getMainLooper()).idle();
			if (ecran.findViewById(com.google.android.material.R.id.snackbar_text) != null) return;
			try {
				Thread.sleep(20);
			} catch (InterruptedException e) {
				throw new AssertionError(e);
			}
		}
	}

	/**
	 * Un fichier rangé dans un nuage : le lire passe par le réseau, ce qu'Android refuse
	 * pendant que l'app dessine l'écran (NetworkOnMainThreadException).
	 */
	private static InputStream fichierDansUnNuage(String contenu) {
		return new ByteArrayInputStream(contenu.getBytes(StandardCharsets.UTF_8)) {
			@Override
			public synchronized int read(byte[] b, int off, int len) {
				if (Looper.myLooper() == Looper.getMainLooper()) throw new NetworkOnMainThreadException();
				return super.read(b, off, len);
			}
		};
	}

	private static String texteDuBandeau(AfPreferenceActivity ecran) {
		TextView bandeau = ecran.findViewById(com.google.android.material.R.id.snackbar_text);
		assertNotNull("Un bandeau doit s'afficher", bandeau);
		return bandeau.getText().toString();
	}

	@Test
	public void ecranAfficheLaReussite() {
		restaurerDansLEcran(SAUVEGARDE, ecran ->
				assertEquals(ecran.getString(R.string.import_settings_done_toast, 2), texteDuBandeau(ecran)));
	}

	@Test
	public void ecranDitCeQuiABloqueEtMontreLeDetail() {
		restaurerDansLEcran(SAUVEGARDE_UN_LIEU_ABIME, ecran -> {
			assertEquals(
					ecran.getResources().getQuantityString(R.plurals.restauration_lieux_bloques, 1, 1),
					texteDuBandeau(ecran));

			View boutonDetail = ecran.findViewById(com.google.android.material.R.id.snackbar_action);
			assertNotNull(boutonDetail);
			boutonDetail.performClick();
			shadowOf(Looper.getMainLooper()).idle();

			Dialog fenetre = ShadowDialog.getLatestDialog();
			assertNotNull("La fenêtre « Détail » doit s'ouvrir", fenetre);
			String detail = ((TextView) fenetre.findViewById(R.id.detail)).getText().toString();
			assertTrue(detail, detail.contains(ecran.getString(R.string.etape_lieu, 3)));
			assertTrue(detail, detail.contains("JSONException"));
			assertFalse(detail, detail.contains("Fictif"));
			assertFalse(detail, detail.contains("Imaginaire"));
		});
	}

	/** Un fichier rangé dans un nuage peut échouer à la fermeture : la restauration reste réussie. */
	@Test
	public void ecranReussitMemeSiLaFermetureDuFichierEchoue() {
		restaurerDansLEcran(AfSettingsBackupTest.failsWhenClosed(SAUVEGARDE), ecran ->
				assertEquals(ecran.getString(R.string.import_settings_done_toast, 2), texteDuBandeau(ecran)));
	}

	/** Le défaut d'origine : la sauvegarde rangée dans un nuage n'était pas lue, sans que l'app dise pourquoi. */
	@Test
	public void ecranRestaureUnFichierRangeDansUnNuage() {
		restaurerDansLEcran(fichierDansUnNuage(SAUVEGARDE), ecran ->
				assertEquals(ecran.getString(R.string.import_settings_done_toast, 2), texteDuBandeau(ecran)));
	}

	@Test
	public void ecranRefuseUnAutreFichier() {
		restaurerDansLEcran("ceci n'est pas une sauvegarde", ecran ->
				assertEquals(ecran.getString(R.string.import_settings_failed_toast), texteDuBandeau(ecran)));
	}
}
