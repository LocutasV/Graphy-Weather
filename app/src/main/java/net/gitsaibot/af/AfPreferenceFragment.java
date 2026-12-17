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
        mFichiers.shutdown();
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

    /**
     * Lecture et écriture des fichiers de sauvegarde, en arrière-plan : un fichier rangé dans un
     * nuage passe par le réseau, et Android interdit le réseau pendant que l'app dessine l'écran.
     */
    private final java.util.concurrent.ExecutorService mFichiers =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    private void exportSettings(Uri uri) {
        final Context context = requireContext().getApplicationContext();
        final String json;
        try {
            json = AfSettingsBackup.buildBackup(context, getCurrentLocation());
        } catch (Exception e) {
            Log.d(TAG, "exportSettings() failed: " + e);
            net.gitsaibot.af.kit.Ecrans.bandeau(requireActivity(), getString(R.string.export_settings_failed_toast));
            return;
        }
        mFichiers.execute(() -> {
            boolean ecrit;
            try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new java.io.IOException("No output stream");
                out.write(json.getBytes(StandardCharsets.UTF_8));
                ecrit = true;
            } catch (Exception e) {
                Log.d(TAG, "exportSettings() failed: " + e);
                ecrit = false;
            }
            final boolean reussi = ecrit;
            mAttente.post(() -> {
                if (!isAdded()) return;
                net.gitsaibot.af.kit.Ecrans.bandeau(requireActivity(), getString(
                        reussi ? R.string.export_settings_done_toast : R.string.export_settings_failed_toast));
            });
        });
    }

    /**
     * Restaure une sauvegarde. Ce qui passe est gardé ; si quelque chose bloque, le bandeau le dit
     * et « Détail » montre l'étape et l'erreur, à copier.
     */
    void importSettings(Uri uri) {
        final Context context = requireContext().getApplicationContext();
        mFichiers.execute(() -> {
            // Le fichier est lu en entier, en arrière-plan. Une erreur à sa fermeture, une fois tout lu,
            // ne doit pas faire passer une restauration réussie pour un échec.
            String json = null;
            Exception erreur = null;
            try {
                InputStream in = context.getContentResolver().openInputStream(uri);
                if (in == null) throw new java.io.IOException("No input stream");
                json = AfSettingsBackup.readAll(in);
            } catch (Exception e) {
                Log.d(TAG, "importSettings(): could not read the file: " + e);
                erreur = e;
            }
            final String lu = json;
            final Exception erreurDeLecture = erreur;
            mAttente.post(() -> terminerRestauration(lu, erreurDeLecture));
        });
    }

    /** Suite de la restauration, de retour sur l'écran, une fois le fichier lu ([json]) ou non. */
    private void terminerRestauration(String json, Exception erreurDeLecture) {
        if (!isAdded()) return;
        Context context = requireContext();
        AfSettingsBackup.RestoreResult result;
        if (json != null) {
            result = AfSettingsBackup.restoreBackup(context, json);
        } else {
            result = new AfSettingsBackup.RestoreResult();
            result.fail(AfSettingsBackup.Step.READ_FILE, 0, erreurDeLecture);
        }

        try {
            if (result.selectedLocation != null && mAfWidgetInfo != null) {
                mAfWidgetInfo.setViewInfo(result.selectedLocation, AfProvider.AfViews.TYPE_DETAILED);
                mLocationPref.setSummary(result.selectedLocation.getTitle());
            }
        } catch (Exception e) {
            result.fail(AfSettingsBackup.Step.SHOW_RESULT, 0, e);
        }

        if (result.isComplete()) {
            net.gitsaibot.af.kit.Ecrans.bandeau(requireActivity(),
                    getString(R.string.import_settings_done_toast, result.numLocationsAdded));
        } else {
            Log.d(TAG, "importSettings() failed at " + result.failedStep + ": " + result.failure);
            final AfSettingsBackup.RestoreResult bilan = result;
            net.gitsaibot.af.kit.Ecrans.bandeau(requireActivity(), texteDuBandeau(bilan),
                    getString(R.string.detail), () -> montrerDetail(bilan));
        }

        // Ce qui a été restauré est appliqué au widget, même si la restauration est incomplète
        if (result.numSettings > 0 || result.selectedLocation != null) programmerApplication();
    }

    /** La restauration n'a rien pu lire du fichier : rien n'a changé dans l'app. */
    private static boolean rienRestaure(AfSettingsBackup.RestoreResult bilan) {
        return bilan.failedStep == AfSettingsBackup.Step.READ_FILE
                || bilan.failedStep == AfSettingsBackup.Step.CHECK_FORMAT;
    }

    private String texteDuBandeau(AfSettingsBackup.RestoreResult bilan) {
        if (bilan.failedStep == AfSettingsBackup.Step.READ_FILE) {
            return getString(R.string.restauration_fichier_illisible);
        } else if (bilan.failedStep == AfSettingsBackup.Step.CHECK_FORMAT) {
            return getString(R.string.import_settings_failed_toast);
        } else if (bilan.numLocationsFailed > 0) {
            return getResources().getQuantityString(R.plurals.restauration_lieux_bloques,
                    bilan.numLocationsFailed, bilan.numLocationsFailed);
        }
        return getString(R.string.restauration_incomplete_bandeau);
    }

    private String nomDeLEtape(AfSettingsBackup.RestoreResult bilan) {
        switch (bilan.failedStep) {
            case READ_FILE: return getString(R.string.etape_lecture);
            case CHECK_FORMAT: return getString(R.string.etape_format);
            case SETTINGS: return getString(R.string.etape_reglages);
            case LOCATION: return getString(R.string.etape_lieu, bilan.failedIndex);
            case SELECTED_LOCATION: return getString(R.string.etape_lieu_choisi);
            default: return getString(R.string.etape_affichage);
        }
    }

    /** Le détail technique à copier : version, étape, erreur. Sans nom ni position de lieu. */
    String detailTechnique(AfSettingsBackup.RestoreResult bilan) {
        return getString(R.string.restauration_detail_entete, getString(R.string.nom_app),
                        net.gitsaibot.af.kit.Ecrans.versionInstallee(requireContext()), android.os.Build.VERSION.RELEASE)
                + "\n" + getString(R.string.restauration_detail_etape, nomDeLEtape(bilan))
                + "\n" + getString(R.string.restauration_detail_erreur, bilan.describeFailure());
    }

    /** Fenêtre « Détail » : ce qui est restauré, ce qui a bloqué, et le détail technique à copier. */
    private void montrerDetail(AfSettingsBackup.RestoreResult bilan) {
        if (!isAdded()) return;
        View contenu = getLayoutInflater().inflate(R.layout.dialogue_detail_restauration, null);

        android.content.res.Resources r = getResources();
        String bloque = bilan.numLocationsFailed > 0
                ? r.getQuantityString(R.plurals.nb_lieux, bilan.numLocationsFailed, bilan.numLocationsFailed)
                : nomDeLEtape(bilan);
        String resume = getString(R.string.restauration_bloque, bloque);
        if (!rienRestaure(bilan)) {
            resume = getString(R.string.restauration_restaure,
                    r.getQuantityString(R.plurals.nb_reglages, bilan.numSettings, bilan.numSettings),
                    r.getQuantityString(R.plurals.nb_lieux, bilan.numLocationsAdded, bilan.numLocationsAdded))
                    + "<br>" + resume;
        }
        ((android.widget.TextView) contenu.findViewById(R.id.resume)).setText(
                androidx.core.text.HtmlCompat.fromHtml(resume, androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY));

        final String detail = detailTechnique(bilan);
        ((android.widget.TextView) contenu.findViewById(R.id.detail)).setText(detail);

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle(rienRestaure(bilan) ? R.string.restauration_impossible : R.string.restauration_incomplete)
                .setView(contenu)
                .setNegativeButton(R.string.copier, (d, w) -> {
                    android.content.ClipboardManager pressePapiers = (android.content.ClipboardManager)
                            requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    pressePapiers.setPrimaryClip(android.content.ClipData.newPlainText(
                            getString(R.string.restauration_incomplete), detail));
                })
                .setPositiveButton(R.string.fermer, null)
                .show();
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