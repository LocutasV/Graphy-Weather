package net.gitsaibot.af.location;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import net.gitsaibot.af.AfUtils;
import net.gitsaibot.af.R;

public class AddLocationDialogFragment extends DialogFragment {

    private LocationViewModel locationViewModel;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        locationViewModel = new ViewModelProvider(requireActivity()).get(LocationViewModel.class);
    }

    /** KMI search is preselected when KMI is the data source being configured (or saved). */
    private boolean isKmiSelectedAsSource() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
        String kmi = Integer.toString(AfUtils.PROVIDER_KMI);
        String editing = prefs.getString(getString(R.string.preference_provider_string), null);
        String saved = prefs.getString(getString(R.string.provider_string), null);
        return kmi.equals(editing != null ? editing : saved);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        View content = requireActivity().getLayoutInflater().inflate(R.layout.dialog_search_location, null);
        EditText editText = content.findViewById(R.id.edittext);
        RadioGroup source = content.findViewById(R.id.search_source);
        source.check(isKmiSelectedAsSource() ? R.id.search_source_kmi : R.id.search_source_world);

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_search_location)
                .setView(content)
                .setPositiveButton(android.R.string.ok, (pDialog, which) -> {
                    InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                    imm.hideSoftInputFromWindow(editText.getWindowToken(), 0);
                    String searchString = editText.getText().toString();
                    if (!TextUtils.isEmpty(searchString)) {
                        if (source.getCheckedRadioButtonId() == R.id.search_source_kmi) {
                            locationViewModel.searchKmiCities(searchString);
                        } else {
                            locationViewModel.searchLocations(searchString);
                        }
                    } else {
                        editText.setText("");
                        Toast.makeText(requireContext(), getString(R.string.location_empty_search_string_toast), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, (nDialog, which) -> {
                    InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                    imm.hideSoftInputFromWindow(editText.getWindowToken(), 0);
                    nDialog.cancel();
                });

        Dialog dialog = builder.create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN |
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        return dialog;
    }
}
