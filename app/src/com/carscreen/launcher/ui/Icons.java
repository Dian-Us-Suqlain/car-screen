package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.drawable.Drawable;

/** Lucide line icons bundled as vector drawables (res/drawable/ic_l_*.xml), tinted on use. */
public final class Icons {

    private Icons() {
    }

    /** name like "wifi" or "cloud_sun"; null if the icon isn't bundled. */
    public static Drawable get(Context c, String name, int tint) {
        int id = c.getResources().getIdentifier("ic_l_" + name.replace('-', '_'), "drawable", c.getPackageName());
        if (id == 0) {
            return null;
        }
        Drawable d = c.getDrawable(id).mutate();
        d.setTint(tint);
        return d;
    }
}
