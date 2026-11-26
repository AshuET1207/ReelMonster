package com.example.reelmonster.overlay;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.Random;

/**
 * The monster. The view is 1.2x the body size so squishing and bobbing happen
 * inside it.
 * Dragging and tapping are handled by OverlayService.
 */
public class MonsterView extends View {

    public static final int BASE_DP = 72;
    /** View side divided by body side. */
    private static final float PAD = 1.2f;

    private final Paint body = paint(0xFF7C4DFF);
    private final Paint ear = paint(0xFF512DA8);
    private final Paint cheek = paint(0x77FF8AA8);
    private final Paint eyeWhite = paint(0xFFFFFFFF);
    private final Paint pupil = paint(0xFF212121);
    private final Paint glowOuter = paint(0x55FFEE58);
    private final Paint glowInner = paint(0xFFFFEE58);
    private final Paint bag = paint(0x66000000);
    private final Paint mouthStroke = paint(0xFF212121);
    private final Paint mouthFill = paint(0xFF212121);
    private final Paint teeth = paint(0xFFFFFFFF);
    private final Paint tongue = paint(0xFFFF6E7F);
    private final Paint badgeRing = paint(0xFFFFFFFF);
    private final Paint badge = paint(0xFFFF5252);
    private final Paint badgeText = paint(0xFFFFFFFF);

    private final RectF oval = new RectF();
    private final Path wave = new Path();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random rng = new Random();

    private final float basePx;

    private MonsterStage look = MonsterStage.SNACK;
    private float scale = 1f;
    private int count = 0;
    private boolean talking = false;
    private boolean blinking = false;

    private float bobPhase = 0f;
    private float squishT = 1f; // 1 = no squish running
    private float squishStrength = 1f;
    private ValueAnimator idleAnim;
    private ValueAnimator squishAnim;

    private final Runnable blinkOn = () -> {
        blinking = true;
        invalidate();
        handler.postDelayed(this.blinkOff, 130);
    };
    private final Runnable blinkOff = () -> {
        blinking = false;
        invalidate();
        scheduleBlink();
    };

    public MonsterView(Context context) {
        super(context);
        basePx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, BASE_DP, getResources().getDisplayMetrics());

        mouthStroke.setStyle(Paint.Style.STROKE);
        mouthStroke.setStrokeCap(Paint.Cap.ROUND);
        bag.setStyle(Paint.Style.STROKE);
        bag.setStrokeCap(Paint.Cap.ROUND);
        badgeText.setTextAlign(Paint.Align.CENTER);
        badgeText.setFakeBoldText(true);
        setLook(MonsterStage.SNACK);
    }

    private static Paint paint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        return p;
    }

    // ------------------------------------------------------------------ state

    /** Side of the whole view in pixels, for the current scale. */
    public int getSizePx() {
        return Math.round(basePx * scale * PAD);
    }

    public float getScale() {
        return scale;
    }

    /** Changes the size. The caller must update the window layout afterwards. */
    public void setScale(float scale) {
        this.scale = scale;
        requestLayout();
        invalidate();
    }

    /** Changes colours and face. Size is controlled separately by setScale(). */
    public void setLook(MonsterStage stage) {
        look = stage;
        body.setColor(stage.body);
        ear.setColor(stage.ear);
        mouthStroke.setColor(stage.ink);
        mouthFill.setColor(stage.ink);
        invalidate();
    }

    public void setCount(int count) {
        this.count = count;
        invalidate();
    }

    public void setTalking(boolean talking) {
        this.talking = talking;
        invalidate();
    }

    public void bump() {
        bump(1f);
    }

    /** Boing. 1 = normal reel, 2 = big (stage change), 0.8 = gentle poke. */
    public void bump(float strength) {
        squishStrength = strength;
        if (squishAnim != null)
            squishAnim.cancel();
        squishAnim = ValueAnimator.ofFloat(0f, 1f);
        squishAnim.setDuration(340);
        squishAnim.addUpdateListener(a -> {
            squishT = (float) a.getAnimatedValue();
            invalidate();
        });
        squishAnim.start();
    }

    // -------------------------------------------------------------- lifecycle

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        idleAnim = ValueAnimator.ofFloat(0f, 1f);
        idleAnim.setDuration(2600);
        idleAnim.setRepeatCount(ValueAnimator.INFINITE);
        idleAnim.setInterpolator(new LinearInterpolator());
        idleAnim.addUpdateListener(a -> {
            bobPhase = (float) a.getAnimatedValue();
            invalidate();
        });
        idleAnim.start();
        scheduleBlink();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (idleAnim != null)
            idleAnim.cancel();
        if (squishAnim != null)
            squishAnim.cancel();
        handler.removeCallbacks(blinkOn);
        handler.removeCallbacks(blinkOff);
        blinking = false;
        super.onDetachedFromWindow();
    }

    private void scheduleBlink() {
        handler.postDelayed(blinkOn, 2200 + rng.nextInt(3200));
    }

    // ---------------------------------------------------------------- drawing

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = getSizePx();
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float v = getWidth();
        float s = v / PAD; // side of the body square
        float off = (v - s) / 2f;
        float k = squish();
        float bob = (float) Math.sin(bobPhase * 2 * Math.PI) * 0.02f * s;

        canvas.save();
        canvas.translate(off, off + bob);
        canvas.scale(1f + k, 1f - k, s / 2f, s * 0.92f); // squish around the "feet"
        drawEars(canvas, s);
        canvas.drawCircle(s * 0.5f, s * 0.52f, s * 0.40f, body);
        if (look.cheeks) {
            canvas.drawCircle(s * 0.26f, s * 0.60f, s * 0.06f, cheek);
            canvas.drawCircle(s * 0.74f, s * 0.60f, s * 0.06f, cheek);
        }
        drawEyes(canvas, s);
        drawMouth(canvas, s);
        drawBadge(canvas, s);
        canvas.restore();
    }

    /** Damped wobble: positive squashes vertically, negative stretches. */
    private float squish() {
        if (squishT >= 1f)
            return 0f;
        return (float) (Math.sin(squishT * 3 * Math.PI) * (1 - squishT)) * 0.15f * squishStrength;
    }

    private void drawEars(Canvas c, float s) {
        c.drawCircle(s * 0.24f, s * 0.20f, s * 0.10f, ear);
        c.drawCircle(s * 0.76f, s * 0.20f, s * 0.10f, ear);
    }

    private void drawEyes(Canvas c, float s) {
        float ey = s * 0.44f;
        mouthStroke.setStrokeWidth(s * 0.035f);
        bag.setStrokeWidth(s * 0.03f);

        for (float ex : new float[] { s * 0.38f, s * 0.62f }) {
            if (blinking) {
                c.drawLine(ex - s * 0.08f, ey, ex + s * 0.08f, ey, mouthStroke);
                continue;
            }
            switch (look.eyes) {
                case NORMAL:
                    c.drawCircle(ex, ey, s * 0.10f, eyeWhite);
                    c.drawCircle(ex + s * 0.01f, ey + s * 0.01f, s * 0.045f, pupil);
                    break;

                case TIRED:
                    c.drawCircle(ex, ey, s * 0.10f, eyeWhite);
                    c.drawCircle(ex, ey + s * 0.03f, s * 0.04f, pupil);
                    // Heavy eyelid: top half of the eye painted with body colour.
                    oval.set(ex - s * 0.101f, ey - s * 0.101f, ex + s * 0.101f, ey + s * 0.101f);
                    c.drawArc(oval, 180f, 180f, true, body);
                    c.drawLine(ex - s * 0.10f, ey, ex + s * 0.10f, ey, mouthStroke);
                    // Eye bag.
                    oval.set(ex - s * 0.11f, ey - s * 0.08f, ex + s * 0.11f, ey + s * 0.12f);
                    c.drawArc(oval, 20f, 140f, false, bag);
                    break;

                case WILD:
                    c.drawCircle(ex, ey, s * 0.115f, eyeWhite);
                    c.drawCircle(ex, ey, s * 0.02f, pupil);
                    break;

                case GLOW:
                    c.drawCircle(ex, ey, s * 0.14f, glowOuter);
                    c.drawCircle(ex, ey, s * 0.085f, glowInner);
                    break;
            }
        }
    }

    private void drawMouth(Canvas c, float s) {
        mouthStroke.setStrokeWidth(s * 0.035f);

        if (talking && look.mouth != MonsterStage.Mouth.OPEN) {
            oval.set(s * 0.42f, s * 0.56f, s * 0.58f, s * 0.72f);
            c.drawOval(oval, mouthFill);
            c.drawCircle(s * 0.5f, s * 0.69f, s * 0.035f, tongue);
            return;
        }

        switch (look.mouth) {
            case SMILE:
                oval.set(s * 0.36f, s * 0.50f, s * 0.64f, s * 0.70f);
                c.drawArc(oval, 20f, 140f, false, mouthStroke);
                break;

            case GRIN:
                oval.set(s * 0.34f, s * 0.54f, s * 0.66f, s * 0.74f);
                c.drawArc(oval, 0f, 180f, true, mouthFill);
                c.drawCircle(s * 0.5f, s * 0.70f, s * 0.035f, tongue);
                break;

            case FLAT:
                c.drawLine(s * 0.40f, s * 0.65f, s * 0.60f, s * 0.66f, mouthStroke);
                break;

            case OPEN:
                oval.set(s * 0.38f, s * 0.54f, s * 0.62f, s * 0.77f);
                c.drawOval(oval, mouthFill);
                c.drawRect(s * 0.43f, s * 0.555f, s * 0.57f, s * 0.59f, teeth);
                c.drawCircle(s * 0.5f, s * 0.72f, s * 0.04f, tongue);
                break;

            case WAVY:
                wave.reset();
                wave.moveTo(s * 0.34f, s * 0.64f);
                wave.quadTo(s * 0.42f, s * 0.57f, s * 0.50f, s * 0.64f);
                wave.quadTo(s * 0.58f, s * 0.71f, s * 0.66f, s * 0.64f);
                c.drawPath(wave, mouthStroke);
                break;
        }
    }

    private void drawBadge(Canvas c, float s) {
        float bx = s * 0.80f;
        float by = s * 0.80f;
        float br = s * 0.19f;
        c.drawCircle(bx, by, br + s * 0.02f, badgeRing);
        c.drawCircle(bx, by, br, badge);

        String text = String.valueOf(count);
        float size = text.length() <= 2 ? s * 0.22f : (text.length() == 3 ? s * 0.16f : s * 0.12f);
        badgeText.setTextSize(size);
        Paint.FontMetrics fm = badgeText.getFontMetrics();
        c.drawText(text, bx, by - (fm.ascent + fm.descent) / 2f, badgeText);
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (idleAnim == null)
            return;
        if (visibility == View.VISIBLE) {
            if (idleAnim.isPaused())
                idleAnim.resume();
        } else if (idleAnim.isRunning()) {
            idleAnim.pause();
        }
    }
}