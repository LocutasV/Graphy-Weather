package net.gitsaibot.af;

import android.os.Bundle;

import androidx.fragment.app.Fragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import net.gitsaibot.af.kit.Ecrans;
import net.gitsaibot.af.kit.KitActivity;

/** Réglage d'un widget : l'en-tête suit le sous-écran ouvert (Unités, Apparence du widget, Mise à jour). */
public class AfPreferenceActivity extends KitActivity implements PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {

    private static final String TAG = "AfPrefActivity";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_preference);
        Ecrans.barreSecondaire(this, getString(R.string.title_configure));
        Ecrans.margesSysteme(findViewById(R.id.bottomBar), false);
    }

    @Override
    public void setTitle(CharSequence title) {
        super.setTitle(title);
        com.google.android.material.appbar.MaterialToolbar t = findViewById(R.id.toolbar);
        if (t != null) t.setTitle(title);
    }

    @Override
    public boolean onPreferenceStartFragment(PreferenceFragmentCompat caller, Preference pref) {
        // Instantiate the new Fragment
        final Bundle args = pref.getExtras();
        final Fragment fragment = getSupportFragmentManager().getFragmentFactory().instantiate(
                getClassLoader(),
                pref.getFragment());
        fragment.setArguments(args);
        // Replace the existing Fragment with the new Fragment
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_preference_activity, fragment)
                .addToBackStack(null)
                .commit();
        return true;
    }
}
