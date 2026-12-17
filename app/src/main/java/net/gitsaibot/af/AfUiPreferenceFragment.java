package net.gitsaibot.af;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentResultListener;
import androidx.preference.EditTextPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceFragmentCompat;

public class AfUiPreferenceFragment extends PreferenceFragmentCompat implements
        Preference.OnPreferenceChangeListener {

    private EditTextPreference mBorderThicknessPreference;
    private EditTextPreference mBorderRoundingPreference;
    private EditTextPreference mWindThresholdPreference;

    @Override
    public void onCreatePreferences(Bundle bundle, String s) {

        // Fond (kit graphisme) : un widget réglé avant ce choix le déduit de l'opacité de son ancienne couleur de fond.
        // Écrit avant l'affichage, sinon la liste enregistrerait sa valeur par défaut.
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
        if (prefs.getString(getString(R.string.background_style_string), null) == null) {
            int ancienne = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.background);
            try {
                ancienne = prefs.getInt(getString(R.string.background_color_int), ancienne);
            } catch (ClassCastException e) {
                // ancienne valeur enregistrée sous une autre forme : on garde la couleur par défaut
            }
            prefs.edit().putString(getString(R.string.background_style_string),
                    net.gitsaibot.af.util.AfWidgetSettings.fondDepuisOpacite((ancienne >>> 24) & 0xFF)).commit();
        }

        addPreferencesFromResource(R.xml.ui_preferences);

        mBorderThicknessPreference = findPreference(getString(R.string.border_thickness_string));
        mBorderRoundingPreference = findPreference(getString(R.string.border_rounding_string));


        mBorderThicknessPreference.setOnPreferenceChangeListener(this);
        mBorderRoundingPreference.setOnPreferenceChangeListener(this);

        mWindThresholdPreference = findPreference(getString(R.string.wind_threshold_string));
        mWindThresholdPreference.setOnPreferenceChangeListener(this);

        SharedPreferences pref = PreferenceManager.getDefaultSharedPreferences(requireContext());

        String bts = pref.getString(getString(R.string.border_thickness_string), "5");
        mBorderThicknessPreference.setSummary(bts + "px");
        String brs = pref.getString(getString(R.string.border_rounding_string), "4");
        mBorderRoundingPreference.setSummary(brs + "px");
        String wts = pref.getString(getString(R.string.wind_threshold_string), getString(R.string.wind_threshold_default));
        mWindThresholdPreference.setSummary(getString(R.string.wind_threshold_summary, wts));

        getParentFragmentManager().setFragmentResultListener("COLOR_RESULT_KEY", this, new FragmentResultListener() {
            @Override
            public void onFragmentResult(@NonNull String requestKey, @NonNull Bundle result) {
                String key = result.getString("key");
                int value = result.getInt("value");

                Preference pref = findPreference(key);
                if (pref instanceof ColorPreference) {
                    ((ColorPreference) pref).setValue(value);
                }
            }
        });
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        net.gitsaibot.af.kit.KitCartes.appliquer(this);
        requireActivity().setTitle(getString(R.string.ui_settings_title));
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {

        if (preference == mBorderThicknessPreference) {

            return onFloatPreferenceChange(preference, newValue, 0.0f, 20.0f,
                    R.string.border_thickness_invalid_number_toast,
                    R.string.border_thickness_invalid_range_toast);

        } else if (preference == mBorderRoundingPreference) {

            return onFloatPreferenceChange(preference, newValue, 0.0f, 20.0f,
                    R.string.border_rounding_invalid_number_toast,
                    R.string.border_rounding_invalid_range_toast);

        } else if (preference == mWindThresholdPreference) {

            float f;
            try {
                f = Float.parseFloat((String)newValue);
            } catch (NumberFormatException e) {
                Toast.makeText(getContext(), getString(R.string.wind_threshold_invalid_number_toast), Toast.LENGTH_SHORT).show();
                return false;
            }
            if (f >= 1.0f && f <= 200.0f) {
                preference.setSummary(getString(R.string.wind_threshold_summary, (String)newValue));
                return true;
            } else {
                Toast.makeText(getContext(), getString(R.string.wind_threshold_invalid_range_toast), Toast.LENGTH_SHORT).show();
                return false;
            }
        }
        return false;
    }

    private boolean onFloatPreferenceChange(Preference preference, Object newValue,
                                            float rangeMin, float rangeMax, int invalidNumberString, int invalidRangeString)
    {
        float f;

        try {
            f = Float.parseFloat((String)newValue);
        } catch (NumberFormatException e) {
            Toast.makeText(getContext(), getString(invalidNumberString), Toast.LENGTH_SHORT).show();
            return false;
        }

        if ((f >= rangeMin) && (f <= rangeMax)) {
            preference.setSummary(newValue + "px");
            return true;
        } else {
            Toast.makeText(getContext(), getString(invalidRangeString), Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    @Override
    public void onDisplayPreferenceDialog(Preference preference) {
        if (preference instanceof ColorPreference) {
            ColorPreferenceFragment dialogFragment = ColorPreferenceFragment.newInstance(
                    preference.getKey(),
                    ((ColorPreference) preference).getValue()
            );
            dialogFragment.show(getParentFragmentManager(), null);
        } else super.onDisplayPreferenceDialog(preference);
    }
}
