package com.harune.ui;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * 글자 재기·그리기와 그림 크기 맞추기. 게임(McG)과 검수용 미리보기(AwtG)가 똑같이 이 코드를 써서
 * 글자 너비·위치가 두 곳에서 정확히 같다.
 * 글꼴은 맑은 고딕 굵게 (윈도우에 기본으로 있는 글꼴. 없으면 자바 기본 글꼴로 대신 그린다).
 */
public final class Paint {
    private Paint() { }

    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    private static final Map<Integer, Font> FONTS = new HashMap<>();

    static Font font(double px) {
        return FONTS.computeIfAbsent((int) Math.round(px * 4), k -> new Font("Malgun Gothic", Font.BOLD, 1).deriveFont((float) (k / 4.0)));
    }

    private static final Map<String, String> CLEAN = new HashMap<>();
    private static final Map<String, Double> VMID = new HashMap<>();

    /** 글꼴에 없는 기호(☠ ♛ ⚔ ⚠ 등)는 네모로 깨지므로 빼고, 앞뒤 빈칸을 정리한다 */
    public static String clean(String s) {
        if (s == null) return "";
        if (CLEAN.size() > 4000) CLEAN.clear();   // [기능:오류 시험 고침] 8시간 동안 쌓이지 않게
        if (VMID.size() > 4000) VMID.clear();
        return CLEAN.computeIfAbsent(s, k -> {
            Font f = font(20);
            StringBuilder b = new StringBuilder();
            k.codePoints().forEach(cp -> { if (cp == 32 || f.canDisplay(cp)) b.appendCodePoint(cp); });
            return b.toString().replaceAll("\s{2,}", "  ").strip();
        });
    }

    public static double width(String s, double px) {
        s = clean(s);
        return s.isEmpty() ? 0 : font(px).getStringBounds(s, FRC).getWidth();
    }

    public static void hints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    /** 글자를 그린다. x = 왼쪽 끝, yCenter = 글자 세로 가운데 */
    public static void text(Graphics2D g, String s, double x, double yCenter, double px, int argb) {
        s = clean(s);
        if (s.isEmpty()) return;
        Font f = font(px);
        // 글자 모양의 실제 위아래(눈에 보이는 범위) 가운데를 yCenter 에 맞춘다. 숫자·한글이 섞여도 같은 줄에서 높이가 맞는다
        double mid = VMID.computeIfAbsent(s, k -> f.deriveFont(100f).createGlyphVector(FRC, k).getVisualBounds().getCenterY() / 100.0);
        g.setFont(f);
        g.setColor(new java.awt.Color(argb, true));
        g.drawString(s, (float) x, (float) (yCenter - mid * px));
    }

    /**
     * 원판 한 장을 (돌리지 않은 상태로) size×size 픽셀에 그린다. 칸 i 는 12시에서 시계 방향으로 i 번째.
     * 요즘 게임 화면처럼 납작하게: 칸은 단색, 칸 사이 얇은 어두운 선, 바깥 얇은 흰 테. 글자는 반지름 방향으로 바깥쪽에 붙여서.
     */
    public static void wheel(Graphics2D g, int size, int[] colors, String[] labels) {
        int n = Math.max(1, colors.length);
        double c = size / 2.0, r = size / 2.0 - Math.max(1, size / 90.0);
        double step = Math.PI * 2 / n;
        for (int i = 0; i < n; i++) {
            double a0 = -Math.PI / 2 + i * step;
            java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
            p.moveTo(c, c);
            int seg = Math.max(6, (int) Math.ceil(96.0 / n));
            for (int k = 0; k <= seg; k++) {
                double a = a0 + step * k / seg;
                p.lineTo(c + Math.cos(a) * r, c + Math.sin(a) * r);
            }
            p.closePath();
            g.setColor(new java.awt.Color(colors[i], true));
            g.fill(p);
        }
        float lw = (float) Math.max(1.2, size / 110.0);
        g.setStroke(new java.awt.BasicStroke(lw));
        g.setColor(new java.awt.Color(0x990A0C10, true));
        for (int i = 0; i < n && n > 1; i++) {
            double a = -Math.PI / 2 + i * step;
            g.draw(new java.awt.geom.Line2D.Double(c, c, c + Math.cos(a) * r, c + Math.sin(a) * r));
        }
        g.setStroke(new java.awt.BasicStroke(lw * 1.3f));
        g.setColor(new java.awt.Color(0x8CFFFFFF, true));
        g.draw(new java.awt.geom.Ellipse2D.Double(c - r, c - r, r * 2, r * 2));
        if (labels == null) return;
        double from = r * 0.26, to = r * 0.9, maxW = to - from;
        double px0 = Math.max(8, Math.min(size * 0.072, r * step * 0.42));
        for (int i = 0; i < n && i < labels.length; i++) {
            String s = clean(labels[i]);
            if (s.isEmpty()) continue;
            double px = px0;
            while (px > px0 * 0.62 && width(s, px) > maxW) px -= 0.5;
            String t = s;
            if (width(t, px) > maxW) { while (t.length() > 1 && width(t + "…", px) > maxW) t = t.substring(0, t.length() - 1); t = t + "…"; }
            double mid = -Math.PI / 2 + (i + 0.5) * step;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.translate(c, c);
            g2.rotate(mid);
            text(g2, t, to - width(t, px), 0, px, 0xFFFFFFFF);
            g2.dispose();
        }
    }

    /** 납작한 판 (G.box 와 같은 뜻). k = 화면 배율, 좌표는 판 왼쪽 위 기준 픽셀 */
    public static void box(Graphics2D g, double w, double h, double radius, double skew, int fill, int stroke) {
        java.awt.Shape s;
        if (skew == 0) s = new java.awt.geom.RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, radius * 2, radius * 2);
        else {
            double a = Math.abs(skew);
            java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
            if (skew > 0) { p.moveTo(a, 0); p.lineTo(w, 0); p.lineTo(w - a, h); p.lineTo(0, h); }
            else { p.moveTo(0, 0); p.lineTo(w - a, 0); p.lineTo(w, h); p.lineTo(a, h); }
            p.closePath();
            s = p;
        }
        if ((fill >>> 24) != 0) { g.setColor(new java.awt.Color(fill, true)); g.fill(s); }
        if ((stroke >>> 24) != 0) { g.setStroke(new java.awt.BasicStroke(1f)); g.setColor(new java.awt.Color(stroke, true)); g.draw(s); }
    }

    public static void tri(Graphics2D g, double w, double h, int argb) {
        java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
        p.moveTo(0, 0); p.lineTo(w, 0); p.lineTo(w / 2, h); p.closePath();
        g.setColor(new java.awt.Color(argb, true));
        g.fill(p);
    }

    /** 그림을 w×h 로 맞춘다. 많이 줄일 때는 절반씩 여러 번 줄여서 깨끗하게 */
    public static BufferedImage scaled(BufferedImage src, int w, int h) {
        w = Math.max(1, w); h = Math.max(1, h);
        BufferedImage cur = src;
        while (cur.getWidth() >= w * 2 && cur.getHeight() >= h * 2) cur = step(cur, cur.getWidth() / 2, cur.getHeight() / 2);
        return cur.getWidth() == w && cur.getHeight() == h ? cur : step(cur, w, h);
    }

    private static BufferedImage step(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    // [기능:새 화면 글자 시작] 가는 글씨·부드러운 그림자 (12/19 화면 다시 디자인)
    public static final int LIGHT = 1, SHADOW = 2;
    private static final Map<Integer, Font> LFONTS = new HashMap<>();

    static Font font(double px, int st) {
        if ((st & LIGHT) == 0) return font(px);
        return LFONTS.computeIfAbsent((int) Math.round(px * 4), k -> new Font("Malgun Gothic", Font.PLAIN, 1).deriveFont((float) (k / 4.0)));
    }

    public static double width(String s, double px, int st) {
        s = clean(s);
        return s.isEmpty() ? 0 : font(px, st).getStringBounds(s, FRC).getWidth();
    }

    /** 그림자가 퍼지는 거리 (글자 크기 비율) */
    public static double spread(double px) { return Math.max(2, px * 0.22); }

    private static final Map<String, BufferedImage> SHADOWS = new HashMap<>();

    /** 글자. st = LIGHT(가는 글씨) | SHADOW(사방으로 번지는 부드러운 그림자). x = 왼쪽 끝, yCenter = 세로 가운데 */
    public static void text(Graphics2D g, String s, double x, double yCenter, double px, int argb, int st) {
        s = clean(s);
        if (s.isEmpty()) return;
        Font f = font(px, st);
        if ((st & SHADOW) != 0) {
            double sc = Math.max(0.25, g.getTransform().getScaleX());
            double sp = spread(px);
            String key = s + "|" + Math.round(px * 4) + "|" + st + "|" + Math.round(sc * 1000);
            String fs = s;
            BufferedImage sh = SHADOWS.computeIfAbsent(key, k -> shadow(fs, f, px, sp, sc));
            if (SHADOWS.size() > 600) SHADOWS.clear();
            Graphics2D g2 = (Graphics2D) g.create();
            double al = ((argb >>> 24) & 0xFF) / 255.0;
            g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float) Math.min(1, al)));
            g2.translate(x - sp, yCenter - px * 0.8 - sp + px * 0.06);
            g2.scale(1 / sc, 1 / sc);
            g2.drawImage(sh, 0, 0, null);
            g2.dispose();
        }
        double mid = VMID.computeIfAbsent(s + "|" + (st & LIGHT), k -> f.deriveFont(100f).createGlyphVector(FRC, k.substring(0, k.lastIndexOf('|'))).getVisualBounds().getCenterY() / 100.0);
        g.setFont(f);
        g.setColor(new java.awt.Color(argb, true));
        g.drawString(s, (float) x, (float) (yCenter - mid * px));
    }

    /** 글자 모양을 검게 찍고 흐리게 번진 그림. (0,0) = 글자 왼쪽 끝 - sp, 글자 세로 가운데 - px*0.8 - sp */
    private static BufferedImage shadow(String s, Font f, double px, double sp, double sc) {
        double w = f.getStringBounds(s, FRC).getWidth();
        int W = Math.max(1, (int) Math.ceil((w + sp * 2) * sc)), H = Math.max(1, (int) Math.ceil((px * 1.6 + sp * 2) * sc));
        BufferedImage m = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D q = m.createGraphics();
        hints(q);
        q.scale(sc, sc);
        double mid = f.deriveFont(100f).createGlyphVector(FRC, s).getVisualBounds().getCenterY() / 100.0;
        q.setFont(f);
        q.setColor(java.awt.Color.BLACK);
        q.drawString(s, (float) sp, (float) (sp + px * 0.8 - mid * px));
        q.dispose();
        int[] a = new int[W * H];
        for (int i = 0; i < a.length; i++) a[i] = (m.getRGB(i % W, i / W) >>> 24);
        int r = Math.max(1, (int) Math.round(sp * sc / 2.2));
        for (int pass = 0; pass < 3; pass++) { a = blurH(a, W, H, r); a = blurV(a, W, H, r); }
        for (int i = 0; i < a.length; i++) {
            int al = Math.min(255, (int) Math.round(a[i] * 2.5));
            m.setRGB(i % W, i / W, (Math.min(240, al) << 24) | 0x05070A);
        }
        return m;
    }

    private static int[] blurH(int[] a, int W, int H, int r) {
        int[] o = new int[a.length];
        for (int y = 0; y < H; y++) {
            int sum = 0, n = 0;
            for (int x = -r; x < W + r; x++) {
                if (x + r < W && x + r >= 0) { sum += a[y * W + x + r]; }
                if (x - r - 1 >= 0) { sum -= a[y * W + x - r - 1]; }
                if (x >= 0 && x < W) o[y * W + x] = sum / (2 * r + 1);
            }
        }
        return o;
    }

    private static int[] blurV(int[] a, int W, int H, int r) {
        int[] o = new int[a.length];
        for (int x = 0; x < W; x++) {
            int sum = 0;
            for (int y = -r; y < H + r; y++) {
                if (y + r < H && y + r >= 0) sum += a[(y + r) * W + x];
                if (y - r - 1 >= 0) sum -= a[(y - r - 1) * W + x];
                if (y >= 0 && y < H) o[y * W + x] = sum / (2 * r + 1);
            }
        }
        return o;
    }
    // [기능:새 화면 글자 끝]
}
