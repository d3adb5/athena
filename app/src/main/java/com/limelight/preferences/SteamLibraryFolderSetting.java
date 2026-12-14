package com.limelight.preferences;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import com.limelight.R;
import com.limelight.utils.SteamLibrarySync;

/** Settings > Steam library shortcuts folder: picking the folder (a persisted tree grant), changing or stopping it. */
final class SteamLibraryFolderSetting {
    private static final int REQUEST_CODE = 1004;

    private final PreferenceFragmentCompat fragment;

    SteamLibraryFolderSetting(PreferenceFragmentCompat fragment) {
        this.fragment = fragment;
    }

    void setUp() {
        Preference pref = fragment.findPreference(SteamLibrarySync.FOLDER_PREF);
        if (pref == null) {
            return;
        }
        updateSummary(pref);
        pref.setOnPreferenceClickListener(preference -> {
            if (SteamLibrarySync.folder(fragment.requireContext()) == null) {
                pick();
                return true;
            }
            new AlertDialog.Builder(fragment.requireContext())
                    .setTitle(R.string.title_steam_library_folder)
                    .setPositiveButton(R.string.steam_library_folder_change, (d, w) -> pick())
                    .setNegativeButton(R.string.steam_library_folder_stop, (d, w) -> {
                        fragment.getPreferenceManager().getSharedPreferences().edit()
                                .remove(SteamLibrarySync.FOLDER_PREF).apply();
                        updateSummary(preference);
                        Toast.makeText(fragment.getActivity(), R.string.steam_library_folder_stopped,
                                Toast.LENGTH_SHORT).show();
                    })
                    .show();
            return true;
        });
    }

    /** The picker's answer; false if {@code requestCode} isn't its. */
    @SuppressWarnings("deprecation")
    boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_CODE) {
            return false;
        }
        if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            Uri tree = data.getData();
            fragment.requireContext().getContentResolver().takePersistableUriPermission(tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            fragment.getPreferenceManager().getSharedPreferences().edit()
                    .putString(SteamLibrarySync.FOLDER_PREF, tree.toString()).apply();
            SteamLibrarySync.syncAllAsync(fragment.requireContext());
            Preference preference = fragment.findPreference(SteamLibrarySync.FOLDER_PREF);
            if (preference != null) {
                updateSummary(preference);
            }
        }
        return true;
    }

    @SuppressWarnings("deprecation")
    private void pick() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        fragment.startActivityForResult(intent, REQUEST_CODE);
    }

    private void updateSummary(Preference preference) {
        Uri folder = SteamLibrarySync.folder(fragment.requireContext());
        preference.setSummary(folder == null ? fragment.getString(R.string.summary_steam_library_folder)
                : fragment.getString(R.string.summary_steam_library_folder_set,
                        Uri.decode(folder.getLastPathSegment())));
    }
}
