package com.carscreen.launcher.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Chooses what the Apps page shows: favourites first, then the grid, from the keys in theme.json
 * (tile ids like "maps" or package names), skipping apps that aren't installed and never showing the
 * same app twice. Any slots left over are filled with the other installed apps, so a unit without
 * YouTube or Spotify still gets a full page.
 */
public final class AppPicker {

    /** Maps a key to the installed app it opens (any stable id, e.g. "package/class"), or null. */
    public interface Resolver {
        String resolve(String key);
    }

    public static final class Picked {
        public final List<String> favourites;
        public final List<String> grid;

        Picked(List<String> favourites, List<String> grid) {
            this.favourites = Collections.unmodifiableList(favourites);
            this.grid = Collections.unmodifiableList(grid);
        }
    }

    private AppPicker() {
    }

    /**
     * @param favourites keys wanted as favourite cards, in order
     * @param grid       keys wanted in the grid, in order
     * @param others     every other installed app's key (fills empty slots, in this order)
     */
    public static Picked pick(List<String> favourites, List<String> grid, List<String> others,
                              Resolver resolver, int favouriteSlots, int gridSlots) {
        List<String> favs = new ArrayList<>();
        List<String> cells = new ArrayList<>();
        Set<String> used = new HashSet<>();
        List<List<String>> sources = new ArrayList<>();
        sources.add(favourites);
        sources.add(grid);
        sources.add(others);
        for (List<String> source : sources) {
            for (String key : source) {
                if (favs.size() >= favouriteSlots && cells.size() >= gridSlots) {
                    return new Picked(favs, cells);
                }
                String app = key == null ? null : resolver.resolve(key);
                if (app == null || !used.add(app)) {
                    continue;
                }
                // A favourite that's missing is replaced by the next app in line, so the cards stay full.
                if (favs.size() < favouriteSlots && source != others) {
                    favs.add(key);
                } else if (cells.size() < gridSlots) {
                    cells.add(key);
                } else if (favs.size() < favouriteSlots) {
                    favs.add(key);
                }
            }
        }
        return new Picked(favs, cells);
    }
}
