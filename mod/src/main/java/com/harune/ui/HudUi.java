package com.harune.ui;

/**
 * 연대책임 다이아서버 화면. 기준 1920×1080. 받침 판 없이 글자·얇은 선·부드러운 그림자 (평소 화면은 HudNew 2안).
 *  - 위 가운데: 공동 목표 (납품 / 목표, 막대, 남은 시간) + 5분 유예 카운트다운
 *  - 왼쪽 위: 내 칭호·납품·순위, 기여도 1~3위, 최근 소식 3줄
 *  - 오른쪽 위: 후원 알림 (작게 쌓임), 그 아래 강화 결과 같은 짧은 소식
 *  - 오른쪽: 대기 중인 후원, 걸린 효과
 *  - 가운데: 큰 알림 (유예 시작·중단, 즉사)
 *  - 끝나면: 결과 화면
 */
public final class HudUi {
    private HudUi() { }

    static final int BG = 0xD90D1015, BG_SOFT = 0xA60D1015;
    static final int WHITE = HudNew.WHITE, SUB = HudNew.SUB, DIM = HudNew.DIM, GOLD = HudNew.GOLD, GOOD = HudNew.GOOD, BAD = HudNew.BAD;
    static final int DIA = HudNew.DIA;
    static final int[] MEDAL = HudNew.MEDAL;

    public static void draw(G g) {
        long now = g.now();
        St.expire(now);
        if (St.result != null && now - St.result.at < RESULT_MS) { result(g, now); return; }   // 결과 화면이 뜨면 평소 화면은 숨김 (25초 뒤 사라짐)
        blackout(g, now);
        HudNew.draw(g);
        if (St.big != null) big(g, now);
    }

    static double fade(long age, long life, long in, long out) {
        if (age < 0) return 0;
        if (age < in) return age / (double) in;
        if (age > life - out) return Math.max(0, (life - age) / (double) out);
        return 1;
    }

    static double ease(double t) { t = Math.max(0, Math.min(1, t)); return 1 - Math.pow(1 - t, 3); }

    static String clock(long sec) {
        long s = Math.max(0, sec);
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%02d:%02d", s / 60, s % 60);
    }

    /** 그림 아이콘 (세로 가운데 cy, 높이 h). 너비를 돌려준다 */
    static double icon(G g, String n, double x, double cy, double h, double al) {
        double w = h * g.aspect(n);
        g.img(n, x, cy - h / 2, w, h, al);
        return w;
    }

    /** 칭호 배지 그림 (높이 h). 너비를 돌려준다 */
    static double badge(G g, int b, double x, double cy, double h, double al) {
        b = Math.max(0, Math.min(5, b));
        return icon(g, St.BADGE_IMG[b], x, cy, h, al);
    }

    static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = 0;
        for (int s = 0; s < 32; s += 8) {
            int ca = (a >>> s) & 0xFF, cb = (b >>> s) & 0xFF;
            r |= ((int) Math.round(ca + (cb - ca) * t) & 0xFF) << s;
        }
        return r;
    }


    // [기능:화면 다시 디자인 시작] 12/19 2안(중계 화면형)에 맞춤: 받침 판 없이 글자·얇은 선·부드러운 그림자
    static final int B = Paint.SHADOW, L = Paint.SHADOW | Paint.LIGHT;

    // ------------------------------------------------------------ 가운데 큰 알림
    static void big(G g, long now) {
        St.Big b = St.big;
        long age = now - b.at;
        double al = fade(age, b.ms, 160, 500);
        int c = switch (b.kind) { case "grace" -> GOLD; case "death" -> BAD; case "stop" -> 0xFFFF8A4A; case "harass" -> 0xFFFF6E5A; default -> WHITE; };
        double cy = g.vh() * 0.33, cx = g.vw() / 2;
        double sc = 1 + (1 - ease(age / 260.0)) * 0.18;
        if (b.kind.equals("death") && age < 600) g.rect(0, 0, g.vw(), g.vh(), G.a(0xFFB0101E, 0.24 * (1 - age / 600.0)));
        double px = 54 * sc, tw = Math.min(g.textWX(b.title, px, B), g.vw() * 0.7);
        g.fitX(b.title, cx, cy, px, 1, G.a(c, al), g.vw() * 0.7, B);
        double lw = 150 * ease(age / 400.0);
        HudNew.line(g, cx - tw / 2 - 28 - lw, cy, lw, 2, G.a(c, al * 0.9), lw, 0);
        HudNew.line(g, cx + tw / 2 + 28, cy, lw, 2, G.a(c, al * 0.9), 0, lw);
        if (!b.sub.isEmpty()) g.fitX(b.sub, cx, cy + 46, 18, 1, G.a(WHITE, al), g.vw() * 0.7, L);
    }

    // ------------------------------------------------------------ 단체 정전
    static void blackout(G g, long now) {
        if (now >= St.blackoutUntil) return;
        long left = St.blackoutUntil - now, age = now - St.blackoutAt;
        double al = Math.min(Math.min(1, age / 400.0), Math.min(1, left / 800.0));
        g.rect(0, 0, g.vw(), g.vh(), G.a(0xFF000000, 0.55 * al));
        g.textX("단체 정전  " + (left + 999) / 1000 + "초", g.vw() / 2, g.vh() * 0.72, 17, 1, G.a(SUB, al), L);
    }

    // ------------------------------------------------------------ 결과 화면
    // [기능:오류 시험 고침] 결과 화면이 끝날 때까지 화면을 덮지 않게 25초 뒤 서서히 사라짐
    static final long RESULT_MS = 25000;

    static void result(G g, long now) {
        St.Result r = St.result;
        long age = now - r.at;
        double al = Math.min(1, age / 500.0) * Math.max(0, Math.min(1, (RESULT_MS - age) / 1000.0));
        g.rect(0, 0, g.vw(), g.vh(), G.a(0xFF05070A, 0.78 * al));
        double cx = g.vw() / 2, y = 118;
        int c = r.ok ? GOLD : BAD;
        String title = r.ok ? "졸업 성공" : "졸업 실패";
        g.textX(title, cx, y, 64, 1, G.a(c, al), B);
        double tw = g.textWX(title, 64, B), lw = 180 * ease((age - 200) / 500.0);
        HudNew.line(g, cx - tw / 2 - 32 - lw, y, lw, 2, G.a(c, al), lw, 0);
        HudNew.line(g, cx + tw / 2 + 32, y, lw, 2, G.a(c, al), 0, lw);
        y += 58;
        String a1 = "납품 " + r.delivered, a2 = "목표 " + r.goal;
        double w1 = g.textWX(a1, 22, B), w2 = g.textWX(a2, 22, L);
        double sx = cx - (w1 + 40 + w2) / 2;
        g.textX(a1, sx, y, 22, 0, G.a(DIA, al), B);
        g.rect(sx + w1 + 19, y - 10, 1, 20, G.a(0x50FFFFFF, al));
        g.textX(a2, sx + w1 + 40, y, 22, 0, G.a(SUB, al), L);
        y += 62;
        int n = r.top.size();
        int cols = n > 9 ? 2 : 1;
        int per = (n + cols - 1) / Math.max(1, cols);
        double cw = 460, gap = 80, total = cols * cw + (cols - 1) * gap, x0 = cx - total / 2, rh = 40;
        g.textX("기여도 순위", x0, y, 14, 0, G.a(SUB, al), L);
        HudNew.line(g, x0, y + 16, total, 1, G.a(0x40FFFFFF, al), 0, 120);
        y += 40;
        for (int i = 0; i < n; i++) {
            St.Top t = r.top.get(i);
            int col = i / Math.max(1, per), row = i % Math.max(1, per);
            double x = x0 + col * (cw + gap), yy = y + row * rh + rh / 2;
            double la = Math.max(0, Math.min(1, (age - 300 - i * 50) / 300.0)) * al;
            if (la <= 0) continue;
            g.textX(String.valueOf(i + 1), x + 14, yy, 18, 1, G.a(i < 3 ? MEDAL[i] : DIM, la), B);
            double bx = x + 42;
            bx += badge(g, t.b, bx, yy, 20, la) + 12;
            String c2 = String.valueOf(t.c);
            g.textX(c2, x + cw, yy, 18, 2, G.a(i < 3 ? MEDAL[i] : WHITE, la), B);
            icon(g, "icons/diamond", x + cw - g.textWX(c2, 18, B) - 22, yy, 15, la);
            g.fitX(t.n, bx, yy, 17, 0, G.a(WHITE, la), x + cw - 34 - g.textWX(c2, 18, B) - bx, B);
            HudNew.line(g, x, yy + rh / 2, cw, 1, G.a(0x1CFFFFFF, la), 60, 60);
        }
    }
    // [기능:화면 다시 디자인 끝]
}
