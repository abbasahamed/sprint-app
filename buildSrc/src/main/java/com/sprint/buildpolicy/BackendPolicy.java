package com.sprint.buildpolicy;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.StringReader;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** Shared by the Gradle build and the app runtime. Validates format, not token authenticity. */
public final class BackendPolicy {
    private static final Pattern PUBLISHABLE = Pattern.compile("sb_publishable_[A-Za-z0-9_-]{16,}");
    private static final Pattern JWT = Pattern.compile("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");

    private BackendPolicy() {}

    public static void requireHosted(String mode, String approvedOrigin, String origin, String key) {
        if (!mode.equals("staging") && !mode.equals("production")) {
            throw new IllegalArgumentException("Invalid hosted backend mode");
        }
        if (!isExactHttpsOrigin(approvedOrigin) || !approvedOrigin.equals(origin)) {
            throw new IllegalArgumentException("Backend origin does not match the approved environment");
        }
        requireClientKey(key);
    }

    private static boolean isExactHttpsOrigin(String value) {
        try {
            URI uri = URI.create(value);
            String host = uri.getHost();
            return host != null && host.contains(".")
                && host.matches("[a-z0-9.-]+") && !host.endsWith(".")
                && value.equals("https://" + host);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    public static void requireClientKey(String key) {
        if (PUBLISHABLE.matcher(key).matches() || isAnonymousJwt(key)) return;
        throw new IllegalArgumentException("Backend requires a Supabase publishable key or anonymous JWT");
    }

    private static boolean isAnonymousJwt(String key) {
        if (key.length() > 8192 || !JWT.matcher(key).matches()) return false;
        String[] segments = key.split("\\.");
        try {
            // Signature validity remains the server's responsibility.
            return "HS256".equals(claim(segments[0], "alg"))
                && "anon".equals(claim(segments[1], "role"))
                && Base64.getUrlDecoder().decode(segments[2]).length == 32;
        } catch (Exception invalid) {
            return false;
        }
    }

    private static String claim(String encoded, String wanted) throws Exception {
        byte[] bytes = Base64.getUrlDecoder().decode(encoded);
        String json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setStrictness(Strictness.STRICT);
            Set<String> names = new HashSet<>();
            String value = null;
            reader.beginObject();
            while (reader.hasNext()) {
                String name = reader.nextName();
                if (!names.add(name)) throw new IllegalArgumentException("Duplicate JWT claim");
                if (name.equals(wanted)) {
                    if (reader.peek() != JsonToken.STRING) throw new IllegalArgumentException("Invalid JWT claim");
                    value = reader.nextString();
                } else {
                    reader.skipValue();
                }
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Trailing JWT data");
            return value;
        }
    }
}
