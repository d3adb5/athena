package com.limelight;

import static com.limelight.utils.ServerHelper.getSecondaryDisplay;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.limelight.binding.video.DecoderChoice;
import com.limelight.computers.ComputerDatabaseManager;
import com.limelight.computers.ComputerManagerListener;
import com.limelight.computers.ComputerManagerService;
import com.limelight.fallback.LocalEmulator;
import com.limelight.fallback.LocalFallback;
import com.limelight.fallback.LocalFallbackHelper;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.nvstream.wol.WakeOnLanSender;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.stream.GameSwitch;
import com.limelight.stream.StreamRegistry;
import com.limelight.ui.LaunchScreen;
import com.limelight.utils.CacheHelper;
import com.limelight.utils.Cocoon;
import com.limelight.utils.Dialog;
import com.limelight.utils.RunningGameReminder;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.ShortcutHelper;
import com.limelight.utils.SpinnerDialog;
import com.limelight.utils.UiHelper;

import org.xmlpull.v1.XmlPullParserException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ShortcutTrampoline extends AppCompatActivity {
    private PreferenceConfiguration prefConfig;
    private String uuidString;
    private NvApp app;
    private ArrayList<Intent> intentStack = new ArrayList<>();

    private int wakeHostTries = 10;
    private ComputerDetails computer;
    private SpinnerDialog blockingLoadSpinner;
    private LaunchScreen launchScreen;

    private ComputerManagerService.ComputerManagerBinder managerBinder;

    // Local fallback: on for game shortcuts while its setting isn't Off; the emulator is set only when it is
    // installed and this Steam game is ticked for it.
    private boolean fallbackOn;
    private LocalEmulator fallbackEmulator;
    private String fallbackId;
    private String fallbackGame;
    private volatile boolean waitingForNetwork;
    private boolean waitedForNetwork;
    private volatile boolean fallbackShown;

    // The other game's stream gets this long to end before the new one starts anyway (Game then ends it itself)
    private static final long STREAM_END_MS = 3_000;
    // The launch went on to a stream (this game's, or Continue): else Cocoon hears that nothing changed
    private boolean started;

    private static final String TAG = "ShortcutTrampoline";
    private static final String KEY_STEAM_APP_ID = "steamappid";

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        public void onServiceConnected(ComponentName className, IBinder binder) {
            final ComputerManagerService.ComputerManagerBinder localBinder =
                    ((ComputerManagerService.ComputerManagerBinder)binder);

            // Wait in a separate thread to avoid stalling the UI
            new Thread() {
                @Override
                public void run() {
                    // Wait for the binder to be ready
                    localBinder.waitForReady();

                    // Now make the binder visible
                    managerBinder = localBinder;

                    // Get the computer object
                    computer = managerBinder.getComputer(uuidString);

                    if (computer == null) {
                        Dialog.displayDialog(ShortcutTrampoline.this,
                                getResources().getString(R.string.conn_error_title),
                                getResources().getString(R.string.scut_pc_not_found),
                                true);

                        if (blockingLoadSpinner != null) {
                            blockingLoadSpinner.dismiss();
                            blockingLoadSpinner = null;
                        }

                        if (managerBinder != null) {
                            unbindService(serviceConnection);
                            managerBinder = null;
                        }

                        return;
                    }

                    // Force CMS to repoll this machine
                    managerBinder.invalidateStateForComputer(computer.uuid);

                    // Start polling
                    managerBinder.startPolling(new ComputerManagerListener() {
                        @Override
                        public void notifyComputerUpdated(final ComputerDetails details) {
                            // Don't care about other computers
                            if (!details.uuid.equalsIgnoreCase(uuidString)) {
                                return;
                            }

                            if (fallbackOn && details.state != ComputerDetails.State.ONLINE) {
                                if (waitingForNetwork || fallbackShown) {
                                    return;
                                }
                                if (details.state == ComputerDetails.State.OFFLINE && onOfflineWithFallback(details)) {
                                    return;
                                }
                            }

                            // Try to wake the target PC if it's not online (up to some retry limit)
                            if (details.state != ComputerDetails.State.ONLINE && details.macAddress != null && --wakeHostTries >= 0) {
                                try {
                                    // Make a best effort attempt to wake the target PC
                                    WakeOnLanSender.sendWolPacket(computer);

                                    // If we sent at least one WoL packet, reset the computer state
                                    // to force ComputerManager to poll it again.
                                    managerBinder.invalidateStateForComputer(computer.uuid);
                                    return;
                                } catch (IOException e) {
                                    // If we got an exception, we couldn't send a single WoL packet,
                                    // so fallthrough into the offline error path.
                                    e.printStackTrace();
                                }
                            }

                            if (details.state != ComputerDetails.State.UNKNOWN) {
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        // Stop showing the spinner
                                        if (blockingLoadSpinner != null) {
                                            blockingLoadSpinner.dismiss();
                                            blockingLoadSpinner = null;
                                        }

                                        // If the managerBinder was destroyed before this callback,
                                        // just finish the activity.
                                        if (managerBinder == null) {
                                            finish();
                                            return;
                                        }

                                        if (details.state == ComputerDetails.State.ONLINE && details.pairState == PairingManager.PairState.PAIRED) {
                                            
                                            // Launch game if provided app ID, otherwise launch app view
                                            if (app != null) {
                                                GameSwitch.Step step = GameSwitch.onHostAnswer(details.runningGameId, details.runningGameUUID,
                                                        app.getAppId(), app.getAppUUID(), otherStream() != null);
                                                if (step != GameSwitch.Step.ASK) {
                                                    startGame(step, quiet(ServerHelper.createStartIntent(ShortcutTrampoline.this, app, details, managerBinder, prefConfig.useVirtualDisplay)));
                                                } else {
                                                    // Create the start intent immediately, so we can safely unbind the managerBinder
                                                    // below before we return.
                                                    final Intent startIntent = quiet(ServerHelper.createStartIntent(ShortcutTrampoline.this, app, details, managerBinder, prefConfig.useVirtualDisplay));

                                                    // The host still runs another game: Continue it, Quit it and start this one, Cancel
                                                    NvApp running = RunningGameReminder.runningApp(ShortcutTrampoline.this,
                                                            details.uuid, details.runningGameId, details.runningGameUUID);
                                                    final Intent continueIntent = quiet(ServerHelper.createStartIntent(ShortcutTrampoline.this,
                                                            running != null ? running : new NvApp(null, details.runningGameUUID, details.runningGameId, false),
                                                            details, managerBinder, prefConfig.useVirtualDisplay));
                                                    RunningGameReminder.show(ShortcutTrampoline.this,
                                                            RunningGameReminder.name(ShortcutTrampoline.this, running),
                                                            RunningGameReminder.name(ShortcutTrampoline.this, app),
                                                            () -> {
                                                                started = true;
                                                                finish();
                                                                if (!RunningGameReminder.continueThroughCocoon(ShortcutTrampoline.this,
                                                                        details.uuid, details.name, running, continueIntent)) {
                                                                    tellCocoonKept();
                                                                    intentStack.add(continueIntent);
                                                                    startActivities(intentStack.toArray(new Intent[]{}));
                                                                    overridePendingTransition(0, 0);
                                                                }
                                                            },
                                                            () -> startGame(GameSwitch.confirmed(otherStream() != null), startIntent),
                                                            ShortcutTrampoline.this::cancelled);
                                                }
                                            } else {
                                                // Close this activity
                                                started = true;
                                                finish();

                                                // Add the PC view at the back (and clear the task)
                                                Intent i;
                                                i = new Intent(ShortcutTrampoline.this, PcView.class);
                                                i.setAction(Intent.ACTION_MAIN);
                                                i.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                                                intentStack.add(i);

                                                // Take this intent's data and create an intent to start the app view
                                                i = new Intent(getIntent());
                                                i.setClass(ShortcutTrampoline.this, AppView.class);
                                                intentStack.add(i);

                                                // If a game is running, we'll make the stream the top level activity
                                                if (details.runningGameId != 0) {
                                                    intentStack.add(ServerHelper.createStartIntent(ShortcutTrampoline.this,
                                                            new NvApp(null, null, details.runningGameId, false), details, managerBinder, prefConfig.useVirtualDisplay));
                                                }

                                                // Now start the activities
                                                startActivities(intentStack.toArray(new Intent[]{}));
                                            }
                                            
                                        }
                                        else if (details.state == ComputerDetails.State.OFFLINE) {
                                            // Computer offline - display an error dialog
                                            Dialog.displayDialog(ShortcutTrampoline.this,
                                                    getResources().getString(R.string.conn_error_title),
                                                    getResources().getString(R.string.error_pc_offline),
                                                    true);
                                        } else if (details.pairState != PairingManager.PairState.PAIRED) {
                                            // Computer not paired - display an error dialog
                                            Dialog.displayDialog(ShortcutTrampoline.this,
                                                    getResources().getString(R.string.conn_error_title),
                                                    getResources().getString(R.string.scut_not_paired),
                                                    true);
                                        }

                                        // We don't want any more callbacks from now on, so go ahead
                                        // and unbind from the service
                                        if (managerBinder != null) {
                                            managerBinder.stopPolling();
                                            unbindService(serviceConnection);
                                            managerBinder = null;
                                        }
                                    }
                                });
                            }
                        }
                    });
                }
            }.start();
        }

        public void onServiceDisconnected(ComponentName className) {
            managerBinder = null;
        }
    };

    // Called on a poll thread with the host offline; true when the fallback took over this update.
    private boolean onOfflineWithFallback(ComputerDetails details) {
        LocalFallback.Place place = LocalFallbackHelper.place(this);
        LocalFallback.Step step = LocalFallback.onOffline(place, fallbackEmulator != null,
                LocalFallbackHelper.wifiEnabled(this), waitedForNetwork);
        LimeLog.info("Local fallback: host offline, " + step);
        switch (step) {
            case AS_BEFORE:
                return false;
            case WAIT_FOR_NETWORK:
                waitForNetwork(details);
                return true;
            default:
                fallbackShown = true;
                runOnUiThread(() -> showFallback(step, place));
                return true;
        }
    }

    // Wi-Fi is on but not connected (waking from sleep): give it time, then poll the host afresh.
    private void waitForNetwork(ComputerDetails details) {
        waitingForNetwork = true;
        runOnUiThread(() -> Toast.makeText(this, getString(R.string.local_fallback_waiting, details.name),
                Toast.LENGTH_SHORT).show());
        new Thread(() -> {
            long end = android.os.SystemClock.elapsedRealtime() + LocalFallback.NETWORK_WAIT_MS;
            while (android.os.SystemClock.elapsedRealtime() < end && managerBinder != null
                    && LocalFallbackHelper.place(this) == LocalFallback.Place.NO_NETWORK) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    return;
                }
            }
            waitedForNetwork = true;
            waitingForNetwork = false;
            ComputerManagerService.ComputerManagerBinder binder = managerBinder;
            if (binder != null) {
                binder.invalidateStateForComputer(details.uuid);
            }
        }, "LocalFallbackWait").start();
    }

    private void showFallback(LocalFallback.Step step, LocalFallback.Place place) {
        fallbackShown = true;
        if (managerBinder != null) {
            managerBinder.stopPolling();
            unbindService(serviceConnection);
            managerBinder = null;
        }
        if (isFinishing()) {
            return;
        }
        String reason;
        switch (place) {
            case NO_NETWORK: reason = getString(R.string.local_fallback_reason_no_network); break;
            case UNREADABLE: reason = LocalFallbackHelper.unreadableReason(this); break;
            default: reason = getString(R.string.local_fallback_reason_away); break;
        }
        String host = computer != null && computer.name != null ? computer.name : getString(R.string.local_fallback_host);
        final Intent again = new Intent(getIntent());
        Runnable retry = () -> {
            started = true; // the next one tells Cocoon
            finish();
            startActivity(again);
        };
        if (step == LocalFallback.Step.NOT_INSTALLED) {
            LocalFallbackHelper.showNotInstalled(this, host, fallbackGame, reason, retry, this::finish);
            return;
        }
        LocalFallbackHelper.showNotice(this, fallbackEmulator, fallbackId, fallbackGame, host, reason,
                step == LocalFallback.Step.FALL_BACK, retry, this::finish);
    }

    protected boolean validateHostInput(String hostUUID, String hostName) {
        // Validate PC UUID/Name
        if (hostUUID == null && hostName == null) {
            Dialog.displayDialog(ShortcutTrampoline.this,
                    getResources().getString(R.string.conn_error_title),
                    getResources().getString(R.string.scut_invalid_uuid),
                    true);
            return false;
        }

        if (hostUUID != null && !hostUUID.isEmpty()) {
            try {
                UUID.fromString(hostUUID);
            } catch (IllegalArgumentException ex) {
                Dialog.displayDialog(ShortcutTrampoline.this,
                        getResources().getString(R.string.conn_error_title),
                        getResources().getString(R.string.scut_invalid_uuid),
                        true);
                return false;
            }
        } else {
            // UUID is null, so fallback to Name
            if (hostName == null || hostName.isEmpty()) {
                Dialog.displayDialog(ShortcutTrampoline.this,
                        getResources().getString(R.string.conn_error_title),
                        getResources().getString(R.string.scut_invalid_uuid),
                        true);
                return false;
            }
        }

        return true;
    }


    protected boolean validateAppInput(String appUUID, String appIDStr, String appName) {
        if (appUUID == null && appIDStr == null && appName == null) {
            // We're just going to the AppView
            return false;
        }

        if (appUUID != null && !appUUID.isEmpty()) {
            try {
                UUID.fromString(appUUID);
            } catch (IllegalArgumentException ex) {
                Dialog.displayDialog(ShortcutTrampoline.this,
                        getResources().getString(R.string.conn_error_title),
                        getResources().getString(R.string.scut_invalid_app_id),
                        true);
                return false;
            }
        } else {
            // Validate App ID (if provided)
            if (appIDStr != null && !appIDStr.isEmpty()) {
                try {
                    Integer.parseInt(appIDStr);
                } catch (NumberFormatException ex) {
                    Dialog.displayDialog(ShortcutTrampoline.this,
                            getResources().getString(R.string.conn_error_title),
                            getResources().getString(R.string.scut_invalid_app_id),
                            true);
                    return false;
                }
            }
        }

        return true;
    }

    private Map<String, String> parseArtFileData(Uri fileUri) {
        if (fileUri == null) {
            return null;
        }

        Map<String, String> artData = new HashMap<>();

        try (InputStream inputStream = getContentResolver().openInputStream(fileUri);
             BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.startsWith("#") || line.isEmpty()) {
                    continue; // Skip comments and empty lines
                }

                if (!line.startsWith("[")) {
                    throw new IOException("Invalid .art file format");
                }

                int separatorIndex = line.indexOf(' ');
                if (separatorIndex > 0 && separatorIndex < line.length() - 1) {
                    String key = line.substring(0, separatorIndex).trim();
                    String value = line.substring(separatorIndex + 1).trim();
                    if (key.endsWith("]")) {
                        key = key.substring(1, key.length() - 1);
                        artData.put(key, value);
                    } else {
                        throw new IOException("Invalid .art file format");
                    }
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "Error reading .art file", e);
            Dialog.displayDialog(ShortcutTrampoline.this,
                    getResources().getString(R.string.conn_error_title),
                    "Error reading .art file: " + e.getMessage(),
                    true);
        }
        return artData;
    }

    // A stream started from a shortcut shows the launch screen instead of the connection dialogs, without a transition.
    private static Intent quiet(Intent start) {
        return start.putExtra(Game.EXTRA_QUIET_LAUNCH, true).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
    }

    // This game's stream runs in the background: back to it without asking the host. The local fallback (for a host out
    // of reach) and an external display (its own start intent) still poll.
    private boolean returnToLiveStream() {
        StreamRegistry.Stream live = StreamRegistry.live();
        if (app == null || fallbackOn || prefConfig.enableFullExDisplay || live == null
                || !live.shows(uuidString, app.getAppUUID(), app.getAppId())) {
            return false;
        }
        LimeLog.info("Shortcut: its stream is running, back to it");
        started = true;
        finish();
        startActivity(quiet(new Intent(this, Game.class).putExtra(Game.EXTRA_RETURN_TO_STREAM, true)));
        overridePendingTransition(0, 0);
        return true;
    }

    // The stream of another game (connected, connecting or suspended); null without one. On an external display Game
    // ends it itself (onNewIntent), as before.
    private StreamRegistry.Stream otherStream() {
        StreamRegistry.Stream stream = StreamRegistry.current();
        return stream == null || prefConfig.enableFullExDisplay
                || stream.shows(uuidString, app.getAppUUID(), app.getAppId()) ? null : stream;
    }

    // Starts the game; the stream takes over the black launch screen in place. Another game's stream ends first, under
    // it: neither the launcher nor the old picture shows in between.
    void startGame(GameSwitch.Step step, Intent start) {
        StreamRegistry.Stream other = step == GameSwitch.Step.END_STREAM_FIRST ? otherStream() : null;
        if (other == null) {
            startNow(start);
            return;
        }
        LimeLog.info("Shortcut: ending the other game's stream first");
        other.disconnect();
        startOnceEnded(start, SystemClock.uptimeMillis() + STREAM_END_MS);
    }

    private void startOnceEnded(Intent start, long deadline) {
        if (isFinishing()) {
            return; // left meanwhile
        }
        if (StreamRegistry.current() == null || SystemClock.uptimeMillis() >= deadline) {
            startNow(start);
        } else {
            new Handler(Looper.getMainLooper()).postDelayed(() -> startOnceEnded(start, deadline), 30);
        }
    }

    private void startNow(Intent start) {
        started = true;
        intentStack.add(start);
        finish();
        startActivities(intentStack.toArray(new Intent[]{}));
        overridePendingTransition(0, 0);
    }

    // Back to where the game was picked. A Cocoon that left the stream alone finds it as it was, not in front.
    void cancelled() {
        StreamRegistry.Stream stream = StreamRegistry.current();
        int streamTask = stream != null ? stream.taskId() : -1;
        if (GameSwitch.goesBehind(Cocoon.kept(getIntent()) != null, streamTask, getTaskId())) {
            moveTaskToBack(true);
        }
        finish();
    }

    // Cocoon tracks the picked game since it launched it: it hears when that game didn't start after all.
    private void tellCocoonKept() {
        PendingIntent kept = Cocoon.kept(getIntent());
        if (kept == null) {
            return;
        }
        try {
            kept.send();
        } catch (PendingIntent.CanceledException e) {
            LimeLog.info("Cocoon launched something else meanwhile");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing() && !started) {
            tellCocoonKept();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefConfig = PreferenceConfiguration.readPreferences(this);

        UiHelper.notifyNewRootView(this);
        ComputerDetails _computer = null;

        Intent intent = getIntent();
        String action = intent.getAction();
        Uri dataUri = intent.getData();

        String hostUUID = null;
        String hostName = null;
        String appName = null;
        String appUUID = null;
        String appIDStr = null;
        String steamAppId = null;

        if (Intent.ACTION_VIEW.equals(action) && dataUri != null) {
            Map<String, String> artData = parseArtFileData(dataUri);

            if (artData != null) {
                hostUUID = artData.get(ShortcutHelper.KEY_HOST_UUID);
                hostName = artData.get(ShortcutHelper.KEY_HOST_NAME);
                appName = artData.get(ShortcutHelper.KEY_APP_NAME);
                appUUID = artData.get(ShortcutHelper.KEY_APP_UUID);
                appIDStr = artData.get(ShortcutHelper.KEY_APP_ID);
                steamAppId = artData.get(KEY_STEAM_APP_ID);
            }
        }

        {
            // PC arguments, both are optional, but at least one must be provided
            if (hostUUID == null) {
                hostUUID = getIntent().getStringExtra(AppView.UUID_EXTRA);
            }
            if (hostName == null) {
                hostName = getIntent().getStringExtra(AppView.NAME_EXTRA);
            }

            // App arguments, all optional, but one must be provided in order to start an app
            if (appUUID == null) {
                appUUID = getIntent().getStringExtra(Game.EXTRA_APP_UUID);
            }
            if (appIDStr == null) {
                appIDStr = getIntent().getStringExtra(Game.EXTRA_APP_ID);
            }
            if (appName == null) {
                appName = getIntent().getStringExtra(Game.EXTRA_APP_NAME);
            }
        }

        if (!validateHostInput(hostUUID, hostName)) {
            // Invalid input, so just return
//            finish();
            return;
        }

        if (hostUUID == null || hostUUID.isEmpty()) {
            // Use hostName to find the corresponding UUID
            ComputerDatabaseManager dbManager = new ComputerDatabaseManager(this);
            _computer = dbManager.getComputerByName(hostName);
            dbManager.close();

            if (_computer == null) {
                Dialog.displayDialog(ShortcutTrampoline.this,
                        getResources().getString(R.string.conn_error_title),
                        getResources().getString(R.string.scut_pc_not_found),
                        true);
//                    finish();
                return;
            }

            hostUUID = _computer.uuid;
        }

        uuidString = hostUUID;

        // Set the AppView UUID intent
        setIntent(new Intent(getIntent()).putExtra(AppView.UUID_EXTRA, uuidString));

        if (validateAppInput(appUUID, appIDStr, appName)) {
            // If app data came from .art file or was determined by appNameString from extras
            if (appUUID != null && !appUUID.isEmpty()) {
                app = new NvApp(appName, // appName can be null if only UUID is provided
                        appUUID,
                        -1, // App ID is not strictly needed if UUID is present
                        getIntent().getBooleanExtra(Game.EXTRA_APP_HDR, false)); // HDR info still from intent
            } else if (appIDStr != null && !appIDStr.isEmpty()) {
                int appID = Integer.parseInt(appIDStr);
                app = new NvApp(appName, // appName can be null if only App ID is provided
                        null,
                        appID,
                        getIntent().getBooleanExtra(Game.EXTRA_APP_HDR, false)); // HDR info still from intent
            } else if (appName != null && !appName.isEmpty()) {
                // Use appNameString (from .art file or intent extra) to find the corresponding AppId and AppUUID
                try {
                    int appID = -1;
                    String appUuidFromFile = null;
                    String rawAppList = CacheHelper.readInputStreamToString(CacheHelper.openCacheFileForInput(getCacheDir(), "applist", uuidString));

                    if (rawAppList.isEmpty()) {
                        Dialog.displayDialog(ShortcutTrampoline.this,
                                getResources().getString(R.string.conn_error_title),
                                getResources().getString(R.string.scut_invalid_app_id) + " (applist cache empty or unreadable)",
                                true);
//                    finish();
                        return;
                    }
                    List<NvApp> applist = NvHTTP.getAppListByReader(new StringReader(rawAppList));

                    for (NvApp _app : applist) {
                        if (_app.getAppName().equalsIgnoreCase(appName)) {
                            appID = _app.getAppId();
                            appUuidFromFile = _app.getAppUUID();
                            break;
                        }
                    }
                    if (appID < 0 && appUuidFromFile == null) { // Need at least one
                        Dialog.displayDialog(ShortcutTrampoline.this,
                                getResources().getString(R.string.conn_error_title),
                                getResources().getString(R.string.scut_invalid_app_id) + " (app not found in cache)",
                                true);
//                    finish();
                        return;
                    }
                    // Update intent with found app ID and UUID if they weren't originally there
                    Intent currentIntent = getIntent();
                    if (currentIntent.getStringExtra(Game.EXTRA_APP_ID) == null && appID != -1) {
                        currentIntent.putExtra(Game.EXTRA_APP_ID, String.valueOf(appID));
                    }
                    if (currentIntent.getStringExtra(Game.EXTRA_APP_UUID) == null && appUuidFromFile != null) {
                        currentIntent.putExtra(Game.EXTRA_APP_UUID, appUuidFromFile);
                    }
                    app = new NvApp(
                            appName,
                            appUuidFromFile,
                            appID,
                            getIntent().getBooleanExtra(Game.EXTRA_APP_HDR, false));
                } catch (IOException | XmlPullParserException e) {
                    Log.e(TAG, "Error processing app list from cache", e);
                    Dialog.displayDialog(ShortcutTrampoline.this,
                            getResources().getString(R.string.conn_error_title),
                            getResources().getString(R.string.scut_invalid_app_id) + " (error parsing applist cache)",
                            true);
//                finish();
                    return;
                }
            }
        }

        fallbackOn = app != null && LocalFallbackHelper.isOn(this);
        if (fallbackOn) {
            LocalEmulator emulator = LocalFallbackHelper.chosen(this);
            fallbackId = emulator == null ? null
                    : LocalFallback.localId(steamAppId, LocalFallbackHelper.chosenGames(this));
            fallbackEmulator = fallbackId != null ? emulator : null;
            fallbackGame = appName != null && !appName.isEmpty() ? appName
                    : steamAppId != null ? steamAppId : getString(R.string.local_fallback_this_game);
        }

        if (returnToLiveStream()) {
            return;
        }
        if (app != null) {
            launchScreen = new LaunchScreen(this);
        }
        DecoderChoice.warmUp();

        // Bind to the computer manager service
        bindService(new Intent(this, ComputerManagerService.class), serviceConnection,
                Service.BIND_AUTO_CREATE);

        // No "Establishing connection" box: black (LaunchTheme) until the stream's own launch screen takes over.
        // Errors still come as dialogs.
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // Finishing: Game is coming, keep what shows until it has drawn
        if (launchScreen != null && !isFinishing()) {
            launchScreen.onFocus(hasFocus);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();

        if (blockingLoadSpinner != null) {
            blockingLoadSpinner.dismiss();
            blockingLoadSpinner = null;
        }

        Dialog.closeDialogs();

        if (managerBinder != null) {
            managerBinder.stopPolling();
            unbindService(serviceConnection);
            managerBinder = null;
        }

        finish();
    }
}
