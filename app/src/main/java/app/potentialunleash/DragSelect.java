package app.potentialunleash;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.widget.AdapterView;
import android.widget.ListView;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 長按後手指不放、上下滑動，就能一路選取（或一路取消）經過的項目。
 * 像相簿 App 一樣：從長按的那一則到手指所在的那一則，中間全部套用同一個動作；
 * 手指往回滑，超出範圍的會恢復原狀。滑到列表上下邊緣會自動捲動。
 */
final class DragSelect {

    interface Host {
        /** 這個位置的項目 id；不能選的（例如小標題）回傳 null */
        String idAt(int position);

        Set<String> selection();

        /** 選取內容改變了，更新畫面 */
        void onDragChanged();

        /** 手指放開了（全部取消時可以離開多選） */
        void onDragEnd();
    }

    private final ListView list;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());

    private boolean active;
    private int anchor = -1, last = -1;
    private boolean selectMode;               // true = 一路選取；false = 一路取消
    private final Set<String> base = new LinkedHashSet<>();
    private float lastY, startY = Float.NaN;
    private boolean moved;
    private int scrollSpeed;

    private final Runnable autoScroll = new Runnable() {
        @Override
        public void run() {
            if (!active || scrollSpeed == 0) return;
            list.scrollListBy(scrollSpeed);
            update(lastY);
            main.postDelayed(this, 16);
        }
    };

    @SuppressLint("ClickableViewAccessibility")
    DragSelect(ListView list, Host host) {
        this.list = list;
        this.host = host;
        list.setOnTouchListener((v, ev) -> {
            if (!active) return false;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    lastY = ev.getY();
                    if (Float.isNaN(startY)) startY = lastY;
                    // 手指要真的移動一段距離才開始連續選取（避免長按時手指微晃多選到下一則）
                    if (!moved) {
                        if (Math.abs(lastY - startY) < Ui.dp(list.getContext(), 16)) return true;
                        moved = true;
                    }
                    update(lastY);
                    updateAutoScroll(lastY);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    stop();
                    host.onDragEnd();
                    return false;     // 讓列表自己收尾（取消按下的樣子）
                default:
                    return true;
            }
        });
    }

    /**
     * 長按那一刻呼叫（在長按處理把這一則切換選取之後）。
     * 之後手指沒放開就滑動，會從這一則開始連續選取。
     */
    void start(int position) {
        String id = host.idAt(position);
        if (id == null) return;
        active = true;
        moved = false;
        startY = Float.NaN;
        anchor = position;
        last = position;
        selectMode = host.selection().contains(id);
        base.clear();
        base.addAll(host.selection());
        // 讓 ListView 不要攔截成捲動
        if (list.getParent() != null) list.getParent().requestDisallowInterceptTouchEvent(true);
    }

    private void update(float y) {
        int pos = list.pointToPosition(list.getWidth() / 2, (int) y);
        if (pos == AdapterView.INVALID_POSITION) {
            // 手指在最上面或最下面的空白處：當成第一個／最後一個看得到的項目
            if (y < 0 || (list.getChildCount() > 0 && y < list.getChildAt(0).getTop())) pos = list.getFirstVisiblePosition();
            else pos = list.getLastVisiblePosition();
        }
        if (pos < 0 || pos == last) return;
        last = pos;
        Set<String> sel = host.selection();
        sel.clear();
        sel.addAll(base);
        int from = Math.min(anchor, pos), to = Math.max(anchor, pos);
        for (int i = from; i <= to; i++) {
            String id = host.idAt(i);
            if (id == null) continue;
            if (selectMode) sel.add(id);
            else sel.remove(id);
        }
        host.onDragChanged();
    }

    private void updateAutoScroll(float y) {
        int edge = Ui.dp(list.getContext(), 64);
        int h = list.getHeight();
        int speed = 0;
        if (y < edge) speed = -Math.max(4, (int) ((edge - y) / 3));
        else if (y > h - edge) speed = Math.max(4, (int) ((y - (h - edge)) / 3));
        boolean wasScrolling = scrollSpeed != 0;
        scrollSpeed = speed;
        if (speed != 0 && !wasScrolling) main.post(autoScroll);
    }

    private void stop() {
        active = false;
        scrollSpeed = 0;
        main.removeCallbacks(autoScroll);
        anchor = -1;
        last = -1;
        base.clear();
    }
}
