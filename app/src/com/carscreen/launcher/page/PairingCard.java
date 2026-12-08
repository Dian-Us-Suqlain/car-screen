package com.carscreen.launcher.page;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.core.PhoneRegistry;
import com.carscreen.launcher.ui.Fonts;
import com.carscreen.launcher.ui.Icons;
import com.carscreen.launcher.ui.ThemeHost;
import com.carscreen.launcher.ui.Views;

import static com.carscreen.launcher.ui.Views.text;

/**
 * The pairing code, over the launcher, while a phone asks to pair: "Pair phone · 482 913 · 1:54".
 * Closes itself when the phone has paired ("Phone paired"), when the code runs out, or on Cancel.
 */
public final class PairingCard extends FrameLayout implements ThemeHost.Listener {

    private static final int W = 560;
    private static final long PAIRED_MS = 1800;

    private final Runnable onCancel;
    private final LinearLayout card;
    private final FrameLayout badge;
    private final ImageView icon;
    private final TextView title;
    private final TextView hint;
    private final TextView code;
    private final TextView countdown;
    private final View barTrack;
    private final View bar;
    private final TextView cancel;
    private ThemeHost theme;
    private long until;
    private boolean paired;

    public PairingCard(Context ctx, Runnable onCancel) {
        super(ctx);
        this.onCancel = onCancel;
        setClickable(true); // the launcher underneath waits while the code is up
        setVisibility(GONE);

        card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(40, 36, 40, 32);

        badge = new FrameLayout(ctx);
        icon = new ImageView(ctx);
        badge.addView(icon, new LayoutParams(30, 30, Gravity.CENTER));
        card.addView(badge, new LinearLayout.LayoutParams(60, 60));

        title = text(ctx, 26, Fonts.grotesk(ctx.getAssets(), 600));
        title.setGravity(Gravity.CENTER);
        card.addView(title, centred(18));

        hint = text(ctx, 16, Fonts.inter(ctx.getAssets(), 400));
        hint.setGravity(Gravity.CENTER);
        card.addView(hint, centred(6));

        code = text(ctx, 76, Fonts.grotesk(ctx.getAssets(), 600));
        code.setGravity(Gravity.CENTER);
        code.setLetterSpacing(0.06f);
        code.setIncludeFontPadding(false);
        card.addView(code, centred(22));

        barTrack = new View(ctx);
        bar = new View(ctx);
        FrameLayout track = new FrameLayout(ctx);
        track.addView(barTrack, new LayoutParams(-1, -1));
        track.addView(bar, new LayoutParams(-1, -1));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(W - 80 - 120, 4);
        tp.topMargin = 22;
        card.addView(track, tp);

        countdown = text(ctx, 14, Fonts.inter(ctx.getAssets(), 500));
        countdown.setGravity(Gravity.CENTER);
        card.addView(countdown, centred(10));

        cancel = text(ctx, 16, Fonts.inter(ctx.getAssets(), 600));
        cancel.setText("Cancel");
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(32, 0, 32, 0);
        cancel.setClickable(true);
        cancel.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                PairingCard.this.onCancel.run();
                hide();
            }
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, 52);
        cp.topMargin = 24;
        card.addView(cancel, cp);

        addView(card, new LayoutParams(W, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    }

    private static LinearLayout.LayoutParams centred(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = top;
        return p;
    }

    /** Shows a new code (main thread). */
    public void showCode(String sixDigits, long untilMs) {
        removeCallbacks(tick);
        removeCallbacks(hideLater);
        paired = false;
        until = untilMs;
        code.setText(sixDigits.length() == 6 ? sixDigits.substring(0, 3) + " " + sixDigits.substring(3) : sixDigits);
        code.setContentDescription(spaced(sixDigits));
        title.setText("Pair phone");
        hint.setText("Type this code on your phone");
        code.setVisibility(VISIBLE);
        ((View) bar.getParent()).setVisibility(VISIBLE);
        countdown.setVisibility(VISIBLE);
        cancel.setVisibility(VISIBLE);
        paint();
        setVisibility(VISIBLE);
        card.setAlpha(0f);
        card.setScaleX(0.96f);
        card.setScaleY(0.96f);
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start();
        tick.run();
    }

    /** The code was used (paired) or ran out, was cancelled, or was locked after wrong tries. */
    public void closed(boolean wasPaired) {
        removeCallbacks(tick);
        if (getVisibility() != VISIBLE) {
            return;
        }
        if (!wasPaired) {
            hide();
            return;
        }
        paired = true;
        title.setText("Phone paired");
        hint.setText("The remote is ready on your phone");
        code.setVisibility(GONE);
        ((View) bar.getParent()).setVisibility(GONE);
        countdown.setVisibility(GONE);
        cancel.setVisibility(GONE);
        paint();
        postDelayed(hideLater, PAIRED_MS);
    }

    public boolean showing() {
        return getVisibility() == VISIBLE;
    }

    public void hide() {
        removeCallbacks(tick);
        removeCallbacks(hideLater);
        setVisibility(GONE);
    }

    private final Runnable hideLater = new Runnable() {
        public void run() {
            hide();
        }
    };

    private final Runnable tick = new Runnable() {
        public void run() {
            long left = Math.max(0, until - System.currentTimeMillis());
            long s = (left + 999) / 1000;
            countdown.setText("Code expires in " + s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60);
            float f = left / (float) PhoneRegistry.CODE_MS;
            bar.setPivotX(0);
            bar.setScaleX(Math.max(0f, Math.min(1f, f)));
            if (left == 0) {
                hide(); // the registry closes it too; this covers a clock that disagrees
                return;
            }
            postDelayed(this, 250);
        }
    };

    private static String spaced(String digits) {
        StringBuilder b = new StringBuilder();
        for (char c : digits.toCharArray()) {
            b.append(c).append(' ');
        }
        return b.toString().trim();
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
        int bg = t.color(Palette.BG);
        setBackgroundColor(Color.argb(200, Color.red(bg), Color.green(bg), Color.blue(bg)));
        card.setBackground(Views.card(t.color(Palette.SURFACE), t.color(Palette.LINE), 28));
        int tint = paired ? t.color(Palette.OK) : t.accent();
        badge.setBackground(Views.round(Color.argb(40, Color.red(tint), Color.green(tint), Color.blue(tint)), 30));
        icon.setImageDrawable(Icons.get(getContext(), paired ? "check" : "smartphone", tint));
        title.setTextColor(t.color(Palette.TEXT));
        hint.setTextColor(t.color(Palette.MUTED));
        code.setTextColor(t.accent());
        code.setShadowLayer(18, 0, 0, Color.argb(110, Color.red(t.accent()), Color.green(t.accent()), Color.blue(t.accent())));
        barTrack.setBackground(Views.round(t.color(Palette.LINE), 2));
        bar.setBackground(Views.round(t.accent(), 2));
        countdown.setTextColor(t.color(Palette.FAINT));
        cancel.setTextColor(t.color(Palette.TEXT));
        cancel.setBackground(Views.card(t.color(Palette.SURFACE2), t.color(Palette.LINE), 26));
    }
}
