package com.carscreen.launcher.page;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.ui.Fonts;
import com.carscreen.launcher.ui.ThemeHost;
import com.carscreen.launcher.ui.Views;

import java.util.ArrayList;
import java.util.List;

import static com.carscreen.launcher.ui.Views.text;

/**
 * Version, licence and credits (fonts, icons, map and weather data), over the whole screen. Opened
 * from the Apps page. Mirrors THIRD_PARTY.md; the full licence texts ship in the APK's assets/fonts.
 */
public final class AboutSheet extends FrameLayout implements ThemeHost.Listener {

    /** Name, what it is, its licence. */
    private static final String[][] CREDITS = {
            {"Inter", "Font", "SIL Open Font License 1.1"},
            {"Space Grotesk", "Font", "SIL Open Font License 1.1"},
            {"Lucide", "Icons, © Lucide Contributors", "ISC License"},
            {"OpenStreetMap", "Map data and tiles, © OpenStreetMap contributors", "ODbL 1.0"},
            {"Open-Meteo", "Weather; air quality from Copernicus CAMS", "CC BY 4.0, non-commercial use"},
    };

    private final TextView title;
    private final TextView version;
    private final TextView close;
    private final List<TextView> names = new ArrayList<>();
    private final List<TextView> details = new ArrayList<>();
    private final TextView footer;

    public AboutSheet(Context ctx, String versionName) {
        super(ctx);
        setClickable(true); // taps don't fall through to the page underneath
        setVisibility(GONE);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(28, 28, 28, 28);

        LinearLayout bar = new LinearLayout(ctx);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        title = text(ctx, 30, Fonts.grotesk(ctx.getAssets(), 600));
        title.setText("About Car Screen");
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        close = text(ctx, 14, Fonts.inter(ctx.getAssets(), 600));
        close.setText("Close");
        close.setGravity(Gravity.CENTER);
        close.setPadding(18, 0, 18, 0);
        close.setMinHeight(44);
        close.setClickable(true);
        close.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                hide();
            }
        });
        bar.addView(close);
        col.addView(bar, new LinearLayout.LayoutParams(-1, 50));

        version = text(ctx, 16, Fonts.inter(ctx.getAssets(), 500));
        version.setText("Version " + versionName + " · MIT License · github.com/Dian-Us-Suqlain/car-screen");
        col.addView(version, Views.margins(0, 12));

        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        for (String[] c : CREDITS) {
            TextView n = text(ctx, 18, Fonts.inter(ctx.getAssets(), 600));
            n.setText(c[0]);
            TextView d = text(ctx, 14, Fonts.inter(ctx.getAssets(), 400));
            d.setText(c[1] + " · " + c[2]);
            names.add(n);
            details.add(d);
            list.addView(n, Views.margins(0, 22));
            list.addView(d, Views.margins(0, 4));
        }
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(list);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 0, 1f);
        sp.topMargin = 8;
        col.addView(scroll, sp);

        footer = text(ctx, 13, Fonts.inter(ctx.getAssets(), 400));
        footer.setText("App and brand names are trademarks of their owners. Installed apps show their own icons.");
        col.addView(footer, Views.margins(0, 12));
        addView(col, new LayoutParams(-1, -1));
    }

    public void show() {
        setVisibility(VISIBLE);
    }

    public void hide() {
        setVisibility(GONE);
    }

    public boolean showing() {
        return getVisibility() == VISIBLE;
    }

    @Override
    public void onTheme(ThemeHost t) {
        setBackgroundColor(t.color(Palette.BG));
        title.setTextColor(t.color(Palette.TEXT));
        version.setTextColor(t.color(Palette.MUTED));
        footer.setTextColor(t.color(Palette.FAINT));
        close.setTextColor(t.color(Palette.ON_ACCENT));
        close.setBackground(Views.round(t.accent(), 22));
        for (TextView n : names) {
            n.setTextColor(t.color(Palette.TEXT));
        }
        for (TextView d : details) {
            d.setTextColor(t.color(Palette.MUTED));
        }
    }
}
