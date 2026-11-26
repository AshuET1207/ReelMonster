package com.example.reelmonster.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.reelmonster.databinding.ActivityDebugLogBinding;
import com.example.reelmonster.util.DiscoveryLog;

public class DebugLogActivity extends AppCompatActivity {

    private ActivityDebugLogBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDebugLogBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnRefresh.setOnClickListener(v -> refresh());

        binding.btnCopy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("ReelMonster log", DiscoveryLog.dump()));
            Toast.makeText(this, "Log copied", Toast.LENGTH_SHORT).show();
        });

        binding.btnClear.setOnClickListener(v -> {
            DiscoveryLog.clear();
            com.example.reelmonster.tracking.ReelCounter.get().resetToday();
            refresh();
        });

        binding.btnPlus10.setOnClickListener(v -> {
            for (int i = 0; i < 10; i++) {
                com.example.reelmonster.tracking.ReelCounter.get().onNewReel("debug");
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        binding.logText.setText(DiscoveryLog.dump());
        binding.scroll.post(() -> binding.scroll.fullScroll(android.view.View.FOCUS_DOWN));
    }
}