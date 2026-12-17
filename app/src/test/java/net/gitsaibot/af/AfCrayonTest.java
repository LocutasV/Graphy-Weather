package net.gitsaibot.af;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.robolectric.Shadows.shadowOf;

import android.appwidget.AppWidgetManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.widget.Button;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;

import net.gitsaibot.af.AfProvider.AfLocations;
import net.gitsaibot.af.util.AfLocationInfo;
import net.gitsaibot.af.util.AfWidgetInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/**
 * Le crayon de l'écran d'accueil (appui long sur le widget) rouvre l'écran de réglages comme
 * pour un nouveau widget. Dans un Android simulé (Robolectric) : un widget déjà réglé doit
 * garder son lieu, et un widget inconnu doit toujours repartir de zéro.
 */
@RunWith(RobolectricTestRunner.class)
public class AfCrayonTest {

	private static Intent crayon(Context context, int appWidgetId) {
		return new Intent(context, AfPreferenceActivity.class)
				.setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
				.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
	}

	private static AfLocationInfo lieuDuWidget(Context context, Uri widget) throws Exception {
		AfWidgetInfo info = AfWidgetInfo.build(context, widget);
		return info.getViewInfo() != null ? info.getViewInfo().getLocationInfo() : null;
	}

	@Test
	public void leCrayonGardeLesReglagesDUnWidgetDejaRegle() throws Exception {
		Context context = ApplicationProvider.getApplicationContext();
		AfLocationInfo berlin = AfLocationInfo.build(context, ContentUris.withAppendedId(AfLocations.CONTENT_URI, 1));
		AfWidgetInfo regle = new AfWidgetInfo(7, AfProvider.AfWidgets.SIZE_LARGE_TINY, null);
		regle.setViewInfo(berlin, AfProvider.AfViews.TYPE_DETAILED);
		Uri widget = regle.commit(context);
		assertNotNull(widget);

		try (ActivityScenario<AfPreferenceActivity> scenario = ActivityScenario.launch(crayon(context, 7))) {
			scenario.onActivity(ecran -> {
				shadowOf(Looper.getMainLooper()).idle();
				Button bouton = ecran.findViewById(R.id.add_widget_button);
				assertEquals("L'écran devrait proposer d'enregistrer, pas d'ajouter un widget",
						context.getString(R.string.enregistrer), bouton.getText().toString());
			});
		}

		AfLocationInfo lieu = lieuDuWidget(context, widget);
		assertNotNull("Le crayon a effacé le lieu du widget", lieu);
		assertEquals(berlin.getTitle(), lieu.getTitle());
	}

	@Test
	public void unNouveauWidgetRepartDeZero() throws Exception {
		Context context = ApplicationProvider.getApplicationContext();

		try (ActivityScenario<AfPreferenceActivity> scenario = ActivityScenario.launch(crayon(context, 8))) {
			scenario.onActivity(ecran -> {
				shadowOf(Looper.getMainLooper()).idle();
				Button bouton = ecran.findViewById(R.id.add_widget_button);
				assertEquals(context.getString(io.github.auborddulit.kit.base.R.string.kit_ajouter_widget),
						bouton.getText().toString());
			});
		}

		Uri widget = ContentUris.withAppendedId(AfProvider.AfWidgets.CONTENT_URI, 8);
		assertNull("Un nouveau widget ne devrait pas encore avoir de lieu", lieuDuWidget(context, widget));
	}
}
