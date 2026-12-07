package com.carscreen.launcher.page;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.carscreen.launcher.AppLauncher;
import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.ui.Fonts;
import com.carscreen.launcher.ui.ThemeHost;
import com.carscreen.launcher.ui.Views;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.carscreen.launcher.ui.Views.text;

/**
 * Every installed app, over the whole screen (the Apps page's "More" tile, and the phone remote's
 * "apps"). Also the two ways out: the unit's stock home screen and Android's default-home setting.
 */
public final class AllAppsSheet extends FrameLayout implements ThemeHost.Listener {

    public interface Host {
        void openApp(AppLauncher.App app);

        void openStockScreen();

        void openHomeSettings();
    }

    private final AppLauncher apps;
    private final Host host;
    private final TextView title;
    private final TextView stock;
    private final TextView home;
    private final TextView close;
    private final Adapter adapter = new Adapter();
    private int textColor = 0xFFFFFFFF;

    public AllAppsSheet(Context ctx, Host host) {
        super(ctx);
        this.apps = AppLauncher.get(ctx);
        this.host = host;
        setClickable(true); // taps don't fall through to the page underneath
        setVisibility(GONE);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(28, 28, 28, 0);

        LinearLayout bar = new LinearLayout(ctx);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        title = text(ctx, 30, Fonts.grotesk(ctx.getAssets(), 600));
        title.setText("All apps");
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        stock = pill(ctx, "Stock screen");
        home = pill(ctx, "Default home app");
        close = pill(ctx, "Close");
        bar.addView(stock, Views.margins(12, 0));
        bar.addView(home, Views.margins(12, 0));
        bar.addView(close, Views.margins(12, 0));
        col.addView(bar, new LinearLayout.LayoutParams(-1, 50));

        GridView grid = new GridView(ctx);
        grid.setNumColumns(8);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(20);
        grid.setHorizontalSpacing(12);
        grid.setSelector(new ColorDrawable(0));
        grid.setClipToPadding(false);
        grid.setPadding(0, 0, 0, 28);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                AllAppsSheet.this.host.openApp(adapter.getItem(position));
            }
        });
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, 0, 1f);
        gp.topMargin = 24;
        col.addView(grid, gp);
        addView(col, new LayoutParams(-1, -1));

        stock.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                AllAppsSheet.this.host.openStockScreen();
            }
        });
        home.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                AllAppsSheet.this.host.openHomeSettings();
            }
        });
        close.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                hide();
            }
        });
    }

    private static TextView pill(Context ctx, String s) {
        TextView p = text(ctx, 14, Fonts.inter(ctx.getAssets(), 600));
        p.setText(s);
        p.setGravity(Gravity.CENTER);
        p.setPadding(18, 0, 18, 0);
        p.setMinHeight(44);
        p.setClickable(true);
        return p;
    }

    public void show(List<AppLauncher.App> list) {
        adapter.setApps(list);
        setVisibility(VISIBLE);
    }

    /** Updates the list if it's showing (apps installed or removed meanwhile). */
    public void setApps(List<AppLauncher.App> list) {
        adapter.setApps(list);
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
        textColor = t.color(Palette.TEXT);
        title.setTextColor(textColor);
        for (TextView p : new TextView[]{stock, home}) {
            p.setTextColor(t.color(Palette.TEXT));
            p.setBackground(Views.card(t.color(Palette.SURFACE), t.color(Palette.LINE), 22));
        }
        close.setTextColor(t.color(Palette.ON_ACCENT));
        close.setBackground(Views.round(t.accent(), 22));
        adapter.notifyDataSetChanged();
    }

    private final class Adapter extends BaseAdapter {
        private List<AppLauncher.App> list = new ArrayList<>();
        private final Map<String, Drawable> icons = new HashMap<>();

        void setApps(List<AppLauncher.App> apps) {
            list = new ArrayList<>(apps);
            icons.clear(); // an app updated since may have a new icon
            notifyDataSetChanged();
        }

        public int getCount() {
            return list.size();
        }

        public AppLauncher.App getItem(int position) {
            return list.get(position);
        }

        public long getItemId(int position) {
            return position;
        }

        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout cell;
            ImageView iv;
            TextView tv;
            if (convertView instanceof LinearLayout) {
                cell = (LinearLayout) convertView;
                iv = (ImageView) cell.getChildAt(0);
                tv = (TextView) cell.getChildAt(1);
            } else {
                Context ctx = getContext();
                cell = new LinearLayout(ctx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                iv = new ImageView(ctx);
                cell.addView(iv, new LinearLayout.LayoutParams(64, 64));
                tv = text(ctx, 14, Fonts.inter(ctx.getAssets(), 500));
                tv.setGravity(Gravity.CENTER);
                tv.setMaxLines(2);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
                tp.topMargin = 8;
                cell.addView(tv, tp);
            }
            AppLauncher.App a = list.get(position);
            String k = a.pkg + "/" + a.cls;
            Drawable d = icons.get(k);
            if (d == null) {
                d = apps.icon(a);
                if (d != null) {
                    icons.put(k, d);
                }
            }
            iv.setImageDrawable(d);
            tv.setText(a.label);
            tv.setTextColor(textColor);
            cell.setContentDescription(a.label);
            return cell;
        }
    }
}
