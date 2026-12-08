package com.carscreen.launcher.core;

import java.util.regex.Pattern;

/**
 * Turns a verified phone command (action + argument) into a call on the car. The argument is parsed
 * and checked here, so the car only ever sees sensible values. Pure Java: the launcher implements
 * {@link Car} with its pages and controls, the dev server with a fake car, and the tests with a
 * recorder.
 */
public final class RemoteActions {

    /** What the phone can ask the car to do. Each returns false when the car can't do it right now. */
    public interface Car {
        boolean play();

        boolean pause();

        boolean toggle();

        boolean next();

        boolean prev();

        boolean seek(long ms);

        /** Presses the playing app's own shuffle button. */
        boolean shuffle();

        /** Presses the playing app's own repeat button. */
        boolean repeat();

        /** Media volume in the unit's own steps (the volume section's 0..max). */
        boolean volume(int level);

        boolean mute(boolean on);

        boolean source(String id);

        boolean equaliser();

        /** "drive", "media" or "apps". */
        boolean page(String page);

        /** A fixed phase, or null to follow the sun. */
        boolean theme(ThemePhase phase);

        boolean night(boolean on);

        /** The launcher's level 10–100, or null for automatic. */
        boolean brightness(Integer percent);

        boolean screenOff(boolean off);

        /** An app by launcher key: a tile id ("maps"), a package, or "pkg/cls". */
        boolean launch(String key);

        boolean navigate(NavIntent.Target target);

        boolean home();
    }

    private static final Pattern SOURCE = Pattern.compile("[a-z0-9_]{1,32}");
    private static final Pattern APP_KEY = Pattern.compile("[A-Za-z0-9_.$/]{1,200}");
    private static final Pattern NUMBER = Pattern.compile("\\d{1,9}");

    private RemoteActions() {
    }

    /** True for every action {@link #run} understands. */
    public static boolean isKnown(String action) {
        switch (action == null ? "" : action) {
            case "play": case "pause": case "toggle": case "next": case "prev": case "seek": case "shuffle":
            case "repeat": case "vol": case "mute": case "source": case "eq": case "page": case "theme":
            case "night": case "bright": case "screen": case "launch": case "nav": case "home":
                return true;
            default:
                return false;
        }
    }

    /**
     * Runs one command. Returns true when done, false when the argument is wrong or the car can't
     * do it now, and null for an action it doesn't know (the server answers those differently).
     */
    public static Boolean run(Car car, String action, String arg) {
        if (!isKnown(action)) {
            return null;
        }
        String a = arg == null ? "" : arg;
        switch (action) {
            case "play":
                return car.play();
            case "pause":
                return car.pause();
            case "toggle":
                return car.toggle();
            case "next":
                return car.next();
            case "prev":
                return car.prev();
            case "seek":
                return NUMBER.matcher(a).matches() && car.seek(Long.parseLong(a));
            case "shuffle":
                return car.shuffle();
            case "repeat":
                return car.repeat();
            case "vol":
                return NUMBER.matcher(a).matches() && a.length() <= 4 && car.volume(Integer.parseInt(a));
            case "mute": {
                Boolean on = onOff(a);
                return on != null && car.mute(on);
            }
            case "source":
                return SOURCE.matcher(a).matches() && car.source(a);
            case "eq":
                return car.equaliser();
            case "page":
                return (a.equals("drive") || a.equals("media") || a.equals("apps")) && car.page(a);
            case "theme":
                if (a.equals("auto")) {
                    return car.theme(null);
                }
                for (ThemePhase p : ThemePhase.values()) {
                    if (p.name().toLowerCase(java.util.Locale.ROOT).equals(a)) {
                        return car.theme(p);
                    }
                }
                return false;
            case "night": {
                Boolean on = onOff(a);
                return on != null && car.night(on);
            }
            case "bright":
                if (a.equals("auto")) {
                    return car.brightness(null);
                }
                if (!NUMBER.matcher(a).matches() || a.length() > 3) {
                    return false;
                }
                int p = Integer.parseInt(a);
                return p >= 10 && p <= 100 && car.brightness(p);
            case "screen": {
                Boolean on = onOff(a);
                return on != null && car.screenOff(!on);
            }
            case "launch": {
                String key = CommandCodec.fromHexArg(a);
                return key != null && APP_KEY.matcher(key).matches() && car.launch(key);
            }
            case "nav": {
                NavIntent.Target t = NavIntent.parse(CommandCodec.fromHexArg(a));
                return t != null && car.navigate(t);
            }
            case "home":
                return car.home();
            default:
                return null;
        }
    }

    private static Boolean onOff(String a) {
        return a.equals("on") ? Boolean.TRUE : a.equals("off") ? Boolean.FALSE : null;
    }
}
