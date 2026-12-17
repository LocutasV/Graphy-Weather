package net.gitsaibot.af;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceGroupAdapter;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;

import net.gitsaibot.af.kit.KitCartes;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/**
 * Les réglages d'un widget dans un Android simulé (Robolectric) : les lignes doivent être posées
 * sur les cartes du kit (en retrait de 16 dp), et les titres de section rester sur le fond.
 */
@RunWith(RobolectricTestRunner.class)
public class AfCartesReglagesTest {

	private static int nombreDeCartes(RecyclerView liste) {
		int n = 0;
		for (int i = 0; i < liste.getItemDecorationCount(); i++) {
			if (liste.getItemDecorationAt(i) instanceof KitCartes) n++;
		}
		return n;
	}

	@Test
	public void lesReglagesDuWidgetSontPosesSurDesCartes() {
		Context context = ApplicationProvider.getApplicationContext();
		Intent intent = new Intent(context, AfPreferenceActivity.class)
				.setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
				.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42);

		try (ActivityScenario<AfPreferenceActivity> scenario = ActivityScenario.launch(intent)) {
			scenario.onActivity(ecran -> {
				shadowOf(Looper.getMainLooper()).idle();
				AfPreferenceFragment reglages = (AfPreferenceFragment) ecran.getSupportFragmentManager()
						.findFragmentById(R.id.fragment_preference_activity);
				assertNotNull(reglages);
				RecyclerView liste = reglages.getListView();

				assertEquals("Les cartes du kit ne sont pas posées sur la liste des réglages", 1, nombreDeCartes(liste));

				// Demander les cartes une seconde fois ne doit pas les poser en double.
				KitCartes.appliquer(reglages);
				assertEquals(1, nombreDeCartes(liste));

				int marge = Math.round(16 * context.getResources().getDisplayMetrics().density);
				PreferenceGroupAdapter adaptateur = (PreferenceGroupAdapter) liste.getAdapter();
				assertNotNull(adaptateur);
				int lignes = 0, titres = 0;
				for (int i = 0; i < liste.getChildCount(); i++) {
					View vue = liste.getChildAt(i);
					Preference reglage = adaptateur.getItem(liste.getChildAdapterPosition(vue));
					if (reglage instanceof PreferenceCategory) {
						titres++;
						assertEquals("Le titre « " + reglage.getTitle() + " » devrait rester sur le fond", 0, vue.getLeft());
					} else {
						lignes++;
						assertEquals("La ligne « " + reglage.getTitle() + " » devrait être en retrait, sur une carte",
								marge, vue.getLeft());
						assertEquals(liste.getWidth() - marge, vue.getRight());
					}
				}
				assertTrue("Aucune ligne de réglage affichée", lignes > 0);
				assertTrue("Aucun titre de section affiché", titres > 0);
			});
		}
	}
}
