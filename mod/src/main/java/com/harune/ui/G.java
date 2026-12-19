package com.harune.ui;

/**
 * 화면 코드가 쓰는 그리기 도구. 좌표는 가로 1920 × 세로 1080 기준.
 * 실제 창 크기에 맞추는 일은 구현한 쪽이 한다.
 *  - 게임 안: client/McG
 *  - 미리보기: tools/Preview.java 의 AwtG (같은 화면 코드를 그림 파일로)
 * 그림 이름은 textures/ui/ 아래 파일 이름(확장자 없이). 예: "dh_panel"
 */
public interface G {
    double vw();
    double vh();

    /** 지금 시각 (밀리초). 미리보기에서는 원하는 장면 시각을 돌려준다 */
    long now();

    /** 그림 전체를 그 자리·크기로 */
    void img(String name, double x, double y, double w, double h, double alpha);

    /** 그림의 일부(비율 sx0~sx1, sy0~sy1)를 그 자리·크기로 (9칸 늘림용) */
    void imgPart(String name, double sx0, double sy0, double sx1, double sy1, double x, double y, double w, double h, double alpha);

    void rect(double x, double y, double w, double h, int argb);

    /** 가로 그라데이션 사각형 (왼쪽 색 → 오른쪽 색) */
    void grad(double x, double y, double w, double h, int argbL, int argbR);

    double textW(String s, double px);

    /** 글자. anchor: 0 왼쪽, 1 가운데, 2 오른쪽. y 는 글자의 세로 가운데 */
    void text(String s, double x, double y, double px, int anchor, int argb);

    /** 플레이어 얼굴 */
    void face(String uuid, double x, double y, double size, double alpha);

    /** 그림 원본의 가로/세로 비율 (없으면 1) */
    double aspect(String name);

    /**
     * 원판 룰렛. 가운데 (cx, cy), 반지름 r, 시계 방향으로 deg 도 돌린 상태로 그린다.
     * 칸 i 는 위쪽(12시)에서 시계 방향으로 i 번째. key 가 같으면 같은 원판(칸·색·글자)으로 보고 다시 그리지 않는다.
     * labels 가 null 이면 글자 없이.
     */
    void wheel(String key, int[] colors, String[] labels, double cx, double cy, double r, double deg, double alpha);

    /**
     * 납작한 판. radius = 모서리 둥글기, skew = 평행사변형 기울기(윗변이 오른쪽으로 skew 만큼, 음수면 왼쪽),
     * fill = 채움색, stroke = 1픽셀 테두리색 (0 이면 없음). 크기가 같으면 다시 그리지 않는다.
     */
    void box(double x, double y, double w, double h, double radius, double skew, int fill, int stroke);

    /** 아래를 가리키는 삼각형 (바늘). (x, y) = 왼쪽 위, w×h 안에 */
    void tri(double x, double y, double w, double h, int argb);

    /** 흰색 단색 그림을 그 색으로 칠해서 */
    void tint(String name, double x, double y, double w, double h, int argb);

    /** 글자 (st = Paint.LIGHT 가는 글씨 | Paint.SHADOW 부드러운 그림자). anchor·y 는 text 와 같음 */
    void textX(String s, double x, double y, double px, int anchor, int argb, int st);

    double textWX(String s, double px, int st);

    /** textX + 너무 길면 줄이고 … */
    default void fitX(String s, double x, double y, double px, int anchor, int argb, double maxW, int st) {
        double p = px;
        while (p > px * 0.72 && textWX(s, p, st) > maxW) p -= 1;
        if (textWX(s, p, st) > maxW) {
            String t = s;
            while (t.length() > 1 && textWX(t + "…", p, st) > maxW) t = t.substring(0, t.length() - 1);
            s = t.stripTrailing() + "…";
        }
        textX(s, x, y, p, anchor, argb, st);
    }

    /** 효과음 (미리보기에서는 무시) */
    default void sound(String id, float pitch) { }

    // ---------------- 도움 함수 ----------------
    static int a(int argb, double alpha) {
        int al = (int) Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, alpha)));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    /** 9칸 늘림: 원본 테두리 비율(l,t,r,b)을 화면에서는 픽셀 크기(dl,dt,dr,db)로 고정하고 가운데만 늘린다 */
    default void nine(String n, double x, double y, double w, double h, double l, double t, double r, double b,
                      double dl, double dt, double dr, double db, double al) {
        double[] sx = {0, l, 1 - r, 1}, sy = {0, t, 1 - b, 1};
        double[] dx = {x, x + dl, x + w - dr, x + w}, dy = {y, y + dt, y + h - db, y + h};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
            double ww = dx[i + 1] - dx[i], hh = dy[j + 1] - dy[j];
            if (ww <= 0.5 || hh <= 0.5) continue;
            imgPart(n, sx[i], sy[j], sx[i + 1], sy[j + 1], dx[i], dy[j], ww, hh, al);
        }
    }

    /** 가로로만 늘림 (양 끝 비율 e 를 화면 de 픽셀로 고정) */
    default void three(String n, double x, double y, double w, double h, double e, double de, double al) {
        imgPart(n, 0, 0, e, 1, x, y, de, h, al);
        imgPart(n, e, 0, 1 - e, 1, x + de, y, w - de * 2, h, al);
        imgPart(n, 1 - e, 0, 1, 1, x + w - de, y, de, h, al);
    }

    /** 글자가 maxW 보다 길면 크기를 줄이고, 그래도 넘치면 끝을 … 로 */
    default void fit(String s, double x, double y, double px, int anchor, int argb, double maxW) {
        double p = px;
        while (p > px * 0.72 && textW(s, p) > maxW) p -= 1;
        if (textW(s, p) > maxW) {
            String t = s;
            while (t.length() > 1 && textW(t + "…", p) > maxW) t = t.substring(0, t.length() - 1);
            s = t.stripTrailing() + "…";
        }
        text(s, x, y, p, anchor, argb);
    }

    /** 게임 화면 위에 바로 쓰는 글자 (네 방향 어두운 테두리) */
    default void outline(String s, double x, double y, double px, int anchor, int argb, double maxW) {
        double p = px;
        while (p > px * 0.72 && textW(s, p) > maxW) p -= 1;
        double o = Math.max(1.2, p / 16);
        int dark = a(0xE0100818, ((argb >>> 24) & 0xFF) / 255.0);
        text(s, x - o, y, p, anchor, dark);
        text(s, x + o, y, p, anchor, dark);
        text(s, x, y - o, p, anchor, dark);
        text(s, x, y + o, p, anchor, dark);
        text(s, x, y, p, anchor, argb);
    }
}
