package com.limelight.preferences;

import static com.limelight.utils.ServerHelper.getActiveDisplay;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.media.MediaCodecInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.app.Activity;
import android.os.Handler;
import android.os.Vibrator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.fragment.app.DialogFragment;
import androidx.preference.CheckBoxPreference;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.MultiSelectListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;
import com.limelight.utils.NotificationAsk;
import androidx.preference.PreferenceScreen;

import com.bytehamster.lib.preferencesearch.SearchConfiguration;
import com.bytehamster.lib.preferencesearch.SearchPreferenceResult;
import com.bytehamster.lib.preferencesearch.SearchPreference;
import com.bytehamster.lib.preferencesearch.SearchPreferenceResultListener;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.Range;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.Toast;

import com.google.gson.Gson;
import com.limelight.DebugInfoActivity;
import com.limelight.BuildConfig;
import com.limelight.Game;
import com.limelight.GameMenu;
import com.limelight.LimeLog;
import com.limelight.PcView;
import com.limelight.R;
import com.limelight.binding.audio.MicrophoneCaptureManager;
import com.limelight.binding.input.virtual_controller.keyboard.KeyBoardControllerConfigurationLoader;
import com.limelight.binding.video.MediaCodecHelper;
import com.limelight.utils.Dialog;
import com.limelight.utils.FileUriUtils;
import com.limelight.utils.SteamLibrarySync;
import com.limelight.fallback.LocalEmulator;
import com.limelight.fallback.LocalFallbackHelper;
import com.limelight.utils.PerformanceDataTracker;
import com.limelight.utils.UiHelper;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Map;
import com.limelight.binding.input.InternalControllers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import android.view.InputDevice;
import android.view.KeyEvent;

public class StreamSettings extends AppCompatActivity implements SearchPreferenceResultListener {
    /** Opens the settings at the microphone (alias .MicrophoneSettings, exported for Retroid Tools). */
    public static final String ACTION_MICROPHONE_SETTINGS = "local.retroid.athena.action.MICROPHONE_SETTINGS";
    private PreferenceConfiguration previousPrefs;
    private int previousDisplayPixelCount;

    private SettingsFragment prefsFragment;

    // HACK for Android 9
    static DisplayCutout displayCutoutP;

    void reloadSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode mode = getActiveDisplay(StreamSettings.this, previousPrefs).getMode();
            previousDisplayPixelCount = mode.getPhysicalWidth() * mode.getPhysicalHeight();
        }
        prefsFragment = new SettingsFragment(PreferenceConfiguration.readPreferences(
                this,
                PreferenceManager.getDefaultSharedPreferences(this)
        ));
        getSupportFragmentManager().beginTransaction().replace(
                R.id.stream_settings, prefsFragment
        ).commitAllowingStateLoss();
    }

    @Override
    public void onSearchResultClicked(SearchPreferenceResult result) {
        result.closeSearchPage(this);
        result.highlight(prefsFragment);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
//        setTheme(R.style.AppTheme);
        super.onCreate(savedInstanceState);

        previousPrefs = PreferenceConfiguration.readPreferences(this);

        UiHelper.setLocale(this);

        setContentView(R.layout.activity_stream_settings);

        UiHelper.notifyNewRootView(this);
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();

        // We have to use this hack on Android 9 because we don't have Display.getCutout()
        // which was added in Android 10.
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.P) {
            // Insets can be null when the activity is recreated on screen rotation
            // https://stackoverflow.com/questions/61241255/windowinsets-getdisplaycutout-is-null-everywhere-except-within-onattachedtowindo
            WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
            if (insets != null) {
                displayCutoutP = insets.getDisplayCutout();
            }
        }

        reloadSettings();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode mode = getActiveDisplay(StreamSettings.this, previousPrefs).getMode();

            // If the display's physical pixel count has changed, we consider that it's a new display
            // and we should reload our settings (which include display-dependent values).
            //
            // NB: We aren't using displayId here because that stays the same (DEFAULT_DISPLAY) when
            // switching between screens on a foldable device.
            if (mode.getPhysicalWidth() * mode.getPhysicalHeight() != previousDisplayPixelCount) {
                reloadSettings();
            }
        }
    }

    @Override
    // NOTE: This will NOT be called on Android 13+ with android:enableOnBackInvokedCallback="true"
    public void onBackPressed() {
        finish();

        // Language changes are handled via configuration changes in Android 13+,
        // so manual activity relaunching is no longer required.
        PreferenceConfiguration newPrefs = PreferenceConfiguration.readPreferences(this);
        if (!newPrefs.language.equals(previousPrefs.language)) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                // Restart the PC view to apply UI changes
                Intent intent = new Intent(this, PcView.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent, null);
            } else {
                if (newPrefs.language == PreferenceConfiguration.DEFAULT_LANGUAGE) {
                    Toast.makeText(this, "Language has been reset to default, please restart the app!", Toast.LENGTH_LONG).show();
                    System.exit(0);
                }
            }
        }
    }

    public static class SettingsFragment extends PreferenceFragmentCompat {
        private static final int READ_REQUEST_CODE = 1001;
        private static final int READ_REQUEST_SPECIAL_CODE = 1002;
        private static final int RECORD_AUDIO_PERMISSION_REQUEST_CODE = 1003;
        private static final int LOCATION_PERMISSION_REQUEST_CODE = 1005;
        private static final int STEAM_LIBRARY_FOLDER_REQUEST_CODE = 1004;

        private int nativeResolutionStartIndex = Integer.MAX_VALUE;
        private boolean nativeFramerateShown = false;

        private PreferenceConfiguration prevPrefConfig;
        private MicrophoneCaptureManager microphoneCaptureManager;
        private CheckBoxPreference microphoneEnablePreference;
        private ListPreference microphoneDevicePreference;
        private MicrophonePreviewPreference microphonePreviewPreference;
        private boolean pendingMicrophoneEnableAfterPermission;
        private EditTextPreference homeWifiPref;

        public SettingsFragment(PreferenceConfiguration prefCfg) {
            prevPrefConfig = prefCfg;
        }

        protected SharedPreferences getPrefs() {
            return getPreferenceManager().getSharedPreferences();
        }

        private void setValue(String preferenceKey, String value) {
            ListPreference pref = (ListPreference) findPreference(preferenceKey);

            pref.setValue(value);
        }

        private void appendPreferenceEntry(ListPreference pref, String newEntryName, String newEntryValue) {
            CharSequence[] newEntries = Arrays.copyOf(pref.getEntries(), pref.getEntries().length + 1);
            CharSequence[] newValues = Arrays.copyOf(pref.getEntryValues(), pref.getEntryValues().length + 1);

            // Add the new option
            newEntries[newEntries.length - 1] = newEntryName;
            newValues[newValues.length - 1] = newEntryValue;

            pref.setEntries(newEntries);
            pref.setEntryValues(newValues);
        }

        private void addNativeResolutionEntry(int nativeWidth, int nativeHeight, boolean insetsRemoved, boolean portrait, boolean is_custom) {
            ListPreference pref = (ListPreference) findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING);

            String newName;

            if (insetsRemoved) {
                newName = getResources().getString(R.string.resolution_prefix_native_fullscreen);
            }
            else {
                newName = is_custom ? getResources().getString(R.string.resolution_prefix_custom) : getResources().getString(R.string.resolution_prefix_native);
            }

            if (PreferenceConfiguration.isSquarishScreen(nativeWidth, nativeHeight)) {
                if (portrait) {
                    newName += " " + getResources().getString(R.string.resolution_prefix_native_portrait);
                }
                else {
                    newName += " " + getResources().getString(R.string.resolution_prefix_native_landscape);
                }
            }

            newName += " ("+nativeWidth+"x"+nativeHeight+")";

            String newValue = nativeWidth+"x"+nativeHeight;

            // Check if the native resolution is already present
            for (CharSequence value : pref.getEntryValues()) {
                if (newValue.equals(value.toString())) {
                    // It is present in the default list, so don't add it again
                    return;
                }
            }

            if (pref.getEntryValues().length < nativeResolutionStartIndex) {
                nativeResolutionStartIndex = pref.getEntryValues().length;
            }
            appendPreferenceEntry(pref, newName, newValue);
        }

        private void addNativeResolutionEntries(int nativeWidth, int nativeHeight, boolean insetsRemoved, boolean is_custom) {
            if (PreferenceConfiguration.isSquarishScreen(nativeWidth, nativeHeight)) {
                addNativeResolutionEntry(nativeHeight, nativeWidth, insetsRemoved, true, is_custom);
            }
            addNativeResolutionEntry(nativeWidth, nativeHeight, insetsRemoved, false, is_custom);
        }

        private void addNativeFrameRateEntry(float framerate, boolean is_custom) {
            if (!is_custom) {
                framerate = Math.round(framerate);
                if (framerate == 0) {
                    return;
                }
            }

            ListPreference pref = (ListPreference) findPreference(PreferenceConfiguration.FPS_PREF_STRING);
            String fpsValue = is_custom ? Float.toString(framerate) : Integer.toString(Math.round(framerate));
            String fpsName = (is_custom ? getResources().getString(R.string.resolution_prefix_custom) : getResources().getString(R.string.resolution_prefix_native)) +
                    " (" + fpsValue + " " + getResources().getString(R.string.fps_suffix_fps) + ")";

            // Check if the native frame rate is already present
            for (CharSequence value : pref.getEntryValues()) {
                if (fpsValue.equals(value.toString())) {
                    // It is present in the default list, so don't add it again
                    nativeFramerateShown = false;
                    return;
                }
            }

            appendPreferenceEntry(pref, fpsName, fpsValue);
            nativeFramerateShown = true;
        }

        private void removeValue(String preferenceKey, String value, Runnable onMatched) {
            int matchingCount = 0;

            ListPreference pref = (ListPreference) findPreference(preferenceKey);

            // Count the number of matching entries we'll be removing
            for (CharSequence seq : pref.getEntryValues()) {
                if (seq.toString().equalsIgnoreCase(value)) {
                    matchingCount++;
                }
            }

            // Create the new arrays
            CharSequence[] entries = new CharSequence[pref.getEntries().length-matchingCount];
            CharSequence[] entryValues = new CharSequence[pref.getEntryValues().length-matchingCount];
            int outIndex = 0;
            for (int i = 0; i < pref.getEntryValues().length; i++) {
                if (pref.getEntryValues()[i].toString().equalsIgnoreCase(value)) {
                    // Skip matching values
                    continue;
                }

                entries[outIndex] = pref.getEntries()[i];
                entryValues[outIndex] = pref.getEntryValues()[i];
                outIndex++;
            }

            if (pref.getValue().equalsIgnoreCase(value)) {
                onMatched.run();
            }

            // Update the preference with the new list
            pref.setEntries(entries);
            pref.setEntryValues(entryValues);
        }

        private void resetBitrateToDefault(SharedPreferences prefs, String res, String fps) {
            if (res == null) {
                res = prefs.getString(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.DEFAULT_RESOLUTION);
            }
            if (fps == null) {
                fps = prefs.getString(PreferenceConfiguration.FPS_PREF_STRING, PreferenceConfiguration.DEFAULT_FPS);
            }

            prefs.edit()
                    .putInt(PreferenceConfiguration.BITRATE_PREF_STRING,
                            PreferenceConfiguration.getDefaultBitrate(res, fps))
                    .apply();
        }

        @NonNull
        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
            View view = super.onCreateView(inflater, container, savedInstanceState);
            UiHelper.applyStatusBarPadding(view);
            return view;
        }

        public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState, boolean unused) {
            return super.onCreateView(inflater, container, savedInstanceState);
        }

        @Override
        public void onCreatePreferences(Bundle bundle, String s) {
            initializePreferences();

            SearchPreference searchPreference = findPreference("searchPreference");
            assert searchPreference != null;
            SearchConfiguration config = searchPreference.getSearchConfiguration();
            config.setActivity((AppCompatActivity) requireActivity());
            config.index(R.xml.preferences);
        }

        private void setupInternalControllers() {
            Preference preference = findPreference("internal_controllers");
            if (preference != null) {
                preference.setOnPreferenceClickListener(p -> {
                    showInternalControllers();
                    return true;
                });
            }
        }

        private void showInternalControllers() {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
            List<String> entries = InternalControllers.entries(
                    prefs.getStringSet(InternalControllers.ADDED_PREF, Collections.emptySet()),
                    prefs.getStringSet(InternalControllers.REMOVED_PREF, Collections.emptySet()));

            List<String> connected = new ArrayList<>();
            for (int id : InputDevice.getDeviceIds()) {
                InputDevice device = InputDevice.getDevice(id);
                if (isController(device)) {
                    connected.add(device.getName());
                }
            }

            List<String> choices = InternalControllers.choices(entries, connected);
            String[] labels = new String[choices.size()];
            boolean[] checked = new boolean[choices.size()];
            for (int i = 0; i < labels.length; i++) {
                String choice = choices.get(i);
                boolean present = false;
                for (String name : connected) {
                    present |= InternalControllers.isListed(name, Collections.singletonList(choice));
                }
                labels[i] = present ? getString(R.string.internal_controllers_connected, choice) : choice;
                checked[i] = entries.contains(choice);
            }

            new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.title_internal_controllers)
                    .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> saveInternalControllers(choices, checked))
                    .setNeutralButton(R.string.internal_controllers_identify, (dialog, which) -> {
                        saveInternalControllers(choices, checked);
                        identifyController();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        }

        private void saveInternalControllers(List<String> choices, boolean[] checked) {
            List<String> chosen = new ArrayList<>();
            for (int i = 0; i < checked.length; i++) {
                if (checked[i]) {
                    chosen.add(choices.get(i));
                }
            }
            saveInternalControllers(chosen);
        }

        private void saveInternalControllers(List<String> chosen) {
            PreferenceManager.getDefaultSharedPreferences(requireContext()).edit()
                    .putStringSet(InternalControllers.ADDED_PREF, InternalControllers.added(chosen))
                    .putStringSet(InternalControllers.REMOVED_PREF, InternalControllers.removed(chosen))
                    .apply();
        }

        private static boolean isController(InputDevice device) {
            // These sources share a class bit with keyboards: the whole value has to match.
            return device != null && !device.isVirtual() &&
                    (device.supportsSource(InputDevice.SOURCE_GAMEPAD) || device.supportsSource(InputDevice.SOURCE_JOYSTICK));
        }

        // Any button on a controller answers, so this can only be cancelled by touch or by a key on something else.
        private void identifyController() {
            AlertDialog waiting = new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.internal_controllers_identify)
                    .setMessage(R.string.internal_controllers_press)
                    .setNegativeButton(android.R.string.cancel, (dialog, which) -> showInternalControllers())
                    .create();
            waiting.setOnKeyListener((dialog, keyCode, event) -> {
                InputDevice device = event.getDevice();
                if (!isController(device)) {
                    return false;
                }
                // On the release, so it does not reach the dialog that comes next.
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    dialog.dismiss();
                    confirmController(device.getName());
                }
                return true;
            });
            waiting.show();
        }

        private void confirmController(String name) {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
            List<String> entries = InternalControllers.entries(
                    prefs.getStringSet(InternalControllers.ADDED_PREF, Collections.emptySet()),
                    prefs.getStringSet(InternalControllers.REMOVED_PREF, Collections.emptySet()));
            AlertDialog.Builder builder = new AlertDialog.Builder(requireContext())
                    .setTitle(name)
                    .setOnCancelListener(dialog -> showInternalControllers());
            if (InternalControllers.isListed(name, entries)) {
                builder.setMessage(R.string.internal_controllers_already)
                        .setPositiveButton(android.R.string.ok, (dialog, which) -> showInternalControllers());
            }
            else {
                builder.setMessage(R.string.internal_controllers_add)
                        .setPositiveButton(R.string.internal_controllers_add_button, (dialog, which) -> {
                            List<String> chosen = new ArrayList<>(entries);
                            chosen.add(name);
                            saveInternalControllers(chosen);
                            showInternalControllers();
                        })
                        .setNegativeButton(android.R.string.cancel, (dialog, which) -> showInternalControllers());
            }
            builder.show();
        }

        private void setupHostPorts() {
            String[] keys = {HostPorts.HTTP, HostPorts.HTTPS, HostPorts.HESTIA_API, HostPorts.RTSP, HostPorts.VIDEO,
                    HostPorts.CONTROL, HostPorts.AUDIO, HostPorts.MIC};
            int[] defaults = {47989, 47984, 0, 48010, 47998, 47999, 48000, 47996};
            for (int i = 0; i < keys.length; i++) {
                EditTextPreference pref = findPreference(keys[i]);
                if (pref == null) {
                    continue;
                }
                final int fallback = defaults[i];
                final boolean hestia = keys[i].equals(HostPorts.HESTIA_API);
                pref.setOnBindEditTextListener(edit -> edit.setInputType(InputType.TYPE_CLASS_NUMBER));
                pref.setSummaryProvider(p -> {
                    String text = ((EditTextPreference) p).getText();
                    if (text == null || text.trim().isEmpty()) {
                        return hestia ? getString(R.string.host_port_auto_hestia)
                                : getString(R.string.host_port_auto, fallback);
                    }
                    return text.trim();
                });
                pref.setOnPreferenceChangeListener((p, value) -> {
                    if (HostPorts.parse((String) value) < 0) {
                        Toast.makeText(getContext(), R.string.host_port_invalid, Toast.LENGTH_LONG).show();
                        return false;
                    }
                    return true;
                });
            }
            EditTextPreference wol = findPreference(HostPorts.WOL);
            if (wol != null) {
                wol.setSummaryProvider(p -> ((EditTextPreference) p).getText());
                wol.setOnPreferenceChangeListener((p, value) -> {
                    if (HostPorts.parseList((String) value) == null) {
                        Toast.makeText(getContext(), R.string.host_ports_invalid, Toast.LENGTH_LONG).show();
                        return false;
                    }
                    return true;
                });
            }
        }

        // A luminance override: its summary names what Android reports when it is left empty.
        private void setUpHdrNits(String key, float detected) {
            EditTextPreference pref = findPreference(key);
            if (pref == null) {
                return;
            }
            pref.setOnBindEditTextListener(edit -> edit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL));
            pref.setSummaryProvider(p -> {
                final float nits = PreferenceConfiguration.parseNits(((EditTextPreference) p).getText());
                if (nits > 0) {
                    return getString(R.string.summary_hdr_nits_custom, formatNits(nits));
                }
                return detected > 0 ? getString(R.string.summary_hdr_nits_auto, formatNits(detected))
                        : getString(R.string.summary_hdr_nits_unknown);
            });
            pref.setOnPreferenceChangeListener((p, value) -> {
                if (PreferenceConfiguration.parseNits((String) value) < 0) {
                    Toast.makeText(getContext(), R.string.hdr_nits_invalid, Toast.LENGTH_LONG).show();
                    return false;
                }
                return true;
            });
        }

        private static String formatNits(float nits) {
            return nits >= 10 ? String.valueOf(Math.round(nits)) : String.format(java.util.Locale.ROOT, "%.3f", nits);
        }

        // Retroid Tools' "Open Athena's settings" (the exported alias .MicrophoneSettings): the Microphone settings
        @Override
        public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
            super.onViewCreated(view, savedInstanceState);
            Intent intent = requireActivity().getIntent();
            if (ACTION_MICROPHONE_SETTINGS.equals(intent.getAction())) {
                intent.setAction(null); // once, not after a reload
                scrollToPreference(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING);
            }
        }

        public void initializePreferences() {
            addPreferencesFromResource(R.xml.preferences);
            PreferenceScreen screen = getPreferenceScreen();
            setupHostPorts();
            setupInternalControllers();
            Preference background = findPreference("checkbox_background_session");
            if (background != null) {
                background.setOnPreferenceChangeListener((p, value) -> {
                    if (Boolean.TRUE.equals(value)) {
                        NotificationAsk.ask(requireActivity());
                    }
                    return true;
                });
            }

            AppCompatActivity activity = (AppCompatActivity) requireActivity();
            PackageManager pm = activity.getPackageManager();

            // hide on-screen controls category on non touch screen devices
            if (!pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) {
                PreferenceCategory category = findPreference("category_onscreen_controls");
                if (category != null) {
                    screen.removePreference(category);
                }
                category = findPreference("category_special_key_layout");
                if (category != null) {
                    screen.removePreference(category);
                }
            }

            // Hide remote desktop mouse mode on pre-Oreo (which doesn't have pointer capture)
            // and NVIDIA SHIELD devices (which support raw mouse input in pointer capture mode)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    getActivity().getPackageManager().hasSystemFeature("com.nvidia.feature.shield")) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_input_settings");
                category.removePreference(findPreference("checkbox_absolute_mouse_mode"));
            }

            // Hide gamepad motion sensor option when running on OSes before Android 12.
            // Support for motion, LED, battery, and other extensions were introduced in S.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_gamepad_settings");
                category.removePreference(findPreference("checkbox_gamepad_motion_sensors"));
            }

            // Hide gamepad motion sensor fallback option if the device has no gyro or accelerometer
            if (!pm.hasSystemFeature(PackageManager.FEATURE_SENSOR_ACCELEROMETER) &&
                    !activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_SENSOR_GYROSCOPE)) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_gamepad_settings");
                category.removePreference(findPreference("checkbox_force_device_motion"));
                category.removePreference(findPreference("checkbox_gamepad_motion_fallback"));
            }

            // Hide USB driver options on devices without USB host support
            if (!pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_gamepad_settings");
                category.removePreference(findPreference("checkbox_usb_bind_all"));
                category.removePreference(findPreference("checkbox_usb_driver"));
            }

            // Remove PiP mode on devices pre-Oreo, where the feature is not available (some low RAM devices),
            // and on Fire OS where it violates the Amazon App Store guidelines for some reason.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    !pm.hasSystemFeature("android.software.picture_in_picture") ||
                    pm.hasSystemFeature("com.amazon.software.fireos")) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_ui_settings");
                category.removePreference(findPreference("checkbox_enable_pip"));
            }

            initializeMicrophonePreferences(screen);

            // Fire TV apps are not allowed to use WebViews or browsers, so hide the Help category
            /*if (getActivity().getPackageManager().hasSystemFeature("amazon.hardware.fire_tv")) {
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_help");
                screen.removePreference(category);
            }*/
            PreferenceCategory category_gamepad_settings =
                    (PreferenceCategory) findPreference("category_gamepad_settings");
            // Remove the vibration options if the device can't vibrate
            if (!((Vibrator)getActivity().getSystemService(Context.VIBRATOR_SERVICE)).hasVibrator()) {
                category_gamepad_settings.removePreference(findPreference("checkbox_vibrate_fallback"));
                category_gamepad_settings.removePreference(findPreference("seekbar_vibrate_fallback_strength"));
                // The entire OSC category may have already been removed by the touchscreen check above
                PreferenceCategory category = findPreference("category_onscreen_controls");
                if (category != null) {
                    category.removePreference(findPreference("checkbox_vibrate_osc"));
                }
                category = findPreference("category_special_key_layout");
                if (category != null) {
                    category.removePreference(findPreference("checkbox_vibrate_keyboard"));
                }
                category = findPreference("category_gamepad_settings");
                if (category != null) {
                    category.removePreference(findPreference("checkbox_enable_device_rumble"));
                }
            }
            else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    !((Vibrator)getActivity().getSystemService(Context.VIBRATOR_SERVICE)).hasAmplitudeControl()) {
                // Remove the vibration strength selector of the device doesn't have amplitude control
                category_gamepad_settings.removePreference(findPreference("seekbar_vibrate_fallback_strength"));
            }

            // Check custom resolution
            String customResStr = prevPrefConfig.customResolution;
            if(customResStr != null && !customResStr.isEmpty()){
                String[] resolutionSegments = customResStr.split("x");
                if(resolutionSegments.length == 2){
                    try {
                        addNativeResolutionEntries(Integer.parseInt(resolutionSegments[0]), Integer.parseInt(resolutionSegments[1]), false, true);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
            
            // Check custom refresh rate
            String customRefreshRateStr = prevPrefConfig.customRefreshRate;
            if (customRefreshRateStr != null && !customRefreshRateStr.isEmpty()) {
                try {
                    float customRefreshRateValue = Float.parseFloat(customRefreshRateStr);
                    if (customRefreshRateValue > 0) {
                        addNativeFrameRateEntry(customRefreshRateValue, true);
                    }
                } catch (NumberFormatException e) {
                    getPrefs().edit().remove(PreferenceConfiguration.CUSTOM_REFRESH_RATE_PREF_STRING).apply();
                }
            }

            Display display = activity.getWindowManager().getDefaultDisplay();
            float maxSupportedFps = display.getRefreshRate();

            // Hide non-supported resolution/FPS combinations
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                int maxSupportedResW = 0;

                // Add a native resolution with any insets included for users that don't want content
                // behind the notch of their display
                boolean hasInsets = false;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    DisplayCutout cutout;

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        // Use the much nicer Display.getCutout() API on Android 10+
                        cutout = display.getCutout();
                    }
                    else {
                        // Android 9 only
                        cutout = displayCutoutP;
                    }

                    if (cutout != null) {
                        int widthInsets = cutout.getSafeInsetLeft() + cutout.getSafeInsetRight();
                        int heightInsets = cutout.getSafeInsetBottom() + cutout.getSafeInsetTop();

                        if (widthInsets != 0 || heightInsets != 0) {
                            DisplayMetrics metrics = new DisplayMetrics();
                            display.getRealMetrics(metrics);

                            int width = Math.max(metrics.widthPixels - widthInsets, metrics.heightPixels - heightInsets);
                            int height = Math.min(metrics.widthPixels - widthInsets, metrics.heightPixels - heightInsets);

                            addNativeResolutionEntries(width, height, false, false);
                            hasInsets = true;
                        }
                    }
                }

                // Always allow resolutions that are smaller or equal to the active
                // display resolution because decoders can report total non-sense to us.
                // For example, a p201 device reports:
                // AVC Decoder: OMX.amlogic.avc.decoder.awesome
                // HEVC Decoder: OMX.amlogic.hevc.decoder.awesome
                // AVC supported width range: 64 - 384
                // HEVC supported width range: 64 - 544
                for (Display.Mode candidate : display.getSupportedModes()) {
                    // Some devices report their dimensions in the portrait orientation
                    // where height > width. Normalize these to the conventional width > height
                    // arrangement before we process them.

                    int width = Math.max(candidate.getPhysicalWidth(), candidate.getPhysicalHeight());
                    int height = Math.min(candidate.getPhysicalWidth(), candidate.getPhysicalHeight());

                    // Some TVs report strange values here, so let's avoid native resolutions on a TV
                    // unless they report greater than 4K resolutions.
                    if (!activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
                            (width > 3840 || height > 2160)) {
                        addNativeResolutionEntries(width, height, hasInsets, false);
                    }

                    if ((width >= 3840 || height >= 2160) && maxSupportedResW < 3840) {
                        maxSupportedResW = 3840;
                    }
                    else if ((width >= 2560 || height >= 1440) && maxSupportedResW < 2560) {
                        maxSupportedResW = 2560;
                    }
                    else if ((width >= 1920 || height >= 1080) && maxSupportedResW < 1920) {
                        maxSupportedResW = 1920;
                    }

                    if (candidate.getRefreshRate() > maxSupportedFps) {
                        maxSupportedFps = candidate.getRefreshRate();
                    }
                }

                // This must be called to do runtime initialization before calling functions that evaluate
                // decoder lists.
                MediaCodecHelper.initialize(getContext(), GlPreferences.readPreferences(requireContext()).glRenderer);

                MediaCodecInfo avcDecoder = MediaCodecHelper.findProbableSafeDecoder("video/avc", -1);
                MediaCodecInfo hevcDecoder = MediaCodecHelper.findProbableSafeDecoder("video/hevc", -1);

                if (avcDecoder != null) {
                    Range<Integer> avcWidthRange = avcDecoder.getCapabilitiesForType("video/avc").getVideoCapabilities().getSupportedWidths();

                    LimeLog.info("AVC supported width range: "+avcWidthRange.getLower()+" - "+avcWidthRange.getUpper());

                    // If 720p is not reported as supported, ignore all results from this API
                    if (avcWidthRange.contains(1280)) {
                        if (avcWidthRange.contains(3840) && maxSupportedResW < 3840) {
                            maxSupportedResW = 3840;
                        }
                        else if (avcWidthRange.contains(1920) && maxSupportedResW < 1920) {
                            maxSupportedResW = 1920;
                        }
                        else if (maxSupportedResW < 1280) {
                            maxSupportedResW = 1280;
                        }
                    }
                }

                if (hevcDecoder != null) {
                    Range<Integer> hevcWidthRange = hevcDecoder.getCapabilitiesForType("video/hevc").getVideoCapabilities().getSupportedWidths();

                    LimeLog.info("HEVC supported width range: "+hevcWidthRange.getLower()+" - "+hevcWidthRange.getUpper());

                    // If 720p is not reported as supported, ignore all results from this API
                    if (hevcWidthRange.contains(1280)) {
                        if (hevcWidthRange.contains(3840) && maxSupportedResW < 3840) {
                            maxSupportedResW = 3840;
                        }
                        else if (hevcWidthRange.contains(1920) && maxSupportedResW < 1920) {
                            maxSupportedResW = 1920;
                        }
                        else if (maxSupportedResW < 1280) {
                            maxSupportedResW = 1280;
                        }
                    }
                }

                LimeLog.info("Maximum resolution slot: "+maxSupportedResW);

                if (maxSupportedResW != 0) {
                    if (maxSupportedResW < 3840) {
                        // 4K is unsupported
                        removeEntryFromListAndSetValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_4K, PreferenceConfiguration.RES_1440P);
                    }
                    if (maxSupportedResW < 2560) {
                        // 1440p is unsupported
                        removeEntryFromListAndSetValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_1440P, PreferenceConfiguration.RES_1080P);
                    }
                    if (maxSupportedResW < 1920) {
                        // 1080p is unsupported
                        removeEntryFromListAndSetValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_1080P, PreferenceConfiguration.RES_720P);
                    }
                    // Never remove 720p
                }
            }
            else {
                // We can get the true metrics via the getRealMetrics() function (unlike the lies
                // that getWidth() and getHeight() tell to us).
                DisplayMetrics metrics = new DisplayMetrics();
                display.getRealMetrics(metrics);
                int width = Math.max(metrics.widthPixels, metrics.heightPixels);
                int height = Math.min(metrics.widthPixels, metrics.heightPixels);
                addNativeResolutionEntries(width, height, false, false);
            }

            if (!PreferenceConfiguration.readPreferences(this.getActivity()).unlockFps) {
                // We give some extra room in case the FPS is rounded down
                if (maxSupportedFps < 118) {
                    removeEntryFromListAndSetValue(PreferenceConfiguration.FPS_PREF_STRING, "120", "90");
                }
                if (maxSupportedFps < 88) {
                    // 1080p is unsupported
                    removeEntryFromListAndSetValue(PreferenceConfiguration.FPS_PREF_STRING, "90", "60");
                }
                // Never remove 30 FPS or 60 FPS
            }
            addNativeFrameRateEntry(maxSupportedFps, false);

            // Android L introduces the drop duplicate behavior of releaseOutputBuffer()
            // that the unlock FPS option relies on to not massively increase latency.
            findPreference(PreferenceConfiguration.UNLOCK_FPS_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    // HACK: We need to let the preference change succeed before reinitializing to ensure
                    // it's reflected in the new layout.
                    reloadSettings();

                    // Allow the original preference change to take place
                    return true;
                }
            });

            // Remove HDR preference for devices below Nougat
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                LimeLog.info("Excluding HDR toggle based on OS");
                PreferenceCategory category =
                        (PreferenceCategory) findPreference("category_video_settings");
                category.removePreference(findPreference("checkbox_enable_hdr"));
                for (String key : new String[] {PreferenceConfiguration.HDR_MAX_NITS_PREF_STRING,
                        PreferenceConfiguration.HDR_AVERAGE_NITS_PREF_STRING, PreferenceConfiguration.HDR_MIN_NITS_PREF_STRING}) {
                    category.removePreference(findPreference(key));
                }
            }
            else {
                Display.HdrCapabilities hdrCaps = display.getHdrCapabilities();
                Log.d("HDR CAP", display + "");
                // We must now ensure our display is compatible with HDR10
                boolean foundHdr10 = false;
                if (hdrCaps != null) {
                    // getHdrCapabilities() returns null on Lenovo Lenovo Mirage Solo (vega), Android 8.0
                    for (int hdrType : hdrCaps.getSupportedHdrTypes()) {
                        if (hdrType == Display.HdrCapabilities.HDR_TYPE_HDR10) {
                            foundHdr10 = true;
                            break;
                        }
                    }
                }

                if (!foundHdr10) {
                    LimeLog.info("Excluding HDR toggle based on display capabilities");
                    PreferenceCategory category =
                            (PreferenceCategory) findPreference("category_video_settings");
                    category.removePreference(findPreference("checkbox_enable_hdr"));
                    for (String key : new String[] {PreferenceConfiguration.HDR_MAX_NITS_PREF_STRING,
                            PreferenceConfiguration.HDR_AVERAGE_NITS_PREF_STRING, PreferenceConfiguration.HDR_MIN_NITS_PREF_STRING}) {
                        category.removePreference(findPreference(key));
                    }
                }
                else if (PreferenceConfiguration.isShieldAtvFirmwareWithBrokenHdr()) {
                    LimeLog.info("Disabling HDR toggle on old broken SHIELD TV firmware");
                    PreferenceCategory category =
                            (PreferenceCategory) findPreference("category_video_settings");
                    CheckBoxPreference hdrPref = (CheckBoxPreference) category.findPreference("checkbox_enable_hdr");
                    hdrPref.setEnabled(false);
                    hdrPref.setChecked(false);
                    hdrPref.setSummary("Update the firmware on your NVIDIA SHIELD Android TV to enable HDR");
                }
                else {
                    setUpHdrNits(PreferenceConfiguration.HDR_MAX_NITS_PREF_STRING, hdrCaps.getDesiredMaxLuminance());
                    setUpHdrNits(PreferenceConfiguration.HDR_AVERAGE_NITS_PREF_STRING, hdrCaps.getDesiredMaxAverageLuminance());
                    setUpHdrNits(PreferenceConfiguration.HDR_MIN_NITS_PREF_STRING, hdrCaps.getDesiredMinLuminance());
                }
            }

            // Add a listener to the FPS and resolution preference
            // so the bitrate can be auto-adjusted
            findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    SharedPreferences prefs = getPrefs();
                    String valueStr = (String) newValue;

                    // Detect if this value is the native resolution option
                    CharSequence[] values = ((ListPreference)preference).getEntryValues();
                    boolean isNativeRes = true;
                    for (int i = 0; i < values.length; i++) {
                        // Look for a match prior to the start of the native resolution entries
                        if (valueStr.equals(values[i].toString()) && i < nativeResolutionStartIndex) {
                            isNativeRes = false;
                            break;
                        }
                    }

                    // If this is native resolution, show the warning dialog
                    if (isNativeRes) {
                        Dialog.displayDialog(getActivity(),
                                getResources().getString(R.string.title_native_res_dialog),
                                getResources().getString(R.string.text_native_res_dialog),
                                false);
                    }

                    // Write the new bitrate value
                    resetBitrateToDefault(prefs, valueStr, null);

                    // Allow the original preference change to take place
                    return true;
                }
            });
            findPreference(PreferenceConfiguration.FPS_PREF_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    SharedPreferences prefs = getPrefs();
                    String valueStr = (String) newValue;

                    // If this is native frame rate, show the warning dialog
                    CharSequence[] values = ((ListPreference)preference).getEntryValues();
                    if (nativeFramerateShown && values[values.length - 1].toString().equals(newValue.toString())) {
                        Dialog.displayDialog(getActivity(),
                                getResources().getString(R.string.title_native_fps_dialog),
                                getResources().getString(R.string.text_native_res_dialog),
                                false);
                    }

                    // Write the new bitrate value
                    resetBitrateToDefault(prefs, null, valueStr);

                    // Allow the original preference change to take place
                    return true;
                }
            });

            findPreference("checkbox_enable_perf_logging").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    Boolean loggingEnabled = (Boolean) newValue;

                    if(!loggingEnabled) {
                        new PerformanceDataTracker().clearLogs(preference.getContext());
                    }

                    // Allow the original preference change to take place
                    return true;
                }
            });

            Preference _pref;
            _pref = findPreference("import_keyboard_file");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/json");
                        startActivityForResult(intent, READ_REQUEST_CODE);
                        return false;
                    }
                });
            }

            _pref = findPreference(SteamLibrarySync.FOLDER_PREF);
            if (_pref != null) {
                updateSteamLibraryFolderSummary(_pref);
                _pref.setOnPreferenceClickListener(preference -> {
                    if (SteamLibrarySync.folder(requireContext()) == null) {
                        pickSteamLibraryFolder();
                        return true;
                    }
                    new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.title_steam_library_folder)
                            .setPositiveButton(R.string.steam_library_folder_change, (d, w) -> pickSteamLibraryFolder())
                            .setNegativeButton(R.string.steam_library_folder_stop, (d, w) -> {
                                getPrefs().edit().remove(SteamLibrarySync.FOLDER_PREF).apply();
                                updateSteamLibraryFolderSummary(preference);
                                Toast.makeText(getActivity(), R.string.steam_library_folder_stopped, Toast.LENGTH_SHORT).show();
                            })
                            .show();
                    return true;
                });
            }

            setUpLocalFallback();

            _pref = findPreference("import_special_button_file");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/json");
                        startActivityForResult(intent, READ_REQUEST_SPECIAL_CODE);
                        return false;
                    }
                });
            }

            _pref = findPreference("share_performance_logs");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Context context = preference.getContext();
                        PerformanceDataTracker tracker = new PerformanceDataTracker();
                        String logs = tracker.getLog(context);

                        if (logs == null || logs.trim().isEmpty()) {
                            Toast.makeText(context, context.getString(R.string.toast_no_logs), Toast.LENGTH_SHORT).show();
                            return false;
                        }

                        String prefixMessage = context.getString(R.string.email_prefix_message);
                        String emailRecipient = context.getString(R.string.email_recipient);
                        String emailSubject = context.getString(R.string.email_subject);
                        String chooserTitle = context.getString(R.string.email_chooser_title);
                        String noEmailClientsMsg = context.getString(R.string.toast_no_email_clients);

                        try {
                            File cacheDir = context.getCacheDir();
                            File logFile = new File(cacheDir, "artemistics_logs.txt");
                            try (FileOutputStream fos = new FileOutputStream(logFile)) {
                                fos.write(logs.getBytes(StandardCharsets.UTF_8));
                            }

                            Uri logFileUri = FileProvider.getUriForFile(context,
                                    context.getPackageName() + ".fileprovider",
                                    logFile);

                            Intent emailIntent = new Intent(Intent.ACTION_SEND);
                            emailIntent.setType("text/plain");
                            emailIntent.putExtra(Intent.EXTRA_EMAIL, new String[]{emailRecipient});
                            emailIntent.putExtra(Intent.EXTRA_SUBJECT, emailSubject);
                            emailIntent.putExtra(Intent.EXTRA_TEXT, prefixMessage);
                            emailIntent.putExtra(Intent.EXTRA_STREAM, logFileUri);

                            emailIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                            context.startActivity(Intent.createChooser(emailIntent, chooserTitle));
                        } catch (IOException e) {
                            Log.d("PerformanceDataTracker", "Error creating log file");
                        } catch (android.content.ActivityNotFoundException ex) {
                            Toast.makeText(context, noEmailClientsMsg, Toast.LENGTH_SHORT).show();
                        }
                        return false;
                    }
                });
            }

            _pref = findPreference("export_keyboard_file");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        File file = new File(requireActivity().getExternalCacheDir(),"export_settings");
                        if(!file.exists()){
                            file.mkdir();
                        }
                        File file1= getJsonContent(requireActivity(),file);
                        if(file1==null){
                            Toast.makeText(requireActivity(),getString(R.string.pref_error_occurred),Toast.LENGTH_SHORT).show();
                            return false;
                        }
                        Uri uri;
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        String authority= BuildConfig.APPLICATION_ID+".fileprovider";
                        uri = FileProvider.getUriForFile(requireActivity(),authority,file1);
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.setType("application/json");
                        startActivity(Intent.createChooser(intent,getString(R.string.pref_save_keyboard_profile)));
                        return false;
                    }
                });
            }

            // The installed version, which Obtainium compares with the release's tag.
            Preference releasePref = findPreference("option_software_release");
            if (releasePref != null) {
                releasePref.setSummary(getString(R.string.summary_installed_version, BuildConfig.VERSION_NAME)
                        + "\n" + releasePref.getSummary());
            }

            _pref = findPreference("pref_debug_info");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(@NonNull Preference preference) {
                        Intent intent=new Intent(requireActivity(), DebugInfoActivity.class);
                        requireActivity().startActivity(intent);
                        return false;
                    }
                });
            }

            EditTextPreference bitrateEditPref = findPreference(PreferenceConfiguration.CUSTOM_BITRATE_PREF_STRING);
            if (bitrateEditPref != null) {
                bitrateEditPref.setOnBindEditTextListener((EditText editText) -> {
                    editText.setInputType(InputType.TYPE_NUMBER_FLAG_DECIMAL);
                    editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)});
                });

                bitrateEditPref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String value = (String) newValue;
                    if (TextUtils.isEmpty(value)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                    float bitrateValue = Float.parseFloat(value) * 1000;
                    int bitrate = (int) bitrateValue;
                    SharedPreferences prefs = getPrefs();
                    prefs.edit().putInt(PreferenceConfiguration.BITRATE_PREF_STRING, bitrate).apply();
                    Toast.makeText(getActivity(), getString(R.string.pref_set_success), Toast.LENGTH_SHORT).show();
                    return true;
                });
            }

            EditTextPreference resolutionEditPref = findPreference(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING);
            if (resolutionEditPref != null) {
                resolutionEditPref.setOnBindEditTextListener((EditText editText) -> {
                    editText.setInputType(InputType.TYPE_CLASS_TEXT);
                    editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(11)});
                });

                resolutionEditPref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String value = (String) newValue;
                    if (TextUtils.isEmpty(value)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                        return false;
                    }

                    // Verify format: [width]x[height]
                    String[] resolutionSegments = value.split("x");
                    if (resolutionSegments.length != 2) {
                        Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                        return false;
                    }

                    try {
                        int width = Integer.parseInt(resolutionSegments[0]);
                        int height = Integer.parseInt(resolutionSegments[1]);
                        
                        if (width <= 0 || height <= 0) {
                            Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                            return false;
                        }

                        // Save the value and reload settings
                        editAndReload(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING, value);

                        return true;
                    } catch (NumberFormatException e) {
                        Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                });
            }

            EditTextPreference customRefreshRatePref = findPreference(PreferenceConfiguration.CUSTOM_REFRESH_RATE_PREF_STRING);
            if (customRefreshRatePref != null) {
                customRefreshRatePref.setOnBindEditTextListener((EditText editText) -> {
                    editText.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                    editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
                });

                customRefreshRatePref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String value = (String) newValue;
                    if (TextUtils.isEmpty(value)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                    
                    try {
                        float refreshRate = Float.parseFloat(value);
                        if (refreshRate <= 0) {
                            Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                            return false;
                        }
                        
                        // Format to max 3 decimal places
                        String formattedValue = String.format("%.3f", refreshRate);
                        // Remove trailing zeros
                        formattedValue = formattedValue.replaceAll("0+$", "").replaceAll("\\.$", "");

                        editAndReload(PreferenceConfiguration.CUSTOM_REFRESH_RATE_PREF_STRING, formattedValue);

                        return true;
                    } catch (NumberFormatException e) {
                        Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                });
            }
        }

        private void initializeMicrophonePreferences(PreferenceScreen screen) {
            microphoneEnablePreference = findPreference(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING);
            microphoneDevicePreference = findPreference(PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING);
            microphonePreviewPreference = findPreference("microphone_preview");

            if (microphoneEnablePreference != null) {
                microphoneEnablePreference.setOnPreferenceChangeListener((preference, newValue) -> {
                    boolean enableMicrophone = (Boolean) newValue;

                    if (enableMicrophone &&
                            !MicrophoneCaptureManager.hasRecordAudioPermission(requireContext())) {
                        pendingMicrophoneEnableAfterPermission = true;
                        requestPermissions(
                                new String[] { Manifest.permission.RECORD_AUDIO },
                                RECORD_AUDIO_PERMISSION_REQUEST_CODE);
                        return false;
                    }

                    pendingMicrophoneEnableAfterPermission = false;
                    getPrefs().edit()
                            .putBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, enableMicrophone)
                            .apply();
                    microphoneEnablePreference.setChecked(enableMicrophone);

                    if (isResumed()) {
                        refreshMicrophonePreview();
                    }
                    return false;
                });
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                getPrefs().edit()
                        .putString(PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, "0")
                        .apply();
                screen.removePreferenceRecursively(PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING);
                microphoneDevicePreference = null;
            }
            else {
                populateMicrophoneDevicePreference();

                if (microphoneDevicePreference != null) {
                    microphoneDevicePreference.setOnPreferenceChangeListener((preference, newValue) -> {
                        String selectedDeviceId = (String) newValue;
                        getPrefs().edit()
                                .putString(PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, selectedDeviceId)
                                .apply();
                        microphoneDevicePreference.setValue(selectedDeviceId);

                        if (isResumed()) {
                            refreshMicrophonePreview();
                        }
                        return false;
                    });
                }
            }

            Preference usbBoostPreference = findPreference(PreferenceConfiguration.MIC_USB_BOOST_PREF_STRING);
            if (usbBoostPreference != null) {
                usbBoostPreference.setOnPreferenceChangeListener((preference, newValue) -> {
                    if (isResumed()) {
                        refreshMicrophonePreview(); // the test hears what the stream will send
                    }
                    return true;
                });
            }

            ListPreference noisePreference = findPreference(PreferenceConfiguration.MIC_NOISE_SUPPRESS_PREF_STRING);
            if (noisePreference != null) {
                showDeepFilterPreferences(noisePreference.getValue());
                noisePreference.setOnPreferenceChangeListener((preference, newValue) -> {
                    showDeepFilterPreferences((String) newValue);
                    return true;
                });
            }

            if (microphonePreviewPreference != null) {
                int statusResId = MicrophoneCaptureManager.hasRecordAudioPermission(requireContext()) ?
                        R.string.microphone_preview_inactive :
                        R.string.microphone_preview_permission_required;
                microphonePreviewPreference.updatePreviewState(getString(statusResId), 0.0, false);
            }
        }

        // The DeepFilterNet3 settings, shown only while it is the noise suppressor
        private void showDeepFilterPreferences(String noiseSuppress) {
            boolean shown = PreferenceConfiguration.MIC_NOISE_SUPPRESS_DEEPFILTER.equals(noiseSuppress);
            for (String key : new String[] {
                    PreferenceConfiguration.MIC_DF_ATTEN_LIMIT_PREF_STRING,
                    PreferenceConfiguration.MIC_DF_POST_FILTER_PREF_STRING,
                    PreferenceConfiguration.MIC_DF_MIN_DB_PREF_STRING,
                    PreferenceConfiguration.MIC_DF_MAX_ERB_DB_PREF_STRING,
                    PreferenceConfiguration.MIC_DF_MAX_DF_DB_PREF_STRING}) {
                Preference preference = findPreference(key);
                if (preference != null) {
                    preference.setVisible(shown);
                }
            }
        }

        private void populateMicrophoneDevicePreference() {
            if (microphoneDevicePreference == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                return;
            }

            java.util.List<MicrophoneCaptureManager.InputDeviceEntry> deviceEntries =
                    MicrophoneCaptureManager.getAvailableInputDevices(requireContext());
            CharSequence[] labels = new CharSequence[deviceEntries.size() + 1];
            CharSequence[] values = new CharSequence[deviceEntries.size() + 1];

            labels[0] = getString(R.string.microphone_device_default);
            values[0] = "0";

            String selectedValue = getPrefs().getString(
                    PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, "0");
            boolean hasSelectedDevice = "0".equals(selectedValue);

            for (int i = 0; i < deviceEntries.size(); i++) {
                MicrophoneCaptureManager.InputDeviceEntry deviceEntry = deviceEntries.get(i);
                labels[i + 1] = deviceEntry.label;
                values[i + 1] = Integer.toString(deviceEntry.id);
                if (values[i + 1].equals(selectedValue)) {
                    hasSelectedDevice = true;
                }
            }

            if (!hasSelectedDevice) {
                selectedValue = "0";
                getPrefs().edit()
                        .putString(PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, selectedValue)
                        .apply();
                if (microphonePreviewPreference != null) {
                    microphonePreviewPreference.updatePreviewState(
                            getString(R.string.microphone_preview_selected_missing), 0.0, false);
                }
            }

            microphoneDevicePreference.setEntries(labels);
            microphoneDevicePreference.setEntryValues(values);
            microphoneDevicePreference.setValue(selectedValue);
        }

        private int getSelectedMicrophoneDeviceId() {
            String selectedValue = getPrefs().getString(
                    PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, "0");
            try {
                return Integer.parseInt(selectedValue);
            }
            catch (NumberFormatException e) {
                return 0;
            }
        }

        private MicrophoneCaptureManager getMicrophoneCaptureManager() {
            if (microphoneCaptureManager == null) {
                microphoneCaptureManager = new MicrophoneCaptureManager(requireContext());
            }
            return microphoneCaptureManager;
        }

        private void refreshMicrophonePreview() {
            if (!isAdded() || microphonePreviewPreference == null) {
                return;
            }

            stopMicrophonePreview();

            if (!MicrophoneCaptureManager.hasRecordAudioPermission(requireContext())) {
                microphonePreviewPreference.updatePreviewState(
                        getString(R.string.microphone_preview_permission_required), 0.0, false);
                return;
            }

            getMicrophoneCaptureManager().setUsbBoost(
                    getPrefs().getInt(PreferenceConfiguration.MIC_USB_BOOST_PREF_STRING, 0));
            if (!getMicrophoneCaptureManager().startPreview(
                    getSelectedMicrophoneDeviceId(),
                    (level, signalDetected, status) -> {
                        if (microphonePreviewPreference != null) {
                            microphonePreviewPreference.updatePreviewState(
                                    status, level, signalDetected);
                        }
                    })) {
                microphonePreviewPreference.updatePreviewState(
                        getString(R.string.microphone_preview_open_failed), 0.0, false);
            }
        }

        private void stopMicrophonePreview() {
            if (microphoneCaptureManager != null) {
                microphoneCaptureManager.stop();
            }
        }

        private void removeEntryFromListAndSetValue(String resolutionPrefString, String entryToRemove, String nextDefault) {
            removeValue(resolutionPrefString, entryToRemove, new Runnable() {
                @Override
                public void run() {
                    SharedPreferences prefs = getPrefs();
                    setValue(resolutionPrefString, nextDefault);
                    resetBitrateToDefault(prefs, null, null);
                }
            });
        }

        private void editAndReload(String prefKey, String newVal) {
            SharedPreferences prefs = getPrefs();
            prefs.edit().putString(prefKey, newVal).apply();

            reloadSettings();
        }

        protected void reloadSettings() {
            // HACK: We need to let the preference change succeed before reinitializing to ensure
            // it's reflected in the new layout.
            final Handler h = new Handler();
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    // Ensure the activity is still open when this timeout expires
                    StreamSettings settingsActivity = (StreamSettings) SettingsFragment.this.getActivity();
                    if (settingsActivity != null) {
                        settingsActivity.reloadSettings();
                    }
                }
            }, 500);
        }

        @Override
        public void onResume() {
            super.onResume();
            refreshMicrophonePreview();
            refreshHomeWifiSummary();
        }

        @Override
        public void onPause() {
            stopMicrophonePreview();
            super.onPause();
        }

        @Override
        public void onDestroy() {
            stopMicrophonePreview();
            microphoneCaptureManager = null;
            super.onDestroy();
        }

        private void pickSteamLibraryFolder() {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, STEAM_LIBRARY_FOLDER_REQUEST_CODE);
        }

        // Only installed emulators are offered; with none the setting says how to set it up and does nothing.
        private void setUpLocalFallback() {
            ListPreference emulator = findPreference(LocalFallbackHelper.PREF_EMULATOR);
            MultiSelectListPreference games = findPreference(LocalFallbackHelper.PREF_GAMES);
            if (emulator == null || games == null) {
                return;
            }
            List<LocalEmulator> installed = LocalFallbackHelper.installed(requireContext());
            List<String> labels = new ArrayList<>(), keys = new ArrayList<>();
            labels.add(getString(R.string.local_fallback_off));
            keys.add(LocalEmulator.OFF);
            for (LocalEmulator e : installed) {
                labels.add(e.label);
                keys.add(e.key);
            }
            emulator.setEntries(labels.toArray(new CharSequence[0]));
            emulator.setEntryValues(keys.toArray(new CharSequence[0]));
            if (!keys.contains(emulator.getValue())) {
                emulator.setValue(LocalEmulator.OFF);
            }
            emulator.setEnabled(!installed.isEmpty());
            emulator.setSummaryProvider(p -> {
                if (installed.isEmpty()) {
                    return getString(R.string.summary_local_fallback_none);
                }
                LocalEmulator e = LocalEmulator.fromKey(((ListPreference) p).getValue());
                return e == null ? getString(R.string.summary_local_fallback_off)
                        : getString(R.string.summary_local_fallback_on, e.label);
            });

            TreeMap<String, String> steam = LocalFallbackHelper.steamGames(requireContext());
            Set<String> chosen = new HashSet<>(games.getValues());
            List<String> names = new ArrayList<>(), ids = new ArrayList<>();
            for (Map.Entry<String, String> g : steam.entrySet()) {
                names.add(g.getKey().substring(0, g.getKey().indexOf('\u0000')));
                ids.add(g.getValue());
            }
            for (String id : chosen) {
                if (!ids.contains(id)) {
                    names.add(id);
                    ids.add(id);
                }
            }
            games.setEntries(names.toArray(new CharSequence[0]));
            games.setEntryValues(ids.toArray(new CharSequence[0]));
            games.setEnabled(!installed.isEmpty() && !ids.isEmpty());
            games.setVisible(!installed.isEmpty());

            homeWifiPref = findPreference(LocalFallbackHelper.PREF_HOME_WIFI);
            if (homeWifiPref != null) {
                homeWifiPref.setVisible(!installed.isEmpty());
                homeWifiPref.setOnBindEditTextListener(edit -> {
                    edit.setSingleLine(true);
                    // Typing on a handheld is slow: offer the Wi-Fi this device is on.
                    if (edit.getText().length() == 0) {
                        String current = currentSsid();
                        if (current != null) {
                            edit.setText(current);
                            edit.setSelection(current.length());
                        }
                    }
                });
                homeWifiPref.setOnPreferenceChangeListener((p, value) -> {
                    if (!((String) value).trim().isEmpty()) {
                        requestLocationForWifiName();
                    }
                    return true;
                });
                refreshHomeWifiSummary();
            }
            emulator.setOnPreferenceChangeListener((p, value) -> {
                if (!LocalEmulator.OFF.equals(value) && !LocalFallbackHelper.homeWifi(requireContext()).isEmpty()) {
                    requestLocationForWifiName();
                }
                return true;
            });
            games.setSummaryProvider(p -> {
                if (ids.isEmpty()) {
                    return getString(R.string.summary_local_fallback_games_empty);
                }
                List<String> picked = new ArrayList<>();
                Set<String> values = ((MultiSelectListPreference) p).getValues();
                for (int i = 0; i < ids.size(); i++) {
                    if (values.contains(ids.get(i))) {
                        picked.add(names.get(i));
                    }
                }
                return picked.isEmpty() ? getString(R.string.summary_local_fallback_games_none)
                        : android.text.TextUtils.join(", ", picked);
            });
        }

        // The setting is one step from where it's asked; nothing is granted behind the user's back.
        private void requestLocationForWifiName() {
            if (!LocalFallbackHelper.hasLocationPermission(requireContext())) {
                requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION_PERMISSION_REQUEST_CODE);
            }
        }

        @SuppressWarnings("deprecation")
        private String currentSsid() {
            if (!LocalFallbackHelper.hasLocationPermission(requireContext())) {
                return null;
            }
            try {
                android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager)
                        requireContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                String ssid = wm == null || wm.getConnectionInfo() == null ? null : wm.getConnectionInfo().getSSID();
                if (ssid == null || ssid.equals("<unknown ssid>")) {
                    return null;
                }
                return ssid.length() >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")
                        ? ssid.substring(1, ssid.length() - 1) : ssid;
            } catch (RuntimeException e) {
                return null;
            }
        }

        private void refreshHomeWifiSummary() {
            if (homeWifiPref == null) {
                return;
            }
            homeWifiPref.setSummaryProvider(p -> {
                String name = ((EditTextPreference) p).getText();
                name = name == null ? "" : name.trim();
                if (name.isEmpty()) {
                    return getString(R.string.summary_local_fallback_home_wifi_empty);
                }
                if (!LocalFallbackHelper.hasLocationPermission(requireContext())) {
                    return getString(R.string.summary_local_fallback_home_wifi_no_permission, name);
                }
                if (!LocalFallbackHelper.locationOn(requireContext())) {
                    return getString(R.string.summary_local_fallback_home_wifi_location_off, name);
                }
                return getString(R.string.summary_local_fallback_home_wifi_set, name);
            });
        }

        private void updateSteamLibraryFolderSummary(Preference preference) {
            Uri folder = SteamLibrarySync.folder(requireContext());
            preference.setSummary(folder == null ? getString(R.string.summary_steam_library_folder) :
                    getString(R.string.summary_steam_library_folder_set, Uri.decode(folder.getLastPathSegment())));
        }

        @Override
        public void onActivityResult(int requestCode, int resultCode, Intent data) {
            super.onActivityResult(requestCode, resultCode, data);
            if (requestCode == STEAM_LIBRARY_FOLDER_REQUEST_CODE) {
                if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                    Uri tree = data.getData();
                    requireContext().getContentResolver().takePersistableUriPermission(tree,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    getPrefs().edit().putString(SteamLibrarySync.FOLDER_PREF, tree.toString()).apply();
                    SteamLibrarySync.syncAllAsync(requireContext());
                    Preference preference = findPreference(SteamLibrarySync.FOLDER_PREF);
                    if (preference != null) {
                        updateSteamLibraryFolderSummary(preference);
                    }
                }
                return;
            }
            if (requestCode == READ_REQUEST_CODE && resultCode == Activity.RESULT_OK && data.getData() != null) {
                try {
                    Uri uri = data.getData();
                    String json = FileUriUtils.openUriForRead(getActivity(), uri);
                    if (TextUtils.isEmpty(json)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_empty_file), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String name = getPrefs().getString(KeyBoardControllerConfigurationLoader.OSC_PREFERENCE, KeyBoardControllerConfigurationLoader.OSC_PREFERENCE_VALUE);
                    SharedPreferences.Editor prefEditor = requireActivity().getSharedPreferences(name, Activity.MODE_PRIVATE).edit();
                    JSONObject object = new JSONObject(json);
                    Iterator it = object.keys();
                    prefEditor.clear();
                    while (it.hasNext()) {
                        String key = (String) it.next();// 获得key
                        String value = object.getString(key);// 获得value
                        prefEditor.putString(key, value);
                    }
                    prefEditor.apply();
                    Toast.makeText(getActivity(), getString(R.string.pref_import_success), Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(getActivity(), getString(R.string.pref_error_occurred) + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
                return;
            }

            if (requestCode == READ_REQUEST_SPECIAL_CODE && resultCode == Activity.RESULT_OK && data.getData() != null) {
                try {
                    Uri uri = data.getData();
                    String json = FileUriUtils.openUriForRead(getActivity(), uri);
                    if (TextUtils.isEmpty(json)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_empty_file), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    SharedPreferences.Editor prefEditor = getActivity().getSharedPreferences(GameMenu.PREF_NAME, Activity.MODE_PRIVATE).edit();
                    prefEditor.putString(GameMenu.KEY_NAME, json);
                    prefEditor.apply();
                    Toast.makeText(getActivity(), getString(R.string.pref_import_success), Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(getActivity(), getString(R.string.pref_error_occurred) + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
        }

        @Override
        public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults);

            if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
                refreshHomeWifiSummary();
                return;
            }

            if (requestCode != RECORD_AUDIO_PERMISSION_REQUEST_CODE) {
                return;
            }

            boolean granted = grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED;

            if (granted) {
                if (pendingMicrophoneEnableAfterPermission && microphoneEnablePreference != null) {
                    getPrefs().edit()
                            .putBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, true)
                            .apply();
                    microphoneEnablePreference.setChecked(true);
                }
                pendingMicrophoneEnableAfterPermission = false;
                if (isResumed()) {
                    refreshMicrophonePreview();
                }
                return;
            }

            pendingMicrophoneEnableAfterPermission = false;
            if (microphoneEnablePreference != null) {
                microphoneEnablePreference.setChecked(false);
            }
            getPrefs().edit()
                    .putBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, false)
                    .apply();
            Toast.makeText(requireContext(), R.string.microphone_permission_denied, Toast.LENGTH_SHORT).show();
            if (microphonePreviewPreference != null) {
                microphonePreviewPreference.updatePreviewState(
                        getString(R.string.microphone_preview_permission_required), 0.0, false);
            }
        }

        @Override
        public void onDisplayPreferenceDialog(@NonNull Preference preference) {
            if (preference instanceof ConfirmDeleteOscPreference) {
                DialogFragment dialogFragment = ConfirmDeleteOscPreference.DialogFragmentCompat.newInstance(preference.getKey());
                dialogFragment.setTargetFragment(this, 0);
                dialogFragment.show(getFragmentManager(), null);
            } else if (preference instanceof ConfirmDeleteKeyboardPreference) {
                DialogFragment dialogFragment = ConfirmDeleteKeyboardPreference.DialogFragmentCompat.newInstance(preference.getKey());
                dialogFragment.setTargetFragment(this, 0);
                dialogFragment.show(getFragmentManager(), null);
            } else super.onDisplayPreferenceDialog(preference);
        }

        private File getJsonContent(Context context,File file){
            String name = getPrefs().getString(KeyBoardControllerConfigurationLoader.OSC_PREFERENCE, KeyBoardControllerConfigurationLoader.OSC_PREFERENCE_VALUE);
            SharedPreferences pref = context.getSharedPreferences(name, Activity.MODE_PRIVATE);
            Map<String,?> map = pref.getAll();
            File file1= new File(file,name+".json");
            String jsonStr=new Gson().toJson(map);
            if(!FileUriUtils.writerFileString(file1,jsonStr)){
                return null;
            }
            return file1;
        }

        //获取所有设置项配置文件
        private File getAllJsonData(File file){
            SharedPreferences pref = getPrefs();
            Map<String,?> map = pref.getAll();
            //获取适配电脑的数据库信息
//            List<ComputerDetails> map= new ComputerDatabaseManager(context).getAllComputers();
            File file1= new File(file,"allJSON.json");
            String jsonStr=new Gson().toJson(map);
            if(!FileUriUtils.writerFileString(file1,jsonStr)){
                return null;
            }
            return file1;
        }
    }
}

