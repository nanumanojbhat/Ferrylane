package io.ferrylane.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

final class MixBar extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final long[] bytes;

    MixBar(Context c, long[] bytesPerKind) {
        super(c);
        bytes = bytesPerKind;
    }

    @Override protected void onDraw(Canvas canvas) {
        long total = 0;
        int parts = 0;
        for (long b : bytes) { total += b; if (b > 0) parts++; }
        if (total == 0) return;
        float h = getHeight(), gap = h / 3, min = h, x = 0;
        float room = getWidth() - gap * (parts - 1) - min * parts;
        for (Kind k : Kind.values()) {
            if (bytes[k.ordinal()] == 0) continue;
            float w = min + room * bytes[k.ordinal()] / total;
            paint.setColor(k.color);
            canvas.drawRoundRect(x, 0, x + w, h, h / 2, h / 2, paint);
            x += w + gap;
        }
    }
}
