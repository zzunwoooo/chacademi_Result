package com.harune.ui;

/**
 * 다른 G 위에 (ox, oy) 로 옮기고 k 배로 줄여서 그리는 도구.
 * 룰렛 카드처럼 한 덩어리를 통째로 작게 만들어 다른 자리에 놓을 때 쓴다.
 */
final class Sub implements G {
    private final G b;
    private final double ox, oy, k;

    Sub(G base, double ox, double oy, double k) { this.b = base; this.ox = ox; this.oy = oy; this.k = k; }

    private double X(double x) { return ox + x * k; }
    private double Y(double y) { return oy + y * k; }

    @Override public double vw() { return b.vw() / k; }
    @Override public double vh() { return b.vh() / k; }
    @Override public long now() { return b.now(); }
    @Override public void img(String n, double x, double y, double w, double h, double a) { b.img(n, X(x), Y(y), w * k, h * k, a); }
    @Override public void imgPart(String n, double sx0, double sy0, double sx1, double sy1, double x, double y, double w, double h, double a) { b.imgPart(n, sx0, sy0, sx1, sy1, X(x), Y(y), w * k, h * k, a); }
    @Override public void rect(double x, double y, double w, double h, int c) { b.rect(X(x), Y(y), w * k, h * k, c); }
    @Override public void grad(double x, double y, double w, double h, int l, int r) { b.grad(X(x), Y(y), w * k, h * k, l, r); }
    @Override public double textW(String s, double px) { return b.textW(s, px * k) / k; }
    @Override public void text(String s, double x, double y, double px, int anchor, int c) { b.text(s, X(x), Y(y), px * k, anchor, c); }
    @Override public double textWX(String s, double px, int st) { return b.textWX(s, px * k, st) / k; }
    @Override public void textX(String s, double x, double y, double px, int anchor, int c, int st) { b.textX(s, X(x), Y(y), px * k, anchor, c, st); }
    @Override public void face(String u, double x, double y, double s, double a) { b.face(u, X(x), Y(y), s * k, a); }
    @Override public double aspect(String n) { return b.aspect(n); }
    @Override public void wheel(String key, int[] cols, String[] labels, double cx, double cy, double r, double deg, double a) { b.wheel(key, cols, labels, X(cx), Y(cy), r * k, deg, a); }
    @Override public void box(double x, double y, double w, double h, double rad, double skew, int fill, int stroke) { b.box(X(x), Y(y), w * k, h * k, rad * k, skew * k, fill, stroke); }
    @Override public void tri(double x, double y, double w, double h, int c) { b.tri(X(x), Y(y), w * k, h * k, c); }
    @Override public void tint(String n, double x, double y, double w, double h, int c) { b.tint(n, X(x), Y(y), w * k, h * k, c); }
    @Override public void sound(String id, float pitch) { b.sound(id, pitch); }
}
