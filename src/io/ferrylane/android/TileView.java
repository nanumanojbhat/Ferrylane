package io.ferrylane.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.View;
import io.ferrylane.core.Item;

final class TileView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF box = new RectF();
    private final Rect source = new Rect();
    private final float dp;
    private final int accent;

    private Item item;
    private Bitmap bitmap;
    private String more;
    private boolean selected;
    private int drawnProgress = -1;

    TileView(Context c, int accent) {
        super(c);
        this.accent = accent;
        dp = c.getResources().getDisplayMetrics().density;
        setFocusable(true);
    }

    int itemId() { Item i = item; return i == null ? -1 : i.id; }

    void bind(Item i, boolean isSelected, String overflow) {
        boolean changed = item != i;
        item = i;
        selected = isSelected;
        more = overflow;
        if (changed) {
            bitmap = null;
            drawnProgress = -1;
            if (i instanceof UriItem && (Kind.of(i) == Kind.PHOTO || Kind.of(i) == Kind.VIDEO)) {
                Thumbs.into(getContext(), (UriItem) i, this);
            }
        }
        setContentDescription(overflow != null ? overflow + " more files" : i.name()
                + (i.size < 0 ? "" : ", " + Formatter.formatShortFileSize(getContext(), i.size)));
        setSelected(isSelected);
        invalidate();
    }

    void picture(int id, Bitmap b) {
        if (itemId() != id) return;
        bitmap = b;
        invalidate();
    }

    void tick() {
        if (item != null && progress() != drawnProgress) invalidate();
    }

    private int progress() {
        if (item.done <= 0) return 0;
        return item.size <= 0 ? 0 : (int) Math.min(100, item.done * 100 / item.size);
    }

    @Override protected void onMeasure(int w, int h) {
        int side = MeasureSpec.getSize(w);
        setMeasuredDimension(side, side);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (item == null) return;
        float w = getWidth(), h = getHeight(), r = 16 * dp;
        float inset = selected ? 7 * dp : 0;
        box.set(inset, inset, w - inset, h - inset);
        clip.rewind();
        clip.addRoundRect(box, r, r, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clip);

        Kind kind = Kind.of(item);
        if (bitmap != null) {
            int side = Math.min(bitmap.getWidth(), bitmap.getHeight());
            int x = (bitmap.getWidth() - side) / 2, y = (bitmap.getHeight() - side) / 2;
            source.set(x, y, x + side, y + side);
            canvas.drawBitmap(bitmap, source, box, paint);
        } else {
            paint.setColor(0xFF000000);
            paint.setShader(new LinearGradient(0, 0, w, h, kind.color, darken(kind.color), Shader.TileMode.CLAMP));
            canvas.drawRect(box, paint);
            paint.setShader(null);
            String ext = Kind.extension(item);
            write(canvas, ext.isEmpty() ? "FILE" : ext, w / 2, h * 0.43f, 17, true, w - 16 * dp);
            write(canvas, item.name(), w / 2, h * 0.62f, 10.5f, false, w - 16 * dp);
        }

        if (more != null) {
            paint.setColor(0xD9000000);
            canvas.drawRect(box, paint);
            write(canvas, "+" + more, w / 2, h / 2 + 8 * dp, 22, true, w);
            drawnProgress = progress();
            canvas.restoreToCount(save);
            return;
        }

        paint.setColor(0xFF000000);
        paint.setShader(new LinearGradient(0, h * 0.62f, 0, h, 0x00000000, 0xA6000000, Shader.TileMode.CLAMP));
        canvas.drawRect(0, h * 0.62f, w, h, paint);
        paint.setShader(null);
        String size = item.size < 0 ? "?" : Formatter.formatShortFileSize(getContext(), item.size);
        write(canvas, (kind == Kind.VIDEO ? "▶ " : "") + size, w / 2, h - inset - 8 * dp, 11, true, w - 12 * dp);

        int p = progress();
        drawnProgress = p;
        if (p > 0 && p < 100) {
            paint.setColor(0x99000000);
            canvas.drawRect(box, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4 * dp);
            paint.setStrokeCap(Paint.Cap.ROUND);
            float rr = w * 0.22f;
            paint.setColor(0x55FFFFFF);
            canvas.drawCircle(w / 2, h / 2, rr, paint);
            paint.setColor(0xFFFFFFFF);
            canvas.drawArc(w / 2 - rr, h / 2 - rr, w / 2 + rr, h / 2 + rr, -90, p * 3.6f, false, paint);
            paint.setStyle(Paint.Style.FILL);
            write(canvas, p + "%", w / 2, h / 2 + 5 * dp, 13, true, w);
        }
        canvas.restoreToCount(save);

        if (p >= 100) badge(canvas, w - inset - 15 * dp, inset + 15 * dp, 0xFF22A06B);
        if (selected) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3 * dp);
            paint.setColor(accent);
            canvas.drawRoundRect(box, r, r, paint);
            paint.setStyle(Paint.Style.FILL);
            badge(canvas, inset + 12 * dp, inset + 12 * dp, accent);
        }
    }

    private void badge(Canvas canvas, float x, float y, int color) {
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(x, y, 11 * dp, paint);
        paint.setColor(color);
        canvas.drawCircle(x, y, 9.5f * dp, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * dp);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(x - 4 * dp, y, x - 1.2f * dp, y + 3 * dp, paint);
        canvas.drawLine(x - 1.2f * dp, y + 3 * dp, x + 4.5f * dp, y - 3 * dp, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void write(Canvas canvas, String s, float x, float y, float sp, boolean bold, float width) {
        text.setColor(0xFFFFFFFF);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(sp * dp);
        text.setTypeface(Typeface.create("sans-serif-medium", bold ? Typeface.BOLD : Typeface.NORMAL));
        CharSequence fit = TextUtils.ellipsize(s, text, width, TextUtils.TruncateAt.MIDDLE);
        canvas.drawText(fit, 0, fit.length(), x, y, text);
    }

    private static int darken(int c) {
        int out = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) out |= (((c >> shift) & 255) * 7 / 10) << shift;
        return out;
    }
}
