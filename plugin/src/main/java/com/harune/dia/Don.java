package com.harune.dia;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 후원 처리 (기획 9장). 표에 있는 개수만 받아 대기열에 세우고, 들어온 순서대로 하나씩 처리한다.
 * 대기열은 재시작해도 남는다(queue.yml). 일시정지 중에는 쌓아만 둔다.
 * 개인 대상(33·200·2,000·4,444)은 대상이 접속해 있지 않거나 죽어 있으면 그 사람 몫으로 미뤘다가, 접속·부활 3초 뒤에 발동한다.
 */
final class Don {
    static final Map<Integer, String> NAMES = new LinkedHashMap<>();
    static {
        NAMES.put(33, "밥");
        NAMES.put(50, "증가");
        NAMES.put(51, "감소");
        NAMES.put(200, "괴롭히기");
        NAMES.put(500, "대왕 증가");
        NAMES.put(510, "대왕 감소");
        NAMES.put(1000, "단체 괴롭히기");
        NAMES.put(2000, "괴롭히기 10연차");
        NAMES.put(4444, "즉사");
        NAMES.put(10000, "전원 즉사");
    }

    static final class Job {
        String donor, targetNick;
        UUID target;
        int count;
        int left;          // 10연차 남은 횟수
        boolean manual;
        Map<String, Object> ser() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("donor", donor); m.put("target", target == null ? "" : target.toString()); m.put("nick", targetNick);
            m.put("count", count); m.put("left", left); m.put("manual", manual);
            return m;
        }
        static Job de(Map<?, ?> m) {
            Job j = new Job();
            j.donor = String.valueOf(m.get("donor"));
            String t = String.valueOf(m.get("target"));
            j.target = t.isEmpty() || t.equals("null") ? null : UUID.fromString(t);
            j.targetNick = String.valueOf(m.get("nick"));
            j.count = ((Number) m.get("count")).intValue();
            j.left = m.get("left") instanceof Number n ? n.intValue() : 0;
            j.manual = Boolean.TRUE.equals(m.get("manual"));
            return j;
        }
    }

    private final HPlugin pl;
    private final ArrayDeque<Job> queue = new ArrayDeque<>();
    private final Map<UUID, List<Job>> deferred = new LinkedHashMap<>();
    final Set<UUID> instant = new HashSet<>();               // 즉사로 죽는 중 (인벤세이브권·귀속 무시)
    final Map<UUID, Long> readyAt = new HashMap<>();         // 부활 3초 뒤
    private Job burst;                                       // 진행 중인 10연차
    private long nextAt;
    private final Map<String, Long> lastSound = new HashMap<>();

    Don(HPlugin pl) { this.pl = pl; }

    boolean accepts(int count) { return NAMES.containsKey(count); }

    // ── 저장 ────────────────────────────────────────────────
    private File file() { return new File(pl.getDataFolder(), "queue.yml"); }

    void load() {
        if (!file().isFile()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file());
        for (Map<?, ?> m : y.getMapList("queue")) try { queue.add(Job.de(m)); } catch (RuntimeException ignored) { }
        var sec = y.getConfigurationSection("deferred");
        if (sec != null) for (String k : sec.getKeys(false)) {
            List<Job> l = new ArrayList<>();
            for (Map<?, ?> m : sec.getMapList(k)) try { l.add(Job.de(m)); } catch (RuntimeException ignored) { }
            try { deferred.put(UUID.fromString(k), l); } catch (IllegalArgumentException ignored) { }
        }
        Map<?, ?> b = y.getConfigurationSection("burst") == null ? null : y.getConfigurationSection("burst").getValues(false);
        if (b != null && !b.isEmpty()) try { burst = Job.de(b); } catch (RuntimeException ignored) { }
        if (!queue.isEmpty() || burst != null) pl.getLogger().info("후원 대기열 " + queue.size() + "건을 이어서 처리합니다.");
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        List<Map<String, Object>> q = new ArrayList<>();
        for (Job j : queue) q.add(j.ser());
        y.set("queue", q);
        for (var e : deferred.entrySet()) {
            List<Map<String, Object>> l = new ArrayList<>();
            for (Job j : e.getValue()) l.add(j.ser());
            y.set("deferred." + e.getKey(), l);
        }
        if (burst != null) y.createSection("burst", burst.ser());
        try { pl.getDataFolder().mkdirs(); y.save(file()); } catch (IOException e) { pl.getLogger().warning("후원 대기열 저장 실패: " + e.getMessage()); }
    }

    // ── 받기 ────────────────────────────────────────────────
    /** 후원을 대기열에 세운다. 표에 없는 개수면 false */
    boolean enqueue(String donor, UUID target, String targetNick, int count, boolean manual) {
        if (!accepts(count)) return false;
        Game.Phase ph = pl.game.phase;
        if (!manual && (ph == Game.Phase.WAIT || ph == Game.Phase.COUNTDOWN) && pl.getConfig().getString("donation.before-start", "drop").equals("drop")) {
            pl.getLogger().info("시작 전 후원이라 넘김: " + donor + " → " + targetNick + " " + count + "개");
            for (Player p : Bukkit.getOnlinePlayers()) if (p.hasPermission("harune.admin"))
                pl.tell(p, "시작 전 후원이라 발동하지 않았습니다: " + donor + " → " + targetNick + " " + count + "개");
            return true;
        }
        if (ph == Game.Phase.END) {
            pl.getLogger().info("끝난 뒤 후원이라 넘김: " + donor + " → " + targetNick + " " + count + "개");
            return true;
        }
        Job j = new Job();
        j.donor = donor; j.target = target; j.targetNick = targetNick; j.count = count; j.manual = manual;
        j.left = count == 2000 ? 10 : 0;
        queue.add(j);
        save();
        pl.net.queueAll(queueLines());
        return true;
    }

    void onStart() { nextAt = System.currentTimeMillis() + 1500; }

    List<String> queueLines() {
        List<String> out = new ArrayList<>();
        if (burst != null) out.add("괴롭히기 10연차 → " + burst.targetNick + " (" + (10 - burst.left) + "/10)");
        for (Job j : queue) out.add(NAMES.get(j.count) + " → " + (isGlobal(j.count) ? "전체" : j.targetNick));
        return out;
    }

    static boolean isGlobal(int c) { return c == 50 || c == 51 || c == 500 || c == 510 || c == 1000 || c == 10000; }

    // ── 처리 ────────────────────────────────────────────────
    private boolean canProcess(Job j) {
        Game.Phase ph = pl.game.phase;
        if (ph == Game.Phase.RUN) return true;
        return ph == Game.Phase.WAIT && j.manual;          // 시작 전 시험 후원(/후원)
    }

    Player ready(UUID id) {
        if (id == null) return null;
        Player p = Bukkit.getPlayer(id);
        if (p == null || p.isDead()) return null;
        Long r = readyAt.get(id);
        return r != null && r > System.currentTimeMillis() ? null : p;
    }

    void tick() {
        long now = System.currentTimeMillis();
        if (now < nextAt) return;
        // 미뤄 둔 개인 후원: 대상이 준비되면
        if (!deferred.isEmpty() && pl.game.phase == Game.Phase.RUN) {
            for (var it = deferred.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                Player p = ready(e.getKey());
                if (p == null || e.getValue().isEmpty()) { if (e.getValue().isEmpty()) it.remove(); continue; }
                Job j = e.getValue().remove(0);
                if (e.getValue().isEmpty()) it.remove();
                if (j.count == 2000) {
                    // [기능:오류 시험 고침 시작] 다른 10연차가 진행 중이면 덮어쓰지 않고 뒤로 미룸
                    if (burst != null) { deferred.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(j); continue; }
                    // [기능:오류 시험 고침 끝]
                    burst = j; nextAt = now + 300; save(); return;
                }
                run(j, p);
                nextAt = now + pl.getConfig().getLong("donation.gap-ms", 900);
                save();
                return;
            }
        }
        if (burst != null) {
            if (pl.game.phase != Game.Phase.RUN && !(pl.game.phase == Game.Phase.WAIT && burst.manual)) return;
            Player p = ready(burst.target);
            if (p == null) {
                // 10연차 도중 사망·퇴장: 남은 횟수는 부활·접속 뒤 이어서
                deferred.computeIfAbsent(burst.target, k -> new ArrayList<>()).add(burst);
                burst = null;
                save();
                return;
            }
            int n = 10 - burst.left + 1;
            Harass.Ev ev = pl.harass.personal(p, null);
            pl.net.bannerAll(burst.donor, 2000, "괴롭히기 10연차 (" + n + "/10) · " + ev.label(), "bad", "icons/" + ev.id(), burst.targetNick);
            chat(burst.donor, 2000, "괴롭히기 10연차 (" + n + "/10) " + ev.label(), burst.targetNick);
            sound("burst", Sound.ENTITY_EVOKER_PREPARE_WOLOLO, 0.5f, 1.4f, 0);
            burst.left--;
            if (burst.left <= 0) burst = null;
            nextAt = now + pl.getConfig().getLong("donation.burst-gap-ms", 1500);
            save();
            pl.net.queueAll(queueLines());
            return;
        }
        Job j = queue.peek();
        if (j == null || !canProcess(j)) return;
        queue.poll();
        if (!isGlobal(j.count) && ready(j.target) == null) {
            // 개인 대상인데 지금 받을 수 없음 → 그 사람 몫으로 미룸
            deferred.computeIfAbsent(j.target, k -> new ArrayList<>()).add(j);
            Player online = j.target == null ? null : Bukkit.getPlayer(j.target);
            announce(j, NAMES.get(j.count) + (online == null ? " (접속하면 발동)" : " (부활하면 발동)"), "neutral", "icons/wait");
            nextAt = now + 400;
            save();
            pl.net.queueAll(queueLines());
            return;
        }
        if (j.count == 2000) {
            burst = j;
            announce(j, "괴롭히기 10연차", "bad", "icons/burst");
            nextAt = now + 1200;
        } else {
            run(j, ready(j.target));
            nextAt = now + pl.getConfig().getLong("donation.gap-ms", 900);
        }
        save();
        pl.net.queueAll(queueLines());
    }

    /** 실제 발동 */
    private void run(Job j, Player p) {
        switch (j.count) {
            case 33 -> {
                Base.give(p, new ItemStack(Material.BREAD, 4));
                announce(j, "밥 · 빵 4개", "good", "icons/bread");
                sound("good", Sound.ENTITY_PLAYER_BURP, 0.8f, 1.2f, 600);
            }
            case 50, 51, 500, 510 -> {
                long d = j.count == 50 ? 1 : j.count == 51 ? -1 : j.count == 500 ? 10 : -10;
                long before = pl.game.goal;
                pl.game.changeGoal(d);
                long real = pl.game.goal - before;
                String name = NAMES.get(j.count) + " " + (real >= 0 ? "+" : "") + real;
                announce(j, name, d > 0 ? "bad" : "good", d > 0 ? "icons/goal_up" : "icons/goal_down");
                sound(d > 0 ? "up" : "down", d > 0 ? Sound.BLOCK_NOTE_BLOCK_BASS : Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, d > 0 ? 0.7f : 1.5f, 350);
            }
            case 200 -> {
                Harass.Ev ev = pl.harass.personal(p, null);
                announce(j, "괴롭히기 · " + ev.label(), "bad", "icons/" + ev.id());
                sound("harass", Sound.ENTITY_EVOKER_PREPARE_WOLOLO, 0.5f, 1.2f, 600);
            }
            case 1000 -> {
                Harass.Ev ev = pl.harass.group(null);
                announce(j, "단체 괴롭히기 · " + ev.label(), "bad", "icons/" + ev.id());
                sound("group", Sound.EVENT_RAID_HORN, 0.6f, 1.2f, 1500);
            }
            case 4444 -> {
                announce(j, "즉사", "bad", "icons/death");
                kill(p);
                pl.net.deathAll(j.targetNick);
            }
            case 10000 -> {
                announce(j, "전원 즉사", "bad", "icons/death_all");
                for (Player o : pl.harass.targets()) kill(o);
                pl.net.deathAll("전원");
            }
            default -> { }
        }
    }

    private void kill(Player p) {
        if (p == null || p.isDead()) return;
        instant.add(p.getUniqueId());
        p.showTitle(Title.title(Component.text("즉사", HPlugin.WARN), Component.empty(), Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(400))));
        p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.6f, 1.4f);
        p.setHealth(0);
    }

    private void announce(Job j, String what, String kind, String icon) {
        String target = isGlobal(j.count) ? "" : j.targetNick;
        pl.net.bannerAll(j.donor, j.count, what, kind, icon, target);
        chat(j.donor, j.count, what, target);
    }

    private void chat(String donor, int count, String what, String target) {
        String t = target == null || target.isEmpty() ? "" : " → " + target;
        // 채팅 알림은 뺌: 같은 내용이 화면 오른쪽 위 알림으로 나옴 (12/20 실제 화면 검수). 서버 기록만 남김
        pl.getLogger().info("[후원] " + donor + " " + count + "개" + t + "  " + what);
        pl.game.log(donor + (t.isEmpty() ? "" : t) + "  " + what);
        pl.game.pushAll();
    }

    /** 같은 종류 효과음이 겹치지 않게 간격을 둔다 */
    private void sound(String kind, Sound s, float vol, float pitch, long gapMs) {
        long now = System.currentTimeMillis();
        if (now - lastSound.getOrDefault(kind, 0L) < gapMs) return;
        lastSound.put(kind, now);
        for (Player p : Bukkit.getOnlinePlayers()) p.playSound(p.getLocation(), s, vol, pitch);
    }

    int size() { return queue.size() + (burst != null ? 1 : 0); }

    void clear() { queue.clear(); deferred.clear(); burst = null; save(); pl.net.queueAll(queueLines()); }
}
