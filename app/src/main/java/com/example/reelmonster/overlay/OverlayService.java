package com.example.reelmonster.overlay;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.example.reelmonster.R;
import com.example.reelmonster.tracking.ForegroundTracker;
import com.example.reelmonster.tracking.ReelAccessibilityService;
import com.example.reelmonster.tracking.ReelCounter;
import com.example.reelmonster.ui.MainActivity;
import com.example.reelmonster.util.DiscoveryLog;
import com.example.reelmonster.util.FunnyLines;
import com.example.reelmonster.util.Prefs;

/**
 * Owns the floating monster. The service runs while the user wants the monster;
 * the monster window itself exists only while Instagram or YouTube is in front
 * (or always, if "Show everywhere" is on).
 */
public class OverlayService extends Service {

    public static final String ACTION_START = "com.example.reelmonster.action.START";
    public static final String ACTION_STOP = "com.example.reelmonster.action.STOP";

    private static final String CHANNEL_ID = "monster_overlay";
    private static final int NOTIFICATION_ID = 1;
    private static final long SPEECH_MS = 3000;

    private static volatile boolean running = false;

    public static boolean isRunning() {
        return running;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private WindowManager windowManager;
    private WindowManager.LayoutParams params;
    private MonsterView monster;
    private SpeechBubble bubble;
    private ValueAnimator snapAnimator;
    private ValueAnimator growAnimator;
    private MonsterStage stage = MonsterStage.SNACK;

    /** Is the monster window currently on screen? */
    private boolean shown = false;
    /** Where the monster rests: which edge, and how far down (0..1 of the free height). */
    private boolean onRight = true;
    private float yFrac = 0.33f;

    private final ReelCounter.Listener counterListener = this::onCountChanged;

    private final ForegroundTracker.Listener foregroundListener = inTarget -> updateVisibility();

    // Held in a field on purpose: SharedPreferences keeps listeners only weakly.
    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener =
            (p, key) -> {
                if (Prefs.KEY_ALWAYS.equals(key)) updateVisibility();
            };

    private final BroadcastReceiver dateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            ReelCounter.get().refresh();   // midnight, clock or time zone change
        }
    };

    private final Runnable refit = () -> {
        if (monster == null) return;
        if (snapAnimator != null) snapAnimator.cancel();
        if (bubble != null) bubble.destroy();
        monster.setTalking(false);
        applyAnchor();
    };

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            Prefs.get(this).setMonsterEnabled(false);   // stays off until the user turns it on
            stopSelf();
            return START_NOT_STICKY;
        }

        promoteToForeground();

        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (monster == null) {
            createMonster();
        }
        running = true;
        updateVisibility();
        return START_NOT_STICKY;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Rotation, fold/unfold, display size change. Wait for the metrics to settle.
        handler.removeCallbacks(refit);
        handler.postDelayed(refit, 250);
    }

    @Override
    public void onDestroy() {
        running = false;
        ReelCounter.get().removeListener(counterListener);
        ForegroundTracker.get().removeListener(foregroundListener);
        if (prefs != null) prefs.unregisterChangeListener(prefListener);
        handler.removeCallbacksAndMessages(null);
        if (snapAnimator != null) snapAnimator.cancel();
        if (growAnimator != null) growAnimator.cancel();
        if (bubble != null) {
            bubble.destroy();
            bubble = null;
        }
        if (monster != null) {
            try {
                unregisterReceiver(dateReceiver);
            } catch (IllegalArgumentException ignored) {
                // Not registered.
            }
            if (shown) {
                try {
                    windowManager.removeView(monster);
                } catch (IllegalArgumentException ignored) {
                    // View was already gone.
                }
            }
            monster = null;
        }
        shown = false;
        super.onDestroy();
    }

    // --------------------------------------------------------- create / show / hide

    private void createMonster() {
        windowManager = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        prefs = Prefs.get(this);

        int count = ReelCounter.get().getCount();
        stage = MonsterStage.forCount(count);

        monster = new MonsterView(this);
        monster.setLook(stage);
        monster.setScale(stage.scale);
        monster.setCount(count);
        monster.setOnTouchListener(new DragListener());
        bubble = new SpeechBubble(this, windowManager);

        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;

        onRight = prefs.isAnchorRight();
        yFrac = prefs.getAnchorY();

        ReelCounter.get().addListener(counterListener);
        ForegroundTracker.get().addListener(foregroundListener);
        prefs.registerChangeListener(prefListener);

        IntentFilter dateFilter = new IntentFilter();
        dateFilter.addAction(Intent.ACTION_DATE_CHANGED);
        dateFilter.addAction(Intent.ACTION_TIME_CHANGED);
        dateFilter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        ContextCompat.registerReceiver(this, dateReceiver, dateFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED);

        ReelCounter.get().refresh();
    }

    private void updateVisibility() {
        if (monster == null) return;
        boolean want = prefs.isAlwaysShow() || ForegroundTracker.get().isInTarget();
        if (want) {
            showMonster();
        } else {
            hideMonster();
        }
    }

    private void showMonster() {
        if (shown || monster == null) return;
        applyAnchor();
        monster.setAlpha(0f);
        try {
            windowManager.addView(monster, params);
        } catch (RuntimeException ex) {
            DiscoveryLog.add("Monster addView failed: " + ex);
            return;
        }
        shown = true;
        monster.animate().alpha(1f).setDuration(150).start();
    }

    private void hideMonster() {
        if (!shown || monster == null) return;
        if (snapAnimator != null) snapAnimator.cancel();
        if (growAnimator != null) growAnimator.cancel();
        bubble.destroy();
        monster.animate().cancel();
        monster.setTalking(false);
        try {
            windowManager.removeView(monster);
        } catch (IllegalArgumentException ignored) {
            // Already gone.
        }
        shown = false;
    }

    // ----------------------------------------------------------------- position

    /** Puts the monster on its remembered edge and height for the current screen size and monster size. */
    private void applyAnchor() {
        DisplayMetrics s = screen();
        int size = monster.getSizePx();
        params.x = onRight ? Math.max(0, s.widthPixels - size) : 0;
        params.y = Math.round(yFrac * Math.max(0, s.heightPixels - size));
        if (monster.isAttachedToWindow()) {
            windowManager.updateViewLayout(monster, params);
        }
    }

    /** Remembers where the monster came to rest. Call after a drag or growth has finished. */
    private void captureAnchor() {
        if (monster == null) return;
        DisplayMetrics s = screen();
        int size = monster.getSizePx();
        onRight = params.x + size / 2 >= s.widthPixels / 2;
        yFrac = Math.max(0f, Math.min(1f,
                params.y / (float) Math.max(1, s.heightPixels - size)));
        prefs.saveAnchor(onRight, yFrac);
    }

    // ------------------------------------------------------- count -> monster

    private void onCountChanged(int count, boolean increased) {
        if (monster == null) return;
        monster.setCount(count);

        MonsterStage next = MonsterStage.forCount(count);
        if (next != stage) {
            MonsterStage old = stage;
            stage = next;
            if (shown && increased && next.ordinal() > old.ordinal()) {
                growTo(next, FunnyLines.stageUp(next));
            } else {
                setStageInstantly(next);   // app start, midnight reset, monster hidden
            }
        } else if (increased && shown) {
            monster.bump(1f);
            if (FunnyLines.shouldSpeak(count)) {
                say(FunnyLines.forCount(count));
            }
        }
    }

    private void setStageInstantly(MonsterStage next) {
        if (growAnimator != null) growAnimator.cancel();
        monster.setLook(next);
        monster.setScale(next.scale);
        applyAnchor();
    }

    private void growTo(MonsterStage next, @Nullable String line) {
        bubble.hide();
        monster.setLook(next);
        monster.bump(2f);

        if (growAnimator != null) growAnimator.cancel();
        growAnimator = ValueAnimator.ofFloat(monster.getScale(), next.scale);
        growAnimator.setDuration(450);
        growAnimator.setInterpolator(new OvershootInterpolator(2f));
        growAnimator.addUpdateListener(a -> {
            if (monster == null || !monster.isAttachedToWindow()) return;
            int old = monster.getSizePx();
            monster.setScale((float) a.getAnimatedValue());
            applySizeKeepingCenter(old);
        });
        growAnimator.addListener(new AnimatorListenerAdapter() {
            private boolean canceled;

            @Override
            public void onAnimationCancel(Animator animation) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (canceled || monster == null) return;
                int old = monster.getSizePx();
                monster.setScale(next.scale);
                applySizeKeepingCenter(old);
                snapToEdge(() -> {
                    captureAnchor();
                    if (line != null) say(line);
                });
            }
        });
        growAnimator.start();
    }

    private void applySizeKeepingCenter(int oldSize) {
        int newSize = monster.getSizePx();
        DisplayMetrics s = screen();
        int cx = params.x + oldSize / 2;
        int cy = params.y + oldSize / 2;
        params.x = clamp(cx - newSize / 2, 0, Math.max(0, s.widthPixels - newSize));
        params.y = clamp(cy - newSize / 2, 0, Math.max(0, s.heightPixels - newSize));
        if (monster.isAttachedToWindow()) {
            windowManager.updateViewLayout(monster, params);
        }
    }

    private void say(String text) {
        if (!shown || monster == null || bubble == null || text == null) return;
        bubble.show(text, params.x, params.y, monster.getSizePx(), SPEECH_MS,
                () -> {
                    if (monster != null) monster.setTalking(false);
                });
        monster.setTalking(true);   // after show(), so a replaced bubble can't switch it off
    }

    private void onTap() {
        monster.bump(0.8f);
        say(FunnyLines.poke());
        DiscoveryLog.add("MARK tap");
    }

    // ------------------------------------------------------------------ snap

    private void snapToEdge(@Nullable Runnable after) {
        if (!shown || monster == null) return;

        int size = monster.getSizePx();
        int screenW = screen().widthPixels;
        boolean goLeft = params.x + size / 2 < screenW / 2;
        int targetX = goLeft ? 0 : Math.max(0, screenW - size);

        if (snapAnimator != null) snapAnimator.cancel();
        if (params.x == targetX) {
            if (after != null) after.run();
            return;
        }

        snapAnimator = ValueAnimator.ofInt(params.x, targetX);
        snapAnimator.setDuration(200);
        snapAnimator.setInterpolator(new DecelerateInterpolator());
        snapAnimator.addUpdateListener(a -> {
            if (monster == null || !monster.isAttachedToWindow()) return;
            params.x = (int) a.getAnimatedValue();
            windowManager.updateViewLayout(monster, params);
        });
        snapAnimator.addListener(new AnimatorListenerAdapter() {
            private boolean canceled;

            @Override
            public void onAnimationCancel(Animator animation) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (!canceled && after != null) after.run();
            }
        });
        snapAnimator.start();
    }

    // ------------------------------------------------------------------ touch

    private class DragListener implements View.OnTouchListener {
        private final int touchSlop = ViewConfiguration.get(OverlayService.this).getScaledTouchSlop();
        private int startX;
        private int startY;
        private float downRawX;
        private float downRawY;
        private boolean dragging;
        private boolean longPressed;

        private final Runnable longPress = () -> {
            longPressed = true;
            monster.bump(1f);
            DiscoveryLog.add("MARK long-press");
            ReelAccessibilityService.dumpNow();
        };

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (snapAnimator != null) snapAnimator.cancel();
                    bubble.hide();
                    startX = params.x;
                    startY = params.y;
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    dragging = false;
                    longPressed = false;
                    handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                    return true;

                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downRawX;
                    float dy = e.getRawY() - downRawY;
                    if (!dragging && Math.hypot(dx, dy) > touchSlop) {
                        dragging = true;
                        handler.removeCallbacks(longPress);
                    }
                    if (dragging) {
                        DisplayMetrics s = screen();
                        int size = monster.getSizePx();
                        params.x = clamp(startX + Math.round(dx), 0, s.widthPixels - size);
                        params.y = clamp(startY + Math.round(dy), 0, s.heightPixels - size);
                        windowManager.updateViewLayout(monster, params);
                    }
                    return true;
                }

                case MotionEvent.ACTION_UP:
                    handler.removeCallbacks(longPress);
                    if (dragging) {
                        snapToEdge(OverlayService.this::captureAnchor);
                    } else if (!longPressed) {
                        v.performClick();
                        onTap();
                    }
                    return true;

                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(longPress);
                    if (dragging) snapToEdge(OverlayService.this::captureAnchor);
                    return true;

                default:
                    return false;
            }
        }
    }

    // ----------------------------------------------------------- notification

    private void promoteToForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW);
        nm.createNotificationChannel(channel);

        PendingIntent open = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent stopIntent = new Intent(this, OverlayService.class).setAction(ACTION_STOP);
        PendingIntent stop = PendingIntent.getService(
                this, 1, stopIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.notification_title))
                .setContentText(getString(R.string.notification_text))
                .setContentIntent(open)
                .addAction(0, getString(R.string.stop), stop)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    // ---------------------------------------------------------------- helpers

    private DisplayMetrics screen() {
        return getResources().getDisplayMetrics();
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(Math.max(min, max), v));
    }
}