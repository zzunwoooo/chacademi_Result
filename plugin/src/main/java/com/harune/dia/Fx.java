package com.harune.dia;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 시간제 효과 공통 (괴롭히기용). 사람별 또는 전체(null) 표시를 걸고, 시간이 끝나면 되돌리는 일을 한다.
 * 같은 효과가 또 걸리면 남은 시간에 이어 붙인다 (10연차 규칙).
 */
final class Fx implements Listener {
    record Flag(String name, String label, String icon, long start, long end, Runnable onEnd) { }

    private final HPlugin pl;
    private final Map<String, Flag> flags = new HashMap<>();          // 키 = uuid|이름 또는 *|이름
    final Map<UUID, Set<Integer>> sealed = new HashMap<>();             // 칸 봉인
    private final Set<UUID> deadEnd = new HashSet<>();

    Fx(HPlugin pl) { this.pl = pl; }

    private static String key(Player p, String name) { return (p == null ? "*" : p.getUniqueId().toString()) + "|" + name; }

    boolean active(Player p, String name) {
        Flag f = flags.get(key(p, name));
        return f != null && f.end() > System.currentTimeMillis();
    }

    /** 효과를 건다. 이미 걸려 있으면 시간을 이어 붙이고 onEnd 는 처음 것을 쓴다. 돌려주는 값 = 끝나는 시각 */
    long set(Player p, String name, String label, String icon, long ms, Runnable onEnd) {
        long now = System.currentTimeMillis();
        String k = key(p, name);
        Flag old = flags.get(k);
        Flag f = old != null && old.end() > now
                ? new Flag(name, label, icon, old.start(), old.end() + ms, old.onEnd())
                : new Flag(name, label, icon, now, now + ms, onEnd);
        flags.put(k, f);
        if (p != null) pl.net.effects(p); else for (Player o : Bukkit.getOnlinePlayers()) pl.net.effects(o);
        return f.end();
    }

    /** 이 사람에게 보이는 효과 목록 (자기 것 + 전체) */
    List<Flag> visible(Player p) {
        long now = System.currentTimeMillis();
        List<Flag> out = new ArrayList<>();
        String me = p.getUniqueId() + "|";
        for (var e : flags.entrySet())
            if ((e.getKey().startsWith(me) || e.getKey().startsWith("*|")) && e.getValue().end() > now && e.getValue().label() != null) out.add(e.getValue());
        return out;
    }

    void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Flag>> it = flags.entrySet().iterator();
        List<Runnable> ends = new ArrayList<>();
        while (it.hasNext()) {
            var e = it.next();
            if (e.getValue().end() <= now) {
                it.remove();
                if (e.getValue().onEnd() != null) ends.add(e.getValue().onEnd());
            }
        }
        for (Runnable r : ends) try { r.run(); } catch (Throwable t) { pl.getLogger().warning("효과 되돌리기 오류: " + t); }
        // 칸 봉인: 봉인된 칸을 들고 있으면 다른 칸으로
        if (!sealed.isEmpty()) for (Player p : Bukkit.getOnlinePlayers()) {
            Set<Integer> s = sealed.get(p.getUniqueId());
            if (s == null || !active(p, "seal")) continue;
            int cur = p.getInventory().getHeldItemSlot();
            if (s.contains(cur)) for (int i = 0; i < 9; i++) if (!s.contains(i)) { p.getInventory().setHeldItemSlot(i); break; }
        }
    }

    /** 서버가 꺼질 때 모든 효과를 되돌린다 */
    void shutdown() {
        for (Flag f : new ArrayList<>(flags.values())) if (f.onEnd() != null) try { f.onEnd().run(); } catch (Throwable ignored) { }
        flags.clear();
    }

    /** 사망하면 이 사람에게 걸린 시간제 효과를 끝낸다 (되돌리기 포함) */
    void clear(Player p) {
        String me = p.getUniqueId() + "|";
        List<Runnable> ends = new ArrayList<>();
        flags.entrySet().removeIf(e -> {
            if (!e.getKey().startsWith(me)) return false;
            if (e.getValue().onEnd() != null) ends.add(e.getValue().onEnd());
            return true;
        });
        for (Runnable r : ends) try { r.run(); } catch (Throwable ignored) { }
        pl.net.effects(p);
    }

    // ── 효과별 규칙 ─────────────────────────────────────────
    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent e) {
        Set<Integer> s = sealed.get(e.getPlayer().getUniqueId());
        if (s != null && active(e.getPlayer(), "seal") && s.contains(e.getNewSlot())) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar(net.kyori.adventure.text.Component.text("봉인된 칸입니다", HPlugin.WARN));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (active(e.getPlayer(), "pick_seized")) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Material m = e.getItem().getItemStack().getType();
        if ((m == Material.DIAMOND || m == Material.DIAMOND_BLOCK) && active(p, "allergy")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (active(null, "strike")) { e.setCancelled(true); p.sendActionBar(net.kyori.adventure.text.Component.text("파업 중입니다. 블록을 캘 수 없습니다", HPlugin.WARN)); return; }
        Block b = e.getBlock();
        if (active(p, "revive_stone") && !pl.base.inBase(b.getLocation())) {
            BlockData data = b.getBlockData().clone();
            Bukkit.getScheduler().runTaskLater(pl, () -> { if (b.getType().isAir()) b.setBlockData(data); }, 40L);
        }
        if (active(p, "bugs") && (b.getType() == Material.STONE || b.getType() == Material.DEEPSLATE || b.getType() == Material.TUFF)) {
            b.getWorld().spawnEntity(b.getLocation().toCenterLocation(), EntityType.SILVERFISH, org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (active(null, "strike")) { e.setCancelled(true); e.getPlayer().sendActionBar(net.kyori.adventure.text.Component.text("파업 중입니다. 블록을 놓을 수 없습니다", HPlugin.WARN)); }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (active(p, "invuln")) { e.setCancelled(true); return; }
        if (active(p, "vulnerable")) e.setDamage(e.getDamage() * 1.5);
    }

    static boolean same(ItemStack a, ItemStack b) { return a == null ? b == null : a.isSimilar(b); }
}
