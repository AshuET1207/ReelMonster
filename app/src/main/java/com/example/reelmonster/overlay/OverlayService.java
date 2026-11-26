package com.example.reelmonster.overlay;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;

import android.os.Handler;
import android.os.Looper;

import com.example.reelmonster.tracking.ReelAccessibilityService;
import com.example.reelmonster.util.DiscoveryLog;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.example.reelmonster.R;
import com.example.reelmonster.ui.MainActivity;
import com.example.reelmonster.tracking.ReelCounter;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;

import androidx.core.content.ContextCompat;

/**
 * Foreground service that owns the floating monster bubble.
 * Drag to move, release to snap to the nearest screen edge, tap to count +1.
 */
public class OverlayService extends Service {

    public static final String ACTION_START = "com.example.reelmonster.action.START";
    public static final String ACTION_STOP = "com.example.reelmonster.action.STOP";

    private static final String CHANNEL_ID = "monster_overlay";
    private static final int NOTIFICATION_ID = 1;
    private static final int EDGE_MARGIN_DP = 4;

    /** Simple flag so the UI can show status. Good enough for the prototype. */
    private static volatile boolean running = false;

    public static boolean isRunning() {
        return running;
    }

    private WindowManager windowManager;
    private WindowManager.LayoutParams params;
    private MonsterView monster;
    private ValueAnimator snapAnimator;
    private final ReelCounter.Listener counterListener = (c, increased) -> {
        if (monster == null)
            return;
        monster.setCount(c);
        if (increased)
            monster.bump();
    };

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private final BroadcastReceiver dateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // Midnight, manual clock change or time zone change: reload today's row.
            ReelCounter.get().refresh();
        }
    };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        // Must be called quickly after startForegroundService().
        promoteToForeground();

        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (monster == null) {
            addBubble();
        }
        running = true;
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        ReelCounter.get().removeListener(counterListener);
        if (snapAnimator != null) {
            snapAnimator.cancel();
        }
        if (monster != null && windowManager != null) {
            try {
                windowManager.removeView(monster);
                unregisterReceiver(dateReceiver);
            } catch (IllegalArgumentException ignored) {
                // View was already gone.
            }
            monster = null;
        }
        super.onDestroy();
    }

    // ---------------------------------------------------------------- bubble

    private void addBubble() {
        windowManager = (WindowManager) getSystemService(Context.WINDOW_SERVICE);

        monster = new MonsterView(this);
        monster.setCount(ReelCounter.get().getCount());
        ReelCounter.get().addListener(counterListener);

        ReelCounter.get().refresh();

        IntentFilter dateFilter = new IntentFilter();
        dateFilter.addAction(Intent.ACTION_DATE_CHANGED);
        dateFilter.addAction(Intent.ACTION_TIME_CHANGED);
        dateFilter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        ContextCompat.registerReceiver(this, dateReceiver, dateFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED);

        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = screen().widthPixels - monster.getSizePx() - dp(EDGE_MARGIN_DP);
        params.y = screen().heightPixels / 3;

        monster.setOnTouchListener(new DragListener());
        windowManager.addView(monster, params);
    }

    private void onTap() {
        monster.bump();
        DiscoveryLog.add("MARK tap");
    }

    private void snapToEdge() {
        int size = monster.getSizePx();
        int margin = dp(EDGE_MARGIN_DP);
        int screenW = screen().widthPixels;
        boolean goLeft = params.x + size / 2 < screenW / 2;
        int targetX = goLeft ? margin : screenW - size - margin;

        if (snapAnimator != null) {
            snapAnimator.cancel();
        }
        snapAnimator = ValueAnimator.ofInt(params.x, targetX);
        snapAnimator.setDuration(200);
        snapAnimator.setInterpolator(new DecelerateInterpolator());
        snapAnimator.addUpdateListener(a -> {
            if (monster == null || !monster.isAttachedToWindow()) {
                return;
            }
            params.x = (int) a.getAnimatedValue();
            windowManager.updateViewLayout(monster, params);
        });
        snapAnimator.start();
    }

    private class DragListener implements View.OnTouchListener {
        private final int touchSlop = ViewConfiguration.get(OverlayService.this).getScaledTouchSlop();
        private final Handler handler = new Handler(Looper.getMainLooper());
        private int startX;
        private int startY;
        private float downRawX;
        private float downRawY;
        private boolean dragging;
        private boolean longPressed;

        private final Runnable longPress = () -> {
            longPressed = true;
            monster.bump();
            DiscoveryLog.add("MARK long-press");
            ReelAccessibilityService.dumpNow();
        };

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (snapAnimator != null) {
                        snapAnimator.cancel();
                    }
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
                        snapToEdge();
                    } else if (!longPressed) {
                        v.performClick();
                        onTap();
                    }
                    return true;

                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(longPress);
                    if (dragging) {
                        snapToEdge();
                    }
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

    private int dp(int value) {
        return Math.round(value * screen().density);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}