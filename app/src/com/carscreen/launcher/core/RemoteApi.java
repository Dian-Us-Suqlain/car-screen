package com.carscreen.launcher.core;

import java.util.regex.Pattern;

/**
 * The phone remote's routes.
 *
 * <ul>
 *   <li>Open: {@code GET /api/hello}, {@code POST /api/pair/start?phone=},
 *       {@code POST /api/pair/finish?phone=&proof=}.</li>
 *   <li>Paired reads, with {@code ?t=<read token>}: {@code /api/state}, {@code /api/events} (Server-Sent
 *       Events), {@code /api/art}, {@code /api/icon?id=}.</li>
 *   <li>Paired commands: {@code POST /api/cmd}, header {@code X-Phone: <phoneId>}, body = a signed
 *       {@link CommandCodec} wire string.</li>
 * </ul>
 * Anything else goes to the fallback handler (the app's static files).
 */
public final class RemoteApi implements Http.Handler {

    /** Pictures the car serves; null when there's nothing to show. */
    public interface Images {
        /** Current album art as JPEG. */
        byte[] art();

        /** An app's icon as PNG, by launcher id ("maps", "spotify", a package, or "pkg/cls"). */
        byte[] icon(String id);
    }

    /** Runs a verified command on the car. */
    public interface Commands {
        /** True when done, false when the car can't right now, null when the action is unknown. */
        Boolean run(String phoneId, String action, String arg);
    }

    /** App ids: launcher tile ids, packages and "pkg/cls" component names. Nothing that needs escaping. */
    private static final Pattern ICON_ID = Pattern.compile("[A-Za-z0-9_.$/]{1,200}");

    private final EventHub hub;
    private final PhoneRegistry phones;
    private final Images images;
    private final Commands commands;
    private final String carName;
    private final String version;
    private final Http.Handler fallback;
    private volatile Runnable refresher;

    public RemoteApi(EventHub hub, PhoneRegistry phones, Images images, Commands commands,
                     String carName, String version, Http.Handler fallback) {
        this.hub = hub;
        this.phones = phones;
        this.images = images;
        this.commands = commands;
        this.carName = carName;
        this.version = version;
        this.fallback = fallback;
        final PhoneRegistry reg = phones;
        hub.setGate(new EventHub.Gate() {
            public boolean allowed(String token) {
                return reg.canRead(token); // a forgotten phone stops hearing the car
            }
        });
    }

    /** Run before answering /api/state, so a phone that isn't streaming yet gets the state as it is now. */
    public void setRefresher(Runnable r) {
        refresher = r;
    }

    public Router.Response handle(Http.Request r) {
        switch (r.path) {
            case "/api/hello":
                if (!isGet(r)) {
                    return method();
                }
                return Router.json(200, new JsonObj().put("ok", true).put("name", carName)
                        .put("screenId", phones.screenId()).put("version", version)
                        .put("pairing", phones.pairingOpen()).toString());
            case "/api/pair/start":
                if (!r.method.equals("POST")) {
                    return method();
                }
                switch (phones.startPairing(r.param("phone"))) {
                    case SHOWN:
                        return ok();
                    case BUSY:
                        return error(409, "busy");
                    case WAIT:
                        return Router.json(429, new JsonObj().put("ok", false).put("error", "wait")
                                .put("retryAfter", (phones.waitMs() + 999) / 1000).toString());
                    default:
                        return error(400, "bad_phone");
                }
            case "/api/pair/finish":
                if (!r.method.equals("POST")) {
                    return method();
                }
                PhoneRegistry.Result paired = phones.finishPairing(r.param("phone"), r.param("proof"));
                hub.recheck(); // pairing a fifth phone forgets the oldest
                return pairResult(paired);
            case "/api/cmd":
                return command(r);
            case "/api/state":
            case "/api/events":
            case "/api/art":
            case "/api/icon":
                return read(r);
            default:
                return fallback != null ? fallback.handle(r) : error(404, "not_found");
        }
    }

    private Router.Response read(Http.Request r) {
        if (!isGet(r)) {
            return method();
        }
        if (!phones.canRead(r.param("t"))) {
            return error(401, "not_paired");
        }
        switch (r.path) {
            case "/api/state": {
                Runnable fresh = refresher;
                if (fresh != null) {
                    fresh.run();
                }
                String s = hub.snapshotJson();
                return s == null ? error(503, "starting") : Router.json(200, s);
            }
            case "/api/events":
                return Router.Response.events(hub, r.param("t"));
            case "/api/art":
                return image(images.art(), "image/jpeg");
            default: {
                String id = r.param("id");
                if (id == null || !ICON_ID.matcher(id).matches()) {
                    return error(400, "bad_value");
                }
                return image(images.icon(id), "image/png");
            }
        }
    }

    private Router.Response command(Http.Request r) {
        if (!r.method.equals("POST")) {
            return method();
        }
        String phoneId = r.header("X-Phone");
        CommandCodec.Command c = phones.verifyCommand(phoneId, r.body.trim());
        if (c == null) {
            return error(401, "bad_signature");
        }
        if (c.action.equals("forget")) {
            phones.forget(phoneId);
            hub.recheck();
            return ok();
        }
        Boolean done;
        try {
            done = commands.run(phoneId, c.action, c.arg);
        } catch (RuntimeException e) {
            done = Boolean.FALSE;
        }
        if (done == null) {
            return error(400, "unknown_action");
        }
        return done ? ok() : error(200, "unavailable");
    }

    private static Router.Response pairResult(PhoneRegistry.Result res) {
        switch (res) {
            case PAIRED: return ok();
            case WRONG_CODE: return error(401, "wrong_code");
            case LOCKED: return error(429, "locked");
            case EXPIRED: return error(410, "expired");
            case NO_PAIRING: return error(409, "no_pairing");
            default: return error(400, "bad_request");
        }
    }

    private static boolean isGet(Http.Request r) {
        return r.method.equals("GET") || r.method.equals("HEAD");
    }

    private static Router.Response ok() {
        return Router.json(200, "{\"ok\":true}");
    }

    private static Router.Response method() {
        return error(405, "method");
    }

    private static Router.Response error(int code, String what) {
        return Router.json(code, "{\"ok\":false,\"error\":" + Router.jsonString(what) + "}");
    }

    private static Router.Response image(byte[] bytes, String type) {
        if (bytes == null) {
            return error(404, "none");
        }
        return new Router.Response(200, type, bytes);
    }
}
