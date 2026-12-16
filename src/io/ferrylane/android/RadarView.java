package io.ferrylane.android;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

final class RadarView extends View {
    enum State { IDLE, LIVE, BUSY }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final int accent;
    private final ValueAnimator clock = ValueAnimator.ofFloat(0, 1);
    private State state = State.IDLE;
    private float phase;

    RadarView(Context c, int accent) {
        super(c);
        this.accent = accent;
        clock.setDuration(2400);
        clock.setRepeatCount(ValueAnimator.INFINITE);
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
        setContentDescription("Add files");
    }

    void state(State s) {
        if (s == state) return;
        state = s;
        sync();
        invalidate();
    }

    private void sync() {
        if (state != State.IDLE && isAttachedToWindow()) {
            if (!clock.isStarted()) clock.start();
        } else {
            clock.cancel();
            phase = 0;
        }
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); sync(); }
    @Override protected void onDetachedFromWindow() { clock.cancel(); super.onDetachedFromWindow(); }

    @Override protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, max = Math.min(cx, cy);
        if (max <= 0) return;
        float core = max * 0.38f;
        int rgb = accent & 0x00FFFFFF;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(max * 0.012f);
        for (int i = 0; i < 3; i++) {
            float f = state == State.IDLE ? (i + 1) / 3.4f : (phase + i / 3f) % 1f;
            int alpha = state == State.IDLE ? 46 - i * 10 : (int) (150 * (1 - f));
            paint.setColor(rgb | (Math.max(0, alpha) << 24));
            canvas.drawCircle(cx, cy, core + (max * 0.96f - core) * f, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF000000);
        paint.setShader(new RadialGradient(cx - core * 0.4f, cy - core * 0.5f, core * 2,
                0xFF000000 | mix(rgb, 0xFFFFFF, 0.35f), accent, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, core, paint);
        paint.setShader(null);

        float u = core * 0.5f;
        arrow.rewind();
        arrow.moveTo(cx, cy - u);
        arrow.lineTo(cx + u * 0.72f, cy - u * 0.1f);
        arrow.lineTo(cx + u * 0.26f, cy - u * 0.1f);
        arrow.lineTo(cx + u * 0.26f, cy + u * 0.85f);
        arrow.lineTo(cx - u * 0.26f, cy + u * 0.85f);
        arrow.lineTo(cx - u * 0.26f, cy - u * 0.1f);
        arrow.lineTo(cx - u * 0.72f, cy - u * 0.1f);
        arrow.close();
        paint.setColor(0xFFFFFFFF);
        canvas.drawPath(arrow, paint);

        if (state == State.BUSY) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(max * 0.045f);
            paint.setColor(accent);
            float r = core + max * 0.09f;
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, phase * 720, 100, false, paint);
        }
    }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int x = (a >> shift) & 255, y = (b >> shift) & 255;
            out |= (int) (x + (y - x) * t) << shift;
        }
        return out;
    }
}
