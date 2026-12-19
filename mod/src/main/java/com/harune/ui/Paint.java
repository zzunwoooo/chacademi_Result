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
}
