package com.harune.dia;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 기여도 순위 · 서열 칭호 배지 (기획 8장).
 * 배지는 리소스팩 글자 그림(harune:badge 글꼴의 ~)으로 채팅·탭 목록에 붙이고, 머리 위 이름표는 모드가 같은 그림으로 그린다.
 */
final class Ranks {
    enum Badge {
        TOP("대주주", '', 0xFFD45A),
        UPPER("상위권", '', 0x4FE08A),
        MIDDLE("중위권", '', 0xFFFFFF),
        LOWER("하위권", '', 0xA8A8A8),
        SLAVE("꼴찌 노예", '', 0xFF5A5A),
        NONE("미납", '', 0x6E6E6E);
        final String label; final char glyph; final int color;
        Badge(String l, char g, int c) { label = l; glyph = g; color = c; }
    }

    static final Key FONT = Key.key("harune", "badge");

    private final HPlugin pl;
    /** 순서대로 정렬한 참여자 (납품한 사람 → 미납) */
    final List<Store.P> order = new ArrayList<>();
    final Map<UUID, Integer> rankOf = new HashMap<>();      // 순위 (미납은 0)
    final Map<UUID, Badge> badgeOf = new HashMap<>();
    private UUID lastTop, lastSlave;
    private final Map<UUID, Badge> lastBracket = new HashMap<>();
    long flipUntil;                                          // 서열 뒤집기 끝나는 시각
    private TextDisplay board;

    Ranks(HPlugin pl) { this.pl = pl; }

    boolean flipped() { return System.currentTimeMillis() < flipUntil; }

    private boolean excluded(Store.P r) {
        for (String n : pl.getConfig().getStringList("game.exclude")) if (n.equalsIgnoreCase(r.name)) return true;
        return false;
    }

    /** 순위·배지를 다시 계산하고 이름·탭·순위판을 갱신. notify = 1위·꼴찌·내 구간이 바뀌면 알림 */
    void refresh(boolean notify) {
        order.clear();
        for (Store.P r : pl.store.list()) if (!excluded(r)) order.add(r);
        order.sort(Comparator.<Store.P>comparingLong(r -> -r.delivered).thenComparingLong(r -> r.delivered > 0 ? r.reachedAt : Long.MAX_VALUE)
                .thenComparing(r -> pl.nicks.of(r)));
        int n = order.size();
        double k = n / (double) Math.max(1, pl.getConfig().getInt("rank.base-players", 18));
        int upperEnd = Math.max(2, (int) Math.round(pl.getConfig().getInt("rank.upper", 5) * k));
        int middleEnd = Math.max(upperEnd, (int) Math.round(pl.getConfig().getInt("rank.middle", 12) * k));
        int ranked = 0;
        boolean anyNone = false;
        for (Store.P r : order) if (r.delivered > 0) ranked++; else anyNone = true;
        rankOf.clear();
        Map<UUID, Badge> real = new HashMap<>();
        for (int i = 0; i < n; i++) {
            Store.P r = order.get(i);
            if (r.delivered <= 0) { rankOf.put(r.id, 0); real.put(r.id, Badge.NONE); continue; }
            int rank = i + 1;
            rankOf.put(r.id, rank);
            Badge b = rank == 1 ? Badge.TOP : rank <= upperEnd ? Badge.UPPER : rank <= middleEnd ? Badge.MIDDLE : Badge.LOWER;
            if (!anyNone && ranked >= 2 && rank == ranked) b = Badge.SLAVE;
            real.put(r.id, b);
        }
        // 서열 뒤집기: 순서를 거꾸로 해서 배지를 붙인다 (꼴찌가 대주주 배지)
        badgeOf.clear();
        if (flipped()) for (int i = 0; i < n; i++) badgeOf.put(order.get(i).id, real.get(order.get(n - 1 - i).id));
        else badgeOf.putAll(real);

        if (notify && pl.game.started()) {
            UUID top = null, slave = null;
            for (Store.P r : order) {
                if (real.get(r.id) == Badge.TOP) top = r.id;
                if (real.get(r.id) == Badge.SLAVE) slave = r.id;
            }
            if (top != null && !top.equals(lastTop)) pl.allNotice("새 대주주: " + pl.nicks.of(pl.store.get(top)) + " (납품 " + pl.store.get(top).delivered + ")");
            if (slave != null && !slave.equals(lastSlave)) pl.allNotice("새 꼴찌 노예: " + pl.nicks.of(pl.store.get(slave)));
            for (Store.P r : order) {
                Badge before = lastBracket.get(r.id), now = real.get(r.id);
                Player p = Bukkit.getPlayer(r.id);
                if (p != null && before != null && before != now && now != Badge.TOP && now != Badge.SLAVE)
                    pl.tell(p, "내 칭호가 " + now.label + "(으)로 바뀌었습니다.");
            }
        }
        lastTop = null; lastSlave = null;
        for (Store.P r : order) {
            if (real.get(r.id) == Badge.TOP) lastTop = r.id;
            if (real.get(r.id) == Badge.SLAVE) lastSlave = r.id;
        }
        lastBracket.clear();
        lastBracket.putAll(real);

        for (Player p : Bukkit.getOnlinePlayers()) apply(p);
        pl.net.namesAll();
        updateBoard();
    }

    Badge badge(UUID id) { return badgeOf.getOrDefault(id, Badge.NONE); }
    int rank(UUID id) { return rankOf.getOrDefault(id, 0); }

    static Component glyph(Badge b) { return Component.text(String.valueOf(b.glyph)).font(FONT).color(NamedTextColor.WHITE); }

    /** 채팅 이름·탭 목록 이름·탭 순서 */
    void apply(Player p) {
        Store.P r = pl.store.get(p);
        String nick = pl.nicks.of(r);
        if (!pl.participant(p)) {
            p.displayName(Component.text(nick, NamedTextColor.GRAY));
            p.playerListName(Component.text(nick + " (관리)", NamedTextColor.DARK_GRAY));
            p.setPlayerListOrder(0);
            return;
        }
        Badge b = badge(r.id);
        Component name = Component.text(nick, TextColor.color(b.color));
        p.displayName(glyph(b).append(Component.text(" ")).append(name));
        p.playerListName(glyph(b).append(Component.text(" ")).append(name)
                .append(Component.text("  " + r.delivered, HPlugin.DIA)));
        int pos = order.indexOf(r);
        p.setPlayerListOrder(pos < 0 ? 0 : 1000 - pos);
    }

    void join(Player p) { apply(p); }

    /** /순위 */
    void printTop(CommandSender to, int max) {
        List<Component> lines = new ArrayList<>();
        lines.add(HPlugin.line("⁙", "납품 순위  (전체 " + pl.game.delivered + " / 목표 " + pl.game.goal + ")", HPlugin.GOLD));
        int shown = 0;
        for (Store.P r : order) {
            if (shown++ >= max) break;
            int rank = rank(r.id);
            lines.add(Component.text((rank == 0 ? " -  " : String.format("%2d  ", rank)), NamedTextColor.GRAY)
                    .append(glyph(badge(r.id))).append(Component.text(" " + pl.nicks.of(r), TextColor.color(badge(r.id).color)))
                    .append(Component.text("  " + r.delivered, HPlugin.DIA)));
        }
        for (Component c : lines) { if (to == null) Bukkit.broadcast(c); else to.sendMessage(c); }
    }

    // ── 거점 순위판 (글자 표시 엔티티 하나) ─────────────────────
    // [기능:순위판 자리·갱신 시작] 12/20 실제 화면 검수: 스폰 정면 위라 화면 위 가운데와 겹침 → 서북쪽 낮은 자리로, 목표가 바뀌어도 1초마다 갱신
    private Component lastBoard;
    private long lastSweep;

    void updateBoard() {
        Location at = pl.base.boardLoc();
        if (at == null || !at.getChunk().isLoaded()) return;
        // [기능:12/21 수정사항] 순위판이 두 개 겹쳐 보이던 것: 지금 판이 아닌 순위판은 5초마다 지움
        if (System.currentTimeMillis() - lastSweep > 5000) {
            lastSweep = System.currentTimeMillis();
            for (Entity e : at.getWorld().getNearbyEntities(at, 40, 20, 40))
                if (e.getScoreboardTags().contains("harune_board") && e != board) e.remove();
        }
        if (board == null || !board.isValid()) {
            board = null;
            for (Entity e : at.getWorld().getNearbyEntities(at, 24, 12, 24)) {
                if (!(e instanceof TextDisplay td) || !e.getScoreboardTags().contains("harune_board")) continue;
                if (board == null && e.getLocation().distanceSquared(at) < 1) board = td;
                else e.remove();   // 옛 자리의 순위판은 지움
            }
            lastBoard = null;
        }
        if (board == null || !board.isValid()) {
            if (!at.getChunk().isLoaded()) return;
            board = at.getWorld().spawn(at, TextDisplay.class, t -> {
                t.addScoreboardTag("harune_board");
                t.setBillboard(Display.Billboard.FIXED);
                t.setBackgroundColor(org.bukkit.Color.fromARGB(170, 12, 18, 30));
                t.setLineWidth(400);
                t.setPersistent(false);   // [기능:12/21 수정사항] 재시작 때 겹치지 않게 저장하지 않음
                t.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.AxisAngle4f(), new org.joml.Vector3f(0.8f, 0.8f, 0.8f), new org.joml.AxisAngle4f()));
            });
            lastBoard = null;
        }
        Component c = Component.text("기여도 순위", HPlugin.GOLD).decorate(TextDecoration.BOLD)
                .append(Component.text("\n납품 " + pl.game.delivered + " / 목표 " + pl.game.goal + "\n", NamedTextColor.WHITE));
        int shown = 0;
        for (Store.P r : order) {
            if (shown++ >= 18) break;
            int rank = rank(r.id);
            c = c.append(Component.text("\n" + (rank == 0 ? "-" : String.valueOf(rank)) + "  ", NamedTextColor.GRAY))
                    .append(glyph(badge(r.id)))
                    .append(Component.text(" " + pl.nicks.of(r) + "  ", TextColor.color(badge(r.id).color)))
                    .append(Component.text(String.valueOf(r.delivered), HPlugin.DIA));
        }
        if (c.equals(lastBoard)) return;
        lastBoard = c;
        board.text(c);
    }
    // [기능:순위판 자리·갱신 끝]

    void shutdown() { }
}
