package com.carscreen.launcher.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the phone remote shows, as named top-level sections ("nowPlaying", "volume", "screen", "drive",
 * "sources", "apps"…), each already rendered to JSON. Comparing sections as text gives the phone
 * change-only updates: an event carries just the sections that differ from the last one sent.
 *
 * <p>The set of sections is fixed by whoever builds the state; a section that disappears isn't
 * reported as removed, so builders always put every section (an empty object when there's nothing).
 */
public final class RemoteState {
    private final Map<String, String> sections = new LinkedHashMap<>();

    public RemoteState put(String name, JsonObj section) {
        sections.put(name, section.toString());
        return this;
    }

    public String section(String name) {
        return sections.get(name);
    }

    public Map<String, String> sections() {
        return Collections.unmodifiableMap(sections);
    }

    /** The full snapshot: {"rev":n,"section":{…},…}. */
    public String toJson(long rev) {
        return render(rev, new ArrayList<>(sections.keySet()));
    }

    /** Sections that are new or differ from {@code prev} (all of them when prev is null), in order. */
    public List<String> changed(RemoteState prev) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> e : sections.entrySet()) {
            if (prev == null || !e.getValue().equals(prev.sections.get(e.getKey()))) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    /** Only the changed sections, with the new rev; null when nothing changed. */
    public String diffJson(RemoteState prev, long rev) {
        List<String> names = changed(prev);
        return names.isEmpty() ? null : render(rev, names);
    }

    private String render(long rev, List<String> names) {
        StringBuilder b = new StringBuilder("{\"rev\":").append(rev);
        for (String n : names) {
            b.append(',').append(Router.jsonString(n)).append(':').append(sections.get(n));
        }
        return b.append('}').toString();
    }
}
