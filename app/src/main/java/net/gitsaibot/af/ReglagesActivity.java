package net.gitsaibot.af;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButtonToggleGroup;

import net.gitsaibot.af.kit.Apparence;
import net.gitsaibot.af.kit.Ecrans;
import net.gitsaibot.af.kit.KitActivity;

/**
 * Réglages de l'app (maquette docs/maquettes/af-06-reglages) : Apparence, Langue, L'appli et la version.
 * Chaque changement s'applique tout de suite.
 */
public class ReglagesActivity extends KitActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reglages);
        Ecrans.barreSecondaire(this, getString(io.github.auborddulit.kit.base.R.string.kit_reglages));
        Ecrans.margesSysteme(findViewById(R.id.scroll), false);

        // --- Apparence : thème
        MaterialButtonToggleGroup theme = findViewById(R.id.theme_group);
        String t = Apparence.theme(this);
        theme.check(Apparence.CLAIR.equals(t) ? R.id.theme_clair
                : Apparence.SOMBRE.equals(t) ? R.id.theme_sombre : R.id.theme_systeme);
        theme.addOnButtonCheckedListener((g, id, coche) -> {
            if (!coche) return;
            String choix = id == R.id.theme_clair ? Apparence.CLAIR
                    : id == R.id.theme_sombre ? Apparence.SOMBRE : Apparence.SYSTEME;
            if (!choix.equals(Apparence.theme(this))) Apparence.setTheme(this, choix);
        });

        // --- Apparence : couleur d'accent (Système et les 6 accents du kit)
        Ecrans.pastillesAccent(findViewById(R.id.accent_swatches), Apparence.accent(this), a -> {
            if (!a.equals(Apparence.accent(this))) {
                Apparence.setAccent(this, a);
                recreate();
            }
        });
        ((TextView) findViewById(R.id.accent_aide)).setText(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? io.github.auborddulit.kit.base.R.string.kit_accent_aide_systeme
                : io.github.auborddulit.kit.base.R.string.kit_accent_aide_sans_systeme);

        // --- Langue (l'allemand reste disponible en suivant la langue du téléphone)
        MaterialButtonToggleGroup langue = findViewById(R.id.langue_group);
        String l = Apparence.langue();
        langue.check("fr".equals(l) ? R.id.langue_fr : "en".equals(l) ? R.id.langue_en : R.id.langue_systeme);
        langue.addOnButtonCheckedListener((g, id, coche) -> {
            if (!coche) return;
            String choix = id == R.id.langue_fr ? "fr" : id == R.id.langue_en ? "en" : "";
            if (!choix.equals(Apparence.langue())) Apparence.setLangue(choix);
        });

        // --- L'appli
        Ecrans.ligne(findViewById(R.id.ligne_a_propos), getString(io.github.auborddulit.kit.base.R.string.kit_a_propos),
                null, null, () -> startActivity(new Intent(this, AProposActivity.class)));
        ((TextView) findViewById(R.id.pied)).setText(getString(R.string.pied_version, Ecrans.versionInstallee(this)));
    }
}
