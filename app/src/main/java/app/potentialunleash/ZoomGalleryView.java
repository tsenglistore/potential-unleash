package app.potentialunleash;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 全螢幕看圖：兩指縮放、拖曳移動、點兩下放大／還原、
 * 左右滑切換圖片、往下滑關閉。
 */
final class ZoomGalleryView extends View {

    interface Listener {
        void onPageChanged(int index, int count);
        void onDismiss();
        /** 往下拖時背景要變淡（0 = 不透明，1 = 全透明） */
        void onDismissProgress(float progress);
    }

    Listener listener;

    private static final float MAX_SCALE = 5f;
    private static final float DOUBLE_TAP_SCALE = 2.5f;

    private final List<String> names = new ArrayList<>();
    private final Map<String, Bitmap> bitmaps = new HashMap<>();
    private int index;

    // 目前這張圖的狀態：以「剛好塞滿畫面」為 1 倍，再縮放 scale、平移 tx/ty
    private float scale = 1f, tx, ty;
    // 沒放大時的拖曳：左右切換用 swipeX、往下關閉用 dismissY
    private float swipeX, dismissY;
    private int dragMode;              // 0 尚未決定、1 左右、2 往下、3 平移放大的圖
    private boolean panning;           // 按下時圖片是放大的 → 拖曳就是平移
    private boolean flung;
    private boolean doubleTapPending;
    private float flingVx, flingVy;
    private ValueAnimator anim;

    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final RectF base = new RectF();
    private final RectF dst = new RectF();
    private final float gap;
    private final ScaleGestureDetector scaler;
    private final GestureDetector gestures;

    ZoomGalleryView(Context c) {
        super(c);
        gap = Ui.dp(c, 24);
        scaler = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(ScaleGestureDetector d) {
                cancelAnim();
                settleSwipeInstantly();
                dragMode = 3;
                return true;
            }

            @Override
            public boolean onScale(ScaleGestureDetector d) {
                zoomTo(Math.max(0.8f, Math.min(MAX_SCALE * 1.2f, scale * d.getScaleFactor())),
                        d.getFocusX(), d.getFocusY());
                return true;
            }
        });
        scaler.setQuickScaleEnabled(false);
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                cancelAnim();
                dragMode = 0;
                panning = scale > 1.01f;
                flung = false;
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                if (scaler.isInProgress()) return true;
                doubleTapPending = false;   // 有拖動就不算點兩下
                if (dragMode == 0 && panning) dragMode = 3;
                if (dragMode == 0) {
                    if (Math.abs(dx) > Math.abs(dy)) dragMode = 1;
                    else if (dy < 0) dragMode = 2;   // 手指往下
                    else return true;
                }
                if (dragMode == 1) {
                    swipeX -= dx;
                    // 第一張往右、最後一張往左時加阻力
                    if ((index == 0 && swipeX > 0) || (index == names.size() - 1 && swipeX < 0)) swipeX += dx * 0.65f;
                } else if (dragMode == 2) {
                    dismissY = Math.max(0, dismissY - dy);
                    if (listener != null) listener.onDismissProgress(Math.min(1f, dismissY / (getHeight() * 0.5f)));
                } else {
                    tx -= dx;
                    ty -= dy;
                    clampPan();
                }
                invalidate();
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                flung = true;
                flingVx = vx;
                flingVy = vy;
                return true;
            }

            // 點兩下：等第二下「放開」才縮放。
            // 若在第二下「按下」時就開始動畫，會被同一次按下觸發的 onDown 取消掉。
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                doubleTapPending = true;
                return true;
            }

            @Override
            public boolean onDoubleTapEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_UP && doubleTapPending && dragMode != 3) {
                    doubleTapPending = false;
                    if (scale > 1.01f) animateZoom(1f, getWidth() / 2f, getHeight() / 2f);
                    else animateZoom(DOUBLE_TAP_SCALE, e.getX(), e.getY());
                }
                return true;
            }
        });
    }

    void setImages(List<String> list, int start) {
        names.clear();
        names.addAll(list);
        index = Math.max(0, Math.min(start, names.size() - 1));
        resetZoom();
        loadAround();
        notifyPage();
    }

    private void loadAround() {
        for (int i = index - 1; i <= index + 1; i++) {
            if (i < 0 || i >= names.size()) continue;
            String n = names.get(i);
            if (bitmaps.containsKey(n)) continue;
            ImageUtil.loadLarge(getContext(), n, b -> {
                bitmaps.put(n, b);
                invalidate();
            });
        }
    }

    private void notifyPage() {
        if (listener != null) listener.onPageChanged(index, names.size());
    }

    private void resetZoom() {
        scale = 1f;
        tx = ty = 0;
        swipeX = 0;
        dismissY = 0;
    }

    /** 轉成橫向／直向時，畫面大小改變：取消動畫並重新塞滿畫面 */
    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        cancelAnim();
        dragMode = 0;
        resetZoom();
        if (listener != null) listener.onDismissProgress(0);
        invalidate();
    }

    // ------------------------------------------------------------------ 觸控

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        scaler.onTouchEvent(e);
        gestures.onTouchEvent(e);
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) onRelease();
        return true;
    }

    private void onRelease() {
        if (scale < 1f) {
            animateZoom(1f, getWidth() / 2f, getHeight() / 2f);
        } else if (scale > MAX_SCALE) {
            animateZoom(MAX_SCALE, getWidth() / 2f, getHeight() / 2f);
        }
        if (dragMode == 1) {
            float w = getWidth();
            int target = index;
            boolean fast = flung && Math.abs(flingVx) > 800;
            if ((swipeX < -w / 4 || (fast && flingVx < 0)) && index < names.size() - 1) target = index + 1;
            else if ((swipeX > w / 4 || (fast && flingVx > 0)) && index > 0) target = index - 1;
            animateSwipe(target);
        } else if (dragMode == 2) {
            boolean fast = flung && flingVy > 1200;
            if (dismissY > getHeight() * 0.18f || fast) {
                animateDismiss();
            } else {
                animateValue(dismissY, 0, v -> {
                    dismissY = v;
                    if (listener != null) listener.onDismissProgress(Math.min(1f, v / (getHeight() * 0.5f)));
                }, null);
            }
        }
        dragMode = 0;
    }

    /** 縮放時若剛好在左右拖曳到一半，直接歸位 */
    private void settleSwipeInstantly() {
        swipeX = 0;
        dismissY = 0;
        if (listener != null) listener.onDismissProgress(0);
    }

    private void zoomTo(float newScale, float fx, float fy) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        // 讓手指下的那一點保持不動
        float px = (fx - cx - tx) / scale, py = (fy - cy - ty) / scale;
        scale = newScale;
        tx = fx - cx - px * scale;
        ty = fy - cy - py * scale;
        if (scale >= 1f) clampPan();
        invalidate();
    }

    /** 放大後不能拖到露出圖片外面 */
    private void clampPan() {
        if (!computeBase(current())) {
            tx = ty = 0;
            return;
        }
        float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
        float dw = base.width() * scale, dh = base.height() * scale;
        if (dw <= w) tx = 0;
        else {
            float left0 = cx + (base.left - cx) * scale;
            tx = Math.max(w - (left0 + dw), Math.min(-left0, tx));
        }
        if (dh <= h) ty = 0;
        else {
            float top0 = cy + (base.top - cy) * scale;
            ty = Math.max(h - (top0 + dh), Math.min(-top0, ty));
        }
    }

    // ------------------------------------------------------------------ 動畫

    private interface FloatSetter { void set(float v); }

    private void animateValue(float from, float to, FloatSetter setter, Runnable end) {
        cancelAnim();
        anim = ValueAnimator.ofFloat(from, to);
        anim.setDuration(220);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            setter.set((float) a.getAnimatedValue());
            invalidate();
        });
        if (end != null) {
            anim.addListener(new android.animation.AnimatorListenerAdapter() {
                boolean cancelled;
                @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
                @Override public void onAnimationEnd(android.animation.Animator a) { if (!cancelled) end.run(); }
            });
        }
        anim.start();
    }

    private void cancelAnim() {
        if (anim != null) anim.cancel();
        anim = null;
    }

    private void animateZoom(float target, float fx, float fy) {
        float startScale = scale, startTx = tx, startTy = ty;
        // 先算出目標位置
        zoomTo(target, fx, fy);
        float endTx = tx, endTy = ty;
        scale = startScale;
        tx = startTx;
        ty = startTy;
        animateValue(0f, 1f, t -> {
            scale = startScale + (target - startScale) * t;
            tx = startTx + (endTx - startTx) * t;
            ty = startTy + (endTy - startTy) * t;
        }, null);
    }

    private void animateSwipe(int target) {
        float w = getWidth() + gap;
        float end = target == index ? 0 : (target > index ? -w : w);
        animateValue(swipeX, end, v -> swipeX = v, () -> {
            if (target != index) {
                index = target;
                resetZoom();
                loadAround();
                notifyPage();
            } else {
                swipeX = 0;
            }
            invalidate();
        });
    }

    private void animateDismiss() {
        animateValue(dismissY, getHeight(), v -> {
            dismissY = v;
            if (listener != null) listener.onDismissProgress(1f);
        }, () -> {
            if (listener != null) listener.onDismiss();
        });
    }

    // ------------------------------------------------------------------ 繪圖

    private Bitmap current() {
        return index < names.size() ? bitmaps.get(names.get(index)) : null;
    }

    /** 圖片「剛好塞滿畫面」時的位置 */
    private boolean computeBase(Bitmap b) {
        if (b == null || getWidth() == 0) return false;
        float w = getWidth(), h = getHeight();
        float k = Math.min(w / b.getWidth(), h / b.getHeight());
        float bw = b.getWidth() * k, bh = b.getHeight() * k;
        base.set((w - bw) / 2f, (h - bh) / 2f, (w + bw) / 2f, (h + bh) / 2f);
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (names.isEmpty()) return;
        float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;

        // 目前這張
        Bitmap b = current();
        if (computeBase(b)) {
            float shrink = dragMode == 2 || dismissY > 0 ? Math.max(0.7f, 1f - dismissY / (h * 2f)) : 1f;
            float s = scale * shrink;
            dst.set(cx + (base.left - cx) * s + tx + swipeX,
                    cy + (base.top - cy) * s + ty + dismissY,
                    cx + (base.right - cx) * s + tx + swipeX,
                    cy + (base.bottom - cy) * s + ty + dismissY);
            c.drawBitmap(b, null, dst, paint);
        }
        // 左右滑動時，旁邊那張跟著出現
        if (swipeX != 0) {
            int ni = swipeX < 0 ? index + 1 : index - 1;
            if (ni >= 0 && ni < names.size()) {
                Bitmap nb = bitmaps.get(names.get(ni));
                if (computeBase(nb)) {
                    float off = swipeX + (swipeX < 0 ? w + gap : -(w + gap));
                    dst.set(base.left + off, base.top, base.right + off, base.bottom);
                    c.drawBitmap(nb, null, dst, paint);
                }
            }
        }
    }
}
