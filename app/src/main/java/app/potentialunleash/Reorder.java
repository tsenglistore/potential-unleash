package app.potentialunleash;

import android.annotation.SuppressLint;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

/**
 * 按住每一列右邊的 ≡ 上下拖動來調整順序。
 * 用法：每一列 setTag(id) 後加進同一個 LinearLayout，再把 handle(...) 做出來的把手放進列裡。
 * 放開手指時回傳新的 id 順序。
 */
final class Reorder {

    interface Dropped { void onDropped(List<String> ids); }

    private Reorder() {}

    /** 做一個 ≡ 把手 */
    static ImageView handle(LinearLayout container, View row, ScrollView scroll, Dropped cb) {
        ImageView h = new ImageView(container.getContext());
        h.setImageResource(R.drawable.ic_drag_handle);
        h.setImageTintList(android.content.res.ColorStateList.valueOf(
                Ui.color(container.getContext(), R.color.text_secondary)));
        int p = Ui.dp(container.getContext(), 10);
        h.setPadding(p, p, p, p);
        h.setContentDescription("按住拖動調整順序");
        h.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(container.getContext(), 44),
                Ui.dp(container.getContext(), 44)));
        new Drag(container, row, scroll, cb).attach(h);
        return h;
    }

    /**
     * 拖動期間不改動畫面結構（避免閃爍）：被拖的那列跟著手指移動，
     * 其他列用位移讓出空位；放開後才一次把順序排好。
     * 交換有「緩衝區」：要拖過鄰居中線再多一段距離才會換，往回也一樣，不會一直跳來跳去。
     */
    private static final class Drag {
        final LinearLayout container;
        final View row;
        final ScrollView scroll;
        final Dropped cb;
        float startY, lastRawY;
        int startScroll;
        boolean dragging, movedEnough;
        Drawable oldBg;
        float oldElevation;
        final List<View> rows = new ArrayList<>();
        boolean[] shifted;
        int self;
        final Runnable autoScroll = new Runnable() {
            @Override
            public void run() {
                if (!dragging || scroll == null) return;
                int speed = edgeSpeed();
                if (speed != 0) {
                    scroll.scrollBy(0, speed);
                    follow();
                }
                scroll.postOnAnimation(this);
            }
        };

        Drag(LinearLayout container, View row, ScrollView scroll, Dropped cb) {
            this.container = container;
            this.row = row;
            this.scroll = scroll;
            this.cb = cb;
        }

        @SuppressLint("ClickableViewAccessibility")
        void attach(View handle) {
            handle.setOnTouchListener((v, ev) -> {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        begin(ev.getRawY());
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lastRawY = ev.getRawY();
                        if (Math.abs(lastRawY - startY) > Ui.dp(row.getContext(), 12)) movedEnough = true;
                        follow();
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        end();
                        return true;
                }
                return false;
            });
        }

        void begin(float rawY) {
            if (dragging) return;
            dragging = true;
            movedEnough = false;
            startY = rawY;
            lastRawY = rawY;
            startScroll = scroll == null ? 0 : scroll.getScrollY();
            rows.clear();
            for (int i = 0; i < container.getChildCount(); i++) {
                View v = container.getChildAt(i);
                v.animate().cancel();
                v.setTranslationY(0);
                rows.add(v);
            }
            self = rows.indexOf(row);
            shifted = new boolean[rows.size()];
            ViewGroup p = (ViewGroup) row.getParent();
            if (p != null) p.requestDisallowInterceptTouchEvent(true);
            if (scroll != null) scroll.requestDisallowInterceptTouchEvent(true);
            oldBg = row.getBackground();
            oldElevation = row.getElevation();
            // 拖動中的那列：淡紫底色標示（不換陰影，避免閃爍）
            row.setBackground(Ui.round(Ui.color(row.getContext(), R.color.accent_soft), Ui.dp(row.getContext(), oldElevation > 0 ? 16 : 8)));
            row.setTranslationZ(Ui.dp(row.getContext(), 2));
            row.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            if (scroll != null) scroll.postOnAnimation(autoScroll);
        }

        void follow() {
            if (!dragging || self < 0) return;
            int scrolled = scroll == null ? 0 : scroll.getScrollY() - startScroll;
            float dy = lastRawY - startY + scrolled;
            // 不能拖出清單範圍
            float extra = row.getHeight() * 0.6f;   // 可以稍微拖出頭，最上面、最下面的位置才換得到
            float minDy = rows.get(0).getTop() - row.getTop() - extra;
            float maxDy = rows.get(rows.size() - 1).getBottom() - row.getBottom() + extra;
            dy = Math.max(minDy, Math.min(maxDy, dy));
            row.setTranslationY(dy);
            float center = row.getTop() + dy + row.getHeight() / 2f;
            int gap = span(row);
            for (int j = 0; j < rows.size(); j++) {
                if (j == self) continue;
                View v = rows.get(j);
                float c = v.getTop() + v.getHeight() / 2f;
                float margin = v.getHeight() * 0.15f;         // 緩衝區
                boolean was = shifted[j];
                boolean now;
                if (j > self) now = was ? center > c - margin : center > c + margin;   // 下面的列往上讓位
                else now = was ? center < c + margin : center < c - margin;            // 上面的列往下讓位
                if (now != was) {
                    shifted[j] = now;
                    v.animate().translationY(now ? (j > self ? -gap : gap) : 0).setDuration(180).start();
                    row.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                }
            }
        }

        void end() {
            if (!dragging) return;
            dragging = false;
            if (scroll != null) scroll.removeCallbacks(autoScroll);
            if (self < 0) {
                row.setTranslationZ(0);
                row.setBackground(oldBg);
                return;
            }
            // 最後位置 = 原位置 + 往上讓位的列數 − 往下讓位的列數
            int target = self;
            float slot = 0;
            for (int j = 0; j < rows.size(); j++) {
                if (!shifted[j]) continue;
                if (j > self) { target++; slot += span(rows.get(j)); }
                else { target--; slot -= span(rows.get(j)); }
            }
            final int finalTarget = target;
            row.animate().translationY(slot).setDuration(150).withEndAction(() -> {
                // 一次排好：清掉位移、調整順序（同一個畫面更新內完成，不會閃）
                for (View v : rows) {
                    v.animate().cancel();
                    v.setTranslationY(0);
                }
                row.setTranslationZ(0);
                row.setBackground(oldBg);
                if (finalTarget != self) {
                    container.removeView(row);
                    container.addView(row, finalTarget);
                    List<String> ids = new ArrayList<>();
                    for (int i = 0; i < container.getChildCount(); i++) {
                        Object t = container.getChildAt(i).getTag();
                        if (t instanceof String) ids.add((String) t);
                    }
                    cb.onDropped(ids);
                }
            }).start();
        }

        /** 手指靠近捲動區上下緣時的捲動速度（先拖動一小段才會開始） */
        int edgeSpeed() {
            if (!movedEnough) return 0;
            int[] loc = new int[2];
            scroll.getLocationOnScreen(loc);
            int top = loc[1], bottom = loc[1] + scroll.getHeight();
            // 清單整個都在畫面裡就不需要捲動
            int[] cl = new int[2];
            container.getLocationOnScreen(cl);
            boolean needUp = cl[1] < top, needDown = cl[1] + container.getHeight() > bottom;
            int edge = Ui.dp(scroll.getContext(), 32);
            if (needUp && lastRawY < top + edge) return -Math.max(2, (int) ((top + edge - lastRawY) / 8));
            if (needDown && lastRawY > bottom - edge) return Math.max(2, (int) ((lastRawY - (bottom - edge)) / 8));
            return 0;
        }

        static int span(View v) {
            int h = v.getHeight();
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                h += ((ViewGroup.MarginLayoutParams) lp).topMargin + ((ViewGroup.MarginLayoutParams) lp).bottomMargin;
            }
            return h;
        }
    }
}
