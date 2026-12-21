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

    private static final class Drag {
        final LinearLayout container;
        final View row;
        final ScrollView scroll;
        final Dropped cb;
        float startY;
        int startScroll;
        float lastRawY;
        boolean dragging;
        int pendingTop = Integer.MIN_VALUE;   // 交換後等版面重排完成才再判斷
        Drawable oldBg;
        float oldElevation;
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
            dragging = true;
            startY = rawY;
            lastRawY = rawY;
            startScroll = scroll == null ? 0 : scroll.getScrollY();
            ViewGroup p = (ViewGroup) row.getParent();
            if (p != null) p.requestDisallowInterceptTouchEvent(true);
            if (scroll != null) scroll.requestDisallowInterceptTouchEvent(true);
            oldBg = row.getBackground();
            oldElevation = row.getElevation();
            if (!(row instanceof LinearLayout && oldBg != null && row.getElevation() > 0)) {
                row.setBackground(Ui.round(Ui.color(row.getContext(), R.color.surface), Ui.dp(row.getContext(), 8)));
            }
            row.setElevation(Ui.dp(row.getContext(), 8));
            row.setScaleX(1.02f);
            row.setScaleY(1.02f);
            row.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            if (scroll != null) scroll.postOnAnimation(autoScroll);
        }

        void follow() {
            int scrolled = scroll == null ? 0 : scroll.getScrollY() - startScroll;
            float dy = lastRawY - startY + scrolled;
            row.setTranslationY(dy);
            if (pendingTop != Integer.MIN_VALUE) {
                if (row.getTop() != pendingTop) return;
                pendingTop = Integer.MIN_VALUE;
            }
            int idx = container.indexOfChild(row);
            float center = row.getTop() + dy + row.getHeight() / 2f;
            // 往下：超過下一列的中線就交換
            View next = next(idx);
            if (next != null && center > next.getTop() + next.getHeight() / 2f) {
                int shift = span(next);
                pendingTop = row.getTop() + shift;
                container.removeView(next);
                container.addView(next, idx);
                startY += shift;
                row.setTranslationY(row.getTranslationY() - shift);
                next.setTranslationY(span(row));
                next.animate().translationY(0).setDuration(150).start();
                return;
            }
            View prev = prev(idx);
            if (prev != null && center < prev.getTop() + prev.getHeight() / 2f) {
                int shift = span(prev);
                pendingTop = row.getTop() - shift;
                container.removeView(prev);
                container.addView(prev, idx);       // 原本 row 的位置（移除 prev 後 row 往前一格）
                startY -= shift;
                row.setTranslationY(row.getTranslationY() + shift);
                prev.setTranslationY(-span(row));
                prev.animate().translationY(0).setDuration(150).start();
            }
        }

        void end() {
            if (!dragging) return;
            dragging = false;
            pendingTop = Integer.MIN_VALUE;
            if (scroll != null) scroll.removeCallbacks(autoScroll);
            row.animate().translationY(0).scaleX(1f).scaleY(1f).setDuration(150)
                    .withEndAction(() -> {
                        row.setElevation(oldElevation);
                        row.setBackground(oldBg);
                    }).start();
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < container.getChildCount(); i++) {
                Object t = container.getChildAt(i).getTag();
                if (t instanceof String) ids.add((String) t);
            }
            cb.onDropped(ids);
        }

        /** 手指靠近捲動區上下緣時的捲動速度 */
        int edgeSpeed() {
            int[] loc = new int[2];
            scroll.getLocationOnScreen(loc);
            int top = loc[1], bottom = loc[1] + scroll.getHeight();
            int edge = Ui.dp(scroll.getContext(), 72);
            if (lastRawY < top + edge) return -Math.max(6, (int) ((top + edge - lastRawY) / 4));
            if (lastRawY > bottom - edge) return Math.max(6, (int) ((lastRawY - (bottom - edge)) / 4));
            return 0;
        }

        View next(int idx) {
            for (int i = idx + 1; i < container.getChildCount(); i++) {
                View v = container.getChildAt(i);
                if (v.getTag() instanceof String) return v;
                return null;
            }
            return null;
        }

        View prev(int idx) {
            for (int i = idx - 1; i >= 0; i--) {
                View v = container.getChildAt(i);
                if (v.getTag() instanceof String) return v;
                return null;
            }
            return null;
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
