package net.gitsaibot.af;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.robolectric.Shadows.shadowOf;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.button.MaterialButton;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/**
 * Le bouton principal des réglages d'un widget (« Ajouter le widget ») dans un Android simulé
 * (Robolectric) : il doit avoir la forme demandée par le guide de style du kit, c'est-à-dire
 * toute la largeur moins 16 dp de marge de chaque côté, 56 dp de haut et des coins de 16 dp.
 */
@RunWith(RobolectricTestRunner.class)
public class AfBoutonPrincipalTest {

	@Test
	public void leBoutonPrincipalALaFormeDuGuide() {
		Context context = ApplicationProvider.getApplicationContext();
		Intent intent = new Intent(context, AfPreferenceActivity.class)
				.setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
				.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42);

		try (ActivityScenario<AfPreferenceActivity> scenario = ActivityScenario.launch(intent)) {
			scenario.onActivity(ecran -> {
				shadowOf(Looper.getMainLooper()).idle();
				MaterialButton bouton = ecran.findViewById(R.id.add_widget_button);
				assertNotNull(bouton);

				float densite = context.getResources().getDisplayMetrics().density;
				int marge = Math.round(16 * densite);
				assertEquals("Les coins du bouton principal devraient faire 16 dp",
						Math.round(16 * densite), bouton.getCornerRadius());
				assertEquals("Le bouton principal devrait faire 56 dp de haut",
						Math.round(56 * densite), bouton.getHeight());
				assertEquals(marge, bouton.getLeft());
				assertEquals(ecran.findViewById(R.id.racine).getWidth() - 2 * marge, bouton.getWidth());
			});
		}
	}
}
