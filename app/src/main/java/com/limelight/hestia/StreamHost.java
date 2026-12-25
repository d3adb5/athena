package com.limelight.hestia;

import static com.limelight.Game.EXTRA_HESTIA_KNOWN;
import static com.limelight.Game.EXTRA_PC_UUID;

import android.view.Gravity;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.BuildConfig;
import com.limelight.Game;
import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.nvstream.StreamConfiguration;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.preferences.PreferenceConfiguration;

/** What Game asks of a Hermes or Ares host beyond GameStream: a prepared session, and how it serves the stream. */
public final class StreamHost {
    /** On the main thread, with the notice to show or null; without {@code starts} the notice says why no stream can. */
    public interface Prepared {
        void run(String notice, boolean starts);
    }

    /** The host speaks another major version of the stream protocol; the message says which side to update. */
    private static final class Incompatible extends Exception {
        Incompatible(String message) {
            super(message);
        }
    }

    private final Game game;
    private final NvHTTP httpConn;
    private final AresHost aresHost;
    private final StreamConfiguration streamConfig;
    private final PreferenceConfiguration prefConfig;
    private final MediaCodecDecoderRenderer decoderRenderer;
    private final ViewParent rootView;
    private final int appId;
    // Session parameters for the prepare request
    private int hestiaPrepareWidth, hestiaPrepareHeight, hestiaPrepareFps, hestiaPrepareRefreshRate;
    private int hestiaPrepareBitrate;
    private boolean hestiaPrepareHdr;

    /** @param httpConn null when the launch carried no certificate: nothing is asked then */
    public StreamHost(Game game, NvHTTP httpConn, AresHost aresHost, StreamConfiguration streamConfig,
            PreferenceConfiguration prefConfig, MediaCodecDecoderRenderer decoderRenderer, ViewParent rootView,
            int appId) {
        this.game = game;
        this.httpConn = httpConn;
        this.aresHost = aresHost;
        this.streamConfig = streamConfig;
        this.prefConfig = prefConfig;
        this.decoderRenderer = decoderRenderer;
        this.rootView = rootView;
        this.appId = appId;
    }

    public void setSession(int width, int height, int fps, int refreshRate, int bitrateKbps, boolean hdr) {
        hestiaPrepareWidth = width;
        hestiaPrepareHeight = height;
        hestiaPrepareFps = fps;
        hestiaPrepareRefreshRate = refreshRate;
        hestiaPrepareBitrate = bitrateKbps;
        hestiaPrepareHdr = hdr;
    }

    /** Whether {@link #prepare} has anything to ask: with no isolated session, only a known host's protocol. */
    public boolean asks(boolean isolated) {
        return httpConn != null && (isolated || aresHost.isFamily());
    }

    /** Checks the host's protocol and, for an isolated session, prepares it, off the main thread; needs httpConn. */
    public void prepare(boolean isolated, Prepared prepared) {
        final boolean hestiaKnown = game.getIntent().getBooleanExtra(EXTRA_HESTIA_KNOWN, false);
        new Thread(() -> {
            String notice = null;
            boolean starts = true;
            try {
                if (isolated) {
                    notice = prepareHestiaSession(hestiaPrepareWidth, hestiaPrepareHeight, hestiaPrepareFps,
                            hestiaPrepareBitrate, hestiaPrepareHdr, hestiaPrepareRefreshRate);
                } else {
                    checkStream(aresHost.streamCheck(httpConn));
                }
            } catch (Incompatible e) {
                LimeLog.warning(e.getMessage());
                notice = e.getMessage();
                starts = false;
            } catch (java.io.IOException e) {
                LimeLog.info("Hestia API unavailable; using GameStream launch: "
                        + e.getClass().getSimpleName());
                if (hestiaKnown) {
                    notice = game.getString(R.string.hestia_prepare_unreachable);
                }
            }
            final String finalNotice = notice;
            final boolean finalStarts = starts;
            game.runOnUiThread(() -> prepared.run(finalNotice, finalStarts));
        }, "HestiaSessionPrepare").start();
    }

    private void checkStream(HestiaCapabilities caps) throws Incompatible {
        if (caps != null && caps.streamMatch() != StreamProtocol.Match.COMPATIBLE) {
            throw new Incompatible(HestiaStatusUi.streamIncompatible(game, caps.getStreamProtocol()));
        }
    }

    /**
     * Send Hestia session hints for this launch. Returns a user-facing notice
     * (success or the reason the hints were not applied), or null when the
     * host is simply not Hermes. Runs off the UI thread.
     */
    private String prepareHestiaSession(int width, int height, int fps, int bitrateKbps,
            boolean hdr, int refreshRate) throws java.io.IOException, Incompatible {
        HestiaCapabilities caps = aresHost.capabilities(httpConn);
        AresHost.remember(game, game.getIntent().getStringExtra(EXTRA_PC_UUID), caps.isHermes());
        checkStream(caps);
        if (caps.isIncompatibleHermes()) {
            LimeLog.warning("Hermes protocol is incompatible; using GameStream launch");
            return game.getString(R.string.hestia_prepare_incompatible);
        }
        if (!caps.isSupported()) {
            // Ordinary Moonlight/Sunshine/Apollo host: nothing to say.
            return null;
        }
        if (!caps.hasVirtualDisplay()) {
            return game.getString(R.string.hestia_prepare_no_virtual_display);
        }

        HestiaPermissions permissions = httpConn.getHestiaPermissions();
        if (permissions == null) {
            return game.getString(R.string.hestia_prepare_failed,
                    game.getString(R.string.hestia_detail_permissions_unreadable));
        }
        if (!permissions.canLaunchApps()) {
            LimeLog.warning("Hestia client lacks launch permission; using GameStream launch");
            return game.getString(R.string.hestia_prepare_no_launch);
        }

        int scale = prefConfig.resolutionScaleFactor;
        switch (HestiaSessionRequest.check(width, height, fps, bitrateKbps, scale,
                refreshRate, BuildConfig.VERSION_NAME)) {
            case FPS_UNSUPPORTED:
                return game.getString(R.string.hestia_prepare_fps_unsupported, fps,
                        HestiaStatusUi.formatFps(caps.getSupportedFps()));
            case OUT_OF_RANGE:
                return game.getString(R.string.hestia_prepare_out_of_range, width, height, scale);
            case INVALID:
                return game.getString(R.string.hestia_prepare_failed,
                        game.getString(R.string.hestia_detail_invalid_settings));
            case NONE:
            default:
                break;
        }

        HestiaSessionRequest payload = HestiaSessionRequest.create(width, height, fps,
                bitrateKbps, scale, hdr, true, appId, refreshRate, BuildConfig.VERSION_NAME);
        HestiaApiResponse response = httpConn.prepareHestiaSession(payload);
        if (!response.isOk()) {
            LimeLog.warning("Hestia v1 preparation rejected: " + response.describeError());
            return game.getString(R.string.hestia_prepare_failed, response.describeError());
        }
        LimeLog.info("Hestia v1 virtual display session prepared");
        return prefConfig.showAresSessionInfo ? game.getString(R.string.hestia_prepare_ok, width, height, fps) : null;
    }

    /**
     * Say for a few seconds how Hermes serves this stream: what it captures,
     * the stream's size, rate and codec, the encoder and GPU, and the network
     * latency, so the user sees it is working as intended. Hosts that do not
     * report it, and a stream that has already ended, show nothing. With the
     * session info setting off, only a failure shows.
     */
    public void showHestiaStreamInfo() {
        if (httpConn == null || streamConfig == null) {
            return;
        }
        final NvHTTP http = httpConn;
        final StreamConfiguration config = streamConfig;
        new Thread(() -> {
            HestiaStreamInfo info;
            try {
                info = aresHost.streamInfo(http);
            } catch (Exception e) {
                LimeLog.info("Hermes stream info unavailable: " + e.getMessage());
                return;
            }
            if (info == null) {
                return;
            }

            String message;
            if (!info.isOk()) {
                message = game.getString(R.string.hestia_stream_info_failed, info.getFailure());
            } else if (!prefConfig.showAresSessionInfo) {
                return;
            } else {
                String codec;
                int format = decoderRenderer != null ? decoderRenderer.getActiveVideoFormat() : 0;
                if ((format & MoonBridge.VIDEO_FORMAT_MASK_AV1) != 0) {
                    codec = "AV1";
                } else if ((format & MoonBridge.VIDEO_FORMAT_MASK_H265) != 0) {
                    codec = "HEVC";
                } else {
                    codec = "H.264";
                }
                if ((format & MoonBridge.VIDEO_FORMAT_MASK_10BIT) != 0) {
                    codec += " HDR";
                }
                // The estimate needs a few round trips; a second in it has them.
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    return;
                }
                long rtt = MoonBridge.getEstimatedRttInfo();
                String latency = rtt != -1 ? game.getString(R.string.hestia_stream_info_latency, (int) (rtt >> 32)) : "";
                // Hermes names no GPU for a software encoder, or where it cannot tell.
                String encoder = HestiaStreamInfo.encoderName(info.getEncoder());
                String gpu = HestiaStreamInfo.gpuName(info.getGpu());
                if (!gpu.isEmpty()) {
                    encoder = game.getString(R.string.hestia_stream_info_gpu, encoder, gpu);
                }
                message = game.getString(R.string.hestia_stream_info,
                        HestiaStreamInfo.sentenceCase(info.getCapture()),
                        config.getWidth(), config.getHeight(), config.getLaunchRefreshRate(), codec,
                        encoder) + latency;
            }
            final String text = message;
            game.runOnUiThread(() -> {
                if (game.connected) {
                    showStreamInfoOverlay(text);
                }
            });
        }, "HestiaStreamInfo").start();
    }

    /**
     * A toast would cut the message to two lines on Android 12 and later, so
     * show every line in a box of its own over the top of the stream. It takes
     * no touches, so input goes on reaching the stream beneath it.
     */
    private void showStreamInfoOverlay(String text) {
        if (game.sessionNotice(text)) {
            return;
        }
        if (!(rootView instanceof FrameLayout)) {
            Toast.makeText(game, text, Toast.LENGTH_LONG).show();
            return;
        }
        // Unlike the notice, the box would lie under the launch screen
        game.onceLaunchScreenLifted(() -> showStreamInfoBox((FrameLayout) rootView, text));
    }

    private void showStreamInfoBox(FrameLayout root, String text) {
        final float density = game.getResources().getDisplayMetrics().density;
        final TextView view = new TextView(game);
        view.setText(text);
        view.setTextColor(0xFFFFFFFF);
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        view.setGravity(Gravity.CENTER);
        view.setLineSpacing(0, 1.15f);
        int padH = (int) (16 * density);
        int padV = (int) (10 * density);
        view.setPadding(padH, padV, padH, padV);
        android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
        background.setColor(0xCC000000);
        background.setCornerRadius(12 * density);
        view.setBackground(background);
        view.setClickable(false);
        view.setFocusable(false);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        params.topMargin = (int) (16 * density);
        root.addView(view, params);
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(200).start();
        view.postDelayed(() -> view.animate().alpha(0f).setDuration(400)
                .withEndAction(() -> root.removeView(view)).start(), 4000);
    }
}
