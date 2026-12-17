package net.gitsaibot.af;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Arrays;
import java.util.Locale;

import net.gitsaibot.af.util.AfLocationInfo;
import net.gitsaibot.af.util.AfWidgetInfo;
import net.gitsaibot.af.util.AfWidgetSettings;

import net.gitsaibot.af.kit.Ecrans;
import net.gitsaibot.af.kit.KitActivity;

/**
 * Accueil (maquettes docs/maquettes/af-07-accueil-*) : nom de l'app et ⚙ en haut, « Mes widgets »
 * (toucher un widget ouvre ses réglages, comme dans The Fridge Door) ou l'encadré « Ajouter le widget »
 * tant qu'il n'y en a aucun, puis l'aide pour lire le widget.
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
		AppWidgetManager awm = AppWidgetManager.getInstance(this);
		int[] ids = awm.getAppWidgetIds(new ComponentName(this, AfWidget.class));
		Arrays.sort(ids);

		// Mes widgets : une carte par widget posé
		LinearLayout liste = findViewById(R.id.liste_widgets);
		liste.removeAllViews();
		int padding = Math.round(16 * getResources().getDisplayMetrics().density);
		for (int i = 0; i < ids.length; i++) {
			Uri widgetUri = ContentUris.withAppendedId(AfProvider.AfWidgets.CONTENT_URI, ids[i]);
			AfWidgetInfo info = widget(widgetUri);
			// Un widget posé mais jamais réglé n'est pas encore dans la base : on ouvre alors ses premiers réglages.
			Intent reglages = info != null
					? new Intent(Intent.ACTION_EDIT, widgetUri, this, AfPreferenceActivity.class)
					: new Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE, null, this, AfPreferenceActivity.class)
							.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, ids[i]);
			View carte = getLayoutInflater().inflate(R.layout.carte_widget, liste, false);
			View ligne = carte.findViewById(R.id.ligne);
			ligne.setPaddingRelative(padding, ligne.getPaddingTop(), padding, ligne.getPaddingBottom());
			Ecrans.ligne(ligne, nomDuLieu(info), getString(R.string.accueil_widget_n, i + 1, nomDuFond(widgetUri)), null,
					() -> startActivity(reglages));
			liste.addView(carte);
		}

		// Sans widget : l'encadré pour en ajouter un. Certains écrans d'accueil ne savent pas
		// ajouter un widget depuis une app : on explique alors le geste.
		boolean aucun = ids.length == 0;
		findViewById(R.id.encadre_widget).setVisibility(aucun ? View.VISIBLE : View.GONE);
		boolean epinglage = awm.isRequestPinAppWidgetSupported();
		findViewById(R.id.btn_ajouter).setVisibility(epinglage ? View.VISIBLE : View.GONE);
		((TextView) findViewById(R.id.encadre_texte)).setText(
				epinglage ? R.string.accueil_pas_de_widget_texte : R.string.accueil_pas_de_widget_geste);
		((TextView) findViewById(R.id.aide_widgets)).setText(aucun
				? getString(R.string.accueil_reglages_ou)
				: getString(R.string.accueil_touche_un_widget) + "\n\n" + getString(R.string.accueil_en_poser_un_autre));
	}

	/** Le widget tel qu'il est rangé dans la base, ou null s'il n'y est pas (posé mais jamais réglé). */
	private AfWidgetInfo widget(Uri widgetUri) {
		try {
			return AfWidgetInfo.build(this, widgetUri);
		} catch (Exception e) {
			return null;
		}
	}

	/** Le lieu affiché par un widget, ou « Pas encore de lieu ». */
	private String nomDuLieu(AfWidgetInfo info) {
		AfLocationInfo lieu = info != null && info.getViewInfo() != null ? info.getViewInfo().getLocationInfo() : null;
		return lieu != null && lieu.getTitle() != null ? lieu.getTitle() : getString(R.string.accueil_sans_lieu);
	}

	/** Le fond choisi pour un widget, en minuscules pour la phrase « Widget 1 · fond semi-transparent ». */
	private String nomDuFond(Uri widgetUri) {
		String fond = AfWidgetSettings.build(this, widgetUri).getFond();
		int nom = AfWidgetSettings.FOND_OPAQUE.equals(fond) ? io.github.auborddulit.kit.base.R.string.kit_fond_opaque
				: AfWidgetSettings.FOND_TRANSPARENT.equals(fond) ? io.github.auborddulit.kit.base.R.string.kit_fond_transparent
				: io.github.auborddulit.kit.base.R.string.kit_fond_semi;
		return getString(nom).toLowerCase(Locale.getDefault());
	}

	/** Demande à l'écran d'accueil d'ajouter le widget ; ses réglages s'ouvrent ensuite pour choisir le lieu. */
	private void ajouterWidget() {
		AppWidgetManager awm = AppWidgetManager.getInstance(this);
		if (!awm.requestPinAppWidget(new ComponentName(this, AfWidget.class), null, null)) {
			Ecrans.bandeau(this, getString(R.string.accueil_pas_de_widget_geste));
		}
	}
}
