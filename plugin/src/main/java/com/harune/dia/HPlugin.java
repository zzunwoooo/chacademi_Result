package com.harune.dia;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 하루네 연대책임 다이아서버 플러그인.
 * 기획 = 클로드\하루네_다이아서버\기획안_v2.txt
 *  Game   목표·납품·제한 시간·5분 유예·진행 단계
 *  Store  개인 기록(납품 수·닉네임)
 *  Ranks  기여도 순위·칭호 배지·탭 목록·순위판
 *  Base   거점(보호·납품함·교환소·강화대·부활)
 *  Shop   다이아 교환소 · 귀환 스크롤 · 인벤세이브권
 *  Ench   커스텀 인챈트 10종 · 강화대 · 마법 부여대 · 모루
 *  Don    후원 대기열 · donation 플러그인 연결 · 수동 발동
 *  Harass 괴롭히기 개인 21종 · 단체 19종
 *  Fx     시간제 효과(칸 봉인·파업 등) 공통
 *  Net    클라 모드(harune-ui)와 통신
 */
public final class HPlugin extends JavaPlugin {
    Store store;
    Nicks nicks;
    Net net;
    Game game;
    Ranks ranks;
    Base base;
    Shop shop;
    Ench ench;
    Fx fx;
    Harass harass;
    Don don;
    Cmd cmd;

    static final TextColor SYS = TextColor.color(0xE8E6DF), DIA = TextColor.color(0x5FE3F0), WARN = TextColor.color(0xFF8A7A), GOLD = TextColor.color(0xFFD45A);

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new Store(this);
        nicks = new Nicks(this);
        net = new Net(this);
        game = new Game(this);
        ranks = new Ranks(this);
        base = new Base(this);
        shop = new Shop(this);
        ench = new Ench(this);
        fx = new Fx(this);
        harass = new Harass(this);
        don = new Don(this);
        cmd = new Cmd(this);

        var pm = getServer().getPluginManager();
        pm.registerEvents(new Listeners(this), this);
        pm.registerEvents(base, this);
        pm.registerEvents(shop, this);
        pm.registerEvents(ench, this);
        pm.registerEvents(fx, this);
        pm.registerEvents(harass, this);
        pm.registerEvents(cmd, this);   // [기능:명령어 정리] 자동완성 말풍선·명령 목록 정리
        if (pm.getPlugin("donation") != null) {
            pm.registerEvents(new DonationHook(this), this);
            getLogger().info("후원 연동(donation 플러그인) 켜짐");
        } else getLogger().info("donation 플러그인이 없어 후원 연동은 꺼짐 (/후원 은 사용 가능)");

        getServer().getMessenger().registerOutgoingPluginChannel(this, Net.CH);
        getServer().getMessenger().registerIncomingPluginChannel(this, Net.CH, net);

        for (String name : getDescription().getCommands().keySet()) {
            PluginCommand c = getCommand(name);
            if (c == null) { getLogger().warning("명령어 등록 실패: " + name); continue; }
            c.setExecutor(cmd);
            c.setTabCompleter(cmd);
        }
        for (World w : Bukkit.getWorlds()) {
            w.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
            w.setGameRule(GameRule.SPAWN_RADIUS, 0);
        }
        game.load();
        don.load();
        base.load();
        Bukkit.getScheduler().runTaskTimer(this, game::tickSecond, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, don::tick, 5L, 5L);
        Bukkit.getScheduler().runTaskTimer(this, ench::tickHeld, 10L, 10L);
        Bukkit.getScheduler().runTaskTimer(this, fx::tick, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, harass::releaseHeld, 30L, 30L);   // [기능:12/21 수정사항]
        Bukkit.getScheduler().runTaskTimer(this, store::saveAll, 20L * 60, 20L * 60);
        Bukkit.getScheduler().runTaskTimer(this, () -> { ranks.updateBoard(); base.guardMobs(); }, 40L, 20L);   // 12/20 순위판 1초 갱신·거점 몬스터 막기
        Bukkit.getScheduler().runTask(this, () -> { ranks.refresh(false); for (Player p : Bukkit.getOnlinePlayers()) ranks.join(p); });
        getLogger().info("하루네 연대책임 다이아서버 플러그인 켜짐");
    }

    @Override
    public void onDisable() {
        safe("게임 저장", () -> game.save());
        safe("대기열 저장", () -> don.save());
        safe("기록 저장", () -> store.saveAll());
        safe("효과 정리", () -> fx.shutdown());
        safe("이벤트 정리", () -> harass.shutdown());
        safe("순위판 정리", () -> ranks.shutdown());
        safe("기록 저장", () -> store.saveAll());
    }

    private void safe(String what, Runnable r) {
        try { r.run(); } catch (Throwable t) { getLogger().warning(what + " 중 오류: " + t); }
    }

    void reload() {
        reloadConfig();
        base.load();
        ranks.refresh(false);
    }

    /** 화면에 쓸 이름 */
    String nick(Player p) { return nicks.of(p); }

    /** 이 사람이 참여자인지 (관리자 제외 목록에 없으면 참여자) */
    boolean participant(Player p) {
        return !getConfig().getStringList("game.exclude").stream().anyMatch(n -> n.equalsIgnoreCase(p.getName()));
    }

    // ── 채팅 알림 (앞에 이모트) ─────────────────────────────
    static Component line(String emote, String text, TextColor c) {
        return Component.text(emote + " ", NamedTextColor.WHITE).append(Component.text(text, c));
    }

    void all(String text) { Bukkit.broadcast(line("⨏", text, SYS)); }
    void allNotice(String text) { Bukkit.broadcast(line("⁜", text, GOLD)); }
    void tell(Player p, String text) { p.sendMessage(line("⨏", text, SYS)); }
    void err(Player p, String text) { p.sendMessage(line("⨁", text, WARN)); }
    void dia(Player p, String text) { p.sendMessage(line("⨀", text, DIA)); }
}
