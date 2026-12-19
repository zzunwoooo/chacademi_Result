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
        long now = g.now();
        g.rect(0, 0, g.vw(), g.vh(), 0xB0080A0E);
        double w = 600, h = 300, x = (g.vw() - w) / 2, y = (g.vh() - h) / 2, cx = g.vw() / 2;
        g.box(x, y, w, h, 0, 0, 0xF20D1015, 0x1FFFFFFF);
        g.rect(x, y, w, 3, 0xFFFFC94A);
        g.text(first ? "닉네임을 정해 주세요" : "닉네임 바꾸기", x + 32, y + 46, 26, 0, 0xFFF4F6FA);
        g.text(rule + "  ·  영어는 쓸 수 없어요", x + 32, y + 80, 14, 0, 0xFF9AA3B2);
        // 입력 칸
        double ix = x + 32, iw = w - 64, ih = 52, iy = y + 108;
        g.box(ix, iy, iw, ih, 0, 0, 0xFF161A21, 0x40FFFFFF);
        g.rect(ix, iy + ih - 2, iw, 2, 0xFFFFC94A);
        double fs = 30, fx = ix + 12;
        g.face(self, fx, iy + (ih - fs) / 2, fs, 1);
        double tx = fx + fs + 14, maxW = ix + iw - 16 - tx, px = 24;
        while (px > 16 && g.textW(input, px) > maxW) px -= 1;
        if (input.isEmpty()) g.text("여기에 적어 주세요", tx, iy + ih / 2, 20, 0, 0xFF5F6775);
        else g.text(input, tx, iy + ih / 2, px, 0, 0xFFFFFFFF);
        if (now / 500 % 2 == 0) g.rect(tx + g.textW(input, px) + 3, iy + ih * 0.25, 2, ih * 0.5, 0xFFFFC94A);
        // 안내 / 오류
        boolean waiting = sentAt > 0 && now - sentAt < 3000;
        if (!error.isEmpty()) g.fit(error, x + 32, iy + ih + 26, 15, 0, 0xFFFF4D5E, iw);
        else g.text(waiting ? "확인하는 중…" : "엔터를 누르거나 확인을 누르세요", x + 32, iy + ih + 26, 14, 0, 0xFF9AA3B2);
        // 확인 버튼 (오른쪽 아래)
        bw = 160; bh = 46; bx = x + w - 32 - bw; by = y + h - 32 - bh;
        g.box(bx, by + (down ? 2 : 0), bw, bh, 0, 0, 0xFFFFC94A, 0);
        g.text("확인", bx + bw / 2, by + bh / 2 + (down ? 2 : 0), 19, 1, 0xFF0D1015);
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
