package net.gitsaibot.af;

import android.app.Activity;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;

import net.gitsaibot.af.location.AfLocationSelectionActivity;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import net.gitsaibot.af.util.AfLocationInfo;
import net.gitsaibot.af.util.AfWidgetInfo;

public class AfPreferenceFragment extends PreferenceFragmentCompat implements
        Preference.OnPreferenceChangeListener {

    private static final String TAG = "AfPrefFragment";

    public final static int EXIT_CONFIGURATION = 77;

    private AfWidgetInfo mAfWidgetInfo = null;
    private AfSettings mAfSettings = null;

    private Button mAddWidgetButton;

    private Preference mUiPref;
    private Preference mUpdatePref;
    private Preference mUnitPref;
    private Preference mDeviceProfilePref;
    private Preference mLocationPref;
    private Preference mExportPref;
    private Preference mImportPref;

    private boolean mActionEdit = false;
    private boolean mActivateCalibrationMode = false;

    private ActivityResultLauncher<Intent> deviceProfileLauncher;
    private ActivityResultLauncher<Intent> selectLocationLauncher;
    private ActivityResultLauncher<String> exportSettingsLauncher;
    private ActivityResultLauncher<String[]> importSettingsLauncher;

    @Override
    public void onCreatePreferences(Bundle bundle, String s) {

        addPreferencesFromResource(R.xml.preferences);

        mUnitPref = findPreference("unit_preference");
        mUiPref = findPreference("ui_preference");
        mUpdatePref = findPreference("update_preference");
        mDeviceProfilePref = findPreference("device_profile_preference");
        mLocationPref = findPreference(getString(R.string.location_settings_key));
        mExportPref = findPreference("export_settings_preference");
        mImportPref = findPreference("import_settings_preference");
        setupListeners();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        deviceProfileLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == EXIT_CONFIGURATION) {
                        mActivateCalibrationMode = true;

                        boolean editMode = mActionEdit;

                        if (editMode) {
                            int activeCalibrationTarget = mAfSettings.getCalibrationTarget();

                            boolean isProviderModified = mAfSettings.isProviderPreferenceModified();
                            boolean globalSettingModified = mAfSettings.saveAllPreferences(mActivateCalibrationMode);

                            if (activeCalibrationTarget != AppWidgetManager.INVALID_APPWIDGET_ID) {
                                // Redraw the currently active calibration widget
                                AfWorkManager.enqueueWork(getContext(), new Intent(
                                        AfWorker.ACTION_UPDATE_WIDGET)
                                        .setData(ContentUris.withAppendedId(AfProvider.AfWidgets.CONTENT_URI, activeCalibrationTarget)));
                            }

                            Uri widgetUri = mAfWidgetInfo.getWidgetUri();

                            if (isProviderModified || globalSettingModified) {
                                AfWorkManager.enqueueWork(
                                        getActivity().getApplicationContext(),
                                        new Intent(isProviderModified
                                                ? AfWorker.ACTION_UPDATE_ALL_PROVIDER_CHANGE
                                                : AfWorker.ACTION_UPDATE_ALL)
                                                .setData(widgetUri));
                            } else {
                                AfWorkManager.enqueueWork(
                                        getActivity().getApplicationContext(),
                                        new Intent(AfWorker.ACTION_UPDATE_WIDGET)
                                                .setData(widgetUri));
                            }

                        }
                    }
                });

        selectLocationLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri locationUri = Uri.parse(result.getData().getStringExtra("location"));
                        try {
                            AfLocationInfo afLocationInfo = AfLocationInfo.build(getActivity().getApplicationContext(), locationUri);
                            mAfWidgetInfo.setViewInfo(afLocationInfo, AfProvider.AfViews.TYPE_DETAILED);
                            Log.d(TAG, "onActivityResult(): locationInfo=" + afLocationInfo);
                            programmerApplication();
                        } catch (Exception e) {
                            Toast.makeText(getContext(), "Failed to set up location info", Toast.LENGTH_SHORT).show();
                            Log.d(TAG, "onActivityResult(): Failed to get location data.");
                            e.printStackTrace();
                        }
                    }
                });

        // Settings backup: Android asks where to save / which file to open
        exportSettingsLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/json"),
                uri -> {
                    if (uri != null) exportSettings(uri);
                });

        importSettingsLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri != null) importSettings(uri);
                });

        getActivity().setResult(Activity.RESULT_CANCELED);

        if (getActivity().getIntent() == null || getActivity().getIntent().getAction() == null) {
            Toast.makeText(getContext(), "Could not start configuration activity: Intent or action was null.", Toast.LENGTH_SHORT).show();
            return;
        }

        mActionEdit = getActivity().getIntent().getAction().equals(Intent.ACTION_EDIT);

        if (mActionEdit) {
            Uri widgetUri = getActivity().getIntent().getData();

            if (widgetUri == null) {
                Toast.makeText(getContext(), "Could not start configuration activity: Data was null. Remove and recreate the widget.", Toast.LENGTH_SHORT).show();
                return;
            }

            try {
                mAfWidgetInfo = AfWidgetInfo.build(getContext(), widgetUri);
            } catch (Exception e) {
                Toast.makeText(getContext(), "Failed to get widget information from database. Try removing the widget and creating a new one.", Toast.LENGTH_SHORT).show();
                e.printStackTrace();
                return;
            }
        } else {
            int appWidgetId = getActivity().getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);

            if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
                Toast.makeText(getContext(), "Could not start configuration activity: Missing AppWidgetId.", Toast.LENGTH_SHORT).show();
                return;
            }

            // Crayon du lanceur sur un widget déjà réglé : on garde ses réglages au lieu de repartir de zéro
            AfWidgetInfo existant = null;
            try {
                existant = AfWidgetInfo.build(getContext(),
                        ContentUris.withAppendedId(AfProvider.AfWidgets.CONTENT_URI, appWidgetId));
            } catch (Exception e) {
                // widget inconnu : c'est un nouveau widget
            }

            if (existant != null && existant.getViewInfo() != null && existant.getViewInfo().getLocationInfo() != null) {
                mActionEdit = true;
                mAfWidgetInfo = existant;
            } else {
                AfUtils.deleteWidget(getContext(), appWidgetId);

                mAfWidgetInfo = new AfWidgetInfo(appWidgetId, AfProvider.AfWidgets.SIZE_LARGE_TINY, null);

                Log.d(TAG, "Commit=" + mAfWidgetInfo.commit(getContext()));
            }
        }

        Log.d(TAG, "onCreate(): " + mAfWidgetInfo.toString());

        mAfSettings = AfSettings.build(getContext(), mAfWidgetInfo);

        if (mActionEdit) {
            mAfSettings.initializePreferencesExistingWidget();
        } else {
            mAfSettings.initializePreferencesNewWidget();
        }
        PreferenceManager.getDefaultSharedPreferences(requireContext()).registerOnSharedPreferenceChangeListener(mEcoute);
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        requireActivity().setTitle(getString(R.string.title_configure));
        net.gitsaibot.af.kit.KitCartes.appliquer(this);

        // Bouton du kit en bas : « Ajouter le widget » pour un nouveau widget ; pour un widget déjà posé,
        // les changements s'appliquent tout de suite et « Enregistrer » ferme simplement l'écran.
        mAddWidgetButton = requireActivity().findViewById(R.id.add_widget_button);
        if (mAddWidgetButton != null) {
            mAddWidgetButton.setText(mActionEdit ? getString(R.string.enregistrer)
                    : getString(io.github.auborddulit.kit.base.R.string.kit_ajouter_widget));
            mAddWidgetButton.setOnClickListener(v -> appliquer(true));
        }
    }

    /**
     * Enregistre les réglages du widget et le redessine. [fermer] : c'est le bouton du bas,
     * qui termine aussi l'écran (s'il y a un lieu).
     */
    private void appliquer(boolean fermer) {
        if (getActivity() == null || mAfWidgetInfo == null || mAfSettings == null) return;
        Context mContext = getActivity().getApplicationContext();

        boolean sansLieu = mAfWidgetInfo.getViewInfo() == null || mAfWidgetInfo.getViewInfo().getLocationInfo() == null;
        if (sansLieu && fermer) {
            net.gitsaibot.af.kit.Ecrans.bandeau(getActivity(), getString(R.string.must_select_location));
        }

        Log.d(TAG, "appliquer(): " + mAfWidgetInfo.toString());
        mAfWidgetInfo.commit(mContext);

        boolean isProviderModified = mAfSettings.isProviderPreferenceModified();
        boolean globalSettingModified = mAfSettings.saveAllPreferences(mActivateCalibrationMode);

        if (fermer) {
            PendingIntent configurationIntent = AfUtils.buildConfigurationIntent(mContext, mAfWidgetInfo.getWidgetUri());
            AfUtils.updateWidgetRemoteViews(mContext, mAfWidgetInfo.getAppWidgetId(), getString(R.string.widget_loading), true, configurationIntent);
        }

        Uri widgetUri = mAfWidgetInfo.getWidgetUri();

        if (isProviderModified || globalSettingModified) {
            AfWorkManager.enqueueWork(
                    mContext,
                    new Intent(isProviderModified
                            ? AfWorker.ACTION_UPDATE_ALL_PROVIDER_CHANGE
                            : AfWorker.ACTION_UPDATE_ALL)
                            .setData(widgetUri));
        } else {
            AfWorkManager.enqueueWork(
                    mContext,
                    new Intent(AfWorker.ACTION_UPDATE_WIDGET).setData(widgetUri));
        }

        Intent resultIntent = new Intent();
        resultIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, mAfWidgetInfo.getAppWidgetId());
        getActivity().setResult(Activity.RESULT_OK, resultIntent);

        if (fermer && !sansLieu) {
            getActivity().finish();
        }
    }

    /** Réglage direct : pour un widget déjà posé, chaque changement est appliqué peu après (regroupé). */
    private final Handler mAttente = new Handler(Looper.getMainLooper());
    private final Runnable mAppliquerEnDirect = () -> appliquer(false);
    private final SharedPreferences.OnSharedPreferenceChangeListener mEcoute = (prefs, cle) -> programmerApplication();

    private void programmerApplication() {
        if (!mActionEdit || mAfWidgetInfo == null) return;
        mAttente.removeCallbacks(mAppliquerEnDirect);
        mAttente.postDelayed(mAppliquerEnDirect, 600);
    }

    @Override
    public void onDestroy() {
        PreferenceManager.getDefaultSharedPreferences(requireContext()).unregisterOnSharedPreferenceChangeListener(mEcoute);
        // Un changement en attente est appliqué avant de quitter
        if (mAttente.hasCallbacks(mAppliquerEnDirect)) {
            mAttente.removeCallbacks(mAppliquerEnDirect);
            appliquer(false);
        }
        super.onDestroy();
    }

    /**
     * Sets up all the preference change listeners to use the specified listener.
     */
    private void setupListeners() {

        mLocationPref.setOnPreferenceChangeListener(this);
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {

        return false;
    }

    @Override
    public boolean onPreferenceTreeClick(Preference preference) {

        if (preference == mUnitPref) {
            return super.onPreferenceTreeClick(preference);

        } else if (preference == mUiPref) {
            return super.onPreferenceTreeClick(preference);

        } else if (preference == mUpdatePref) {
            return super.onPreferenceTreeClick(preference);

        } else if (preference == mDeviceProfilePref) {
            Intent intent = new Intent(getContext(), AfDeviceProfileActivity.class);
            intent.setAction(mActionEdit ? Intent.ACTION_EDIT : getActivity().getIntent().getAction());
            intent.setData(mAfWidgetInfo.getWidgetUri());
            deviceProfileLauncher.launch(intent);
            return true;

        } else if (preference == mLocationPref) {
            Intent intent = new Intent(getContext(), AfLocationSelectionActivity.class);
            selectLocationLauncher.launch(intent);
            return true;

        } else if (preference == mExportPref) {
            String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            exportSettingsLauncher.launch("af-wind-settings-" + date + ".json");
            return true;

        } else if (preference == mImportPref) {
            importSettingsLauncher.launch(new String[] { "application/json", "text/plain", "application/octet-stream" });
            return true;
        }

        return false;
    }

    private AfLocationInfo getCurrentLocation() {
        if (mAfWidgetInfo != null && mAfWidgetInfo.getViewInfo() != null) {
            return mAfWidgetInfo.getViewInfo().getLocationInfo();
        }
        return null;
    }

    private void exportSettings(Uri uri) {
        Context context = requireContext();
        try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new Exception("No output stream");
            String json = AfSettingsBackup.buildBackup(context, getCurrentLocation());
            out.write(json.getBytes(StandardCharsets.UTF_8));
            net.gitsaibot.af.kit.Ecrans.bandeau(requireActivity(), getString(R.string.export_settings_done_toast));
        } catch (Exception e) {
            Log.d(TAG, "exportSettings() failed: " + e);
            net.gitsaibot.af.kit.Ecrans.bandeau(requireActivity(), getString(R.string.export_settings_failed_toast));
        }
    }

    private void importSettings(Uri uri) {
        Context context = requireContext();
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            String json = AfUtils.convertStreamToString(in);
            AfSettingsBackup.RestoreResult result = AfSettingsBackup.restoreBackup(context, json);

            if (result.selectedLocation != null && mAfWidgetInfo != null) {
                mAfWidgetInfo.setViewInfo(result.selectedLocation, AfProvider.AfViews.TYPE_DETAILED);
                mLocationPref.setSummary(result.selectedLocation.getTitle());
            }

            net.gitsaibot.af.kit.Ecrans.bandeau(requireActivity(),
                    getString(R.string.import_settings_done_toast, result.numLocationsAdded));
            programmerApplication();
        } catch (Exception e) {
            Log.d(TAG, "importSettings() failed: " + e);
            net.gitsaibot.af.kit.Ecrans.bandeau(requireActivity(), getString(R.string.import_settings_failed_toast));
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        String locationName = null;

        if (mAfWidgetInfo.getViewInfo() != null && mAfWidgetInfo.getViewInfo().getLocationInfo() != null) {
            AfLocationInfo locationInfo = mAfWidgetInfo.getViewInfo().getLocationInfo();
            if (locationInfo != null && locationInfo.getTitle() != null) {
                locationName = locationInfo.getTitle();
            }
        }
        mLocationPref.setSummary(locationName);
    }
}