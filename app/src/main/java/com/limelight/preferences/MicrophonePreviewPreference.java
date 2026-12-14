package com.limelight.preferences;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.View;
import android.widget.ProgressBar;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

import com.limelight.R;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;

public class MicrophonePreviewPreference extends Preference {
    /** Told when its row comes on screen and when it leaves (RecyclerView attaches only the rows it shows). */
    public interface ShownListener {
        void onShown(boolean shown);
    }

    private int levelPercent;
    private boolean signalDetected;
    private ShownListener shownListener;
    // Rows bound to it, and those attached now: a row rebound as it changes may overlap the old one for a while
    private final Set<View> watched = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<View> attached = new HashSet<>();
    private final View.OnAttachStateChangeListener rowWatcher = new View.OnAttachStateChangeListener() {
        @Override
        public void onViewAttachedToWindow(View row) {
            changeAttached(row, true);
        }

        @Override
        public void onViewDetachedFromWindow(View row) {
            changeAttached(row, false);
        }
    };

    public MicrophonePreviewPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public MicrophonePreviewPreference(Context context) {
        super(context);
        init();
    }

    private void init() {
        setSelectable(false);
        setWidgetLayoutResource(R.layout.preference_microphone_preview_widget);
        setSummary(R.string.microphone_preview_inactive);
    }

    public void updatePreviewState(String status, double level, boolean detected) {
        levelPercent = Math.max(0, Math.min(100, (int) Math.round(level * 100.0)));
        signalDetected = detected;
        setSummary(status + "\n" + getContext().getString(
                detected ? R.string.microphone_preview_signal_detected :
                        R.string.microphone_preview_signal_missing));
        notifyChanged();
    }

    public void setShownListener(ShownListener listener) {
        shownListener = listener;
    }

    /** Whether its row is on screen. */
    public boolean isOnScreen() {
        return !attached.isEmpty();
    }

    private void changeAttached(View row, boolean on) {
        boolean was = isOnScreen();
        if (on) {
            attached.add(row);
        } else {
            attached.remove(row);
        }
        if (was != isOnScreen() && shownListener != null) {
            shownListener.onShown(isOnScreen());
        }
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        View row = holder.itemView;
        if (watched.add(row)) {
            row.addOnAttachStateChangeListener(rowWatcher);
            if (row.isAttachedToWindow()) {
                changeAttached(row, true);
            }
        }

        ProgressBar previewBar = (ProgressBar) holder.findViewById(R.id.microphone_preview_bar);
        if (previewBar != null) {
            previewBar.setProgress(levelPercent);
            previewBar.setProgressTintList(ColorStateList.valueOf(Color.parseColor(
                    signalDetected ? "#45c486" : "#5f6f86")));
        }
    }
}
