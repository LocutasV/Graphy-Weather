package net.gitsaibot.af.kit;

import android.os.Bundle;

import android.view.View;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

/** Écran de l'app : bord à bord (sauf exception), avec la couleur d'accent choisie dans les réglages. */
public abstract class KitActivity extends AppCompatActivity {
    private String accentApplique;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        accentApplique = Apparence.accent(this);
        getTheme().applyStyle(Apparence.surcouche(accentApplique), true);
        if (bordABord()) EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
    }

    /** Les écrans du kit s'affichent bord à bord et gèrent eux-mêmes les marges des barres du téléphone. */
    protected boolean bordABord() {
        return true;
    }

    /**
     * Affiche une mise en page reprise de l'app d'origine sous l'en-tête du kit (flèche de retour et titre),
     * en laissant la place des barres du téléphone.
     */
    protected void setContentViewAvecBarre(int layout, CharSequence titre) {
        LinearLayout racine = new LinearLayout(this);
        racine.setId(net.gitsaibot.af.R.id.racine);
        racine.setOrientation(LinearLayout.VERTICAL);
        racine.setBackgroundColor(getColor(io.github.auborddulit.kit.base.R.color.kit_fond));
        getLayoutInflater().inflate(net.gitsaibot.af.R.layout.barre_secondaire, racine, true);
        View contenu = getLayoutInflater().inflate(layout, racine, false);
        contenu.setFitsSystemWindows(false);
        racine.addView(contenu, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(racine);
        Ecrans.barreSecondaire(this, titre);
        Ecrans.margesSysteme(contenu, false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // L'accent a changé dans un autre écran : on redessine celui-ci.
        if (accentApplique != null && !accentApplique.equals(Apparence.accent(this))) recreate();
    }
}
