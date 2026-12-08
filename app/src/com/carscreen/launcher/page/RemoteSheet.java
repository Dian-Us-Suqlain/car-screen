package com.carscreen.launcher.page;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.core.PhoneRegistry;
import com.carscreen.launcher.core.QrCode;
import com.carscreen.launcher.ui.Fonts;
import com.carscreen.launcher.ui.Icons;
import com.carscreen.launcher.ui.ThemeHost;
import com.carscreen.launcher.ui.Views;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import static com.carscreen.launcher.ui.Views.text;

/**
 * The phone remote, from the Apps page's status row: a QR code for the address, how to set it up,
 * and the paired phones with Forget. Over the whole screen, like the About sheet.
 */
public final class RemoteSheet extends FrameLayout implements ThemeHost.Listener {

    /** What the sheet needs from the activity. */
    public interface Host {
        /** "http://ip:port", or null with no network. */
        String address();

        PhoneRegistry phones();

        /** A phone was forgotten here (the status row's count changes). */
        void phonesChanged();
    }

    private static final String[] STEPS = {
            "Connect this screen to your phone’s hotspot, or to the same Wi-Fi.",
            "Scan the code with the phone’s camera, or type the address in Safari.",
            "Share → Add to Home Screen, open Car Remote, and enter the code this screen shows.",
    };

    private final Host host;
    private final TextView title;
    private final TextView close;
    private final FrameLayout qrCard;
    private final QrView qr;
    private final TextView qrCaption;
    private final TextView openLabel;
    private final TextView address;
    private final List<TextView> stepNums = new ArrayList<>();
    private final List<TextView> stepTexts = new ArrayList<>();
    private final TextView phonesLabel;
    private final LinearLayout phoneList;
    private ThemeHost theme;

    public RemoteSheet(Context ctx, Host host) {
        super(ctx);
        this.host = host;
        setClickable(true);
        setVisibility(GONE);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(28, 28, 28, 28);

        LinearLayout bar = new LinearLayout(ctx);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        title = text(ctx, 30, Fonts.grotesk(ctx.getAssets(), 600));
        title.setText("Phone remote");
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

        LinearLayout body = new LinearLayout(ctx);
        body.setPadding(0, 24, 0, 0);

        // ---- left: the QR code
        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        qrCard = new FrameLayout(ctx);
        qrCard.setPadding(18, 18, 18, 18);
        qr = new QrView(ctx);
        qrCard.addView(qr, new LayoutParams(-1, -1));
        left.addView(qrCard, new LinearLayout.LayoutParams(340, 340));
        qrCaption = text(ctx, 14, Fonts.inter(ctx.getAssets(), 500));
        qrCaption.setGravity(Gravity.CENTER);
        left.addView(qrCaption, Views.margins(0, 14));
        body.addView(left, new LinearLayout.LayoutParams(340, -2));

        // ---- right: address, steps, phones
        LinearLayout right = new LinearLayout(ctx);
        right.setOrientation(LinearLayout.VERTICAL);
        openLabel = Views.label(ctx, "OPEN ON YOUR PHONE");
        right.addView(openLabel);
        address = text(ctx, 34, Fonts.grotesk(ctx.getAssets(), 600));
        address.setSingleLine(true);
        right.addView(address, Views.margins(0, 6));
        for (int i = 0; i < STEPS.length; i++) {
            LinearLayout row = new LinearLayout(ctx);
            TextView n = text(ctx, 14, Fonts.grotesk(ctx.getAssets(), 600));
            n.setText(String.valueOf(i + 1));
            n.setGravity(Gravity.CENTER);
            TextView t = text(ctx, 16, Fonts.inter(ctx.getAssets(), 400));
            t.setText(STEPS[i]);
            row.addView(n, new LinearLayout.LayoutParams(28, 28));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
            tp.leftMargin = 14;
            row.addView(t, tp);
            stepNums.add(n);
            stepTexts.add(t);
            right.addView(row, Views.margins(0, i == 0 ? 18 : 12));
        }
        phonesLabel = Views.label(ctx, "PAIRED PHONES");
        right.addView(phonesLabel, Views.margins(0, 30));
        phoneList = new LinearLayout(ctx);
        phoneList.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(phoneList);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 0, 1f);
        sp.topMargin = 8;
        right.addView(scroll, sp);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, -1, 1f);
        rp.leftMargin = 48;
        body.addView(right, rp);

        col.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(col, new LayoutParams(-1, -1));
    }

    public void show() {
        refresh();
        setVisibility(VISIBLE);
    }

    public void hide() {
        setVisibility(GONE);
    }

    public boolean showing() {
        return getVisibility() == VISIBLE;
    }

    /** Re-reads the address and the phones (also after a phone pairs while the sheet is open). */
    public void refresh() {
        String addr = host.address();
        boolean[][] m = addr == null ? null : QrCode.encode(addr);
        qr.setMatrix(m);
        qrCard.setVisibility(m == null ? INVISIBLE : VISIBLE);
        address.setText(addr == null ? "Not connected" : addr.replace("http://", ""));
        qrCaption.setText(addr == null ? "Connect this screen to Wi-Fi or a hotspot first" : "Scan with the phone’s camera");
        fillPhones();
        paint();
    }

    private void fillPhones() {
        phoneList.removeAllViews();
        final PhoneRegistry reg = host.phones();
        List<String> ids = reg.phoneIds();
        Context ctx = getContext();
        if (ids.isEmpty()) {
            TextView none = text(ctx, 16, Fonts.inter(ctx.getAssets(), 400));
            none.setText("No phones yet. A phone pairs the first time it opens the remote.");
            none.setTag("muted");
            phoneList.addView(none, Views.margins(0, 6));
            return;
        }
        SimpleDateFormat day = new SimpleDateFormat("d MMM yyyy", Locale.getDefault());
        for (int i = 0; i < ids.size(); i++) {
            final String id = ids.get(i);
            LinearLayout row = new LinearLayout(ctx);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(18, 0, 10, 0);
            row.setTag("row");
            ImageView ic = new ImageView(ctx);
            ic.setTag("icon");
            row.addView(ic, new LinearLayout.LayoutParams(22, 22));
            LinearLayout words = new LinearLayout(ctx);
            words.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(ctx, 16, Fonts.inter(ctx.getAssets(), 600));
            name.setText("Phone " + (i + 1) + " · " + tail(id));
            name.setTag("text");
            TextView when = text(ctx, 13, Fonts.inter(ctx.getAssets(), 400));
            long at = reg.pairedAt(id);
            when.setText(at > 0 ? "Paired " + day.format(new Date(at)) : "Paired");
            when.setTag("muted");
            words.addView(name);
            words.addView(when);
            LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, -2, 1f);
            wp.leftMargin = 14;
            row.addView(words, wp);
            final TextView forget = text(ctx, 14, Fonts.inter(ctx.getAssets(), 600));
            forget.setText("Forget");
            forget.setGravity(Gravity.CENTER);
            forget.setPadding(20, 0, 20, 0);
            forget.setTag("forget");
            forget.setContentDescription("Forget phone " + (i + 1));
            final boolean[] armed = {false};
            forget.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    // A second tap confirms, so a bump while driving doesn't unpair a phone.
                    if (!armed[0]) {
                        armed[0] = true;
                        forget.setText("Tap again to forget");
                        return;
                    }
                    reg.forget(id);
                    host.phonesChanged();
                    refresh();
                }
            });
            row.addView(forget, new LinearLayout.LayoutParams(-2, 44));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 68);
            lp.topMargin = i == 0 ? 4 : 10;
            phoneList.addView(row, lp);
        }
    }

    /** The last four characters of a phone's id, to tell two phones apart. */
    private static String tail(String id) {
        return id.length() <= 4 ? id.toUpperCase(Locale.ROOT) : id.substring(id.length() - 4).toUpperCase(Locale.ROOT);
    }

    @Override
    public void onTheme(ThemeHost t) {
        theme = t;
        paint();
    }

    private void paint() {
        if (theme == null) {
            return;
        }
        ThemeHost t = theme;
        setBackgroundColor(t.color(Palette.BG));
        title.setTextColor(t.color(Palette.TEXT));
        close.setTextColor(t.color(Palette.ON_ACCENT));
        close.setBackground(Views.round(t.accent(), 22));
        qrCard.setBackground(Views.round(Color.WHITE, 24)); // a QR code scans best dark on white, in any theme
        qrCaption.setTextColor(t.color(Palette.MUTED));
        openLabel.setTextColor(t.color(Palette.FAINT));
        address.setTextColor(t.accent());
        phonesLabel.setTextColor(t.color(Palette.FAINT));
        for (TextView n : stepNums) {
            n.setTextColor(t.accent());
            n.setBackground(Views.card(0, t.accent(), 14));
        }
        for (TextView s : stepTexts) {
            s.setTextColor(t.color(Palette.TEXT));
        }
        for (int i = 0; i < phoneList.getChildCount(); i++) {
            paintTagged(phoneList.getChildAt(i), t);
        }
    }

    private void paintTagged(View v, ThemeHost t) {
        Object tag = v.getTag();
        if ("row".equals(tag)) {
            v.setBackground(Views.card(t.color(Palette.SURFACE), t.color(Palette.LINE), 18));
        } else if ("icon".equals(tag)) {
            ((ImageView) v).setImageDrawable(Icons.get(getContext(), "smartphone", t.accent()));
        } else if ("text".equals(tag)) {
            ((TextView) v).setTextColor(t.color(Palette.TEXT));
        } else if ("muted".equals(tag)) {
            ((TextView) v).setTextColor(t.color(Palette.MUTED));
        } else if ("forget".equals(tag)) {
            ((TextView) v).setTextColor(t.color(Palette.TEXT));
            v.setBackground(Views.card(t.color(Palette.SURFACE2), t.color(Palette.LINE), 22));
        }
        if (v instanceof LinearLayout) {
            LinearLayout g = (LinearLayout) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                paintTagged(g.getChildAt(i), t);
            }
        }
    }

    /** Draws a QR matrix with whole-pixel modules and the standard four-module light margin. */
    static final class QrView extends View {
        private final Paint dark = new Paint();
        private boolean[][] m;

        QrView(Context c) {
            super(c);
            dark.setColor(Color.BLACK);
            dark.setAntiAlias(false);
        }

        void setMatrix(boolean[][] matrix) {
            m = matrix;
            setContentDescription(matrix == null ? null : "QR code for the remote's address");
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            if (m == null) {
                return;
            }
            int n = m.length;
            int side = Math.min(getWidth(), getHeight());
            int cell = Math.max(1, side / (n + 8));
            int off = (side - cell * n) / 2;
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    if (m[y][x]) {
                        c.drawRect(off + x * cell, off + y * cell, off + (x + 1) * cell, off + (y + 1) * cell, dark);
                    }
                }
            }
        }
    }
}
