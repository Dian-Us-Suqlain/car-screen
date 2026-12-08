package com.carscreen.launcher.core;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * HTTP helpers shared by the phone remote's handlers: the response type, JSON output and query
 * parsing. The routes themselves are in {@link RemoteApi} and {@link StaticFiles}.
 */
public final class Router {

    public static final class Response {
        public final int code;
        public final String type;
        public final byte[] body;
        /** When set, the server keeps the connection open as a Server-Sent Events stream from this hub. */
        public final EventHub events;
        /** The stream's owner (the phone's read token), so a newer stream replaces it; or null. */
        public final String streamKey;
        /** Seconds the phone may cache this; 0 = never stored (everything that isn't a static file). */
        public final int maxAge;

        Response(int code, String type, byte[] body) {
            this(code, type, body, null, null, 0);
        }

        Response(int code, String type, byte[] body, int maxAge) {
            this(code, type, body, null, null, maxAge);
        }

        private Response(int code, String type, byte[] body, EventHub events, String streamKey, int maxAge) {
            this.code = code;
            this.type = type;
            this.body = body;
            this.events = events;
            this.streamKey = streamKey;
            this.maxAge = maxAge;
        }

        /** An event stream; the server answers 503 itself when the hub is full. */
        static Response events(EventHub hub) {
            return events(hub, null);
        }

        static Response events(EventHub hub, String key) {
            return new Response(200, "text/event-stream", new byte[0], hub, key, 0);
        }
    }

    private Router() {
    }

    public static Response badRequest() {
        return json(400, "{\"ok\":false,\"error\":\"bad_request\"}");
    }

    /** Quote a string for JSON output. */
    public static String jsonString(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
            }
        }
        return b.append('"').toString();
    }

    public static Response json(int code, String body) {
        return new Response(code, "application/json; charset=utf-8", body.getBytes(StandardCharsets.UTF_8));
    }

    static Map<String, String> parseQuery(String query) {
        Map<String, String> out = new HashMap<>();
        if (query == null || query.isEmpty()) {
            return out;
        }
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String k = eq >= 0 ? pair.substring(0, eq) : pair;
            String v = eq >= 0 ? pair.substring(eq + 1) : "";
            try {
                out.put(URLDecoder.decode(k, "UTF-8"), URLDecoder.decode(v, "UTF-8"));
            } catch (UnsupportedEncodingException | IllegalArgumentException ignored) {
                // Malformed escapes are dropped; the action then sees a missing value (400).
            }
        }
        return out;
    }
}
