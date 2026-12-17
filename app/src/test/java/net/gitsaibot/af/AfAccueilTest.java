package net.gitsaibot.af;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;

import net.gitsaibot.af.AfProvider.AfLocations;
import net.gitsaibot.af.util.AfLocationInfo;
import net.gitsaibot.af.util.AfWidgetInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/**
 * L'accueil « Mes widgets » dans un Android simulé (Robolectric) : une carte par widget posé,
 * et toucher une carte ouvre les réglages de ce widget.
 */
@RunWith(RobolectricTestRunner.class)
public class AfAccueilTest {

	private static String texte(View carte, int id) {
		return ((TextView) carte.findViewById(id)).getText().toString();
	}

	@Test
	public void sansWidgetLAccueilProposeDEnAjouterUn() {
		Context context = ApplicationProvider.getApplicationContext();

		try (ActivityScenario<AfIntro> scenario = ActivityScenario.launch(AfIntro.class)) {
			scenario.onActivity(ecran -> {
				LinearLayout liste = ecran.findViewById(R.id.liste_widgets);
				assertEquals(0, liste.getChildCount());
				assertEquals(View.VISIBLE, ecran.findViewById(R.id.encadre_widget).getVisibility());
				assertEquals(context.getString(R.string.accueil_reglages_ou),
						((TextView) ecran.findViewById(R.id.aide_widgets)).getText().toString());
			});
		}
	}

	@Test
	public void uneCarteParWidgetEtLaToucherOuvreSesReglages() throws Exception {
		Application context = ApplicationProvider.getApplicationContext();
		ComponentName widget = new ComponentName(context, AfWidget.class);
		AppWidgetManager awm = AppWidgetManager.getInstance(context);
		shadowOf(awm).bindAppWidgetId(7, widget);
		shadowOf(awm).bindAppWidgetId(12, widget);

		// Le widget 7 est réglé sur Berlin (lieu d'origine de l'app) ; le 12 est posé mais jamais réglé.
		AfLocationInfo berlin = AfLocationInfo.build(context, ContentUris.withAppendedId(AfLocations.CONTENT_URI, 1));
		AfWidgetInfo regle = new AfWidgetInfo(7, AfProvider.AfWidgets.SIZE_LARGE_TINY, null);
		regle.setViewInfo(berlin, AfProvider.AfViews.TYPE_DETAILED);
		Uri widgetRegle = regle.commit(context);
		assertNotNull(widgetRegle);

		try (ActivityScenario<AfIntro> scenario = ActivityScenario.launch(AfIntro.class)) {
			scenario.onActivity(ecran -> {
				LinearLayout liste = ecran.findViewById(R.id.liste_widgets);
				assertEquals(2, liste.getChildCount());
				assertEquals(View.GONE, ecran.findViewById(R.id.encadre_widget).getVisibility());

				View premiere = liste.getChildAt(0);
				assertEquals(berlin.getTitle(), texte(premiere, R.id.titre));
				assertEquals(context.getString(R.string.accueil_widget_n, 1,
								context.getString(io.github.auborddulit.kit.base.R.string.kit_fond_semi).toLowerCase()),
						texte(premiere, R.id.sous_titre));

				View seconde = liste.getChildAt(1);
				assertEquals(context.getString(R.string.accueil_sans_lieu), texte(seconde, R.id.titre));

				// Widget réglé : ses réglages se rouvrent, sans rien effacer.
				premiere.findViewById(R.id.ligne).performClick();
				Intent ouvert = shadowOf(context).getNextStartedActivity();
				assertNotNull("Toucher la carte n'a rien ouvert", ouvert);
				assertEquals(AfPreferenceActivity.class.getName(), ouvert.getComponent().getClassName());
				assertEquals(Intent.ACTION_EDIT, ouvert.getAction());
				assertEquals(widgetRegle, ouvert.getData());

				// Widget jamais réglé : ses premiers réglages s'ouvrent.
				seconde.findViewById(R.id.ligne).performClick();
				ouvert = shadowOf(context).getNextStartedActivity();
				assertNotNull("Toucher la carte n'a rien ouvert", ouvert);
				assertEquals(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE, ouvert.getAction());
				assertEquals(12, ouvert.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1));
				assertNull(shadowOf(context).getNextStartedActivity());
			});
		}
	}
}
