package net.gitsaibot.af.kit;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;
import android.text.style.MetricAffectingSpan;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.snackbar.Snackbar;

import net.gitsaibot.af.R;

/** Petits outils communs aux écrans de l'app, pour suivre le kit graphisme avec des vues Android. */
public final class Ecrans {
    private static final int KIT_TEXTE = io.github.auborddulit.kit.base.R.color.kit_texte;
    private static final int KIT_TEXTE_SECONDAIRE = io.github.auborddulit.kit.base.R.color.kit_texte_secondaire;
    private static final int KIT_TEXTE_ATTENUE = io.github.auborddulit.kit.base.R.color.kit_texte_attenue;

    private Ecrans() {}

    /** Police appliquée à une partie d'un texte (le nom de l'app en Outfit). */
    private static final class PoliceSpan extends MetricAffectingSpan {
        private final Typeface police;

        PoliceSpan(Typeface police) {
            this.police = police;
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            appliquer(tp);
        }

        @Override
        public void updateMeasureState(@NonNull TextPaint tp) {
            appliquer(tp);
        }

        private void appliquer(Paint p) {
            p.setTypeface(police);
        }
    }

    /** Nom de l'app en Outfit : « AF » fin et gris, « Wind » gras et couleur d'accent. */
    public static void nomDeLApp(TextView tv) {
        Context c = tv.getContext();
        Typeface fin = ResourcesCompat.getFont(c, io.github.auborddulit.kit.base.R.font.kit_outfit_light);
        Typeface gras = ResourcesCompat.getFont(c, io.github.auborddulit.kit.base.R.font.kit_outfit_bold);
        String debut = c.getString(R.string.nom_debut);
        String nom = c.getString(R.string.nom_fin);
        int accent = MaterialColors.getColor(tv, androidx.appcompat.R.attr.colorPrimary);
        SpannableStringBuilder s = new SpannableStringBuilder();
        s.append(debut);
        if (fin != null) s.setSpan(new PoliceSpan(fin), 0, debut.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new ForegroundColorSpan(c.getColor(KIT_TEXTE_SECONDAIRE)), 0, debut.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int d = s.length();
        s.append(nom);
        if (gras != null) s.setSpan(new PoliceSpan(gras), d, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new ForegroundColorSpan(accent), d, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tv.setText(s);
        tv.setContentDescription(c.getString(R.string.nom_app));
    }

    /** En-tête d'un écran secondaire (layout barre_secondaire) : titre et flèche de retour. */
    public static MaterialToolbar barreSecondaire(androidx.activity.ComponentActivity a, CharSequence titre) {
        MaterialToolbar t = a.findViewById(R.id.toolbar);
        t.setTitle(titre);
        t.setNavigationOnClickListener(v -> a.getOnBackPressedDispatcher().onBackPressed());
        return t;
    }

    /** Ajoute aux marges d'une vue la place des barres du téléphone (en bas, ou en haut si [haut]). */
    public static void margesSysteme(View v, boolean haut) {
        final int gauche = v.getPaddingLeft(), droite = v.getPaddingRight(), dessus = v.getPaddingTop(), dessous = v.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(v, (vue, insets) -> {
            Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            if (haut) vue.setPadding(gauche + b.left, dessus + b.top, droite + b.right, dessous);
            else vue.setPadding(gauche + b.left, dessus, droite + b.right, dessous + b.bottom);
            return insets;
        });
        if (v instanceof ViewGroup) ((ViewGroup) v).setClipToPadding(false);
    }

    /** Remplit une ligne de réglage (layout ligne_choix) : titre, explication, valeur, chevron si elle ouvre quelque chose. */
    public static void ligne(View v, String titre, String sousTitre, String valeur, Runnable onClick) {
        ((TextView) v.findViewById(R.id.titre)).setText(titre);
        TextView st = v.findViewById(R.id.sous_titre);
        st.setText(sousTitre);
        st.setVisibility(sousTitre == null || sousTitre.isEmpty() ? View.GONE : View.VISIBLE);
        TextView val = v.findViewById(R.id.valeur);
        val.setText(valeur);
        val.setVisibility(valeur == null || valeur.isEmpty() ? View.GONE : View.VISIBLE);
        v.findViewById(R.id.chevron).setVisibility(onClick != null ? View.VISIBLE : View.GONE);
        if (onClick != null) {
            v.setClickable(true);
            v.setOnClickListener(x -> onClick.run());
        } else {
            v.setClickable(false);
            v.setOnClickListener(null);
            v.setBackground(null);
        }
    }

    /** Bandeau en bas de l'écran (le guide de style remplace les petits messages par des bandeaux). */
    public static void bandeau(Activity a, CharSequence texte) {
        bandeau(a, texte, null, null);
    }

    /**
     * Bandeau avec un bouton ([action], par exemple « Détail ») : il reste affiché plus longtemps,
     * le temps de lire et de toucher le bouton. Il se pose au-dessus du bouton du bas de l'écran.
     */
    public static void bandeau(Activity a, CharSequence texte, CharSequence action, Runnable onAction) {
        View racine = a.findViewById(R.id.racine);
        if (racine == null) racine = a.findViewById(android.R.id.content);
        Snackbar s = Snackbar.make(racine, texte, action == null ? Snackbar.LENGTH_LONG : DUREE_BANDEAU_AVEC_BOUTON);
        s.setTextMaxLines(3);
        // Couleurs du kit, inversées par rapport à l'écran : fond couleur du texte, texte couleur du fond.
        s.setBackgroundTint(a.getColor(KIT_TEXTE));
        s.setTextColor(a.getColor(io.github.auborddulit.kit.base.R.color.kit_fond));
        if (action != null && onAction != null) {
            s.setAction(action, v -> onAction.run());
            s.setActionTextColor(accentInverse(a));
        }
        View boutonDuBas = a.findViewById(R.id.bottomBar);
        if (boutonDuBas != null) s.setAnchorView(boutonDuBas);
        s.show();
    }

    private static final int DUREE_BANDEAU_AVEC_BOUTON = 10000; // millisecondes

    /** Couleur d'accent de l'autre thème (clair ou sombre) : lisible sur le fond inversé du bandeau. */
    private static int accentInverse(Activity a) {
        Configuration conf = new Configuration(a.getResources().getConfiguration());
        conf.uiMode = (conf.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (sombre(a) ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES);
        Context inverse = new ContextThemeWrapper(a.createConfigurationContext(conf), R.style.AfTheme);
        inverse.getTheme().applyStyle(Apparence.surcouche(Apparence.accent(a)), true);
        return MaterialColors.getColor(inverse, androidx.appcompat.R.attr.colorPrimary,
                inverse.getColor(io.github.auborddulit.kit.base.R.color.kit_sarcelle));
    }

    /** Ouvre une adresse dans le navigateur ; sans navigateur, l'adresse s'affiche dans un bandeau. */
    public static void ouvrir(Activity a, String adresse) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(adresse)));
        } catch (ActivityNotFoundException e) {
            bandeau(a, adresse);
        }
    }

    /** Version installée, pour l'écran À propos et le bas des réglages. */
    public static String versionInstallee(Context c) {
        try {
            String v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            return v != null ? v : "?";
        } catch (Exception e) {
            return "?";
        }
    }

    /** Pastilles des couleurs d'accent : Système et les 6 accents du kit ; l'anneau marque le choix. */
    public interface ChoixAccent {
        void choisi(String accent);
    }

    public static void pastillesAccent(LinearLayout rangee, String actuel, ChoixAccent onChoix) {
        Context c = rangee.getContext();
        float densite = c.getResources().getDisplayMetrics().density;
        rangee.removeAllViews();
        for (String accent : Apparence.ACCENTS) {
            boolean choisi = accent.equals(actuel);
            FrameLayout cellule = new FrameLayout(c);
            cellule.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
            cellule.setClickable(true);
            cellule.setFocusable(true);
            cellule.setContentDescription(c.getString(Apparence.nom(accent)));
            cellule.setOnClickListener(x -> onChoix.choisi(accent));

            View anneau = new View(c);
            anneau.setLayoutParams(new FrameLayout.LayoutParams(dp(42, densite), dp(42, densite), Gravity.CENTER));
            if (choisi) {
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setStroke(dp(2, densite), c.getColor(KIT_TEXTE));
                anneau.setBackground(g);
            }
            cellule.addView(anneau);

            GradientDrawable rond = new GradientDrawable();
            rond.setShape(GradientDrawable.OVAL);
            View pastille;
            if (Apparence.SYSTEME.equals(accent)) {
                ImageView iv = new ImageView(c);
                iv.setScaleType(ImageView.ScaleType.CENTER);
                iv.setImageResource(R.drawable.ic_palette);
                rond.setStroke(Math.max(1, Math.round(1.5f * densite)), c.getColor(KIT_TEXTE_ATTENUE));
                pastille = iv;
            } else {
                rond.setColor(Apparence.couleur(c, accent));
                pastille = new View(c);
            }
            pastille.setBackground(rond);
            pastille.setLayoutParams(new FrameLayout.LayoutParams(dp(32, densite), dp(32, densite), Gravity.CENTER));
            cellule.addView(pastille);

            ViewCompat.setAccessibilityDelegate(cellule, new AccessibilityDelegateCompat() {
                @Override
                public void onInitializeAccessibilityNodeInfo(@NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName("android.widget.RadioButton");
                    info.setCheckable(true);
                    info.setChecked(choisi);
                }
            });
            rangee.addView(cellule);
        }
    }

    /** Le thème affiché est-il sombre ? */
    public static boolean sombre(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int dp(float v, float densite) {
        return Math.round(v * densite);
    }
}
