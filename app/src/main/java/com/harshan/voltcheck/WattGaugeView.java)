package com.harshan.voltcheck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class WattGaugeView extends View {

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sparkFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();

    private final List<Float> history = new ArrayList<>();
    private float animatedWatts = 0f;
    private float maxWatts = 65f;
    private float pulsePhase = 0f;
    private boolean charging = false;
    private int accentColor = 0xFF3FB950;
    private String tierText = "READY";

    public WattGaugeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(26f);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(0xFF21262D);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(26f);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(3.5f);

        sparkPaint.setStyle(Paint.Style.STROKE);
        sparkPaint.setStrokeWidth(5f);
        sparkPaint.setStrokeCap(Paint.Cap.ROUND);
        sparkPaint.setStrokeJoin(Paint.Join.ROUND);

        sparkFillPaint.setStyle(Paint.Style.FILL);

        valuePaint.setColor(Color.WHITE);
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setFakeBoldText(true);

        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setFakeBoldText(true);
    }

    public void setTelemetry(float watts, float tempC, boolean isCharging) {
        this.charging = isCharging;
        float clamped = Math.max(0f, watts);
        if (clamped > maxWatts) {
            maxWatts = ((float) Math.ceil(clamped / 10f)) * 10f;
        }

        if (!isCharging) {
            accentColor = 0xFF8B949E;
            tierText = "DISCHARGING";
        } else if (tempC >= 41f) {
            accentColor = 0xFFFF7B72;
            tierText = "THERMAL GUARD";
        } else if (clamped >= 18f) {
            accentColor = 0xFF3FB950;
            tierText = "SUPERVOOC / FAST";
        } else if (clamped >= 8f) {
            accentColor = 0xFF58A6FF;
            tierText = "FAST CHARGE";
        } else {
            accentColor = 0xFFD29922;
            tierText = "SLOW / TRICKLE";
        }

        history.add(clamped);
        if (history.size() > 60) {
            history.remove(0);
        }

        ValueAnimator anim = ValueAnimator.ofFloat(animatedWatts, clamped);
        anim.setDuration(420);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            animatedWatts = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    public void stepPulse() {
        pulsePhase += charging ? 0.16f : 0.04f;
        if (pulsePhase > (float) (Math.PI * 2)) {
            pulsePhase -= (float) (Math.PI * 2);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h * 0.43f;
        float radius = Math.min(w, h) * 0.31f;

        float wave = (float) Math.sin(pulsePhase);
        ringPaint.setColor(accentColor);
        ringPaint.setAlpha(charging ? (int) (70 + (wave + 1f) * 45) : 30);
        canvas.drawCircle(cx, cy, radius + 20f + wave * 8f, ringPaint);

        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
        canvas.drawArc(arcRect, 135f, 270f, false, trackPaint);

        float ratio = Math.min(1f, animatedWatts / maxWatts);
        arcPaint.setShader(new LinearGradient(
                cx - radius, cy, cx + radius, cy,
                new int[]{0xFF58A6FF, accentColor},
                null, Shader.TileMode.CLAMP));
        canvas.drawArc(arcRect, 135f, 270f * ratio, false, arcPaint);
        arcPaint.setShader(null);

        valuePaint.setTextSize(radius * 0.46f);
        canvas.drawText(String.format(Locale.US, "%.1f W", animatedWatts), cx, cy + 12f, valuePaint);

        labelPaint.setColor(accentColor);
        labelPaint.setTextSize(radius * 0.17f);
        canvas.drawText(tierText, cx, cy + radius * 0.50f, labelPaint);

        if (history.size() > 1) {
            float left = w * 0.06f;
            float right = w * 0.94f;
            float top = h * 0.79f;
            float height = h * 0.16f;
            float step = (right - left) / (history.size() - 1);

            sparkPaint.setColor(accentColor);
            sparkFillPaint.setColor(accentColor);
            sparkFillPaint.setAlpha(38);

            for (int i = 0; i < history.size() - 1; i++) {
                float x1 = left + i * step;
                float x2 = left + (i + 1) * step;
                float y1 = top + height - (Math.min(1f, history.get(i) / maxWatts) * height);
                float y2 = top + height - (Math.min(1f, history.get(i + 1) / maxWatts) * height);
                canvas.drawLine(x1, y1, x2, y2, sparkPaint);
            }
        }
    }
}
