package com.limelight.utils;

// Whether a launch names the stream that already runs. Shortcuts (.art) carry an app UUID and no id (-1),
// the app grid both, so UUIDs decide when both have one; ids only when both are real.
public final class StreamIdentity {
    private StreamIdentity() {
    }

    public static boolean same(String nextPc, String currentPc, String nextApp, String currentApp,
                               int nextId, int currentId) {
        if (nextPc == null) {
            // Carries no stream (Athena's own return intents)
            return true;
        }
        if (!nextPc.equalsIgnoreCase(currentPc)) {
            return false;
        }
        if (!isEmpty(nextApp) && !isEmpty(currentApp)) {
            return nextApp.equalsIgnoreCase(currentApp);
        }
        return isRealId(nextId) && nextId == currentId;
    }

    private static boolean isRealId(int id) {
        return id != 0 && id != -1;
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }
}
