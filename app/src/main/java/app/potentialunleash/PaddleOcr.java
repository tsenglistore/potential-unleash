package app.potentialunleash;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;

import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * 拍照取字的辨識引擎：百度 PaddleOCR 的 PP-OCRv6 small（Apache 2.0 授權），
 * 用 ONNX Runtime 在手機上離線執行，不需要網路，也不需要下載模型。
 */
final class PaddleOcr {

    static final class Line {
        final String text;
        final Rect box;
        Line(String text, Rect box) { this.text = text; this.box = box; }
    }

    private static final int DET_MAX_SIDE = 1600;   // 偵測用的縮圖大小（夠看清楚小字，又不會太慢）
    private static final int REC_HEIGHT = 48;
    private static final int REC_MAX_WIDTH = 3200;
    private static final float DROP_SCORE = 0.5f;   // 信心太低的行不要（和官方預設相同）

    private static PaddleOcr instance;

    private final OrtEnvironment env;
    private final OrtSession det, rec;
    private final String detIn, recIn;
    private final String[] dict;

    /** 第一次呼叫會載入模型（約 1～2 秒），之後重複使用 */
    static synchronized PaddleOcr get(Context c) throws Exception {
        if (instance == null) instance = new PaddleOcr(c.getApplicationContext());
        return instance;
    }

    private PaddleOcr(Context c) throws Exception {
        env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        o.setIntraOpNumThreads(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors())));
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        det = env.createSession(asset(c, "ocr/det.onnx"), o);
        rec = env.createSession(asset(c, "ocr/rec.onnx"), o);
        detIn = det.getInputNames().iterator().next();
        recIn = rec.getInputNames().iterator().next();
        String d = new String(asset(c, "ocr/dict.txt"), StandardCharsets.UTF_8);
        List<String> chars = new ArrayList<>();
        for (String s : d.split("\n", -1)) {
            if (s.endsWith("\r")) s = s.substring(0, s.length() - 1);
            chars.add(s);
        }
        while (!chars.isEmpty() && chars.get(chars.size() - 1).isEmpty()) chars.remove(chars.size() - 1);
        dict = chars.toArray(new String[0]);
    }

    private static byte[] asset(Context c, String name) throws Exception {
        try (InputStream in = c.getAssets().open(name)) {
            return NoteStore.readAll(in);
        }
    }

    /** 辨識整張照片，回傳每一行（已照閱讀順序排好），框的座標是照片座標 */
    List<Line> recognize(Bitmap photo) throws Exception {
        int W = photo.getWidth(), H = photo.getHeight();
        float k = Math.min(1f, DET_MAX_SIDE / (float) Math.max(W, H));
        int nw = Math.max(32, Math.round(W * k / 32f) * 32);
        int nh = Math.max(32, Math.round(H * k / 32f) * 32);

        // ---- 偵測：找出每一行字的位置
        Bitmap small = Bitmap.createScaledBitmap(photo, nw, nh, true);
        float[] input = toTensor(small, true);
        if (small != photo) small.recycle();
        float[] prob;
        try (OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), new long[]{1, 3, nh, nw});
             OrtSession.Result r = det.run(Collections.singletonMap(detIn, t))) {
            FloatBuffer fb = ((OnnxTensor) r.get(0)).getFloatBuffer();
            prob = new float[fb.remaining()];
            fb.get(prob);
        }
        List<float[]> boxes = OcrCore.detect(prob, nw, nh);
        OcrCore.sortReadingOrder(boxes);

        // ---- 辨識：把每一行切出來轉正，再讀字
        float sx = W / (float) nw, sy = H / (float) nh;
        List<Line> out = new ArrayList<>();
        for (float[] q : boxes) {
            float[] src = new float[8];
            for (int i = 0; i < 8; i += 2) { src[i] = q[i] * sx; src[i + 1] = q[i + 1] * sy; }
            String text = readLine(photo, src);
            if (text == null) continue;
            text = text.trim();
            if (text.isEmpty()) continue;
            out.add(new Line(text, bounds(src, W, H)));
        }
        return out;
    }

    private String readLine(Bitmap photo, float[] q) throws Exception {
        float cw = Math.max(dist(q, 0, 1), dist(q, 3, 2));
        float ch = Math.max(dist(q, 0, 3), dist(q, 1, 2));
        if (cw < 2 || ch < 2) return null;
        boolean rotate = ch / cw >= 1.5f;          // 直排：轉 90 度（逆時針）再讀
        float outW = rotate ? ch : cw, outH = rotate ? cw : ch;
        float scale = REC_HEIGHT / outH;
        int w = Math.min(REC_MAX_WIDTH, Math.max(1, (int) Math.ceil(outW * scale)));
        float sxw = w / outW;                        // 寬度被上限截斷時一起壓扁
        float[] dst = rotate
                ? new float[]{0, cw, 0, 0, ch, 0, ch, cw}      // 左上→左下、右上→左上、右下→右上、左下→右下
                : new float[]{0, 0, cw, 0, cw, ch, 0, ch};
        for (int i = 0; i < 8; i += 2) { dst[i] *= sxw; dst[i + 1] *= scale; }

        Matrix m = new Matrix();
        if (!m.setPolyToPoly(q, 0, dst, 0, 4)) return null;
        Bitmap crop = Bitmap.createBitmap(w, REC_HEIGHT, Bitmap.Config.ARGB_8888);
        BitmapShader shader = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        shader.setLocalMatrix(m);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        p.setShader(shader);
        new Canvas(crop).drawPaint(p);
        float[] input = toTensor(crop, false);
        crop.recycle();

        try (OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), new long[]{1, 3, REC_HEIGHT, w});
             OrtSession.Result r = rec.run(Collections.singletonMap(recIn, t))) {
            OnnxTensor o = (OnnxTensor) r.get(0);
            long[] shape = o.getInfo().getShape();      // [1, T, C]
            FloatBuffer fb = o.getFloatBuffer();
            float[] logits = new float[fb.remaining()];
            fb.get(logits);
            float[] score = new float[1];
            String s = OcrCore.ctcDecode(logits, (int) shape[1], (int) shape[2], dict, score);
            return score[0] < DROP_SCORE ? null : s;
        }
    }

    /** 轉成模型要的 [3][H][W]，通道順序 BGR（和 PaddleOCR 用 OpenCV 讀圖一致） */
    private static float[] toTensor(Bitmap b, boolean det) {
        int w = b.getWidth(), h = b.getHeight(), n = w * h;
        int[] px = new int[n];
        b.getPixels(px, 0, w, 0, 0, w, h);
        float[] t = new float[3 * n];
        for (int i = 0; i < n; i++) {
            int c = px[i];
            float r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, bl = (c & 0xFF) / 255f;
            if (det) {
                t[i] = (bl - 0.485f) / 0.229f;
                t[n + i] = (g - 0.456f) / 0.224f;
                t[2 * n + i] = (r - 0.406f) / 0.225f;
            } else {
                t[i] = (bl - 0.5f) / 0.5f;
                t[n + i] = (g - 0.5f) / 0.5f;
                t[2 * n + i] = (r - 0.5f) / 0.5f;
            }
        }
        return t;
    }

    private static float dist(float[] q, int a, int b) {
        return (float) Math.hypot(q[a * 2] - q[b * 2], q[a * 2 + 1] - q[b * 2 + 1]);
    }

    private static Rect bounds(float[] q, int W, int H) {
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (int i = 0; i < 8; i += 2) {
            x0 = Math.min(x0, q[i]); x1 = Math.max(x1, q[i]);
            y0 = Math.min(y0, q[i + 1]); y1 = Math.max(y1, q[i + 1]);
        }
        return new Rect(Math.max(0, Math.round(x0)), Math.max(0, Math.round(y0)),
                Math.min(W, Math.round(x1)), Math.min(H, Math.round(y1)));
    }
}
