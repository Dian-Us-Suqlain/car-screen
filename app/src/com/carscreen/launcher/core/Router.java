package com.carscreen.launcher.core;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Maps HTTP requests from the iPhone remote to launcher actions.
 * Pure Java so it can be tested on the Mac; the Android side implements {@link Actions}.
 */
public final class Router {

    /** What the remote can ask the head unit to do. */
    public interface Actions {
        boolean launch(String target);

        boolean mediaKey(String key);

        boolean volume(String direction);

        String statusJson();
    }

    public static final class Response {
        public final int code;
        public final String type;
        public final byte[] body;

        Response(int code, String type, byte[] body) {
            this.code = code;
            this.type = type;
            this.body = body;
        }
    }

    public static final Set<String> TARGETS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "home", "maps", "youtube", "spotify", "btmusic", "carplay", "radio", "phone", "music",
            "settings", "apps", "stock")));
    public static final Set<String> KEYS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "playpause", "next", "prev")));
    public static final Set<String> VOLUMES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "up", "down")));

    private interface Op {
        boolean run(String value);
    }

    private Router() {
    }

    public static Response handle(String method, String target, final Actions actions, String html) {
        String path = target;
        String query = "";
        int q = target.indexOf('?');
        if (q >= 0) {
            path = target.substring(0, q);
            query = target.substring(q + 1);
        }
        Map<String, String> params = parseQuery(query);

        if (path.equals("/") || path.equals("/index.html")) {
            if (!method.equals("GET") && !method.equals("HEAD")) {
                return json(405, "{\"ok\":false,\"error\":\"method\"}");
            }
            return new Response(200, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
        }
        if (path.equals("/api/status")) {
            if (!method.equals("GET") && !method.equals("HEAD")) {
                return json(405, "{\"ok\":false,\"error\":\"method\"}");
            }
            return json(200, actions.statusJson());
        }
        if (path.equals("/api/launch")) {
            return action(method, params.get("t"), TARGETS, new Op() {
                public boolean run(String v) {
                    return actions.launch(v);
                }
            });
        }
        if (path.equals("/api/key")) {
            return action(method, params.get("k"), KEYS, new Op() {
                public boolean run(String v) {
                    return actions.mediaKey(v);
                }
            });
        }
        if (path.equals("/api/vol")) {
            return action(method, params.get("d"), VOLUMES, new Op() {
                public boolean run(String v) {
                    return actions.volume(v);
                }
            });
        }
        return json(404, "{\"ok\":false,\"error\":\"not_found\"}");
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

    private static Response action(String method, String value, Set<String> allowed, Op op) {
        if (!"POST".equals(method)) {
            return json(405, "{\"ok\":false,\"error\":\"method\"}");
        }
        if (value == null || !allowed.contains(value)) {
            return json(400, "{\"ok\":false,\"error\":\"bad_value\"}");
        }
        boolean ok;
        try {
            ok = op.run(value);
        } catch (RuntimeException e) {
            ok = false;
        }
        return json(200, ok ? "{\"ok\":true}" : "{\"ok\":false,\"error\":\"unavailable\"}");
    }

    private static Response json(int code, String body) {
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
