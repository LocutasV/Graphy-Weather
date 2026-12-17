package net.gitsaibot.af;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import net.gitsaibot.af.kit.Ecrans;
import net.gitsaibot.af.kit.KitActivity;

/**
 * Accueil (maquette docs/maquettes/af-03-accueil) : nom de l'app et ⚙ en haut,
 * encadré « Ajouter le widget » tant qu'il n'y en a aucun, puis l'aide pour lire le widget.
 */
public class AfIntro extends KitActivity {

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.intro);

		Ecrans.margesSysteme(findViewById(R.id.entete), true);
		Ecrans.margesSysteme(findViewById(R.id.scroll), false);
		Ecrans.nomDeLApp(findViewById(R.id.nom_app));

		findViewById(R.id.btn_reglages).setOnClickListener(v ->
				startActivity(new Intent(this, ReglagesActivity.class)));
		findViewById(R.id.btn_ajouter).setOnClickListener(v -> ajouterWidget());
	}

	@Override
	protected void onResume() {
		super.onResume();
		// L'encadré disparaît dès qu'un widget est posé sur l'écran d'accueil
		AppWidgetManager awm = AppWidgetManager.getInstance(this);
		int[] ids = awm.getAppWidgetIds(new ComponentName(this, AfWidget.class));
		findViewById(R.id.encadre_widget).setVisibility(ids.length == 0 ? View.VISIBLE : View.GONE);

		// Certains écrans d'accueil ne savent pas ajouter un widget depuis une app : on explique le geste
		boolean epinglage = awm.isRequestPinAppWidgetSupported();
		findViewById(R.id.btn_ajouter).setVisibility(epinglage ? View.VISIBLE : View.GONE);
		((TextView) findViewById(R.id.encadre_texte)).setText(
				epinglage ? R.string.accueil_pas_de_widget_texte : R.string.accueil_pas_de_widget_geste);
	}

	/** Demande à l'écran d'accueil d'ajouter le widget ; ses réglages s'ouvrent ensuite pour choisir le lieu. */
	private void ajouterWidget() {
		AppWidgetManager awm = AppWidgetManager.getInstance(this);
		if (!awm.requestPinAppWidget(new ComponentName(this, AfWidget.class), null, null)) {
			Ecrans.bandeau(this, getString(R.string.accueil_pas_de_widget_geste));
		}
	}
}
