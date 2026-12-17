package net.gitsaibot.af;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.appbar.MaterialToolbar;

import net.gitsaibot.af.location.AfLocationSelectionActivity;
import net.gitsaibot.af.util.AfWidgetInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/**
 * Ouvre « Profils d'écran » et « Choisir un lieu » dans un Android simulé (Robolectric) :
 * les deux écrans doivent s'afficher sous l'en-tête du kit (flèche de retour et titre), sans planter.
 */
@RunWith(RobolectricTestRunner.class)
public class AfEcransSecondairesTest {

	private static MaterialToolbar enTete(android.app.Activity ecran) {
		MaterialToolbar barre = ecran.findViewById(R.id.toolbar);
		assertNotNull("L'écran n'a pas l'en-tête du kit", barre);
		assertNotNull("L'en-tête n'a pas de flèche de retour", barre.getNavigationIcon());
		return barre;
	}

	@Test
	public void profilsDEcranSOuvreSousLEnTeteDuKit() {
		Context context = ApplicationProvider.getApplicationContext();
		Uri widget = new AfWidgetInfo(42, AfProvider.AfWidgets.SIZE_LARGE_TINY, null).commit(context);
		assertNotNull(widget);

		Intent intent = new Intent(context, AfDeviceProfileActivity.class).setData(widget);
		try (ActivityScenario<AfDeviceProfileActivity> scenario = ActivityScenario.launch(intent)) {
			scenario.onActivity(ecran -> {
				shadowOf(Looper.getMainLooper()).idle();
				assertFalse("L'écran s'est refermé tout seul", ecran.isFinishing());

				assertEquals(context.getString(R.string.device_profiles_title), enTete(ecran).getTitle().toString());

				TextView guide = ecran.findViewById(R.id.af_device_profile_guide);
				assertEquals(context.getString(R.string.device_profiles_guide), guide.getText().toString());

				EditText largeur = ecran.findViewById(R.id.af_device_profile_portrait_width);
				assertTrue("La largeur en portrait n'est pas un nombre : " + largeur.getText(),
						largeur.getText().toString().matches("\\d+"));
			});
		}
	}

	@Test
	public void flecheDeRetourFermeProfilsDEcran() {
		Context context = ApplicationProvider.getApplicationContext();
		Uri widget = new AfWidgetInfo(43, AfProvider.AfWidgets.SIZE_LARGE_TINY, null).commit(context);

		Intent intent = new Intent(context, AfDeviceProfileActivity.class).setData(widget);
		try (ActivityScenario<AfDeviceProfileActivity> scenario = ActivityScenario.launch(intent)) {
			scenario.onActivity(ecran -> {
				MaterialToolbar barre = enTete(ecran);
				for (int i = 0; i < barre.getChildCount(); i++) {
					if (barre.getChildAt(i) instanceof android.widget.ImageButton) barre.getChildAt(i).performClick();
				}
				shadowOf(Looper.getMainLooper()).idle();
				assertTrue("La flèche de retour n'a pas fermé l'écran", ecran.isFinishing());
			});
		}
	}

	@Test
	public void choisirUnLieuSOuvreSousLEnTeteDuKit() {
		Context context = ApplicationProvider.getApplicationContext();

		try (ActivityScenario<AfLocationSelectionActivity> scenario = ActivityScenario.launch(AfLocationSelectionActivity.class)) {
			scenario.onActivity(ecran -> {
				assertEquals(context.getString(R.string.location_settings_title), enTete(ecran).getTitle().toString());
				assertNotNull(ecran.findViewById(R.id.add_location_button));
				assertNotNull(ecran.findViewById(R.id.bottomBar));

				// Les lieux arrivent en arrière-plan : une app neuve contient Berlin et Oslo.
				ListView liste = ecran.findViewById(android.R.id.list);
				long fin = System.currentTimeMillis() + 10_000;
				while (liste.getCount() < 2 && System.currentTimeMillis() < fin) {
					shadowOf(Looper.getMainLooper()).idle();
					try {
						Thread.sleep(20);
					} catch (InterruptedException e) {
						throw new AssertionError(e);
					}
				}
				assertEquals(2, liste.getCount());
			});
		}
	}
}
