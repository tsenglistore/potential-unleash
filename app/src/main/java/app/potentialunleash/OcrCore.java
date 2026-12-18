package app.potentialunleash;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * PP-OCR 的前後處理（純 Java，不依賴 Android，方便測試）。
 * 偵測：DB 機率圖 → 連通區塊 → 最小外接旋轉矩形 → 往外擴（unclip）。
 * 辨識：CTC 貪婪解碼。
 */
final class OcrCore {

    private OcrCore() {}

    static final float DET_THRESH = 0.2f;     // 和官方 PP-OCRv6_small_det 設定相同
    static final float BOX_THRESH = 0.45f;
    static final float UNCLIP_RATIO = 1.4f;
    static final float MIN_SIZE = 3f;

    /** 四個角：左上、右上、右下、左下（x0,y0,x1,y1,x2,y2,x3,y3），座標是機率圖的座標 */
    static List<float[]> detect(float[] prob, int w, int h) {
        List<float[]> out = new ArrayList<>();
        boolean[] seen = new boolean[w * h];
        int[] stack = new int[w * h];
        int[] rowMin = new int[h], rowMax = new int[h];
        for (int start = 0; start < w * h; start++) {
            if (seen[start] || prob[start] <= DET_THRESH) continue;
            // 找出整個連通區塊（4 連通），同時記下每一列最左、最右的點
            Arrays.fill(rowMin, Integer.MAX_VALUE);
            Arrays.fill(rowMax, Integer.MIN_VALUE);
            int top = h, bottom = -1, count = 0, sp = 0;
            stack[sp++] = start;
            seen[start] = true;
            while (sp > 0) {
                int p = stack[--sp];
                int x = p % w, y = p / w;
                count++;
                if (x < rowMin[y]) rowMin[y] = x;
                if (x > rowMax[y]) rowMax[y] = x;
                if (y < top) top = y;
                if (y > bottom) bottom = y;
                if (x > 0) { int q = p - 1; if (!seen[q] && prob[q] > DET_THRESH) { seen[q] = true; stack[sp++] = q; } }
                if (x < w - 1) { int q = p + 1; if (!seen[q] && prob[q] > DET_THRESH) { seen[q] = true; stack[sp++] = q; } }
                if (y > 0) { int q = p - w; if (!seen[q] && prob[q] > DET_THRESH) { seen[q] = true; stack[sp++] = q; } }
                if (y < h - 1) { int q = p + w; if (!seen[q] && prob[q] > DET_THRESH) { seen[q] = true; stack[sp++] = q; } }
            }
            if (count < 4) continue;
            // 每列左右兩端（含像素的四個角）→ 凸包 → 最小外接矩形
            List<float[]> pts = new ArrayList<>();
            for (int y = top; y <= bottom; y++) {
                if (rowMin[y] == Integer.MAX_VALUE) continue;
                pts.add(new float[]{rowMin[y], y});
                pts.add(new float[]{rowMin[y], y + 1});
                pts.add(new float[]{rowMax[y] + 1, y});
                pts.add(new float[]{rowMax[y] + 1, y + 1});
            }
            float[] rect = minAreaRect(convexHull(pts));   // cx, cy, ux, uy, halfW, halfH
            if (Math.min(rect[4], rect[5]) * 2 < MIN_SIZE) continue;
            if (boxScore(prob, w, h, rect) < BOX_THRESH) continue;
            // unclip：和官方一樣，往外推 面積×比例÷周長
            float rw = rect[4] * 2, rh = rect[5] * 2;
            float d = rw * rh * UNCLIP_RATIO / (2 * (rw + rh));
            rect[4] += d;
            rect[5] += d;
            if (Math.min(rect[4], rect[5]) * 2 < MIN_SIZE + 2) continue;
            out.add(orderCorners(corners(rect)));
        }
        return out;
    }

    /** Andrew monotone chain，回傳逆時針凸包 */
    static List<float[]> convexHull(List<float[]> pts) {
        List<float[]> p = new ArrayList<>(pts);
        p.sort((a, b) -> a[0] != b[0] ? Float.compare(a[0], b[0]) : Float.compare(a[1], b[1]));
        int n = p.size();
        if (n < 3) return p;
        float[][] hull = new float[2 * n][];
        int k = 0;
        for (int i = 0; i < n; i++) {
            while (k >= 2 && cross(hull[k - 2], hull[k - 1], p.get(i)) <= 0) k--;
            hull[k++] = p.get(i);
        }
        for (int i = n - 2, t = k + 1; i >= 0; i--) {
            while (k >= t && cross(hull[k - 2], hull[k - 1], p.get(i)) <= 0) k--;
            hull[k++] = p.get(i);
        }
        List<float[]> res = new ArrayList<>();
        for (int i = 0; i < k - 1; i++) res.add(hull[i]);
        return res;
    }

    private static float cross(float[] o, float[] a, float[] b) {
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    }

    /** 旋轉卡尺：沿凸包每一條邊試一次，取面積最小的矩形 */
    static float[] minAreaRect(List<float[]> hull) {
        float[] best = null;
        double bestArea = Double.MAX_VALUE;
        int n = hull.size();
        for (int i = 0; i < n; i++) {
            float[] a = hull.get(i), b = hull.get((i + 1) % n);
            double ex = b[0] - a[0], ey = b[1] - a[1];
            double len = Math.hypot(ex, ey);
            if (len < 1e-6) continue;
            double ux = ex / len, uy = ey / len;
            double minU = Double.MAX_VALUE, maxU = -Double.MAX_VALUE, minV = Double.MAX_VALUE, maxV = -Double.MAX_VALUE;
            for (float[] p : hull) {
                double u = p[0] * ux + p[1] * uy, v = -p[0] * uy + p[1] * ux;
                minU = Math.min(minU, u); maxU = Math.max(maxU, u);
                minV = Math.min(minV, v); maxV = Math.max(maxV, v);
            }
            double area = (maxU - minU) * (maxV - minV);
            if (area < bestArea) {
                bestArea = area;
                double cu = (minU + maxU) / 2, cv = (minV + maxV) / 2;
                best = new float[]{(float) (cu * ux - cv * uy), (float) (cu * uy + cv * ux),
                        (float) ux, (float) uy, (float) ((maxU - minU) / 2), (float) ((maxV - minV) / 2)};
            }
        }
        if (best == null) {   // 退化情況：只有一個點
            float[] p = hull.get(0);
            best = new float[]{p[0], p[1], 1, 0, 0.5f, 0.5f};
        }
        return best;
    }

    /** 矩形內的平均機率（和官方 box_score_fast 一樣，用擴張前的框） */
    static float boxScore(float[] prob, int w, int h, float[] r) {
        float[] c = corners(r);
        int x0 = w, x1 = 0, y0 = h, y1 = 0;
        for (int i = 0; i < 8; i += 2) {
            x0 = Math.min(x0, (int) Math.floor(c[i])); x1 = Math.max(x1, (int) Math.ceil(c[i]));
            y0 = Math.min(y0, (int) Math.floor(c[i + 1])); y1 = Math.max(y1, (int) Math.ceil(c[i + 1]));
        }
        x0 = Math.max(0, x0); y0 = Math.max(0, y0); x1 = Math.min(w - 1, x1); y1 = Math.min(h - 1, y1);
        double sum = 0;
        int n = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                float dx = x + 0.5f - r[0], dy = y + 0.5f - r[1];
                float u = dx * r[2] + dy * r[3], v = -dx * r[3] + dy * r[2];
                if (Math.abs(u) <= r[4] && Math.abs(v) <= r[5]) { sum += prob[y * w + x]; n++; }
            }
        }
        return n == 0 ? 0 : (float) (sum / n);
    }

    static float[] corners(float[] r) {
        float ax = r[2] * r[4], ay = r[3] * r[4];      // 沿 u 方向的半邊
        float bx = -r[3] * r[5], by = r[2] * r[5];     // 沿 v 方向的半邊
        return new float[]{r[0] - ax - bx, r[1] - ay - by, r[0] + ax - bx, r[1] + ay - by,
                r[0] + ax + bx, r[1] + ay + by, r[0] - ax + bx, r[1] - ay + by};
    }

    /** 和官方 get_mini_boxes 相同的排序：左邊兩點上面的是左上，右邊兩點上面的是右上 */
    static float[] orderCorners(float[] c) {
        Integer[] idx = {0, 1, 2, 3};
        Arrays.sort(idx, (a, b) -> Float.compare(c[a * 2], c[b * 2]));
        int tl, bl, tr, br;
        if (c[idx[0] * 2 + 1] <= c[idx[1] * 2 + 1]) { tl = idx[0]; bl = idx[1]; } else { tl = idx[1]; bl = idx[0]; }
        if (c[idx[2] * 2 + 1] <= c[idx[3] * 2 + 1]) { tr = idx[2]; br = idx[3]; } else { tr = idx[3]; br = idx[2]; }
        return new float[]{c[tl * 2], c[tl * 2 + 1], c[tr * 2], c[tr * 2 + 1],
                c[br * 2], c[br * 2 + 1], c[bl * 2], c[bl * 2 + 1]};
    }

    /** 由上往下、同一列由左往右（和官方 sorted_boxes 相同的想法，同列容許高度一半的誤差） */
    static void sortReadingOrder(List<float[]> boxes) {
        boxes.sort((a, b) -> Float.compare(a[1], b[1]));
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i; j > 0; j--) {
                float[] p = boxes.get(j - 1), q = boxes.get(j);
                float tol = Math.max(10f, Math.min(height(p), height(q)) * 0.5f);
                if (Math.abs(q[1] - p[1]) < tol && q[0] < p[0]) {
                    boxes.set(j - 1, q);
                    boxes.set(j, p);
                } else break;
            }
        }
    }

    private static float height(float[] q) {
        return Math.max(Math.abs(q[7] - q[1]), Math.abs(q[5] - q[3]));
    }

    /** CTC 貪婪解碼。logits 是 [T][C] 攤平；0 = 空白，1..dict.length = 字表，最後一個 = 空格 */
    static String ctcDecode(float[] logits, int t, int c, String[] dict, float[] scoreOut) {
        StringBuilder sb = new StringBuilder();
        int prev = -1;
        double sum = 0;
        int n = 0;
        for (int i = 0; i < t; i++) {
            int best = 0;
            float bv = logits[i * c];
            for (int k = 1; k < c; k++) {
                float v = logits[i * c + k];
                if (v > bv) { bv = v; best = k; }
            }
            if (best != 0 && best != prev) {
                if (best <= dict.length) sb.append(dict[best - 1]);
                else sb.append(' ');
                sum += bv;
                n++;
            }
            prev = best;
        }
        if (scoreOut != null) scoreOut[0] = n == 0 ? 0 : (float) (sum / n);
        return sb.toString();
    }
}
