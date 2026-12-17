package net.gitsaibot.af.kit;

import android.os.Bundle;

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

    @Override
    protected void onResume() {
        super.onResume();
        // L'accent a changé dans un autre écran : on redessine celui-ci.
        if (accentApplique != null && !accentApplique.equals(Apparence.accent(this))) recreate();
    }
}
