package com.reclaim.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import com.reclaim.app.util.UiAnimations;

import java.util.Random;

public class FiberSplashView extends View {
    private static final int STRANDS = 180;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();
    private final Path path = new Path();
    private final float[] phase = new float[STRANDS];
    private final float[] speed = new float[STRANDS];
    private final float[] amp = new float[STRANDS];
    private final float[] freq = new float[STRANDS];
    private final float[] baseY = new float[STRANDS];
    private final int[] color = new int[STRANDS];
    private final int[] alpha = new int[STRANDS];
    private final float[] stroke = new float[STRANDS];
    private final long start = System.currentTimeMillis();
    private final boolean animateMotion;
    private boolean running = true;

    private static final int[] PALETTE = {
            0xFF1F6F54, 0xFF2E8B6A, 0xFF4FAF87, 0xFF7FC9A8,
            0xFFA8D8C0, 0xFFDCEFE4, 0xFF256B52, 0xFFD96D45
    };

    public FiberSplashView(Context c, AttributeSet a) {
        super(c, a);
        animateMotion = UiAnimations.animationsEnabled(c);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        Random r = new Random(42);
        for (int i = 0; i < STRANDS; i++) {
            phase[i] = r.nextFloat() * 6.28f;
            speed[i] = 0.25f + r.nextFloat() * 1.1f;
            amp[i] = 32f + r.nextFloat() * 110f;
            freq[i] = 0.002f + r.nextFloat() * 0.005f;
            baseY[i] = r.nextFloat();
            // Keep terracotta accent rare and luminous
            int idx = (i % 18 == 0) ? PALETTE.length - 1 : r.nextInt(PALETTE.length - 1);
            color[i] = PALETTE[idx];
            alpha[i] = 40 + r.nextInt(140);
            stroke[i] = 0.8f + r.nextFloat() * 1.6f;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            bgPaint.setShader(new LinearGradient(
                    0f, 0f, w * 0.6f, h,
                    new int[]{0xFF0A241A, 0xFF133B2C, 0xFF0D2B20},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
        }
    }

    public void stop() {
        running = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        android.util.Log.e("ReClaimFiber", "onDraw w=" + getWidth() + " h=" + getHeight());
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        canvas.drawRect(0, 0, w, h, bgPaint);
        if (running && animateMotion) {
            postInvalidateOnAnimation();
        }

        float t = animateMotion ? (System.currentTimeMillis() - start) / 1000f : 0.4f;
        for (int i = 0; i < STRANDS; i++) {
            float y0 = baseY[i] * h;
            paint.setColor(color[i]);
            paint.setAlpha(alpha[i]);
            paint.setStrokeWidth(stroke[i]);
            path.reset();
            path.moveTo(0, y0);
            for (int x = 0; x <= w; x += 16) {
                float a = amp[i];
                float y = y0
                        + (float) Math.sin(x * freq[i] + t * speed[i] + phase[i]) * a
                        + (float) Math.sin(x * freq[i] * 0.5f - t * speed[i] * 0.7f + phase[i] * 1.3f) * (a * 0.35f)
                        + (float) Math.sin(t * 0.6f + i) * 6f;
                path.lineTo(x, y);
            }
            canvas.drawPath(path, paint);
        }
        if (running && animateMotion) {
            postInvalidateDelayed(16);
        }
    }
}
