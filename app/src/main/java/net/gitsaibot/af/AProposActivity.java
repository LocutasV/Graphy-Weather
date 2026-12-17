package net.gitsaibot.af;

import android.os.Bundle;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import net.gitsaibot.af.kit.Ecrans;
import net.gitsaibot.af.kit.KitActivity;

/** À propos, au modèle commun du kit graphisme : version, ce que l'appli envoie, licence, code, auteur, bibliothèques. */
public class AProposActivity extends KitActivity {
    private static final String DEPOT = "https://github.com/auborddulit/AF-Wind-Widget";
    private static final String LICENCE = "https://www.gnu.org/licenses/gpl-3.0.html";

    /** Bibliothèques, polices, icônes et données utilisées par l'app, avec leur licence. */
    private static final String[][] BIBLIOTHEQUES = {
            { "AndroidX (Core, AppCompat, Activity, Preference, WorkManager…)", "Apache 2.0" },
            { "Material Components for Android", "Apache 2.0" },
            { "Gson", "Apache 2.0" },
            { "Kit graphisme (auborddulit)", "MIT" },
            { "Outfit", "SIL Open Font License 1.1" },
            { "Meteocons (Bas Milius)", "MIT" },
            { "Material Symbols (Google)", "Apache 2.0" },
            { "Open-Meteo", "CC BY 4.0" },
            { "MET Norway", "CC BY 4.0" },
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_a_propos);
        Ecrans.barreSecondaire(this, getString(io.github.auborddulit.kit.base.R.string.kit_a_propos));
        Ecrans.margesSysteme(findViewById(R.id.scroll), false);
        Ecrans.nomDeLApp(findViewById(R.id.nom_app));

        Ecrans.ligne(findViewById(R.id.ligne_version), getString(io.github.auborddulit.kit.base.R.string.kit_version),
                null, Ecrans.versionInstallee(this), null);
        Ecrans.ligne(findViewById(R.id.ligne_nouveautes), getString(io.github.auborddulit.kit.base.R.string.kit_quoi_de_neuf),
                null, null, () -> Ecrans.ouvrir(this, DEPOT + "/releases"));
        Ecrans.ligne(findViewById(R.id.ligne_licence), getString(io.github.auborddulit.kit.base.R.string.kit_licence),
                null, "GPL-3.0", () -> Ecrans.ouvrir(this, LICENCE));
        Ecrans.ligne(findViewById(R.id.ligne_code), getString(io.github.auborddulit.kit.base.R.string.kit_code_source),
                null, "GitHub", () -> Ecrans.ouvrir(this, DEPOT));
        Ecrans.ligne(findViewById(R.id.ligne_auteur), getString(io.github.auborddulit.kit.base.R.string.kit_auteur),
                null, "auborddulit", null);
        Ecrans.ligne(findViewById(R.id.ligne_bibliotheques), getString(io.github.auborddulit.kit.base.R.string.kit_bibliotheques),
                null, String.valueOf(BIBLIOTHEQUES.length), this::montrerBibliotheques);
    }

    private void montrerBibliotheques() {
        StringBuilder s = new StringBuilder();
        for (String[] b : BIBLIOTHEQUES) {
            if (s.length() > 0) s.append("\n\n");
            s.append(b[0]).append('\n').append(b[1]);
        }
        s.append("\n\n").append(getString(R.string.credits_autres));
        new MaterialAlertDialogBuilder(this)
                .setTitle(io.github.auborddulit.kit.base.R.string.kit_bibliotheques)
                .setMessage(s)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}
