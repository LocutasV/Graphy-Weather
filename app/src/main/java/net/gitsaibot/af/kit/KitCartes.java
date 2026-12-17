package net.gitsaibot.af.kit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceScreen;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Réglages en cartes du kit graphisme : les lignes d'une même catégorie sont posées sur une carte grise
 * aux coins arrondis, séparées par un trait fin ; les titres de catégorie restent sur le fond.
 */
public final class KitCartes extends RecyclerView.ItemDecoration {
    private final float rayon;
    private final int marge;
    private final int ecart;
    private final int retraitTrait;
    private final Paint carte = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trait = new Paint();
    private final Path chemin = new Path();
    private final RectF rect = new RectF();
    private final PreferenceFragmentCompat ecran;
    /** Pour chaque ligne de la liste, dans l'ordre : est-elle sur une carte (et non un titre de catégorie) ? */
    private final List<Boolean> lignes = new ArrayList<>();

    private KitCartes(Context c, PreferenceFragmentCompat ecran) {
        this.ecran = ecran;
        float d = c.getResources().getDisplayMetrics().density;
        rayon = 16 * d;
        marge = Math.round(16 * d);
        ecart = Math.round(8 * d);
        retraitTrait = Math.round(16 * d);
        carte.setColor(c.getColor(io.github.auborddulit.kit.base.R.color.kit_carte));
        trait.setColor(c.getColor(io.github.auborddulit.kit.base.R.color.kit_separateur));
        trait.setStrokeWidth(Math.max(1, Math.round(d)));
    }

    /** À appeler dans onViewCreated d'un écran de réglages. */
    public static void appliquer(PreferenceFragmentCompat f) {
        f.setDivider(null);
        sansPlaceIcone(f.getPreferenceScreen());
        RecyclerView liste = f.getListView();
        // La liste porte déjà la décoration des traits d'AndroidX : on cherche la nôtre, pas une liste sans décoration.
        for (int i = 0; i < liste.getItemDecorationCount(); i++) {
            if (liste.getItemDecorationAt(i) instanceof KitCartes) return;
        }
        liste.addItemDecoration(new KitCartes(f.requireContext(), f));
    }

    /** Les réglages du kit n'ont pas d'icône : on ne leur garde pas de place à gauche. */
    private static void sansPlaceIcone(PreferenceGroup g) {
        if (g == null) return;
        g.setIconSpaceReserved(false);
        for (int i = 0; i < g.getPreferenceCount(); i++) {
            Preference p = g.getPreference(i);
            p.setIconSpaceReserved(false);
            if (p instanceof PreferenceGroup) sansPlaceIcone((PreferenceGroup) p);
        }
    }

    /** Refait la liste des lignes affichées, dans l'ordre où la liste des réglages les montre. */
    private void relire() {
        lignes.clear();
        PreferenceScreen e = ecran.getPreferenceScreen();
        if (e != null) aplatir(e);
    }

    private void aplatir(PreferenceGroup g) {
        for (int i = 0; i < g.getPreferenceCount(); i++) {
            Preference p = g.getPreference(i);
            if (!p.isVisible()) continue;
            boolean categorie = p instanceof PreferenceCategory;
            lignes.add(!categorie);
            if (categorie) aplatir((PreferenceGroup) p);
        }
    }

    private boolean surCarte(int position) {
        return position >= 0 && position < lignes.size() && lignes.get(position);
    }

    @Override
    public void getItemOffsets(@NonNull Rect out, @NonNull View vue, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        relire();
        int pos = parent.getChildAdapterPosition(vue);
        if (!surCarte(pos)) {
            out.set(0, 0, 0, 0);
            return;
        }
        boolean dernier = !surCarte(pos + 1);
        out.set(marge, 0, marge, dernier ? ecart : 0);
    }

    @Override
    public void onDraw(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        relire();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View vue = parent.getChildAt(i);
            int pos = parent.getChildAdapterPosition(vue);
            if (!surCarte(pos)) continue;
            boolean premier = !surCarte(pos - 1);
            boolean dernier = !surCarte(pos + 1);
            float haut = vue.getTop() + vue.getTranslationY();
            float bas = vue.getBottom() + vue.getTranslationY();
            rect.set(vue.getLeft(), haut, vue.getRight(), bas);
            float h = premier ? rayon : 0, b = dernier ? rayon : 0;
            chemin.reset();
            chemin.addRoundRect(rect, new float[] { h, h, h, h, b, b, b, b }, Path.Direction.CW);
            c.drawPath(chemin, carte);
            if (!premier) c.drawLine(rect.left + retraitTrait, haut, rect.right - retraitTrait, haut, trait);
        }
    }
}
