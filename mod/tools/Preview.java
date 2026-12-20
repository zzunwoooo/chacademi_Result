import com.harune.ui.G;
import com.harune.ui.HudUi;
import com.harune.ui.Paint;
import com.harune.ui.St;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * HUD 미리보기. 게임이 쓰는 화면 코드(ui 패키지)를 그대로 불러 그림 파일로 뽑는다.
 *   javac -encoding UTF-8 -cp gson.jar -d out src/main/java/com/harune/ui/*.java tools/Preview.java
 *   java -cp "out;gson.jar" Preview <스킨 폴더> <출력 폴더>
 */
public class Preview {
    static final File TEX = new File("src/main/resources/assets/harune/textures/ui");
    static File skins;
    static File BGDIR;
    static long NOW = 1_000_000;
    static com.harune.ui.NickUi nick;

    static final class AwtG implements G {
        final Graphics2D g; final double vw, vh, k;
        static final Map<String, BufferedImage> cache = new HashMap<>();
        AwtG(Graphics2D g, double vw, double vh, double k) { this.g = g; this.vw = vw; this.vh = vh; this.k = k; }
        static BufferedImage load(File f) { return cache.computeIfAbsent(f.getPath(), p -> { try { return f.isFile() ? ImageIO.read(f) : null; } catch (Exception e) { return null; } }); }
        public double vw() { return vw; }
        public double vh() { return vh; }
        public long now() { return NOW; }
        void alpha(double a) { g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, a)))); }
        public void img(String n, double x, double y, double w, double h, double a) { imgPart(n, 0, 0, 1, 1, x, y, w, h, a); }
        public void imgPart(String n, double sx0, double sy0, double sx1, double sy1, double x, double y, double w, double h, double a) {
            BufferedImage im = load(new File(TEX, n + ".png"));
            if (im == null) { g.setColor(Color.MAGENTA); g.fillRect((int) (x * k), (int) (y * k), (int) (w * k), (int) (h * k)); System.out.println("!! 없는 그림 " + n); return; }
            if (w <= 0 || h <= 0 || a <= 0) return;
            int ix0 = (int) Math.round(sx0 * im.getWidth()), iy0 = (int) Math.round(sy0 * im.getHeight());
            int ix1 = (int) Math.round(sx1 * im.getWidth()), iy1 = (int) Math.round(sy1 * im.getHeight());
            if (ix1 <= ix0 || iy1 <= iy0) return;
            BufferedImage sub = im.getSubimage(ix0, iy0, ix1 - ix0, iy1 - iy0);
            int px = (int) Math.round(x * k), py = (int) Math.round(y * k), pw = (int) Math.round((x + w) * k) - px, ph = (int) Math.round((y + h) * k) - py;
            if (pw <= 0 || ph <= 0) return;
            alpha(a);
            g.drawImage(Paint.scaled(sub, pw, ph), px, py, null);
            alpha(1);
        }
        public void rect(double x, double y, double w, double h, int c) {
            g.setColor(new Color(c, true));
            g.fill(new java.awt.geom.Rectangle2D.Double(x * k, y * k, w * k, h * k));
        }
        public void grad(double x, double y, double w, double h, int l, int r) {
            if (w <= 0) return;
            g.setPaint(new GradientPaint((float) (x * k), 0, new Color(l, true), (float) ((x + w) * k), 0, new Color(r, true)));
            g.fill(new java.awt.geom.Rectangle2D.Double(x * k, y * k, w * k, h * k));
        }
        public double textW(String s, double px) { return Paint.width(s, px); }
        public void text(String s, double x, double y, double px, int anchor, int c) {
            double w = Paint.width(s, px), left = anchor == 1 ? x - w / 2 : anchor == 2 ? x - w : x;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.scale(k, k);
            Paint.text(g2, s, left, y, px, c);
            g2.dispose();
        }
        public double textWX(String s, double px, int st) { return Paint.width(s, px, st); }
        public void textX(String s, double x, double y, double px, int anchor, int argb, int st) {
            double w = Paint.width(s, px, st), left = anchor == 1 ? x - w / 2 : anchor == 2 ? x - w : x;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.scale(k, k);
            Paint.text(g2, s, left, y, px, argb, st);
            g2.dispose();
        }
        public void face(String u, double x, double y, double s, double a) {
            String[] names = {"steve", "alex", "ari", "kai"};
            BufferedImage sk = load(new File(skins, names[Math.abs(u.hashCode()) % names.length] + ".png"));
            if (sk == null) return;
            alpha(a);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(sk.getSubimage(8, 8, 8, 8), (int) (x * k), (int) (y * k), (int) (s * k), (int) (s * k), null);
            g.drawImage(sk.getSubimage(40, 8, 8, 8), (int) (x * k), (int) (y * k), (int) (s * k), (int) (s * k), null);
            Paint.hints(g);
            alpha(1);
        }
        public void wheel(String key, int[] cols, String[] labels, double cx, double cy, double r, double deg, double a) {
            int px = Math.max(8, (int) Math.round(r * 2 * k));
            BufferedImage im = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
            Graphics2D w = im.createGraphics(); Paint.hints(w); Paint.wheel(w, px, cols, labels); w.dispose();
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, a))));
            g2.translate(cx * k, cy * k); g2.rotate(Math.toRadians(deg));
            g2.drawImage(im, -px / 2, -px / 2, null); g2.dispose();
        }
        public void box(double x, double y, double w, double h, double rad, double skew, int fill, int stroke) {
            Graphics2D g2 = (Graphics2D) g.create(); g2.translate(x * k, y * k); Paint.box(g2, w * k, h * k, rad * k, skew * k, fill, stroke); g2.dispose();
        }
        public void tri(double x, double y, double w, double h, int c) {
            Graphics2D g2 = (Graphics2D) g.create(); g2.translate(x * k, y * k); Paint.tri(g2, w * k, h * k, c); g2.dispose();
        }
        public void tint(String n, double x, double y, double w, double h, int c) {
            BufferedImage im = load(new File(TEX, n + ".png"));
            if (im == null) { System.out.println("!! 없는 그림 " + n); return; }
            int pw = Math.max(1, (int) Math.round(w * k)), ph = Math.max(1, (int) Math.round(h * k));
            BufferedImage t = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
            Graphics2D q = t.createGraphics(); Paint.hints(q);
            q.drawImage(Paint.scaled(im, pw, ph), 0, 0, null);
            q.setComposite(AlphaComposite.SrcIn); q.setColor(new Color(c | 0xFF000000)); q.fillRect(0, 0, pw, ph); q.dispose();
            alpha(((c >>> 24) & 0xFF) / 255.0); g.drawImage(t, (int) Math.round(x * k), (int) Math.round(y * k), null); alpha(1);
        }
        public double aspect(String n) { BufferedImage im = load(new File(TEX, n + ".png")); return im == null ? 1 : im.getWidth() / (double) im.getHeight(); }
    }

    /** 게임 화면 대신 깔 배경 (하늘·블록 언덕) */
    static void background(Graphics2D g, int W, int H, String kind) {
        Color top = kind.equals("cave") ? new Color(22, 24, 28) : kind.equals("end") ? new Color(14, 8, 26) : new Color(120, 168, 255);
        Color bot = kind.equals("cave") ? new Color(52, 54, 60) : kind.equals("end") ? new Color(36, 22, 54) : new Color(190, 220, 255);
        g.setPaint(new GradientPaint(0, 0, top, 0, H * 0.6f, bot));
        g.fillRect(0, 0, W, H);
        Random r = new Random(4);
        int bs = Math.max(8, W / 60);
        Color grass = kind.equals("cave") ? new Color(96, 98, 104) : kind.equals("end") ? new Color(222, 222, 160) : new Color(92, 158, 60);
        Color dirt = kind.equals("cave") ? new Color(70, 72, 78) : kind.equals("end") ? new Color(190, 190, 130) : new Color(120, 86, 56);
        double hgt = H * 0.62;
        for (int x = 0; x < W; x += bs) {
            hgt += (r.nextInt(3) - 1) * bs * 0.6;
            hgt = Math.max(H * 0.5, Math.min(H * 0.75, hgt));
            int gy = (int) (hgt / bs) * bs;
            g.setColor(grass); g.fillRect(x, gy, bs, bs);
            g.setColor(dirt); g.fillRect(x, gy + bs, bs, H - gy);
        }
        // 십자선과 핫바 자리
        g.setColor(new Color(255, 255, 255, 180));
        g.fillRect(W / 2 - 1, H / 2 - 9, 2, 18); g.fillRect(W / 2 - 9, H / 2 - 1, 18, 2);
        g.setColor(new Color(0, 0, 0, 120));
        g.fillRect(W / 2 - 182 * W / 1920, H - 46 * H / 1080, 364 * W / 1920, 44 * H / 1080);
    }

    static JsonObject j(String s) { return JsonParser.parseString(s).getAsJsonObject(); }

    static final String[] NICK = {"유복실", "지붕위소희", "나는상윤", "하루네", "복난감막내", "광부킴", "다이아요정", "곡괭이장인", "새벽광부", "아주긴닉네임이에요"};

    /** 평소 상태. top3 = 1~3위 */
    static void base(String phase, long goal, long delivered, long remain, long grace, long my, int rank, int badge, boolean longNames) {
        St.clear();
        String n1 = longNames ? NICK[9] : NICK[0];
        String s = "{\"t\":\"state\",\"phase\":\"" + phase + "\",\"goal\":" + goal + ",\"delivered\":" + delivered + ",\"remain\":" + remain
                + ",\"grace\":" + grace + ",\"success\":false,\"my\":" + my + ",\"rank\":" + rank + ",\"badge\":" + badge + ",\"player\":true,\"count\":18,"
                + "\"top\":[{\"n\":\"" + n1 + "\",\"c\":31,\"b\":0},{\"n\":\"" + NICK[1] + "\",\"c\":24,\"b\":1},{\"n\":\"" + NICK[2] + "\",\"c\":19,\"b\":1}],"
                + "\"logs\":[\"별풍선요정 → 유복실  괴롭히기 · 싱크홀\",\"킴광부 다이아 +3 납품\",\"익명의후원자  증가 +1\"]}";
        St.state(j(s), NOW - 400);
        St.goalAt = 0; St.goalDir = 0; St.deliveredAt = 0;
        St.names(j("{\"map\":{}}"));
    }

    static void banner(String donor, int count, String name, String kind, String icon, String target, long ago) {
        St.banner(j("{\"donor\":\"" + donor + "\",\"count\":" + count + ",\"name\":\"" + name + "\",\"kind\":\"" + kind + "\",\"icon\":\"" + icon + "\",\"target\":\"" + target + "\"}"), NOW - ago);
    }

    static void effect(String id, String name, long ms, long total) {
        St.Effect e = new St.Effect();
        e.id = id; e.name = name; e.icon = "icons/" + id; e.ms = ms; e.total = total; e.at = NOW;
        St.effects.add(e);
    }

    // 새 화면 시안: 실제 게임 화면 그림을 깔고 HudNew 를 그린다
    static void mockShot(File out, String name, File bg, int v) throws Exception {
        int W = 1920, H = 1080;
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        Paint.hints(g);
        g.drawImage(Paint.scaled(ImageIO.read(bg), W, H), 0, 0, null);
        g.setColor(new Color(255, 255, 255, 200));
        g.fillRect(W / 2 - 1, H / 2 - 9, 2, 18); g.fillRect(W / 2 - 9, H / 2 - 1, 18, 2);
        com.harune.ui.HudNew.V = v;
        com.harune.ui.HudNew.draw(new AwtG(g, W, H, 1));
        g.dispose();
        ImageIO.write(im, "png", new File(out, name + ".png"));
        System.out.println("OK " + name);
    }

    static void mock(File out, String bgDir) throws Exception {
        File cave = new File(bgDir, "bg_cave.png"), over = new File(bgDir, "bg_over.png");
        for (int v = 1; v <= 2; v++) {
            base("RUN", 150, 42, 6 * 3600 + 1234, -1, 12, 4, 1, false);
            banner("별풍선요정", 200, "괴롭히기 · 싱크홀", "bad", "icons/sinkhole", "유복실", 900);
            banner("익명의후원자", 50, "목표 +1", "bad", "icons/goal_up", "", 2500);
            St.goalAt = NOW - 500; St.goalDir = 1;
            effect("reverse", "거꾸로 조작", 7000, 10000);
            effect("seal", "칸 봉인", 21000, 30000);
            St.vfx.clear(); St.vfx.add(new St.VFx("야간 투시", 460000, 480000)); St.vfx.add(new St.VFx("성급함", 252000, 300000));
            mockShot(out, "새시안" + v + "_동굴", cave, v);
            mockShot(out, "새시안" + v + "_밝은곳", over, v);
            base("RUN", 150, 151, 2 * 3600 + 15, 263, 31, 1, 0, false);
            St.deliveredAt = NOW - 200; St.goalDir = 0;
            St.vfx.clear();
            banner("큰손", 2000, "괴롭히기 10연차 (4/10) · 모루 낙하", "bad", "", "나는상윤", 300);
            banner("밥사주는사람", 33, "밥 · 빵 4개", "good", "", "하루네", 2200);
            St.queue.add("큰손 → 나는상윤  괴롭히기 10연차 (남은 6회)");
            mockShot(out, "새시안" + v + "_유예중", cave, v);
        }
    }

    static void shot(File out, String name, int W, int H, String bg) throws Exception {
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        Paint.hints(g);
        File bf = BGDIR == null ? null : new File(BGDIR, "bg_" + (bg.equals("cave") ? "cave" : "over") + ".png");
        if (bf != null && bf.isFile()) {
            g.drawImage(Paint.scaled(ImageIO.read(bf), W, H), 0, 0, null);
            g.setColor(new Color(255, 255, 255, 200));
            g.fillRect(W / 2 - 1, H / 2 - 9, 2, 18); g.fillRect(W / 2 - 9, H / 2 - 1, 18, 2);
        } else background(g, W, H, bg);
        double k = Math.min(W / 1920.0, H / 1080.0);
        AwtG ag = new AwtG(g, W / k, H / k, k);
        HudUi.draw(ag);
        if (nick != null) nick.draw(ag);
        g.dispose();
        ImageIO.write(im, "png", new File(out, name + ".png"));
        System.out.println("OK " + name);
    }

    public static void main(String[] a) throws Exception {
        skins = new File(a[0]);
        File out = new File(a[1]);
        out.mkdirs();
        if (a.length > 2) BGDIR = new File(a[2]);
        if (a.length > 3) { mock(out, a[2]); return; }

        base("RUN", 150, 42, 6 * 3600 + 1234, -1, 12, 4, 1, false);
        banner("별풍선요정", 200, "괴롭히기 · 싱크홀", "bad", "icons/sinkhole", "유복실", 900);
        banner("익명의후원자", 50, "증가 +1", "bad", "icons/goal_up", "", 2500);
        St.goalAt = NOW - 500; St.goalDir = 1;
        effect("reverse", "거꾸로 조작", 7000, 10000);
        effect("seal", "칸 봉인", 21000, 30000);
        shot(out, "01_평소", 1920, 1080, "over");

        base("RUN", 150, 151, 2 * 3600 + 15, 263, 31, 1, 0, false);
        St.deliveredAt = NOW - 200;
        St.big("grace", "5분 유예 시작", "5분 동안 목표를 지키면 졸업합니다", 3200, NOW - 900);
        shot(out, "02_유예시작", 1920, 1080, "over");

        base("RUN", 160, 151, 2 * 3600, -1, 31, 1, 0, false);
        banner("대왕님", 500, "대왕 증가 +10", "bad", "icons/goal_up", "", 600);
        St.goalAt = NOW - 300; St.goalDir = 1;
        St.big("stop", "유예 중단", "목표가 다시 올랐습니다 · 계속 캐세요", 3200, NOW - 700);
        shot(out, "03_유예중단", 1920, 1080, "over");

        base("RUN", 180, 77, 1800, -1, 0, 0, 5, false);
        banner("큰손", 2000, "괴롭히기 10연차 (4/10) · 모루 낙하", "bad", "icons/anvil", "나는상윤", 300);
        banner("큰손", 2000, "괴롭히기 10연차 (3/10) · 짐 폭탄", "bad", "icons/shuffle", "나는상윤", 1800);
        banner("밥사주는사람", 33, "밥 · 빵 4개", "good", "icons/bread", "하루네", 2600);
        St.queue.add("큰손 → 나는상윤  괴롭히기 10연차 (남은 6회)");
        St.queue.add("익명 → 유복실  즉사 (부활하면 발동)");
        shot(out, "04_10연차_대기열", 1920, 1080, "over");

        base("RUN", 150, 88, 3 * 3600, -1, 3, 17, 4, false);
        St.big("death", "즉사", "지붕위소희 님이 쓰러졌습니다", 2800, NOW - 200);
        banner("무서운후원자", 4444, "즉사", "bad", "icons/death", "지붕위소희", 200);
        shot(out, "05_즉사", 1920, 1080, "cave");

        base("RUN", 150, 88, 3 * 3600, -1, 3, 17, 4, false);
        St.blackoutUntil = NOW + 9000; St.blackoutAt = NOW - 2000;
        banner("어둠의자식", 1000, "단체 괴롭히기 · 단체 정전", "bad", "icons/blackout", "", 1500);
        shot(out, "06_단체정전", 1920, 1080, "cave");

        base("WAIT", 100, 0, 8 * 3600, -1, 0, 0, 5, false);
        St.top.clear(); St.logs.clear();
        shot(out, "07_시작전", 1920, 1080, "over");

        base("END", 163, 165, 0, -1, 31, 1, 0, false);
        St.success = true;
        StringBuilder r = new StringBuilder("{\"ok\":true,\"goal\":163,\"delivered\":165,\"top\":[");
        String[] more = {"유복실", "지붕위소희", "나는상윤", "하루네", "복난감막내", "광부킴", "다이아요정", "곡괭이장인", "새벽광부", "아주긴닉네임이에요", "막내광부", "삽질왕", "돌깨는사람", "용암조심", "횃불지기", "물양동이", "밥먹는중", "잠수왕"};
        int[] cs = {31, 24, 19, 14, 13, 11, 10, 9, 8, 7, 6, 5, 4, 2, 1, 1, 0, 0};
        int[] bs = {0, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 3, 3, 3, 4, 5, 5};
        for (int i = 0; i < 18; i++) r.append(i > 0 ? "," : "").append("{\"n\":\"").append(more[i]).append("\",\"c\":").append(cs[i]).append(",\"b\":").append(bs[i]).append("}");
        r.append("]}");
        St.result(j(r.toString()), NOW - 3000);
        shot(out, "08_결과_성공", 1920, 1080, "over");

        base("RUN", 150, 42, 1234, -1, 12, 4, 1, true);
        banner("아주아주긴후원자닉네임입니다", 10000, "전원 즉사", "bad", "icons/death_all", "", 400);
        St.toast("강화 결과 · 폭발 채굴 III", true, NOW - 500);
        shot(out, "09_최악_긴이름_작은창", 1280, 720, "cave");

        base("WAIT", 100, 0, 8 * 3600, -1, 0, 0, 5, false);
        com.harune.ui.NickUi.Host host = new com.harune.ui.NickUi.Host() { public void submit(String n) { } public void close() { } public void clickSound() { } };
        nick = new com.harune.ui.NickUi(host, true, "", "한글·숫자 2~8글자", "u0");
        shot(out, "10_닉네임", 1920, 1080, "over");
        nick = null;
    }
}
