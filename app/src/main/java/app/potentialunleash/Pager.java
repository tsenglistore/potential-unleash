package app.potentialunleash;

import android.content.Context;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

/**
 * 左右滑動切換分頁（跟十點睡一樣的手感）：
 * - 畫面跟著手指走，拉到第一頁／最後一頁外面會有阻力；
 * - 放手後依手指速度決定停在哪一頁，用彈簧物理滑過去（帶一點點回彈），滑到一半也能再抓住；
 * - 裡面有可以左右捲動的東西（例如標籤列）時，讓它先捲。
 */
final class Pager extends ViewGroup {

    interface Listener {
        /** 位置（0 = 第一頁，1.5 = 第二、三頁中間），每一格畫面都會呼叫，用來同步底部導覽 */
        void onScroll(float position);

        /** 停在某一頁 */
        void onPageSelected(int page);

        /** 手指開始拖動 */
        void onDragStart();
    }

    // 彈簧：跟十點睡相同——臨界阻尼、角頻率 15（不回彈，滑過去的速度和十點睡一樣）
    private static final float OMEGA = 15f;
    private static final float STIFFNESS = OMEGA * OMEGA;
    private static final float DAMPING = 2f * OMEGA;

    private Listener listener;
    private final int touchSlop, minFling;
    private VelocityTracker velocity;
    private float downX, downY, lastX;
    private boolean dragging;
    private int current;

    // 彈簧狀態（以「頁」為單位）
    private float pos, vel, target;
    private boolean springing;
    private long lastFrame;

    private final Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long now) {
            if (!springing) return;
            float dt = lastFrame == 0 ? 1f / 120f : Math.min(0.05f, (now - lastFrame) / 1e9f);
            lastFrame = now;
            // 分成小步計算，60Hz／120Hz 都一樣穩
            int steps = Math.max(1, (int) Math.ceil(dt / 0.004f));
            float h = dt / steps;
            for (int i = 0; i < steps; i++) {
                float acc = -STIFFNESS * (pos - target) - DAMPING * vel;
                vel += acc * h;
                pos += vel * h;
            }
            if (Math.abs(pos - target) < 0.0008f && Math.abs(vel) < 0.01f) {
                pos = target;
                vel = 0;
                springing = false;
            }
            applyPos();
            if (springing) Choreographer.getInstance().postFrameCallback(this);
        }
    };

    Pager(Context c) {
        super(c);
        ViewConfiguration vc = ViewConfiguration.get(c);
        touchSlop = vc.getScaledTouchSlop();
        minFling = Math.round(350 * c.getResources().getDisplayMetrics().density);   // 跟十點睡一樣
    }

    void setListener(Listener l) { listener = l; }

    int current() { return current; }

    /** 切到某一頁（點底部導覽時用彈簧滑過去） */
    void setPage(int page, boolean animate) {
        page = Math.max(0, Math.min(getChildCount() - 1, page));
        boolean changed = page != current;
        current = page;
        target = page;
        if (animate && getWidth() > 0) {
            startSpring();
        } else {
            springing = false;
            pos = page;
            vel = 0;
            applyPos();
        }
        if (changed && listener != null) listener.onPageSelected(page);
    }

    private void startSpring() {
        if (!springing) {
            springing = true;
            lastFrame = 0;
            Choreographer.getInstance().postFrameCallback(frame);
        }
    }

    private void applyPos() {
        int w = getWidth();
        if (w > 0) scrollTo(Math.round(pos * w), 0);
        // 跟十點睡一樣：離開中間的分頁會慢慢變淡
        for (int i = 0; i < getChildCount(); i++) {
            float off = Math.min(1f, Math.abs(i - pos));
            getChildAt(i).setAlpha(1f - 0.7f * off);
        }
        if (listener != null) listener.onScroll(pos);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec), h = MeasureSpec.getSize(hSpec);
        int cw = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY);
        int ch = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(cw, ch);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l, h = b - t;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).layout(i * w, 0, (i + 1) * w, h);
        scrollTo(Math.round(pos * w), 0);
    }

    // ------------------------------------------------------------------ 觸控

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = ev.getX();
                downY = ev.getY();
                dragging = false;
                track(ev, true);
                if (springing) {          // 滑到一半再抓住
                    springing = false;
                    vel = 0;
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    if (listener != null) listener.onDragStart();
                    return true;
                }
                break;
            case MotionEvent.ACTION_MOVE: {
                track(ev, false);
                float dx = ev.getX() - downX, dy = ev.getY() - downY;
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.4f
                        && !childCanScroll(this, (int) downX, (int) downY, dx)) {
                    dragging = true;
                    lastX = ev.getX();
                    getParent().requestDisallowInterceptTouchEvent(true);
                    if (listener != null) listener.onDragStart();
                    return true;
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                recycle();
                break;
        }
        return dragging;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int w = getWidth();
        if (w == 0) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                track(ev, true);
                lastX = ev.getX();
                return true;
            case MotionEvent.ACTION_MOVE: {
                track(ev, false);
                float dx = ev.getX() - lastX;
                lastX = ev.getX();
                if (!dragging) {
                    if (Math.abs(ev.getX() - downX) < touchSlop) return true;
                    dragging = true;
                    if (listener != null) listener.onDragStart();
                }
                float max = getChildCount() - 1;
                float p = pos - dx / w;
                // 超出頭尾：阻力
                if (p < 0 || p > max) p = pos - dx / w * 0.3f;
                pos = Math.max(-0.25f, Math.min(max + 0.25f, p));
                applyPos();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                float v = 0;
                if (velocity != null) {
                    velocity.computeCurrentVelocity(1000);
                    v = velocity.getXVelocity();
                }
                recycle();
                if (!dragging) return true;
                dragging = false;
                int page;
                if (Math.abs(v) > minFling) page = v < 0 ? (int) Math.floor(pos) + 1 : (int) Math.ceil(pos) - 1;
                else page = Math.round(pos);
                page = Math.max(0, Math.min(getChildCount() - 1, page));
                // 把手指的速度帶進彈簧，放手的感覺才連貫
                vel = -v / w;
                boolean changed = page != current;
                current = page;
                target = page;
                startSpring();
                if (changed && listener != null) listener.onPageSelected(page);
                return true;
            }
        }
        return true;
    }

    private void track(MotionEvent ev, boolean reset) {
        if (velocity == null) velocity = VelocityTracker.obtain();
        if (reset) velocity.clear();
        velocity.addMovement(ev);
    }

    private void recycle() {
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
    }

    /** 手指下面有沒有可以往這個方向捲的子元件（例如標籤列） */
    private static boolean childCanScroll(View v, int x, int y, float dx) {
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            int sx = v.getScrollX(), sy = v.getScrollY();
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View c = g.getChildAt(i);
                if (c.getVisibility() != VISIBLE) continue;
                int cx = x + sx, cy = y + sy;
                if (cx >= c.getLeft() && cx < c.getRight() && cy >= c.getTop() && cy < c.getBottom()) {
                    if (childCanScroll(c, cx - c.getLeft(), cy - c.getTop(), dx)) return true;
                }
            }
        }
        return !(v instanceof Pager) && v.canScrollHorizontally(dx > 0 ? -1 : 1);
    }
}
