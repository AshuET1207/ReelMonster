package com.example.reelmonster.overlay;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * A speech bubble in its own overlay window, placed beside the monster.
 * The window can never be touched, so taps go straight through to the app below.
 */
public final class SpeechBubble {

    private static final long FADE_MS = 150;

    private final Context context;
    private final WindowManager wm;
    private final TextView view;
    private final WindowManager.LayoutParams lp;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideRunnable = this::hide;

    private boolean attached = false;
    private int gen = 0;            // bumps on every show/hide so stale fade-outs do nothing
    private Runnable onDone;

    SpeechBubble(Context context, WindowManager wm) {
        this.context = context;
        this.wm = wm;

        view = new TextView(context);
        view.setTextColor(0xFF212121);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setPadding(dp(12), dp(8), dp(12), dp(8));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFFFFFFF);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(2), 0xFF7C4DFF);
        view.setBackground(bg);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        // Android 12+ blocks taps that pass through overlays more than 80% opaque.
        lp.alpha = 0.8f;
    }

    /** @param done runs once when this bubble disappears or is replaced. */
    void show(String text, int monsterX, int monsterY, int monsterSize,
              long durationMs, Runnable done) {
        finishPrevious();
        gen++;
        handler.removeCallbacks(hideRunnable);
        view.animate().cancel();
        onDone = done;

        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int gap = dp(6);
        int maxW = Math.max(dp(120),
                Math.min(dp(220), dm.widthPixels - monsterSize - gap - dp(8)));

        view.setMaxWidth(maxW);
        view.setText(text);
        view.measure(
                View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int bw = view.getMeasuredWidth();
        int bh = view.getMeasuredHeight();

        boolean monsterOnRight = monsterX + monsterSize / 2 > dm.widthPixels / 2;
        int x = monsterOnRight ? monsterX - bw - gap : monsterX + monsterSize + gap;
        lp.x = clamp(x, 0, dm.widthPixels - bw);
        lp.y = clamp(monsterY + monsterSize / 2 - bh / 2, 0, dm.heightPixels - bh);

        if (!attached) {
            view.setAlpha(0f);
            wm.addView(view, lp);
            attached = true;
        } else {
            wm.updateViewLayout(view, lp);
        }
        view.animate().alpha(1f).setDuration(FADE_MS).start();
        handler.postDelayed(hideRunnable, durationMs);
    }

    void hide() {
        handler.removeCallbacks(hideRunnable);
        finishPrevious();
        if (!attached) return;
        final int g = ++gen;
        view.animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> {
            if (g == gen) removeNow();
        }).start();
    }

    /** Removes the window without callbacks. Call when the service stops. */
    void destroy() {
        handler.removeCallbacks(hideRunnable);
        gen++;
        view.animate().cancel();
        onDone = null;
        removeNow();
    }

    private void finishPrevious() {
        Runnable d = onDone;
        onDone = null;
        if (d != null) d.run();
    }

    private void removeNow() {
        if (!attached) return;
        try {
            wm.removeView(view);
        } catch (IllegalArgumentException ignored) {
            // Already gone.
        }
        attached = false;
    }

    private int dp(int v) {
        return Math.round(v * context.getResources().getDisplayMetrics().density);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(Math.max(min, max), v));
    }
}