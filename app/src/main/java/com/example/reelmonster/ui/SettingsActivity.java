package com.example.reelmonster.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.reelmonster.R;
import com.example.reelmonster.databinding.ActivitySettingsBinding;
import com.example.reelmonster.overlay.OverlayLauncher;
import com.example.reelmonster.tracking.ReelCounter;
import com.example.reelmonster.util.BatteryHelper;
import com.example.reelmonster.util.Prefs;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class SettingsActivity extends AppCompatActivity {

    private ActivitySettingsBinding binding;
    private Prefs prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        prefs = Prefs.get(this);

        binding.switchMonster.setChecked(prefs.isMonsterEnabled());
        binding.switchMonster.setOnCheckedChangeListener((button, on) -> {
            if (on && !Settings.canDrawOverlays(this)) {
                Toast.makeText(this, R.string.needs_overlay_toast, Toast.LENGTH_SHORT).show();
                binding.switchMonster.setChecked(false);
                return;
            }
            OverlayLauncher.setEnabled(this, on);
        });

        binding.switchAlways.setChecked(prefs.isAlwaysShow());
        binding.switchAlways.setOnCheckedChangeListener((button, on) -> prefs.setAlwaysShow(on));

        binding.btnReset.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.reset_title)
                        .setMessage(R.string.reset_message)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.reset,
                                (d, which) -> ReelCounter.get().resetToday())
                        .show());

        binding.btnBattery.setOnClickListener(v -> BatteryHelper.request(this));

        binding.btnDontKill.setOnClickListener(v ->
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com"))));
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean exempt = BatteryHelper.isExempt(this);
        binding.batteryStatus.setText((exempt ? "✓ " : "✗ ")
                + getString(exempt ? R.string.unrestricted : R.string.optimized));
        binding.batteryStatus.setTextColor(getColor(exempt ? R.color.status_ok : R.color.status_bad));
        binding.btnBattery.setVisibility(exempt ? android.view.View.GONE : android.view.View.VISIBLE);
    }
}