package com.example.reelmonster.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.color.MaterialColors;

import java.util.Collections;
import java.util.List;

/** Seven vertical bars with a count above each and a day label below. */
public class WeekChartView extends View {

    public static final class Bar {
        public final String label;
        public final int count;
        public final boolean today;

        public Bar(String label, int count, boolean today) {
            this.label = label;
            this.count = count;
            this.today = today;
        }
    }

    private final Paint barToday = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barOther = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barEmpty = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valueText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelTodayText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private List<Bar> bars = Collections.emptyList();

    public WeekChartView(Context context) {
        this(context, null);
    }

    public WeekChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        int primary = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorPrimary, 0xFF7C4DFF);
        int onSurface = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, 0xFF222222);
        int onSurfaceVariant = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF666666);

        barToday.setColor(primary);
        barOther.setColor(ColorUtils.setAlphaComponent(primary, 110));
        barEmpty.setColor(ColorUtils.setAlphaComponent(onSurface, 40));

        valueText.setColor(onSurface);
        valueText.setTextAlign(Paint.Align.CENTER);
        valueText.setTextSize(sp(12));
        valueText.setTypeface(Typeface.DEFAULT_BOLD);

        labelText.setColor(onSurfaceVariant);
        labelText.setTextAlign(Paint.Align.CENTER);
        labelText.setTextSize(sp(12));

        labelTodayText.setColor(primary);
        labelTodayText.setTextAlign(Paint.Align.CENTER);
        labelTodayText.setTextSize(sp(12));
        labelTodayText.setTypeface(Typeface.DEFAULT_BOLD);
    }

    public void setBars(List<Bar> bars) {
        this.bars = bars == null ? Collections.emptyList() : bars;

        StringBuilder desc = new StringBuilder("Reels in the last 7 days: ");
        for (int i = 0; i < this.bars.size(); i++) {
            Bar b = this.bars.get(i);
            if (i > 0) desc.append(", ");
            desc.append(b.label).append(' ').append(b.count);
        }
        setContentDescription(desc.toString());
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bars.isEmpty()) return;

        float w = getWidth();
        float h = getHeight();
        float valueArea = dp(22);
        float labelArea = dp(22);
        float chartTop = valueArea;
        float chartBottom = h - labelArea;
        float chartH = chartBottom - chartTop;

        int max = 1;
        for (Bar b : bars) {
            max = Math.max(max, b.count);
        }

        float slot = w / bars.size();
        float barW = Math.min(slot * 0.56f, dp(36));
        float radius = barW / 3f;

        for (int i = 0; i < bars.size(); i++) {
            Bar b = bars.get(i);
            float cx = slot * i + slot / 2f;

            float barH = b.count == 0
                    ? dp(3)
                    : Math.max(dp(6), chartH * b.count / max);
            float top = chartBottom - barH;

            Paint p = b.count == 0 ? barEmpty : (b.today ? barToday : barOther);
            rect.set(cx - barW / 2f, top, cx + barW / 2f, chartBottom);
            canvas.drawRoundRect(rect, radius, radius, p);

            if (b.count > 0) {
                canvas.drawText(String.valueOf(b.count), cx, top - dp(4), valueText);
            }
            canvas.drawText(b.label, cx, h - dp(5), b.today ? labelTodayText : labelText);
        }
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}