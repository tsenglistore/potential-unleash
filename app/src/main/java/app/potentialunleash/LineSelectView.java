package app.potentialunleash;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 顯示照片，並把辨識到的每一行字框起來。
 * 點一下選取／取消；手指劃過可以連續選（或連續取消）。
 */
final class LineSelectView extends View {

    interface Listener { void onSelectionChanged(); }

    Listener listener;

    private Bitmap bitmap;
    private final List<Rect> boxes = new ArrayList<>();
    final Set<Integer> selected = new LinkedHashSet<>();

    private float scale = 1f, offX, offY;
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selOutline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmp = new RectF();
    private final float pad;

    private boolean dragSelect;     // 這次手指劃過是「選取」還是「取消」
    private int lastHit = -1;

    LineSelectView(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        pad = 3 * d;
        int accent = Ui.color(c, R.color.accent);
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(1.5f * d);
        outline.setColor((accent & 0x00FFFFFF) | 0xAA000000);
        fill.setColor((accent & 0x00FFFFFF) | 0x66000000);
        selOutline.setStyle(Paint.Style.STROKE);
        selOutline.setStrokeWidth(2.5f * d);
        selOutline.setColor(accent);
    }

    void setImage(Bitmap b) {
        bitmap = b;
        boxes.clear();
        selected.clear();
        layoutImage();
        invalidate();
    }

    void setBoxes(List<Rect> list) {
        boxes.clear();
        boxes.addAll(list);
        selected.clear();
        invalidate();
    }

    void selectAll(boolean on) {
        selected.clear();
        if (on) for (int i = 0; i < boxes.size(); i++) selected.add(i);
        invalidate();
        if (listener != null) listener.onSelectionChanged();
    }

    int count() { return boxes.size(); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        layoutImage();
    }

    private void layoutImage() {
        if (bitmap == null || getWidth() == 0) return;
        scale = Math.min(getWidth() / (float) bitmap.getWidth(), getHeight() / (float) bitmap.getHeight());
        offX = (getWidth() - bitmap.getWidth() * scale) / 2f;
        offY = (getHeight() - bitmap.getHeight() * scale) / 2f;
    }

    private void toScreen(Rect r, RectF out) {
        out.set(offX + r.left * scale - pad, offY + r.top * scale - pad,
                offX + r.right * scale + pad, offY + r.bottom * scale + pad);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (bitmap == null) return;
        tmp.set(offX, offY, offX + bitmap.getWidth() * scale, offY + bitmap.getHeight() * scale);
        c.drawBitmap(bitmap, null, tmp, bmpPaint);
        float r = 4 * getResources().getDisplayMetrics().density;
        for (int i = 0; i < boxes.size(); i++) {
            toScreen(boxes.get(i), tmp);
            if (selected.contains(i)) {
                c.drawRoundRect(tmp, r, r, fill);
                c.drawRoundRect(tmp, r, r, selOutline);
            } else {
                c.drawRoundRect(tmp, r, r, outline);
            }
        }
    }

    private int hit(float x, float y) {
        int best = -1;
        float bestArea = Float.MAX_VALUE;
        float slop = 6 * getResources().getDisplayMetrics().density;
        for (int i = 0; i < boxes.size(); i++) {
            toScreen(boxes.get(i), tmp);
            tmp.inset(-slop, -slop);
            if (tmp.contains(x, y)) {
                float area = tmp.width() * tmp.height();
                if (area < bestArea) {
                    best = i;
                    bestArea = area;
                }
            }
        }
        return best;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (bitmap == null || boxes.isEmpty()) return false;
        int i = hit(e.getX(), e.getY());
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastHit = -1;
                if (i < 0) {
                    dragSelect = true;      // 從空白處開始劃：劃到的行都選起來
                    return true;
                }
                dragSelect = !selected.contains(i);
                apply(i);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (i >= 0 && i != lastHit) apply(i);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                lastHit = -1;
                return true;
        }
        return true;
    }

    private void apply(int i) {
        lastHit = i;
        boolean changed = dragSelect ? selected.add(i) : selected.remove(i);
        if (changed) {
            invalidate();
            if (listener != null) listener.onSelectionChanged();
        }
    }
}
