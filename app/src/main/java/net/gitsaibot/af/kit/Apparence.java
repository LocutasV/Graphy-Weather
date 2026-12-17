package net.gitsaibot.af.kit;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import net.gitsaibot.af.R;

/**
 * Apparence de l'app selon le kit graphisme : thème (Système · Clair · Sombre), couleur d'accent et langue.
 * Rangée à part des réglages des widgets, pour que la sauvegarde et la restauration ne la touchent pas.
 */
public final class Apparence {
    public static final String SYSTEME = "systeme";
    public static final String CLAIR = "clair";
    public static final String SOMBRE = "sombre";

    /** Clés des accents du kit, dans l'ordre d'affichage. */
    public static final String[] ACCENTS = { "systeme", "sarcelle", "bleu", "prune", "cuivre", "ocre", "vert" };

    private static final String FICHIER = "apparence";

    private Apparence() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(FICHIER, Context.MODE_PRIVATE);
    }

    public static String theme(Context c) {
        String t = prefs(c).getString("theme", SYSTEME);
        return CLAIR.equals(t) || SOMBRE.equals(t) ? t : SYSTEME;
    }

    public static void setTheme(Context c, String t) {
        prefs(c).edit().putString("theme", t).apply();
        appliquerTheme(c);
    }

    public static void appliquerTheme(Context c) {
        String t = theme(c);
        AppCompatDelegate.setDefaultNightMode(
                CLAIR.equals(t) ? AppCompatDelegate.MODE_NIGHT_NO
                        : SOMBRE.equals(t) ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    /** Accent choisi ; une valeur inconnue redevient Système. */
    public static String accent(Context c) {
        String a = prefs(c).getString("accent", SYSTEME);
        for (String k : ACCENTS) if (k.equals(a)) return a;
        return SYSTEME;
    }

    public static void setAccent(Context c, String a) {
        prefs(c).edit().putString("accent", a).apply();
    }

    /** Surcouche de couleur à poser sur le thème d'un écran, avant son affichage. */
    public static int surcouche(String accent) {
        switch (accent) {
            case "sarcelle": return R.style.Accent_Sarcelle;
            case "bleu": return R.style.Accent_Bleu;
            case "prune": return R.style.Accent_Prune;
            case "cuivre": return R.style.Accent_Cuivre;
            case "ocre": return R.style.Accent_Ocre;
            case "vert": return R.style.Accent_Vert;
            default: return R.style.Accent_Systeme;
        }
    }

    /** Couleur d'un accent fixe (pour les pastilles), dans le thème de [c]. Système : la couleur du téléphone. */
    public static int couleur(Context c, String accent) {
        switch (accent) {
            case "sarcelle": return c.getColor(io.github.auborddulit.kit.base.R.color.kit_sarcelle);
            case "bleu": return c.getColor(io.github.auborddulit.kit.base.R.color.kit_bleu);
            case "prune": return c.getColor(io.github.auborddulit.kit.base.R.color.kit_prune);
            case "cuivre": return c.getColor(io.github.auborddulit.kit.base.R.color.kit_cuivre);
            case "ocre": return c.getColor(io.github.auborddulit.kit.base.R.color.kit_ocre);
            case "vert": return c.getColor(io.github.auborddulit.kit.base.R.color.kit_vert);
            default: return c.getColor(io.github.auborddulit.kit.base.R.color.kit_sarcelle);
        }
    }

    /** Nom d'un accent, dans la langue de l'app. */
    public static int nom(String accent) {
        switch (accent) {
            case "sarcelle": return io.github.auborddulit.kit.base.R.string.kit_accent_sarcelle;
            case "bleu": return io.github.auborddulit.kit.base.R.string.kit_accent_bleu;
            case "prune": return io.github.auborddulit.kit.base.R.string.kit_accent_prune;
            case "cuivre": return io.github.auborddulit.kit.base.R.string.kit_accent_cuivre;
            case "ocre": return io.github.auborddulit.kit.base.R.string.kit_accent_ocre;
            case "vert": return io.github.auborddulit.kit.base.R.string.kit_accent_vert;
            default: return io.github.auborddulit.kit.base.R.string.kit_accent_systeme;
        }
    }

    /** Langue de l'app : "" = celle du téléphone, sinon "fr", "en" ou "de". */
    public static String langue() {
        String t = AppCompatDelegate.getApplicationLocales().toLanguageTags();
        if (t.isEmpty()) return "";
        return t.split(",")[0].split("-")[0];
    }

    public static void setLangue(String l) {
        AppCompatDelegate.setApplicationLocales(
                l.isEmpty() ? LocaleListCompat.getEmptyLocaleList() : LocaleListCompat.forLanguageTags(l));
    }
}
