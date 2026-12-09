package app.potentialunleash;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * 知識地圖：筆記（圓點）與標籤（紫色圓點）用線連起來。
 * 排版用簡單的「力導向」：有連線的互相吸引、所有點互相排斥。
 */
final class GraphView extends View {

    interface Listener {
        void onNoteTap(String noteId);
        void onTagTap(String tag);
    }

    Listener listener;

    private static final class Node {
        String key;          // "n:筆記id" 或 "t:標籤"
        boolean tag;
        boolean principle;
        String label;
        float x, y, dx, dy;
        int degree;
        float r;             // 半徑（地圖座標）
    }

    private List<Node> nodes = new ArrayList<>();
    private int[][] edges = new int[0][];
    private boolean laying;
    private int generation;

    private float scale = 1f, offX, offY;
    private boolean fitted;

    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint notePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint principlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tagPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tagLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScaleGestureDetector scaler;
    private final GestureDetector gestures;

    GraphView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        edgePaint.setColor(Ui.color(c, R.color.graph_edge));
        edgePaint.setStrokeWidth(1.2f * density);
        notePaint.setColor(Ui.color(c, R.color.text_secondary));
        principlePaint.setColor(Ui.color(c, R.color.gold));
        tagPaint.setColor(Ui.color(c, R.color.accent));
        ringPaint.setColor(Ui.color(c, R.color.graph_bg));
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(2 * density);
        labelPaint.setColor(Ui.color(c, R.color.text_primary));
        labelPaint.setTextSize(12 * density);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        tagLabelPaint.setColor(Ui.color(c, R.color.accent));
        tagLabelPaint.setTextSize(13 * density);
        tagLabelPaint.setTextAlign(Paint.Align.CENTER);
        tagLabelPaint.setFakeBoldText(true);
        labelBg.setColor(Ui.color(c, R.color.graph_bg));
        labelBg.setAlpha(200);

        scaler = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                zoomAround(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                return true;
            }
        });
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) { return true; }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                offX -= dx;
                offY -= dy;
                invalidate();
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                Node n = hit(e.getX(), e.getY());
                if (n != null && listener != null) {
                    if (n.tag) listener.onTagTap(n.key.substring(2));
                    else listener.onNoteTap(n.key.substring(2));
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                zoomAround(1.8f, e.getX(), e.getY());
                return true;
            }
        });
    }

    // ------------------------------------------------------------------ 資料

    void setNotes(List<Note> notes) {
        // 保留舊位置，重新排版時比較不會整張亂跳
        Map<String, Node> old = new HashMap<>();
        for (Node n : nodes) old.put(n.key, n);

        List<Node> list = new ArrayList<>();
        Map<String, Integer> index = new HashMap<>();
        Map<String, Integer> byTitle = new HashMap<>();
        for (Note n : notes) {
            Node node = new Node();
            node.key = "n:" + n.id;
            node.principle = n.principle;
            node.label = shorten(n.displayTitle(), 12);
            index.put(node.key, list.size());
            byTitle.put(n.displayTitle().toLowerCase(Locale.ROOT), list.size());
            if (!n.title.trim().isEmpty()) byTitle.put(n.title.trim().toLowerCase(Locale.ROOT), list.size());
            list.add(node);
        }
        List<int[]> e = new ArrayList<>();
        for (Note n : notes) {
            int from = index.get("n:" + n.id);
            for (String t : NoteStore.tagsOf(n)) {
                String key = "t:" + t;
                Integer ti = index.get(key);
                if (ti == null) {
                    Node tag = new Node();
                    tag.key = key;
                    tag.tag = true;
                    tag.label = "#" + shorten(t, 10);
                    ti = list.size();
                    index.put(key, ti);
                    list.add(tag);
                }
                e.add(new int[]{from, ti});
            }
            for (String l : NoteStore.linksOf(n)) {
                Integer to = byTitle.get(l.toLowerCase(Locale.ROOT));
                if (to != null && to != from) e.add(new int[]{from, to});
            }
        }
        for (int[] ed : e) {
            list.get(ed[0]).degree++;
            list.get(ed[1]).degree++;
        }
        Random rnd = new Random(42);
        float spread = (float) Math.sqrt(Math.max(1, list.size())) * 60;
        for (Node n : list) {
            n.r = (n.tag ? 9 : 7) + 2.5f * (float) Math.sqrt(n.degree);
            if (n.principle) n.r += 3;
            Node o = old.get(n.key);
            if (o != null) {
                n.x = o.x;
                n.y = o.y;
            } else {
                n.x = (rnd.nextFloat() - 0.5f) * spread * 2;
                n.y = (rnd.nextFloat() - 0.5f) * spread * 2;
            }
        }
        int[][] edgeArr = e.toArray(new int[0][]);
        boolean refit = old.isEmpty() || !fitted;
        int gen = ++generation;
        laying = true;
        invalidate();
        new Thread(() -> {
            layout(list, edgeArr);
            main.post(() -> {
                if (gen != generation) return;
                nodes = list;
                edges = edgeArr;
                laying = false;
                if (refit || getWidth() == 0) fitted = false;
                if (getWidth() > 0 && !fitted) fit();
                invalidate();
            });
        }).start();
    }

    private static String shorten(String s, int max) {
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    /** 力導向排版（在背景執行緒） */
    private static void layout(List<Node> nodes, int[][] edges) {
        int n = nodes.size();
        if (n == 0) return;
        int iterations = n > 400 ? 150 : n > 150 ? 250 : 400;
        float k = 70f;            // 理想距離
        float temp = 60f;
        for (int it = 0; it < iterations; it++) {
            for (Node a : nodes) {
                a.dx = 0;
                a.dy = 0;
            }
            // 互相排斥
            for (int i = 0; i < n; i++) {
                Node a = nodes.get(i);
                for (int j = i + 1; j < n; j++) {
                    Node b = nodes.get(j);
                    float dx = a.x - b.x, dy = a.y - b.y;
                    float d2 = dx * dx + dy * dy;
                    if (d2 < 0.01f) {
                        dx = (float) Math.random() - 0.5f;
                        dy = (float) Math.random() - 0.5f;
                        d2 = 0.5f;
                    }
                    if (d2 > 250000f) continue; // 距離超過 500 就不管
                    float d = (float) Math.sqrt(d2);
                    float f = k * k / d;
                    float fx = dx / d * f, fy = dy / d * f;
                    a.dx += fx;
                    a.dy += fy;
                    b.dx -= fx;
                    b.dy -= fy;
                }
            }
            // 連線互相吸引
            for (int[] e : edges) {
                Node a = nodes.get(e[0]), b = nodes.get(e[1]);
                float dx = a.x - b.x, dy = a.y - b.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy) + 0.01f;
                float f = d * d / k;
                float fx = dx / d * f, fy = dy / d * f;
                a.dx -= fx;
                a.dy -= fy;
                b.dx += fx;
                b.dy += fy;
            }
            // 往中心拉，沒有連線的點才不會飄太遠
            for (Node a : nodes) {
                a.dx -= a.x * 0.05f;
                a.dy -= a.y * 0.05f;
                float d = (float) Math.sqrt(a.dx * a.dx + a.dy * a.dy);
                if (d > 0) {
                    float lim = Math.min(d, temp);
                    a.x += a.dx / d * lim;
                    a.y += a.dy / d * lim;
                }
            }
            temp = Math.max(1f, temp * 0.985f);
        }
    }

    // ------------------------------------------------------------------ 視角

    /** 縮放到剛好看見全部 */
    void fit() {
        if (nodes.isEmpty() || getWidth() == 0) return;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Node n : nodes) {
            minX = Math.min(minX, n.x - n.r);
            minY = Math.min(minY, n.y - n.r);
            maxX = Math.max(maxX, n.x + n.r);
            maxY = Math.max(maxY, n.y + n.r);
        }
        float pad = 48 * density;
        float w = Math.max(1, maxX - minX), h = Math.max(1, maxY - minY);
        float sx = (getWidth() - pad * 2) / (w * density), sy = (getHeight() - pad * 2) / (h * density);
        scale = clamp(Math.min(sx, sy), 0.2f, 2.5f);
        float cx = (minX + maxX) / 2, cy = (minY + maxY) / 2;
        offX = getWidth() / 2f - cx * scale * density;
        offY = getHeight() / 2f - cy * scale * density;
        fitted = true;
        invalidate();
    }

    private void zoomAround(float factor, float fx, float fy) {
        float ns = clamp(scale * factor, 0.15f, 5f);
        float real = ns / scale;
        offX = fx - (fx - offX) * real;
        offY = fy - (fy - offY) * real;
        scale = ns;
        invalidate();
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    private float sx(Node n) { return n.x * scale * density + offX; }

    private float sy(Node n) { return n.y * scale * density + offY; }

    private Node hit(float x, float y) {
        Node best = null;
        float bestD = Float.MAX_VALUE;
        for (Node n : nodes) {
            float dx = sx(n) - x, dy = sy(n) - y;
            float d = dx * dx + dy * dy;
            float r = Math.max(n.r * scale * density, 22 * density); // 至少 22dp 好點
            if (d < r * r && d < bestD) {
                best = n;
                bestD = d;
            }
        }
        return best;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (!fitted && !laying) fit();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        boolean a = scaler.onTouchEvent(e);
        boolean b = scaler.isInProgress() || gestures.onTouchEvent(e);
        return a || b;
    }

    // ------------------------------------------------------------------ 繪圖

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (laying && nodes.isEmpty()) {
            c.drawText("整理地圖中…", getWidth() / 2f, getHeight() / 2f, labelPaint);
            return;
        }
        for (int[] e : edges) {
            Node a = nodes.get(e[0]), b = nodes.get(e[1]);
            c.drawLine(sx(a), sy(a), sx(b), sy(b), edgePaint);
        }
        boolean showNoteLabels = scale >= 0.7f || nodes.size() <= 25;
        RectF bg = new RectF();
        for (Node n : nodes) {
            float x = sx(n), y = sy(n), r = n.r * scale * density;
            if (x < -r - 200 || y < -r - 50 || x > getWidth() + r + 200 || y > getHeight() + r + 50) continue;
            Paint p = n.tag ? tagPaint : n.principle ? principlePaint : notePaint;
            c.drawCircle(x, y, r, p);
            c.drawCircle(x, y, r, ringPaint);
            if (n.principle) drawStar(c, x, y, r * 0.6f);

            boolean show = n.tag || n.principle || showNoteLabels;
            if (!show) continue;
            Paint lp = n.tag ? tagLabelPaint : labelPaint;
            float ty = y + r + lp.getTextSize() + 2 * density;
            float tw = lp.measureText(n.label);
            bg.set(x - tw / 2 - 4 * density, ty - lp.getTextSize(), x + tw / 2 + 4 * density, ty + 4 * density);
            c.drawRoundRect(bg, 6 * density, 6 * density, labelBg);
            c.drawText(n.label, x, ty, lp);
        }
    }

    private final android.graphics.Path star = new android.graphics.Path();
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private void drawStar(Canvas c, float cx, float cy, float r) {
        starPaint.setColor(0xFFFFFFFF);
        star.reset();
        for (int i = 0; i < 10; i++) {
            double ang = Math.PI / 5 * i - Math.PI / 2;
            float rr = i % 2 == 0 ? r : r * 0.45f;
            float px = cx + (float) Math.cos(ang) * rr, py = cy + (float) Math.sin(ang) * rr;
            if (i == 0) star.moveTo(px, py);
            else star.lineTo(px, py);
        }
        star.close();
        c.drawPath(star, starPaint);
    }
}
