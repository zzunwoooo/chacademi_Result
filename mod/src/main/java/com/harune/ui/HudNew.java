package com.harune.ui;

// [기능:화면 다시 디자인 시작] 12/19 오너 "1900년대 게임 같아, 아예 다시 디자인 해" → 판 없이 글자·얇은 선·부드러운 그림자만
/**
 * 새 화면 시안. 기준 1920×1080. 상자(받침 판)를 쓰지 않고 글자와 선에 부드러운 그림자만 넣는다.
 *  V = 1 : 떠 있는 글자형 (위 가운데 큰 숫자 + 얇은 막대, 왼쪽 순위, 오른쪽 후원 알림)
 *  V = 2 : 중계 화면형 (위 가운데 넓게 번지는 어두운 띠 안에 시간·목표·달성률을 한 줄로, 오른쪽 후원은 한 줄씩)
 */
public final class HudNew {
    private HudNew() { }

    public static int V = 2;   // 12/20 오너가 2안 고름

    static final int B = Paint.SHADOW, L = Paint.SHADOW | Paint.LIGHT;
    static final int WHITE = 0xFFF6F8FB, SUB = 0xFFCED4DD, DIM = 0xFF8D96A3, GOLD = 0xFFFFCB52, GOOD = 0xFF5BE6A4, BAD = 0xFFFF5F6E;
    static final int DIA = 0xFF63E6F2;
    static final int[] MEDAL = {0xFFFFCB52, 0xFFDCE2EA, 0xFFE89A5E};

    public static void draw(G g) {
        long now = g.now();
        if (V == 2) { goal2(g, now); left(g, now, true); right2(g, now); }
        else { goal1(g, now); left(g, now, false); right1(g, now); }
    }

    // ------------------------------------------------------------ 도움
    static int clear(int c) { return c & 0x00FFFFFF; }

    /** 양 끝이 서서히 사라지는 가로 선 */
    static void line(G g, double x, double y, double w, double h, int c, double fadeL, double fadeR) {
        if (w <= 0) return;
        fadeL = Math.min(fadeL, w / 2); fadeR = Math.min(fadeR, w / 2);
        if (fadeL > 0) g.grad(x, y, fadeL, h, clear(c), c);
        g.rect(x + fadeL, y, w - fadeL - fadeR, h, c);
        if (fadeR > 0) g.grad(x + w - fadeR, y, fadeR, h, c, clear(c));
    }

    /** 선 아래 옅은 그림자 + 선 */
    static void sline(G g, double x, double y, double w, double h, int c, double fadeL, double fadeR) {
        line(g, x, y + 1, w, h + 1, G.a(0xFF000000, 0.35 * (((c >>> 24) & 0xFF) / 255.0)), fadeL, fadeR);
        line(g, x, y, w, h, c, fadeL, fadeR);
    }

    /** 사방이 서서히 사라지는 어두운 띠 (위쪽은 화면 끝에 붙임) */
    static void band(G g, double x, double y, double w, double h, double al, double fadeSide, double fadeBottom) {
        double step = 2;
        for (double yy = 0; yy < h; yy += step) {
            double t = yy < h - fadeBottom ? 1 : Math.max(0, (h - yy) / fadeBottom);
            t = t * t * (3 - 2 * t);
            line(g, x, y + yy, w, step, G.a(0xFF05070B, al * t), fadeSide, fadeSide);
        }
    }

    static double ease(double t) { t = Math.max(0, Math.min(1, t)); return 1 - Math.pow(1 - t, 3); }

    static String clock(long sec) { return HudUi.clock(sec); }

    static double icon(G g, String n, double x, double cy, double h, double al) { return HudUi.icon(g, n, x, cy, h, al); }

    static int mix(int a, int b, double t) { return HudUi.mix(a, b, t); }

    /** 남은 시간 칸에 쓸 글 (작은 이름, 큰 값, 색) */
    static Object[] timeText(long now) {
        switch (St.phase) {
            case "WAIT": return new Object[]{"시작 전", "목표 " + St.goal + "개", SUB};
            case "COUNTDOWN": return new Object[]{"곧 시작", "준비하세요", GOLD};
            case "PAUSE": return new Object[]{"일시정지", clock(St.remain), GOLD};
            case "END": return new Object[]{"종료", St.success ? "졸업 성공" : "실패", St.success ? GOOD : BAD};
            default:
                long r = St.remainNow(now);
                int c = r <= 600 && now / 500 % 2 == 0 ? BAD : WHITE;
                return new Object[]{r <= 0 && St.grace >= 0 ? "유예로 연장 중" : "남은 시간", clock(r), c};
        }
    }

    static int goalColor(long now) {
        long gAge = now - St.goalAt;
        return gAge < 1500 && St.goalDir != 0 ? mix(St.goalDir > 0 ? BAD : GOOD, SUB, gAge / 1500.0) : SUB;
    }

    static int delColor(long now) {
        long dAge = now - St.deliveredAt;
        return dAge < 900 ? mix(DIA, WHITE, dAge / 900.0) : WHITE;
    }

    static double progress() { return St.goal <= 0 ? 1 : Math.min(1, St.delivered / (double) St.goal); }

    /** 목표가 바뀐 순간 숫자 옆에 잠깐 뜨는 ▲▼ */
    static void goalArrow(G g, long now, double x, double cy) {
        long gAge = now - St.goalAt;
        if (gAge >= 1500 || St.goalDir == 0) return;
        double up = ease(gAge / 1500.0) * 10;
        g.textX(St.goalDir > 0 ? "▲" : "▼", x, cy - (St.goalDir > 0 ? up : -up), 13, 0, G.a(St.goalDir > 0 ? BAD : GOOD, 1 - gAge / 1500.0), B);
    }

    // ------------------------------------------------------------ 1안: 위 가운데
    static void goal1(G g, long now) {
        double cx = g.vw() / 2, cy = 44;
        String dv = String.valueOf(St.delivered), gv = "/ " + St.goal;
        double ih = 26, iw = ih * g.aspect("icons/diamond");
        double w = iw + 10 + g.textWX(dv, 42, B) + 10 + g.textWX(gv, 24, L);
        double x = cx - w / 2;
        icon(g, "icons/diamond", x, cy + 1, ih, 1);
        x += iw + 10;
        g.textX(dv, x, cy, 42, 0, delColor(now), B);
        x += g.textWX(dv, 42, B) + 10;
        g.textX(gv, x, cy + 5, 24, 0, goalColor(now), L);
        goalArrow(g, now, x + g.textWX(gv, 24, L) + 6, cy - 4);
        // 막대
        double lw = 440, lx = cx - lw / 2, ly = 78, pr = progress();
        sline(g, lx, ly, lw, 3, 0x48FFFFFF, 30, 30);
        boolean full = St.delivered >= St.goal && St.goal > 0;
        if (pr > 0) line(g, lx, ly, lw * pr, 3, full ? GOLD : DIA, 0, 0);
        long dAge = now - St.deliveredAt;
        if (dAge < 600 && pr > 0) line(g, lx, ly, lw * pr, 3, G.a(0xFFFFFFFF, 0.7 * (1 - dAge / 600.0)), 0, 0);
        // 아래 줄: 달성률 · 남은 시간
        String pc = Math.round(pr * 100) + "%";
        g.textX(pc, lx, ly + 20, 15, 0, full ? GOLD : DIA, B);
        g.textX("달성", lx + g.textWX(pc, 15, B) + 6, ly + 20, 12, 0, SUB, L);
        Object[] t = timeText(now);
        String big = (String) t[1];
        g.textX(big, lx + lw, ly + 20, 16, 2, (Integer) t[2], B);
        g.textX((String) t[0], lx + lw - g.textWX(big, 16, B) - 8, ly + 20, 12, 2, SUB, L);
        grace(g, now, cx, ly + 58);
    }

    /** 5분 유예 카운트다운 (목표 아래) */
    static void grace(G g, long now, double cx, double y) {
        long gr = St.graceNow(now);
        if (gr < 0 || "END".equals(St.phase)) return;
        double pulse = 0.5 + 0.5 * Math.sin(now / 260.0);
        g.textX("졸업까지", cx, y, 13, 1, GOLD, B);
        g.textX(clock(gr), cx, y + 32, 38, 1, gr <= 10 ? mix(BAD, WHITE, pulse) : mix(GOLD, WHITE, pulse * 0.35), B);
        double lw = 200;
        sline(g, cx - lw / 2, y + 60, lw, 2, 0x40FFFFFF, 20, 20);
        line(g, cx - lw / 2, y + 60, lw * Math.min(1, gr / (double) Math.max(1, St.graceMax)), 2, GOLD, 0, 0);   // [기능:오류 시험 고침] 유예 길이 설정값 따라
        g.textX("목표가 다시 오르면 멈춥니다", cx, y + 78, 12, 1, SUB, B);
    }

    // ------------------------------------------------------------ 2안: 위 가운데 (중계 화면형)
    static void goal2(G g, long now) {
        double cx = g.vw() / 2;
        band(g, cx - 470, 0, 940, 96, 0.62, 230, 34);
        double cy = 38;
        String dv = String.valueOf(St.delivered), gv = "/ " + St.goal;
        double ih = 24, iw = ih * g.aspect("icons/diamond");
        double w = iw + 10 + g.textWX(dv, 38, B) + 8 + g.textWX(gv, 22, L);
        double x = cx - w / 2;
        icon(g, "icons/diamond", x, cy + 1, ih, 1);
        x += iw + 10;
        g.textX(dv, x, cy, 38, 0, delColor(now), B);
        x += g.textWX(dv, 38, B) + 8;
        g.textX(gv, x, cy + 4, 22, 0, goalColor(now), L);
        goalArrow(g, now, x + g.textWX(gv, 22, L) + 6, cy - 4);
        // 양옆 칸
        Object[] t = timeText(now);
        double sx = 215;
        g.rect(cx - sx + 50, 20, 1, 38, 0x30FFFFFF);
        g.rect(cx + sx - 51, 20, 1, 38, 0x30FFFFFF);
        g.textX((String) t[0], cx - sx - 40, 24, 11, 1, SUB, L);
        g.textX((String) t[1], cx - sx - 40, 46, 22, 1, (Integer) t[2], B);
        double pr = progress();
        boolean full = St.delivered >= St.goal && St.goal > 0;
        g.textX("달성률", cx + sx + 40, 24, 11, 1, SUB, L);
        g.textX(Math.round(pr * 100) + "%", cx + sx + 40, 46, 22, 1, full ? GOLD : DIA, B);
        // 막대
        double lw = 600, lx = cx - lw / 2, ly = 74;
        line(g, lx, ly, lw, 2, 0x38FFFFFF, 90, 90);
        if (pr > 0) line(g, lx, ly, lw * pr, 2, full ? GOLD : DIA, 40, 0);
        long dAge = now - St.deliveredAt;
        if (dAge < 600 && pr > 0) line(g, lx, ly, lw * pr, 2, G.a(0xFFFFFFFF, 0.7 * (1 - dAge / 600.0)), 40, 0);
        grace(g, now, cx, 118);
    }

    // ------------------------------------------------------------ 왼쪽 위 (두 안 공통, chips = 2안 순위 숫자 네모)
    static void left(G g, long now, boolean chips) {
        double x = 28, y = 40;
        if (St.player) {
            String rk = St.rank > 0 ? St.rank + "위" : "순위 없음";
            double rp = St.rank > 0 ? 28 : 20;
            g.textX(rk, x, y, rp, 0, WHITE, B);
            if (St.count > 0) g.textX("/ " + St.count + "명", x + g.textWX(rk, rp, B) + 8, y + 4, 15, 0, SUB, L);
            y += 32;
            g.textX("내 납품", x, y, 13, 0, SUB, L);
            double nx = x + g.textWX("내 납품", 13, L) + 8;
            nx += icon(g, "icons/diamond", nx, y, 15, 1) + 5;
            g.textX(String.valueOf(St.my), nx, y, 16, 0, DIA, B);
        } else {
            g.textX("관전 중", x, y, 20, 0, SUB, B);
        }
        y += 40;
        double lw = 244;
        g.textX("기여도 순위", x, y, 12, 0, SUB, L);
        sline(g, x, y + 12, lw, 1, 0x50FFFFFF, 0, 80);
        y += 34;
        if (St.top.isEmpty()) {
            g.textX("아직 납품한 사람이 없습니다", x, y, 13, 0, DIM, L);
            y += 28;
        }
        for (int i = 0; i < St.top.size() && i < 3; i++) {
            St.Top t = St.top.get(i);
            String c = String.valueOf(t.c);
            if (chips) {
                g.box(x, y - 10, 20, 20, 3, 0, MEDAL[i], 0);
                g.text(String.valueOf(i + 1), x + 10, y, 13, 1, 0xFF0B0E13);
            } else {
                g.textX(String.valueOf(i + 1), x + 6, y, 17, 1, MEDAL[i], B);
            }
            g.textX(c, x + lw, y, 16, 2, i == 0 ? GOLD : WHITE, B);
            g.fitX(t.n, x + 30, y, 15, 0, WHITE, lw - 30 - g.textWX(c, 16, B) - 14, B);
            y += 28;
        }
        if (!St.logs.isEmpty()) {
            y += 12;
            for (int i = 0; i < St.logs.size() && i < 3; i++) {
                double al = i == 0 ? 1 : i == 1 ? 0.8 : 0.62;
                g.fitX(St.logs.get(i), x, y, 12, 0, G.a(i == 0 ? WHITE : SUB, al), 330, B);
                y += 21;
            }
        }
    }

    // ------------------------------------------------------------ 1안: 오른쪽
    static int kindColor(String k) { return "good".equals(k) ? GOOD : "bad".equals(k) ? BAD : WHITE; }

    static void right1(G g, long now) {
        double right = g.vw() - 28, y = 30;
        for (St.Banner b : St.banners) {
            long age = now - b.at;
            double al = HudUi.fade(age, St.BANNER_MS, 150, 600);
            double slide = (1 - ease(age / 240.0)) * 36;
            int kc = kindColor(b.kind);
            double r = right - 12 + slide;
            g.rect(right - 2 + slide, y - 10, 2, 42, G.a(kc, al));
            g.fitX(b.donor + " · 별풍선 " + b.count + "개", r, y, 12, 2, G.a(SUB, al), 380, L);
            String name = b.name + (b.target.isEmpty() ? "" : "  →  " + b.target);
            g.fitX(name, r, y + 22, 17, 2, G.a(kc, al), 420, B);
            y += 58;
        }
        for (St.Toast t : St.toasts) {
            long age = now - t.at;
            double al = HudUi.fade(age, St.TOAST_MS, 120, 500);
            g.fitX(t.text, right, y, 15, 2, G.a(t.ok ? DIA : BAD, al), 420, B);
            y += 30;
        }
        y = Math.max(y + 8, 220);
        effectsAndQueue(g, now, right, y);
    }

    static void effectsAndQueue(G g, long now, double right, double y) {
        if (!St.queue.isEmpty()) {
            g.textX("대기 중인 후원 " + St.queue.size() + "건", right, y, 12, 2, GOLD, B);
            y += 22;
            for (int i = 0; i < St.queue.size() && i < 3; i++) {
                g.fitX(St.queue.get(i), right, y, 12, 2, SUB, 380, B);
                y += 20;
            }
            y += 14;
        }
        for (St.Effect e : St.effects) {
            long left = Math.max(0, e.ms - (now - e.at));
            String sec = (left + 999) / 1000 + "초";
            g.textX(sec, right, y, 14, 2, GOLD, B);
            g.fitX(e.name, right - g.textWX(sec, 14, B) - 10, y, 14, 2, WHITE, 180, B);
            double lw = 200;
            sline(g, right - lw, y + 15, lw, 2, 0x40FFFFFF, 40, 0);
            double f = Math.min(1, left / (double) Math.max(1, e.total));
            line(g, right - lw * f, y + 15, lw * f, 2, BAD, 0, 0);
            y += 40;
        }
        // [기능:바닐라 효과 목록 시작]
        for (St.VFx v : St.vfx) {
            String sec = v.ms < 0 ? "∞" : v.ms >= 60000 ? (v.ms / 60000) + ":" + String.format("%02d", (v.ms / 1000) % 60) : (v.ms + 999) / 1000 + "초";
            g.textX(sec, right, y, 14, 2, DIA, B);
            g.fitX(v.name, right - g.textWX(sec, 14, B) - 10, y, 14, 2, WHITE, 180, B);
            double lw = 200;
            sline(g, right - lw, y + 15, lw, 2, 0x40FFFFFF, 40, 0);
            double f = v.ms < 0 ? 1 : Math.min(1, v.ms / (double) Math.max(1, v.max));
            line(g, right - lw * f, y + 15, lw * f, 2, DIA, 0, 0);
            y += 40;
        }
        // [기능:바닐라 효과 목록 끝]
    }

    // ------------------------------------------------------------ 2안: 오른쪽 (한 줄씩)
    static void right2(G g, long now) {
        double top = St.minimap ? g.vh() * 0.37 : 32;   // [기능:12/21 수정사항] 미니맵에 가리지 않게
        double right = g.vw() - 28, y = top;
        for (St.Banner b : St.banners) {
            long age = now - b.at;
            double al = HudUi.fade(age, St.BANNER_MS, 150, 600);
            double slide = (1 - ease(age / 240.0)) * 36;
            int kc = kindColor(b.kind);
            double x = right + slide;
            if (!b.target.isEmpty()) {   // [기능:오류 시험 고침] 긴 이름은 줄여서 가운데 띠를 침범하지 않게
                g.fitX(b.target, x, y, 15, 2, G.a(WHITE, al), 140, B);
                x -= Math.min(g.textWX(b.target, 15, B), 140) + 6;
                g.textX("→", x, y, 13, 2, G.a(SUB, al), L);
                x -= g.textWX("→", 13, L) + 6;
            }
            g.fitX(b.name, x, y, 15, 2, G.a(kc, al), 230, B);
            x -= Math.min(g.textWX(b.name, 15, B), 230) + 10;
            String cnt = String.valueOf(b.count);
            double cw = g.textWX(cnt, 12, 0) + 12;
            g.box(x - cw, y - 9, cw, 18, 3, 0, G.a(GOLD, al), 0);
            g.text(cnt, x - cw / 2, y, 12, 1, G.a(0xFF15110A, al));
            x -= cw + 8;
            g.fitX(b.donor, x, y, 13, 2, G.a(SUB, al), 180, B);
            y += 32;
        }
        for (St.Toast t : St.toasts) {
            long age = now - t.at;
            double al = HudUi.fade(age, St.TOAST_MS, 120, 500);
            g.fitX(t.text, right, y, 14, 2, G.a(t.ok ? DIA : BAD, al), 420, B);
            y += 30;
        }
        y = Math.max(y + 14, top + 168);
        effectsAndQueue(g, now, right, y);
    }
}
// [기능:화면 다시 디자인 끝]
