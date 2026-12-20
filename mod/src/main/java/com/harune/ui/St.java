package com.harune.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 서버(HaruneDiamond 플러그인)에서 받은 화면 상태. 게임 코드에 기대지 않아서 미리보기 도구에서도 그대로 쓴다.
 */
public final class St {
    private St() { }

    /** 칭호 배지 (서버 Ranks.Badge 순서와 같음) */
    public static final String[] BADGE = {"대주주", "상위권", "중위권", "하위권", "꼴찌 노예", "미납"};
    public static final String[] BADGE_IMG = {"badge_top", "badge_upper", "badge_middle", "badge_lower", "badge_slave", "badge_none"};
    public static final int[] BADGE_COLOR = {0xFFFFD45A, 0xFF4FE08A, 0xFFFFFFFF, 0xFFA8A8A8, 0xFFFF5A5A, 0xFF8A8A8A};

    public static final class Top { public String n; public long c; public int b; }

    public static final class Banner {
        public String donor, name, kind, icon, target;
        public int count;
        public long at;
    }

    // [기능:바닐라 효과 목록 시작] 물약 등 바닐라 효과 (클라이언트가 매 프레임 채움)
    public static final class VFx { public String name; public long ms, max; public VFx(String n, long ms, long max) { name = n; this.ms = ms; this.max = max; } }
    public static final List<VFx> vfx = new ArrayList<>();
    public static final java.util.Map<String, Long> vfxMax = new java.util.HashMap<>();
    // [기능:바닐라 효과 목록 끝]
    public static final class Effect {
        public String id, name, icon;
        public long ms, total, at;
    }

    public static final class Big {
        public String kind, title, sub;
        public long at, ms;
    }

    public static final class Toast { public String text; public boolean ok; public long at; }

    public static final class Result {
        public boolean ok;
        public long goal, delivered, at;
        public final List<Top> top = new ArrayList<>();
    }

    public static boolean has;
    public static String phase = "WAIT";
    public static long goal, delivered, remain, grace = -1, my, stateAt, graceMax = 300;
    public static int rank, badge = 5, count;
    public static boolean success, player = true;
    public static final List<Top> top = new ArrayList<>();
    public static final List<String> logs = new ArrayList<>();
    public static final List<String> queue = new ArrayList<>();
    public static final List<Banner> banners = new ArrayList<>();
    public static final List<Effect> effects = new ArrayList<>();
    public static final List<Toast> toasts = new ArrayList<>();
    public static Big big;
    public static Result result;
    /** 납품·목표 숫자가 바뀔 때 반짝이는 연출 */
    public static long deliveredAt, goalAt;
    public static int goalDir;
    /** 「거꾸로 조작」·「단체 정전」 끝나는 시각 */
    public static volatile long invertUntil, blackoutUntil, blackoutAt;
    /** 「칸 봉인」 잠긴 핫바 칸과 끝나는 시각 */
    public static volatile int[] sealed = new int[0];
    public static volatile long sealedUntil;
    /** 계정 UUID → 닉네임 / 배지 번호(-1 = 참여자 아님) */
    public static final Map<String, String> names = new ConcurrentHashMap<>();
    public static final Map<String, Integer> badges = new ConcurrentHashMap<>();

    public static final long BANNER_MS = 4200, TOAST_MS = 2600;

    public static void clear() {
        has = false;
        top.clear(); logs.clear(); queue.clear(); banners.clear(); effects.clear(); toasts.clear();
        big = null; result = null;
        names.clear(); badges.clear();
        invertUntil = blackoutUntil = sealedUntil = 0;
        sealed = new int[0];
        grace = -1;
        stateAt = 0;
    }

    static String s(JsonObject o, String k) { JsonElement e = o.get(k); return e == null || e.isJsonNull() ? "" : e.getAsString(); }
    static long l(JsonObject o, String k) { JsonElement e = o.get(k); return e == null || e.isJsonNull() ? 0 : e.getAsLong(); }
    static boolean b(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && !e.isJsonNull() && e.getAsBoolean(); }

    static List<Top> tops(JsonArray a) {
        List<Top> out = new ArrayList<>();
        if (a != null) for (JsonElement el : a) {
            JsonObject x = el.getAsJsonObject();
            Top t = new Top();
            t.n = s(x, "n"); t.c = l(x, "c"); t.b = Math.max(0, Math.min(5, (int) l(x, "b")));
            out.add(t);
        }
        return out;
    }

    public static void state(JsonObject o, long now) {
        long g = l(o, "goal"), d = l(o, "delivered");
        if (has && d > delivered) deliveredAt = now;
        if (has && g != goal) { goalAt = now; goalDir = g > goal ? 1 : -1; }
        has = true;
        phase = s(o, "phase");
        goal = g; delivered = d;
        remain = l(o, "remain");
        grace = o.has("grace") ? l(o, "grace") : -1;
        if (grace > graceMax) graceMax = grace;   // [기능:오류 시험 고침] 유예 막대 최대값
        success = b(o, "success");
        my = l(o, "my");
        rank = (int) l(o, "rank");
        badge = Math.max(0, Math.min(5, (int) l(o, "badge")));
        player = !o.has("player") || b(o, "player");
        count = (int) l(o, "count");
        top.clear();
        top.addAll(tops(o.getAsJsonArray("top")));
        logs.clear();
        JsonArray lg = o.getAsJsonArray("logs");
        if (lg != null) for (JsonElement e : lg) logs.add(e.getAsString());
        stateAt = now;
        if (!"END".equals(phase)) result = null;
    }

    public static void names(JsonObject o) {
        JsonObject m = o.getAsJsonObject("map");
        if (m == null) return;
        names.clear(); badges.clear();
        for (var en : m.entrySet()) {
            JsonObject x = en.getValue().getAsJsonObject();
            names.put(en.getKey(), s(x, "n"));
            badges.put(en.getKey(), (int) l(x, "b"));
        }
    }

    public static void banner(JsonObject o, long now) {
        Banner b = new Banner();
        b.donor = s(o, "donor"); b.name = s(o, "name"); b.kind = s(o, "kind"); b.icon = s(o, "icon"); b.target = s(o, "target");
        b.count = (int) l(o, "count");
        b.at = now;
        banners.add(0, b);
        while (banners.size() > 4) banners.remove(banners.size() - 1);
        // [기능:12/21 수정사항 시작] 괴롭히기가 걸리면 가운데에 이벤트 이름 + 후원자(대상)
        int cut = b.name.lastIndexOf(" · ");
        if (b.name.contains("괴롭히기") && cut > 0)
            big("harass", b.name.substring(cut + 3), b.name.substring(0, cut) + " · " + b.donor + " (" + (b.target.isEmpty() ? "전원" : b.target) + ")", 2600, now);
        // [기능:12/21 수정사항 끝]
    }

    public static void queue(JsonObject o) {
        queue.clear();
        JsonArray a = o.getAsJsonArray("lines");
        if (a != null) for (JsonElement e : a) queue.add(e.getAsString());
    }

    public static void effects(JsonObject o, long now) {
        effects.clear();
        JsonArray a = o.getAsJsonArray("list");
        if (a != null) for (JsonElement el : a) {
            JsonObject x = el.getAsJsonObject();
            Effect e = new Effect();
            e.id = s(x, "id"); e.name = s(x, "name"); e.icon = s(x, "icon");
            e.ms = l(x, "ms"); e.total = Math.max(1, l(x, "total")); e.at = now;
            effects.add(e);
        }
    }

    public static void fx(JsonObject o, long now) {
        String n = s(o, "name");
        long ms = l(o, "ms");
        if (n.equals("reverse")) invertUntil = ms <= 0 ? 0 : now + ms;
        if (n.equals("blackout")) { blackoutUntil = ms <= 0 ? 0 : now + ms; blackoutAt = now; }
    }

    public static void sealed(JsonObject o, long now) {
        JsonArray a = o.getAsJsonArray("slots");
        int[] s = new int[a == null ? 0 : a.size()];
        for (int i = 0; i < s.length; i++) s[i] = a.get(i).getAsInt();
        sealed = s;
        sealedUntil = now + Math.max(0, l(o, "ms"));
    }

    /** 미니맵(저니맵)이 오른쪽 위를 차지하면 오른쪽 목록을 그 아래에서 시작 */
    public static boolean minimap;

    public static void big(String kind, String title, String sub, long ms, long now) {
        Big g = new Big();
        g.kind = kind; g.title = title; g.sub = sub; g.ms = ms; g.at = now;
        big = g;
    }

    public static void alert(JsonObject o, long now) {
        String k = s(o, "kind");
        switch (k) {
            case "grace_start" -> big("grace", "5분 유예 시작", "5분 동안 목표를 지키면 졸업합니다", 3200, now);
            case "grace_stop" -> big("stop", "유예 중단", "목표가 다시 올랐습니다 · 계속 캐세요", 3200, now);
            default -> big(k, s(o, "title"), s(o, "desc"), 3000, now);
        }
    }

    public static void death(JsonObject o, long now) {
        String n = s(o, "name");
        boolean all = n.equals("전원");
        big("death", all ? "전원 즉사" : "즉사", all ? "참여자 모두 쓰러졌습니다" : n + " 님이 쓰러졌습니다", 2800, now);
    }

    public static void result(JsonObject o, long now) {
        Result r = new Result();
        r.ok = b(o, "ok"); r.goal = l(o, "goal"); r.delivered = l(o, "delivered"); r.at = now;
        r.top.addAll(tops(o.getAsJsonArray("top")));
        result = r;
    }

    public static void toast(String text, boolean ok, long now) {
        Toast t = new Toast();
        t.text = text; t.ok = ok; t.at = now;
        toasts.add(0, t);
        while (toasts.size() > 3) toasts.remove(toasts.size() - 1);
    }

    /** 지금 남은 시간(초): 받은 값에서 흐른 만큼 뺀다 (진행 중일 때만) */
    public static long remainNow(long now) {
        if (!"RUN".equals(phase)) return remain;
        return Math.max(0, remain - (now - stateAt) / 1000);
    }

    public static long graceNow(long now) {
        if (grace < 0) return -1;
        if (!"RUN".equals(phase)) return grace;
        return Math.max(0, grace - (now - stateAt) / 1000);
    }

    public static void expire(long now) {
        banners.removeIf(b -> now - b.at > BANNER_MS);
        toasts.removeIf(t -> now - t.at > TOAST_MS);
        effects.removeIf(e -> e.ms - (now - e.at) <= 0);
        if (big != null && now - big.at > big.ms + 400) big = null;
    }
}
