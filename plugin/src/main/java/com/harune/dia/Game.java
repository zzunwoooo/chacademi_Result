package com.harune.dia;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 진행 상태: 목표 · 납품 · 제한 시간 · 5분 유예 · 단계.
 * 기획 4장: 납품 ≥ 목표가 되면 5분 유예 시작, 목표가 다시 납품보다 커지면 유예 중단(다시 닿으면 5분부터),
 * 유예가 0이 되면 성공. 제한 시간이 끝날 때 유예 중이면 유예가 끝날 때까지 연장, 연장 중 중단되면 실패.
 */
final class Game {
    enum Phase { WAIT, COUNTDOWN, RUN, PAUSE, END }

    private final HPlugin pl;
    Phase phase = Phase.WAIT;
    long goal, delivered;
    long remain;                 // 남은 제한 시간(초)
    int grace = -1;              // 남은 유예(초), -1 = 유예 아님
    int countdown;
    boolean success;
    final List<String> logs = new ArrayList<>();   // 최근 후원 기록 3줄
    private final BossBar bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);

    Game(HPlugin pl) {
        this.pl = pl;
        goal = pl.getConfig().getLong("game.start-goal", 100);
        remain = pl.getConfig().getLong("game.duration-minutes", 480) * 60;
    }

    boolean running() { return phase == Phase.RUN; }
    /** 시작한 뒤(일시정지 포함, 끝나기 전) */
    boolean started() { return phase == Phase.RUN || phase == Phase.PAUSE; }

    private File file() { return new File(pl.getDataFolder(), "state.yml"); }

    void load() {
        File f = file();
        if (!f.isFile()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        try { phase = Phase.valueOf(y.getString("phase", "WAIT")); } catch (IllegalArgumentException e) { phase = Phase.WAIT; }
        if (phase == Phase.COUNTDOWN) phase = Phase.WAIT;
        // 재시작으로 다시 켜지면 진행 중이던 게임은 일시정지 상태로 돌아온다 (관리자가 /일시정지 로 재개)
        if (phase == Phase.RUN) phase = Phase.PAUSE;
        goal = y.getLong("goal", goal);
        delivered = y.getLong("delivered", 0);
        remain = y.getLong("remain", remain);
        grace = y.getInt("grace", -1);
        success = y.getBoolean("success", false);
        logs.clear();
        logs.addAll(y.getStringList("logs"));
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("phase", phase.name());
        y.set("goal", goal);
        y.set("delivered", delivered);
        y.set("remain", remain);
        y.set("grace", grace);
        y.set("success", success);
        y.set("logs", logs);
        try { pl.getDataFolder().mkdirs(); y.save(file()); } catch (IOException e) { pl.getLogger().warning("상태 저장 실패: " + e.getMessage()); }
    }

    // ── 진행 ────────────────────────────────────────────────
    String start() {
        if (phase != Phase.WAIT) return "이미 시작했습니다. (지금: " + phase + ")";
        countdown = pl.getConfig().getInt("game.start-countdown", 10);
        phase = Phase.COUNTDOWN;
        return null;
    }

    /** 일시정지 ↔ 재개. 돌려주는 글은 결과 안내 */
    String togglePause() {
        if (phase == Phase.RUN) { phase = Phase.PAUSE; pl.allNotice("일시정지되었습니다. 제한 시간과 유예, 후원 처리가 멈춥니다."); }
        else if (phase == Phase.PAUSE) { phase = Phase.RUN; pl.allNotice("다시 시작합니다."); checkGrace(); }
        else return "진행 중일 때만 쓸 수 있습니다.";
        save();
        pushAll();
        return null;
    }

    void tickSecond() {
        switch (phase) {
            case COUNTDOWN -> {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.showTitle(Title.title(Component.text(String.valueOf(countdown), HPlugin.DIA), Component.text("곧 시작합니다", NamedTextColor.WHITE),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(100))));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.2f);
                }
                if (--countdown <= 0) {
                    phase = Phase.RUN;
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        p.showTitle(Title.title(Component.text("시작!", HPlugin.DIA), Component.text("목표 다이아 " + goal + "개", NamedTextColor.WHITE)));
                        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                    }
                    pl.allNotice("연대책임 다이아서버를 시작합니다. 목표 " + goal + "개, 제한 시간 " + fmt(remain) + ".");
                    pl.don.onStart();
                    save();
                }
            }
            case RUN -> {
                if (remain > 0) {
                    remain--;
                    if (remain == 3600 || remain == 1800 || remain == 600 || remain == 60) pl.allNotice("남은 제한 시간 " + fmt(remain) + ".");
                }
                if (grace >= 0) {
                    grace--;
                    if (grace == 60) graceAlert("유예 1분 남았습니다.");
                    if (grace == 10) graceAlert("유예 10초 남았습니다.");
                    if (grace <= 0) { finish(true); return; }
                } else if (remain <= 0) { finish(false); return; }
                if (remain == 0 && grace >= 0 && grace % 30 == 0) pl.allNotice("제한 시간이 끝났지만 유예가 끝날 때까지 연장합니다.");
                if (remain % 10 == 0) save();
            }
            default -> { }
        }
        pushAll();
    }

    private void graceAlert(String text) {
        pl.allNotice(text);
        for (Player p : Bukkit.getOnlinePlayers()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.4f);
    }

    /** 납품·목표가 바뀔 때마다 유예를 맞춘다 */
    void checkGrace() {
        if (!started()) return;
        if (delivered >= goal) {
            if (grace < 0) {
                grace = pl.getConfig().getInt("game.grace-seconds", 300);
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (!pl.net.hasMod(p))   // [기능:오류 시험 고침] 모드가 있으면 화면 가운데 큰 알림만 (겹침 막기)
                    p.showTitle(Title.title(Component.text("목표 달성!", HPlugin.GOLD), Component.text("5분 동안 지키면 졸업입니다", NamedTextColor.WHITE)));
                    p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                }
                pl.allNotice("목표를 달성했습니다. 5분 유예를 시작합니다.");
                pl.net.alertAll("grace_start", "5분 유예 시작", "");
            }
        } else if (grace >= 0) {
            grace = -1;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!pl.net.hasMod(p))   // [기능:오류 시험 고침] 모드가 있으면 큰 알림만
                p.showTitle(Title.title(Component.text("유예 중단", HPlugin.WARN), Component.text("목표가 다시 올라갔습니다", NamedTextColor.WHITE)));
                p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.7f, 0.8f);
            }
            pl.allNotice("목표가 납품 수보다 커져 유예가 중단되었습니다.");
            pl.net.alertAll("grace_stop", "유예 중단", "");
            if (remain <= 0 && phase == Phase.RUN) finish(false);   // [기능:오류 시험 고침] 일시정지 중엔 끝내지 않음
        }
        save();
    }

    void finish(boolean ok) {
        phase = Phase.END;
        success = ok;
        grace = -1;
        save();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (ok) {
                p.showTitle(Title.title(Component.text("졸업 성공!", HPlugin.GOLD), Component.text("납품 " + delivered + " / 목표 " + goal, NamedTextColor.WHITE),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(6), Duration.ofSeconds(1))));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                firework(p);
            } else {
                p.showTitle(Title.title(Component.text("실패", HPlugin.WARN), Component.text("납품 " + delivered + " / 목표 " + goal, NamedTextColor.WHITE),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(6), Duration.ofSeconds(1))));
                p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.6f, 1f);
            }
        }
        pl.allNotice(ok ? "졸업 성공! 납품 " + delivered + " / 목표 " + goal : "실패했습니다. 납품 " + delivered + " / 목표 " + goal);
        pl.ranks.printTop(null, 5);
        pl.net.resultAll(ok);
        pushAll();
    }

    private void firework(Player p) {
        Firework fw = p.getWorld().spawn(p.getLocation().add(0, 1, 0), Firework.class);
        FireworkMeta m = fw.getFireworkMeta();
        m.addEffect(FireworkEffect.builder().withColor(Color.AQUA, Color.WHITE).with(FireworkEffect.Type.BALL_LARGE).flicker(true).build());
        m.setPower(1);
        fw.setFireworkMeta(m);
    }

    // ── 목표·납품 ──────────────────────────────────────────
    void changeGoal(long delta) {
        long min = pl.getConfig().getLong("game.min-goal", 1);
        goal = Math.max(min, goal + delta);
        checkGrace();
        save();
        pushAll();
    }

    void setGoal(long g) {
        goal = Math.max(pl.getConfig().getLong("game.min-goal", 1), g);
        checkGrace();
        save();
        pushAll();
    }

    /** 납품. 넣은 개수를 기록하고 전체 알림 */
    void addDelivered(Player who, Store.P rec, long n) {
        if (n == 0) return;
        rec.delivered = Math.max(0, rec.delivered + n);
        rec.reachedAt = System.currentTimeMillis();
        rec.dirty = true;
        delivered = Math.max(0, delivered + n);
        if (who != null && n > 0) {
            pl.allNotice(pl.nick(who) + "  +" + n + "  (" + delivered + " / " + goal + ")");
            for (Player p : Bukkit.getOnlinePlayers()) p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.3f);
        }
        pl.ranks.refresh(true);
        checkGrace();
        save();
        pushAll();
    }

    void resetContrib() {
        for (Store.P r : pl.store.list()) { r.delivered = 0; r.reachedAt = 0; r.dirty = true; }
        pl.store.saveAll();
        delivered = 0;
        grace = -1;
        save();
        pl.ranks.refresh(false);
        pushAll();
    }

    /** 처음 상태로 (행사 전 시험이 끝난 뒤) */
    void resetAll() {
        resetContrib();
        pl.harass.held.clear();   // [기능:12/21 수정사항]
        phase = Phase.WAIT;
        goal = pl.getConfig().getLong("game.start-goal", 100);
        remain = pl.getConfig().getLong("game.duration-minutes", 480) * 60;
        grace = -1;
        success = false;
        logs.clear();
        save();
        pushAll();
    }

    void log(String s) {
        logs.add(s);
        while (logs.size() > 3) logs.remove(0);
    }

    // ── 화면 갱신 ─────────────────────────────────────────
    void pushAll() {
        for (Player p : Bukkit.getOnlinePlayers()) push(p);
    }

    void push(Player p) {
        if (pl.net.hasMod(p)) { pl.net.state(p); p.hideBossBar(bar); return; }
        // 모드가 없는 사람은 보스바로
        String s = "납품 " + delivered + " / " + goal + "   ·   남은 시간 " + fmt(remain) + (grace >= 0 ? "   ·   유예 " + fmt(grace) : "");
        if (phase == Phase.WAIT) s = "시작 전   ·   목표 " + goal;
        if (phase == Phase.PAUSE) s = "일시정지   ·   " + s;
        if (phase == Phase.END) s = (success ? "졸업 성공" : "실패") + "   ·   납품 " + delivered + " / " + goal;
        bar.name(Component.text(s, NamedTextColor.WHITE));
        bar.progress((float) Math.max(0, Math.min(1, goal == 0 ? 1 : delivered / (double) goal)));
        bar.color(grace >= 0 ? BossBar.Color.YELLOW : BossBar.Color.BLUE);
        p.showBossBar(bar);
    }

    static String fmt(long sec) {
        if (sec < 0) sec = 0;
        long h = sec / 3600, m = sec % 3600 / 60, s = sec % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }

    /** 다이아 아이템 개수 (블록은 9개) */
    static long countDiamonds(ItemStack[] items) {
        long n = 0;
        for (ItemStack it : items) {
            if (it == null) continue;
            if (it.getType() == Material.DIAMOND && plainItem(it)) n += it.getAmount();
            else if (it.getType() == Material.DIAMOND_BLOCK && plainItem(it)) n += it.getAmount() * 9L;
        }
        return n;
    }

    /** 이름 붙인 특수 아이템이 아닌 그냥 다이아인지 */
    static boolean plainItem(ItemStack it) {
        return !it.hasItemMeta() || !it.getItemMeta().getPersistentDataContainer().has(Shop.KEY_ITEM);
    }
}
