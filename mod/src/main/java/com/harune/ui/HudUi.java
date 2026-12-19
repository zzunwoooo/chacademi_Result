package com.harune.ui;

/**
 * 연대책임 다이아서버 화면. 기준 1920×1080. 납작한 반투명 판 + 얇은 색 선 + 굵은 글씨.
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
    static final int WHITE = 0xFFF4F6FA, SUB = 0xFF9AA3B2, DIM = 0xFF6E7684, GOLD = 0xFFFFC94A, GOOD = 0xFF46E39A, BAD = 0xFFFF4D5E;
    static final int DIA = 0xFF5FE3F0;
    static final int[] MEDAL = {0xFFFFC94A, 0xFFD3DAE4, 0xFFE0975A};

    public static void draw(G g) {
        long now = g.now();
        St.expire(now);
        if (St.result != null) { result(g, now); return; }   // 결과 화면이 뜨면 평소 화면은 숨김
        blackout(g, now);
        goalPanel(g, now);
        left(g, now);
        right(g, now);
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

    // ------------------------------------------------------------ 위 가운데 공동 목표
    static final double GP_W = 560, GP_H = 70, GP_Y = 12;

    static void goalPanel(G g, long now) {
        double cx = g.vw() / 2, x = cx - GP_W / 2, y = GP_Y;
        g.box(x, y, GP_W, GP_H, 0, 0, BG, 0);
        g.rect(x, y, GP_W, 2, DIA);
        // 왼쪽: 다이아 + 납품 / 목표
        double ix = x + 18;
        ix += icon(g, "icons/diamond", ix, y + 31, 34, 1) + 12;
        long dAge = now - St.deliveredAt, gAge = now - St.goalAt;
        int dc = dAge < 900 ? mix(DIA, WHITE, dAge / 900.0) : WHITE;
        String dv = String.valueOf(St.delivered);
        g.text(dv, ix, y + 31, 34, 0, dc);
        double tx = ix + g.textW(dv, 34) + 8;
        g.text("/", tx, y + 33, 24, 0, DIM);
        tx += g.textW("/", 24) + 8;
        int gc = gAge < 1500 ? mix(St.goalDir > 0 ? BAD : GOOD, WHITE, gAge / 1500.0) : WHITE;
        String gv = String.valueOf(St.goal);
        g.text(gv, tx, y + 33, 26, 0, gc);
        if (gAge < 1500 && St.goalDir != 0) {
            double up = ease(gAge / 1500.0) * 14;
            g.text(St.goalDir > 0 ? "▲" : "▼", tx + g.textW(gv, 26) + 6, y + 30 - (St.goalDir > 0 ? up : -up), 14, 0,
                    G.a(St.goalDir > 0 ? BAD : GOOD, 1 - gAge / 1500.0));
        }
        // 오른쪽: 남은 시간 / 단계
        double rx = x + GP_W - 18;
        String big, small;
        int bc = WHITE;
        switch (St.phase) {
            case "WAIT" -> { big = "시작 전"; small = "목표 " + St.goal + "개"; bc = SUB; }
            case "COUNTDOWN" -> { big = "곧 시작"; small = "준비하세요"; bc = GOLD; }
            case "PAUSE" -> { big = "일시정지"; small = "남은 " + clock(St.remain); bc = GOLD; }
            case "END" -> { big = St.success ? "졸업 성공" : "실패"; small = "8시간 종료"; bc = St.success ? GOOD : BAD; }
            default -> {
                long r = St.remainNow(now);
                big = clock(r);
                small = r <= 0 && St.grace >= 0 ? "유예로 연장 중" : "남은 시간";
                if (r <= 600) bc = (now / 500 % 2 == 0) ? BAD : WHITE;
            }
        }
        g.text(small, rx, y + 18, 12, 2, SUB);
        g.text(big, rx, y + 38, 24, 2, bc);
        // 아래: 막대
        double bx = x + 18, bw = GP_W - 36, by = y + GP_H - 12, bh = 5;
        double pr = St.goal <= 0 ? 1 : Math.min(1, St.delivered / (double) St.goal);
        g.rect(bx, by, bw, bh, 0x2EFFFFFF);
        g.rect(bx, by, bw * pr, bh, St.delivered >= St.goal && St.goal > 0 ? GOLD : DIA);
        if (dAge < 600) g.rect(bx, by, bw * pr, bh, G.a(0xFFFFFFFF, 0.6 * (1 - dAge / 600.0)));
        grace(g, now, cx, y + GP_H + 8);
    }

    /** 5분 유예: 목표를 넘으면 목표 판 바로 아래에 크게 */
    static void grace(G g, long now, double cx, double y) {
        long gr = St.graceNow(now);
        if (gr < 0 || "END".equals(St.phase)) return;
        double w = 380, h = 64, x = cx - w / 2;
        double pulse = 0.5 + 0.5 * Math.sin(now / 260.0);
        g.box(x, y, w, h, 0, 0, 0xEE1A1405, 0);
        g.rect(x, y, w, 2, GOLD);
        g.rect(x, y + h - 2, w * (gr / 300.0), 2, G.a(GOLD, 0.8));
        g.text("졸업까지", x + 18, y + 22, 14, 0, GOLD);
        g.text("목표가 다시 오르면 멈춥니다", x + 18, y + 44, 12, 0, SUB);
        g.text(clock(gr), x + w - 18, y + h / 2, 36, 2, gr <= 10 ? mix(BAD, WHITE, pulse) : mix(GOLD, WHITE, pulse * 0.4));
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

    // ------------------------------------------------------------ 왼쪽 위
    static final double LX = 14, LY = 14, LW = 316;

    static void left(G g, long now) {
        double y = LY;
        // 내 정보
        if (St.player) {
            double h = 58;
            g.box(LX, y, LW, h, 0, 0, BG, 0);
            int bc = St.BADGE_COLOR[St.badge];
            g.rect(LX, y, 3, h, bc);
            double bw = badge(g, St.badge, LX + 14, y + 20, 22, 1);
            g.text(St.rank > 0 ? St.rank + "위" : "순위 없음", LX + 14 + bw + 10, y + 20, 15, 0, WHITE);
            if (St.count > 0) g.text("/ " + St.count + "명", LX + 14 + bw + 10 + g.textW(St.rank > 0 ? St.rank + "위" : "순위 없음", 15) + 6, y + 20, 12, 0, SUB);
            g.text("내 납품", LX + 14, y + 43, 12, 0, SUB);
            double nx = LX + 14 + g.textW("내 납품", 12) + 8;
            nx += icon(g, "icons/diamond", nx, y + 43, 14, 1) + 5;
            g.text(St.my + "개", nx, y + 43, 15, 0, DIA);
            y += h + 6;
        } else {
            g.box(LX, y, LW, 30, 0, 0, BG_SOFT, 0);
            g.text("관전 중", LX + 14, y + 15, 14, 0, SUB);
            y += 36;
        }
        // 기여도 1~3위
        g.box(LX, y, LW, 22, 0, 0, BG_SOFT, 0);
        g.text("기여도 순위", LX + 12, y + 11, 12, 0, SUB);
        g.text("/순위 로 전체 보기", LX + LW - 12, y + 11, 11, 2, DIM);
        y += 24;
        if (St.top.isEmpty()) {
            g.box(LX, y, LW, 32, 0, 0, BG_SOFT, 0);
            g.text("아직 납품한 사람이 없습니다", LX + 14, y + 16, 13, 0, DIM);
            y += 34;
        }
        for (int i = 0; i < St.top.size() && i < 3; i++) {
            St.Top t = St.top.get(i);
            double h = 36;
            g.box(LX, y, LW, h, 0, 0, BG, 0);
            g.box(LX + 10, y + 7, 22, 22, 11, 0, MEDAL[i], 0);
            g.text(String.valueOf(i + 1), LX + 21, y + h / 2, 14, 1, 0xFF0D1015);
            double bx = LX + 40;
            bx += badge(g, t.b, bx, y + h / 2, 21, 1) + 8;
            String c = String.valueOf(t.c);
            double cw = g.textW(c, 15), iw = 14 * g.aspect("icons/diamond");
            g.text(c, LX + LW - 12, y + h / 2, 15, 2, WHITE);
            icon(g, "icons/diamond", LX + LW - 12 - cw - 5 - iw, y + h / 2, 14, 1);
            g.fit(t.n, bx, y + h / 2, 15, 0, St.BADGE_COLOR[t.b] | 0xFF000000, LX + LW - 12 - cw - iw - 14 - bx);
            y += h + 2;
        }
        // 최근 소식
        if (!St.logs.isEmpty()) {
            y += 6;
            for (int i = 0; i < St.logs.size() && i < 3; i++) {
                double al = i == 0 ? 1 : i == 1 ? 0.8 : 0.6;
                g.box(LX, y, LW, 24, 0, 0, G.a(BG_SOFT, al), 0);
                g.fit(St.logs.get(i), LX + 10, y + 12, 12, 0, G.a(i == 0 ? WHITE : SUB, al), LW - 20);
                y += 26;
            }
        }
    }

    // ------------------------------------------------------------ 오른쪽
    static final double RW = 360;

    static int kindColor(String k) { return "good".equals(k) ? GOOD : "bad".equals(k) ? BAD : SUB; }

    static void right(G g, long now) {
        double right = g.vw() - 14, y = 14;
        // 후원 알림: 작게 쌓임, 화면 가운데를 가리지 않음
        for (St.Banner b : St.banners) {
            long age = now - b.at;
            double al = fade(age, St.BANNER_MS, 150, 600);
            double slide = (1 - ease(age / 220.0)) * 40;
            double h = 56, x = right - RW + slide;
            int kc = kindColor(b.kind);
            g.box(x, y, RW, h, 0, 0, G.a(BG, al), 0);
            g.rect(x, y, 3, h, G.a(kc, al));
            double iw = b.icon.isEmpty() ? 0 : icon(g, b.icon, x + 12, y + h / 2, 38, al) + 10;
            double tx = x + 12 + iw, maxW = x + RW - 12 - tx;
            String top = b.donor + " · 별풍선 " + b.count + "개";
            g.fit(top, tx, y + 17, 12, 0, G.a(SUB, al), maxW);
            String name = b.name + (b.target.isEmpty() ? "" : "  → " + b.target);
            g.fit(name, tx, y + 37, 16, 0, G.a(kc == SUB ? WHITE : kc, al), maxW);
            y += h + 4;
        }
        for (St.Toast t : St.toasts) {
            long age = now - t.at;
            double al = fade(age, St.TOAST_MS, 120, 500);
            double h = 28, x = right - RW;
            g.box(x, y, RW, h, 0, 0, G.a(BG, al), 0);
            g.rect(x, y, 3, h, G.a(t.ok ? DIA : BAD, al));
            g.fit(t.text, x + 14, y + h / 2, 14, 0, G.a(WHITE, al), RW - 24);
            y += h + 4;
        }
        // 대기 중인 후원
        y = Math.max(y + 6, 260);
        if (!St.queue.isEmpty()) {
            g.box(right - RW, y, RW, 22, 0, 0, BG_SOFT, 0);
            g.text("대기 중인 후원 " + St.queue.size() + "건", right - RW + 12, y + 11, 12, 0, GOLD);
            y += 24;
            for (int i = 0; i < St.queue.size() && i < 3; i++) {
                g.box(right - RW, y, RW, 22, 0, 0, BG_SOFT, 0);
                g.fit(St.queue.get(i), right - RW + 12, y + 11, 12, 0, SUB, RW - 24);
                y += 24;
            }
            y += 6;
        }
        // 걸린 효과
        for (St.Effect e : St.effects) {
            long left = Math.max(0, e.ms - (now - e.at));
            double h = 34, x = right - 250;
            g.box(x, y, 250, h, 0, 0, BG, 0);
            g.rect(x, y, 3, h, BAD);
            double iw = icon(g, e.icon, x + 10, y + h / 2 - 1, 24, 1) + 8;
            g.fit(e.name, x + 10 + iw, y + 14, 13, 0, WHITE, 150);
            g.text((left + 999) / 1000 + "초", x + 240, y + 14, 13, 2, GOLD);
            double bw = 250 - 20 - iw;
            g.rect(x + 10 + iw, y + h - 8, bw, 3, 0x2EFFFFFF);
            g.rect(x + 10 + iw, y + h - 8, bw * Math.min(1, left / (double) e.total), 3, BAD);
            y += h + 3;
        }
    }

    // ------------------------------------------------------------ 가운데 큰 알림
    static void big(G g, long now) {
        St.Big b = St.big;
        long age = now - b.at;
        double al = fade(age, b.ms, 160, 500);
        int c = switch (b.kind) { case "grace" -> GOLD; case "death" -> BAD; case "stop" -> 0xFFFF8A4A; default -> WHITE; };
        double cy = g.vh() * 0.34, cx = g.vw() / 2;
        double sc = 1 + (1 - ease(age / 260.0)) * 0.25;
        if (b.kind.equals("death") && age < 500) g.rect(0, 0, g.vw(), g.vh(), G.a(0xFFB0101E, 0.28 * (1 - age / 500.0)));
        double tw = g.textW(b.title, 58 * sc);
        g.rect(cx - tw / 2 - 40, cy - 46, tw + 80, 2, G.a(c, al * 0.8));
        g.outline(b.title, cx, cy, 58 * sc, 1, G.a(c, al), g.vw() * 0.8);
        if (!b.sub.isEmpty()) g.outline(b.sub, cx, cy + 50, 20, 1, G.a(WHITE, al), g.vw() * 0.8);
    }

    // ------------------------------------------------------------ 단체 정전: 화면 가장자리부터 어둡게
    static void blackout(G g, long now) {
        if (now >= St.blackoutUntil) return;
        long left = St.blackoutUntil - now, age = now - St.blackoutAt;
        double al = Math.min(Math.min(1, age / 400.0), Math.min(1, left / 800.0));
        g.rect(0, 0, g.vw(), g.vh(), G.a(0xFF000000, 0.55 * al));
        g.outline("단체 정전 " + (left + 999) / 1000 + "초", g.vw() / 2, g.vh() * 0.72, 18, 1, G.a(SUB, al), 600);
    }

    // ------------------------------------------------------------ 결과 화면
    static void result(G g, long now) {
        St.Result r = St.result;
        long age = now - r.at;
        double al = Math.min(1, age / 500.0);
        g.rect(0, 0, g.vw(), g.vh(), G.a(0xFF05070A, 0.72 * al));
        double cx = g.vw() / 2, y = 110;
        int c = r.ok ? GOLD : BAD;
        g.outline(r.ok ? "졸업 성공" : "졸업 실패", cx, y, 72, 1, G.a(c, al), 1200);
        y += 64;
        String line = "납품 " + r.delivered + " / 목표 " + r.goal;
        g.text(line, cx, y, 22, 1, G.a(WHITE, al));
        y += 46;
        g.text("기여도 순위", cx, y, 16, 1, G.a(SUB, al));
        y += 24;
        int n = r.top.size();
        int cols = n > 9 ? 2 : 1;
        int per = (n + cols - 1) / Math.max(1, cols);
        double cw = 470, gap = 24, total = cols * cw + (cols - 1) * gap, x0 = cx - total / 2, rh = 40;
        for (int i = 0; i < n; i++) {
            St.Top t = r.top.get(i);
            int col = i / Math.max(1, per), row = i % Math.max(1, per);
            double x = x0 + col * (cw + gap), yy = y + row * (rh + 4);
            double la = Math.max(0, Math.min(1, (age - 300 - i * 60) / 300.0)) * al;
            g.box(x, yy, cw, rh, 0, 0, G.a(BG, la), 0);
            if (i < 3) g.rect(x, yy, 3, rh, G.a(MEDAL[i], la));
            g.text(String.valueOf(i + 1), x + 26, yy + rh / 2, 17, 1, G.a(i < 3 ? MEDAL[i] : SUB, la));
            double bx = x + 50;
            bx += badge(g, t.b, bx, yy + rh / 2, 20, la) + 10;
            String c2 = t.c + "개";
            g.text(c2, x + cw - 14, yy + rh / 2, 16, 2, G.a(DIA, la));
            g.fit(t.n, bx, yy + rh / 2, 16, 0, G.a(WHITE, la), x + cw - 24 - g.textW(c2, 16) - bx);
        }
    }
}
