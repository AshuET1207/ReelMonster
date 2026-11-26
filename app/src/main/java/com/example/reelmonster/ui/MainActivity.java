package com.example.reelmonster.ui;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.reelmonster.R;
import com.example.reelmonster.data.DailyStats;
import com.example.reelmonster.databinding.ActivityMainBinding;
import com.example.reelmonster.tracking.ReelAccessibilityService;
import com.example.reelmonster.util.TimeFormat;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.example.reelmonster.overlay.OverlayService;
import com.example.reelmonster.overlay.OverlayLauncher;
import com.example.reelmonster.util.BatteryHelper;

/** Dashboard: today's numbers, the 7-day chart and a setup status card. */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private DashboardViewModel vm;

    private final ActivityResultLauncher<String> notificationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                // The service runs either way; without this the notification is just hidden.
            });

    /**
     * Midnight, manual clock change or time zone change: move the dashboard to the
     * new day.
     */
    private final BroadcastReceiver dateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            vm.refreshDate();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        vm = new ViewModelProvider(this).get(DashboardViewModel.class);

        vm.today.observe(this, s -> {
            binding.todayCount.setText(String.valueOf(s == null ? 0 : s.count));
            binding.timeLost.setText(TimeFormat.format(s == null ? 0 : s.millisLost));
        });
        vm.week.observe(this, this::renderWeek);

        binding.btnOverlay.setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))));

        binding.btnAccessibility
                .setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        binding.btnToggle.setOnClickListener(v -> toggleMonster());

        binding.btnDebug.setOnClickListener(v -> startActivity(new Intent(this, DebugLogActivity.class)));

        binding.btnBattery.setOnClickListener(v -> BatteryHelper.request(this));
        binding.btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_DATE_CHANGED);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        ContextCompat.registerReceiver(this, dateReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED);
        vm.refreshDate();
    }

    @Override
    protected void onStop() {
        unregisterReceiver(dateReceiver);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        // The accessibility service can connect a moment after we return from Settings.
        binding.getRoot().postDelayed(this::refreshStatus, 600);
    }

    // ------------------------------------------------------------------ chart

    private void renderWeek(List<DailyStats> rows) {
        LocalDate today = LocalDate.parse(vm.getTodayDate());

        Map<String, DailyStats> byDate = new HashMap<>();
        if (rows != null) {
            for (DailyStats s : rows) {
                byDate.put(s.date, s);
            }
        }

        List<WeekChartView.Bar> bars = new ArrayList<>();
        int totalCount = 0;
        long totalMillis = 0;
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            DailyStats s = byDate.get(d.toString());
            int c = s == null ? 0 : s.count;
            totalCount += c;
            totalMillis += s == null ? 0 : s.millisLost;
            String label = d.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.getDefault());
            bars.add(new WeekChartView.Bar(label, c, i == 0));
        }

        binding.weekChart.setBars(bars);
        binding.weekSummary.setText(
                getString(R.string.week_summary, totalCount, TimeFormat.format(totalMillis)));
    }

    // ----------------------------------------------------------------- status

    private void refreshStatus() {
        boolean canDraw = Settings.canDrawOverlays(this);
        boolean a11y = ReelAccessibilityService.isConnected();
        boolean running = OverlayService.isRunning();
        boolean battery = BatteryHelper.isExempt(this);

        setRow(binding.rowOverlayStatus, canDraw, R.string.granted, R.string.missing);
        setRow(binding.rowAccessibilityStatus, a11y, R.string.connected, R.string.not_connected);
        setRow(binding.rowBubbleStatus, running, R.string.running, R.string.stopped);
        setRow(binding.rowBatteryStatus, battery, R.string.unrestricted, R.string.optimized);

        binding.btnOverlay.setVisibility(canDraw ? android.view.View.GONE : android.view.View.VISIBLE);
        binding.btnAccessibility.setVisibility(a11y ? android.view.View.GONE : android.view.View.VISIBLE);
        binding.btnBattery.setVisibility(battery ? android.view.View.GONE : android.view.View.VISIBLE);

        binding.btnToggle.setText(running ? R.string.stop_monster : R.string.start_monster);
        binding.btnToggle.setEnabled(running || canDraw);

        // Battery is recommended, not required, so it does not block "all set".
        binding.statusSummary.setText(canDraw && a11y ? R.string.all_set : R.string.setup_needed);
    }

    private void setRow(TextView view, boolean ok, int okText, int badText) {
        view.setText((ok ? "✓ " : "✗ ") + getString(ok ? okText : badText));
        view.setTextColor(ContextCompat.getColor(this, ok ? R.color.status_ok : R.color.status_bad));
    }

    private void toggleMonster() {
        if (OverlayService.isRunning()) {
            OverlayLauncher.setEnabled(this, false);
        } else {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, R.string.needs_overlay_toast, Toast.LENGTH_SHORT).show();
                return;
            }
            requestNotificationPermissionIfNeeded();
            OverlayLauncher.setEnabled(this, true);
        }
        binding.getRoot().postDelayed(this::refreshStatus, 300);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this,
                        Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }
}