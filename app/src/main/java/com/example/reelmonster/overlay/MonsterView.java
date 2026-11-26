package com.example.reelmonster.overlay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.View;

/**
 * The cute monster bubble: a purple blob with eyes, a smile and a count badge.
 * Pure drawing. Dragging and tapping are handled by OverlayService.
 */
public class MonsterView extends View {

    public static final int SIZE_DP = 72;

    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ear = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint eyeWhite = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pupil = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mouth = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mouthRect = new RectF();

    private final int sizePx;
    private int count = 0;

    public MonsterView(Context context) {
        super(context);
        sizePx = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, SIZE_DP, getResources().getDisplayMetrics()));

        body.setColor(0xFF7C4DFF);
        ear.setColor(0xFF512DA8);
        eyeWhite.setColor(0xFFFFFFFF);
        pupil.setColor(0xFF212121);

        mouth.setColor(0xFF212121);
        mouth.setStyle(Paint.Style.STROKE);
        mouth.setStrokeCap(Paint.Cap.ROUND);

        badge.setColor(0xFFFF5252);
        badgeText.setColor(0xFFFFFFFF);
        badgeText.setTextAlign(Paint.Align.CENTER);
        badgeText.setFakeBoldText(true);
    }

    public int getSizePx() {
        return sizePx;
    }

    public void setCount(int count) {
        this.count = count;
        invalidate();
    }

    /** Small squish animation, used when the count changes. */
    public void bump() {
        animate().cancel();
        animate().scaleX(1.2f).scaleY(1.2f).setDuration(80)
                .withEndAction(() -> animate().scaleX(1f).scaleY(1f).setDuration(120).start())
                .start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(sizePx, sizePx);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();

        // Ears
        canvas.drawCircle(w * 0.24f, h * 0.20f, w * 0.10f, ear);
        canvas.drawCircle(w * 0.76f, h * 0.20f, w * 0.10f, ear);

        // Body
        canvas.drawCircle(w * 0.5f, h * 0.52f, w * 0.40f, body);

        // Eyes
        canvas.drawCircle(w * 0.38f, h * 0.44f, w * 0.10f, eyeWhite);
        canvas.drawCircle(w * 0.62f, h * 0.44f, w * 0.10f, eyeWhite);
        canvas.drawCircle(w * 0.39f, h * 0.45f, w * 0.045f, pupil);
        canvas.drawCircle(w * 0.63f, h * 0.45f, w * 0.045f, pupil);

        // Smile
        mouth.setStrokeWidth(w * 0.035f);
        mouthRect.set(w * 0.36f, h * 0.50f, w * 0.64f, h * 0.70f);
        canvas.drawArc(mouthRect, 20f, 140f, false, mouth);

        // Count badge (bottom right)
        float bx = w * 0.80f;
        float by = h * 0.80f;
        float br = w * 0.19f;
        canvas.drawCircle(bx, by, br, badge);

        String text = String.valueOf(count);
        float textSize = text.length() <= 2 ? w * 0.22f : (text.length() == 3 ? w * 0.16f : w * 0.12f);
        badgeText.setTextSize(textSize);
        Paint.FontMetrics fm = badgeText.getFontMetrics();
        float textY = by - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(text, bx, textY, badgeText);
    }
}