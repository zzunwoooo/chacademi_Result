package com.harune.dia;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 클라 모드(harune-ui)와 주고받는 통신. 채널 harune:main, 내용은 JSON 글자 그대로.
 * 서버 → 클라: state · names · banner · queue · effects · fx · sealed · alert · result · death · toast · open · close · nickerr
 * 클라 → 서버: hello · nick
 */
final class Net implements PluginMessageListener {
    static final String CH = "harune:main";

    private final HPlugin pl;
    private final Set<UUID> modded = new HashSet<>();

    Net(HPlugin pl) { this.pl = pl; }

    boolean hasMod(Player p) { return modded.contains(p.getUniqueId()); }

    void forget(UUID id) { modded.remove(id); }

    private void send(Player p, JsonObject o) {
        if (!pl.isEnabled() || !p.isOnline() || !hasMod(p)) return;
        p.sendPluginMessage(pl, CH, o.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static JsonObject t(String type) { JsonObject o = new JsonObject(); o.addProperty("t", type); return o; }

    // ── 평소 화면 ───────────────────────────────────────────
    void state(Player p) {
        Game g = pl.game;
        JsonObject o = t("state");
        o.addProperty("phase", g.phase.name());
        o.addProperty("goal", g.goal);
        o.addProperty("delivered", g.delivered);
        o.addProperty("remain", g.remain);
        o.addProperty("grace", g.grace);
        o.addProperty("success", g.success);
        Store.P me = pl.store.get(p);
        o.addProperty("my", me.delivered);
        o.addProperty("rank", pl.ranks.rank(me.id));
        o.addProperty("badge", pl.ranks.badge(me.id).ordinal());
        o.addProperty("player", pl.participant(p));
        o.addProperty("count", pl.ranks.order.size());
        JsonArray top = new JsonArray();
        for (Store.P r : pl.ranks.order) {
            if (top.size() >= 3 || r.delivered <= 0) break;
            JsonObject x = new JsonObject();
            x.addProperty("n", pl.nicks.of(r));
            x.addProperty("c", r.delivered);
            x.addProperty("b", pl.ranks.badge(r.id).ordinal());
            top.add(x);
        }
        o.add("top", top);
        JsonArray logs = new JsonArray();
        for (String s : g.logs) logs.add(s);
        o.add("logs", logs);
        send(p, o);
    }

    /** 머리 위 이름표: 계정 UUID → 닉네임 · 배지 */
    void names(Player p) {
        JsonObject o = t("names");
        JsonObject m = new JsonObject();
        for (Player x : Bukkit.getOnlinePlayers()) {
            JsonObject e = new JsonObject();
            e.addProperty("n", pl.nick(x));
            e.addProperty("b", pl.participant(x) ? pl.ranks.badge(x.getUniqueId()).ordinal() : -1);
            m.add(x.getUniqueId().toString(), e);
        }
        o.add("map", m);
        send(p, o);
    }

    void namesAll() { for (Player p : Bukkit.getOnlinePlayers()) names(p); }

    // ── 후원·이벤트 ─────────────────────────────────────────
    void bannerAll(String donor, int count, String name, String kind, String icon, String target) {
        JsonObject o = t("banner");
        o.addProperty("donor", donor);
        o.addProperty("count", count);
        o.addProperty("name", name);
        o.addProperty("kind", kind);
        o.addProperty("icon", icon);
        o.addProperty("target", target == null ? "" : target);
        for (Player p : Bukkit.getOnlinePlayers()) send(p, o);
    }

    void queueAll(List<String> lines) {
        JsonObject o = t("queue");
        JsonArray a = new JsonArray();
        for (String s : lines) a.add(s);
        o.add("lines", a);
        for (Player p : Bukkit.getOnlinePlayers()) send(p, o);
    }

    void effects(Player p) {
        JsonObject o = t("effects");
        JsonArray a = new JsonArray();
        long now = System.currentTimeMillis();
        for (Fx.Flag f : pl.fx.visible(p)) {
            JsonObject x = new JsonObject();
            x.addProperty("id", f.name());
            x.addProperty("name", f.label());
            x.addProperty("icon", "icons/" + (f.icon() == null ? f.name() : f.icon()));
            x.addProperty("ms", f.end() - now);
            x.addProperty("total", f.end() - f.start());
            a.add(x);
        }
        o.add("list", a);
        send(p, o);
    }

    void fx(Player p, String name, long ms) {
        JsonObject o = t("fx");
        o.addProperty("name", name);
        o.addProperty("ms", ms);
        send(p, o);
    }

    void sealed(Player p, Set<Integer> slots) {
        JsonObject o = t("sealed");
        JsonArray a = new JsonArray();
        for (int s : slots) a.add(s);
        o.add("slots", a);
        o.addProperty("ms", 30000);
        send(p, o);
    }

    void alertAll(String kind, String title, String desc) {
        JsonObject o = t("alert");
        o.addProperty("kind", kind);
        o.addProperty("title", title);
        o.addProperty("desc", desc);
        for (Player p : Bukkit.getOnlinePlayers()) send(p, o);
    }

    void deathAll(String name) {
        JsonObject o = t("death");
        o.addProperty("name", name);
        for (Player p : Bukkit.getOnlinePlayers()) send(p, o);
    }

    void resultAll(boolean ok) { JsonObject o = resultJson(ok); for (Player p : Bukkit.getOnlinePlayers()) send(p, o); }

    // [기능:오류 시험 고침] 끝난 뒤 들어온 사람에게도 결과를 보냄
    private JsonObject resultJson(boolean ok) {
        JsonObject o = t("result");
        o.addProperty("ok", ok);
        o.addProperty("goal", pl.game.goal);
        o.addProperty("delivered", pl.game.delivered);
        JsonArray top = new JsonArray();
        for (Store.P r : pl.ranks.order) {
            if (top.size() >= 18) break;
            JsonObject x = new JsonObject();
            x.addProperty("n", pl.nicks.of(r));
            x.addProperty("c", r.delivered);
            x.addProperty("b", pl.ranks.badge(r.id).ordinal());
            top.add(x);
        }
        o.add("top", top);
        return o;
    }

    void toast(Player p, String text, boolean ok) {
        JsonObject o = t("toast");
        o.addProperty("text", text);
        o.addProperty("ok", ok);
        send(p, o);
    }

    // ── 닉네임 창 ───────────────────────────────────────────
    void openNick(Player p, boolean first, String current, String rule, int max) {
        JsonObject o = t("open");
        o.addProperty("screen", "nick");
        o.addProperty("first", first);
        o.addProperty("current", current == null ? "" : current);
        o.addProperty("rule", rule);
        o.addProperty("max", max);
        send(p, o);
    }

    void closeNick(Player p) {
        JsonObject o = t("close");
        o.addProperty("screen", "nick");
        send(p, o);
    }

    void nickError(Player p, String text) {
        JsonObject o = t("nickerr");
        o.addProperty("text", text);
        send(p, o);
    }

    // ── 받기 ────────────────────────────────────────────────
    @Override
    public void onPluginMessageReceived(String channel, Player p, byte[] message) {
        if (!CH.equals(channel)) return;
        try {
            JsonObject o = JsonParser.parseString(new String(message, StandardCharsets.UTF_8)).getAsJsonObject();
            switch (o.get("t").getAsString()) {
                case "hello" -> {
                    boolean firstHello = modded.add(p.getUniqueId());
                    state(p);
                    namesAll();
                    effects(p);
                    queueAll(pl.don.queueLines());
                    pl.game.push(p);
                    if (pl.game.phase == Game.Phase.END) send(p, resultJson(pl.game.success));   // [기능:오류 시험 고침]
                    if (firstHello) pl.nicks.promptIfNeeded(p);
                }
                case "nick" -> pl.nicks.save(p, o.has("name") ? o.get("name").getAsString() : "");
                default -> { }
            }
        } catch (RuntimeException e) {
            pl.getLogger().warning("모드 신호 읽기 실패 (" + p.getName() + "): " + e.getMessage());
        }
    }
}
