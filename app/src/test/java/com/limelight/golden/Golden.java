package com.limelight.golden;

import static org.junit.Assert.assertEquals;

import android.os.Bundle;
import android.os.IBinder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.TreeSet;

/**
 * Golden outputs: what Athena sends to Retroid Tools, rendered as text and compared with src/test/resources/golden.
 * GOLDEN_UPDATE=1 in the environment rewrites the files (review the diff: it is the wire changing).
 */
public final class Golden {
    private Golden() {}

    /** A Bundle as sorted keys with typed values: strings quoted, longs with L, floats with f, binders as such. */
    public static String render(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Bundle) {
            Bundle bundle = (Bundle) value;
            StringBuilder out = new StringBuilder("{");
            for (String key : new TreeSet<>(bundle.keySet())) {
                if (out.length() > 1) {
                    out.append(", ");
                }
                out.append(key).append('=').append(render(bundle.get(key)));
            }
            return out.append('}').toString();
        }
        if (value instanceof List) {
            StringBuilder out = new StringBuilder("[");
            for (Object item : (List<?>) value) {
                if (out.length() > 1) {
                    out.append(", ");
                }
                out.append(render(item));
            }
            return out.append(']').toString();
        }
        if (value instanceof String) {
            return '"' + (String) value + '"';
        }
        if (value instanceof Long) {
            return value + "L";
        }
        if (value instanceof Float) {
            return value + "f";
        }
        if (value instanceof IBinder) {
            return "<binder>";
        }
        return String.valueOf(value);
    }

    public static void check(String name, String actual) throws IOException {
        File file = new File("src/test/resources/golden/" + name + ".txt");
        if ("1".equals(System.getenv("GOLDEN_UPDATE"))) {
            file.getParentFile().mkdirs();
            Files.write(file.toPath(), actual.getBytes(StandardCharsets.UTF_8));
        }
        assertEquals(name, new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8), actual);
    }
}
