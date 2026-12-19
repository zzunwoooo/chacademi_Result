package com.harune.ui;

/**
 * 한글 닉네임 창. 처음 접속하면 서버가 띄우고, 닉네임을 정할 때까지 닫히지 않는다.
 * 글자 입력은 게임 쪽 입력 칸이 받아 input 에 넣어 준다 (한글 조합은 게임·한글 패치 모드가 처리).
 */
public final class NickUi {
    public interface Host {
        void submit(String name);
        void close();
        void clickSound();
    }

    private final Host host;
    public final boolean first;
    private final String rule, self;
    public String input;
    private String error = "";
    private long sentAt;
    private boolean down;
    private double bx, by, bw, bh;

    public NickUi(Host host, boolean first, String current, String rule, String selfUuid) {
        this.host = host;
        this.first = first;
        this.input = current == null ? "" : current;
        this.rule = rule == null ? "" : rule;
        this.self = selfUuid == null ? "" : selfUuid;
    }

    public void showError(String text) { error = text == null ? "" : text; sentAt = 0; }

    public void draw(G g) {
        // [기능:화면 다시 디자인] 2안 모양: 판 없이 어둡게 깐 화면 위에 글자·밑줄 입력 칸·작은 버튼
        long now = g.now();
        int W = HudNew.WHITE, S = HudNew.SUB, GOLD = HudNew.GOLD, B = Paint.SHADOW, L = Paint.SHADOW | Paint.LIGHT;
        g.rect(0, 0, g.vw(), g.vh(), 0xC805070A);
        double cx = g.vw() / 2, y = g.vh() / 2 - 120, w = 520, x = cx - w / 2;
        String title = first ? "닉네임을 정해 주세요" : "닉네임 바꾸기";
        g.textX(title, cx, y, 34, 1, W, B);
        double tw = g.textWX(title, 34, B);
        HudNew.line(g, cx - tw / 2 - 26 - 120, y, 120, 2, GOLD, 120, 0);
        HudNew.line(g, cx + tw / 2 + 26, y, 120, 2, GOLD, 0, 120);
        g.textX(rule + "  ·  영어는 쓸 수 없어요", cx, y + 40, 15, 1, S, L);
        // 입력 칸: 밑줄만
        double iy = y + 112, fs = 30;
        double px = 28, maxW = w - fs - 30;
        while (px > 18 && g.textWX(input, px, B) > maxW) px -= 1;
        double inW = input.isEmpty() ? g.textWX("여기에 적어 주세요", 22, L) : g.textWX(input, px, B);
        double gx = cx - (fs + 14 + inW) / 2;
        g.face(self, gx, iy - fs / 2, fs, 1);
        double tx = gx + fs + 14;
        if (input.isEmpty()) g.textX("여기에 적어 주세요", tx, iy, 22, 0, HudNew.DIM, L);
        else g.textX(input, tx, iy, px, 0, W, B);
        if (now / 500 % 2 == 0) g.rect(input.isEmpty() ? tx - 8 : tx + inW + 3, iy - 15, 2, 30, GOLD);
        HudNew.line(g, x, iy + 30, w, 1, 0x60FFFFFF, 80, 80);
        HudNew.line(g, x + 60, iy + 30, w - 120, 2, GOLD, 120, 120);
        // 안내 / 오류
        boolean waiting = sentAt > 0 && now - sentAt < 3000;
        if (!error.isEmpty()) g.fitX(error, cx, iy + 64, 15, 1, HudNew.BAD, w, B);
        else g.textX(waiting ? "확인하는 중…" : "엔터를 누르거나 확인을 누르세요", cx, iy + 64, 14, 1, S, L);
        // 확인 버튼
        bw = 180; bh = 44; bx = cx - bw / 2; by = iy + 104;
        g.box(bx, by + (down ? 2 : 0), bw, bh, 4, 0, GOLD, 0);
        g.text("확인", bx + bw / 2, by + bh / 2 + (down ? 2 : 0), 18, 1, 0xFF14110A);
    }

    public void submit() {
        String name = input.strip();
        if (name.isEmpty()) { error = "닉네임을 적어 주세요."; return; }
        if (!name.matches("[가-힣0-9]+")) { error = "완성된 한글과 숫자만 쓸 수 있어요."; return; }
        error = "";
        sentAt = System.currentTimeMillis();
        host.submit(name);
    }

    public void mouseDown(double mx, double my) {
        if (mx >= bx && mx < bx + bw && my >= by && my < by + bh) { down = true; host.clickSound(); submit(); }
    }

    public void mouseUp() { down = false; }
}
