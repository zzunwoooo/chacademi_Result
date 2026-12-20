package com.harune.dia;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 접속·퇴장·사망·부활 */
final class Listeners implements Listener {

    // [기능:12/21 수정사항] 채팅에도 한글 닉네임
    @EventHandler(priority = EventPriority.HIGH)
    public void onChat(io.papermc.paper.event.player.AsyncChatEvent e) {
        e.renderer((src, dn, msg, viewer) -> Component.text("<", NamedTextColor.WHITE)
                .append(Component.text(pl.nick(src), NamedTextColor.WHITE))
                .append(Component.text("> ", NamedTextColor.WHITE)).append(msg));
    }
    private final HPlugin pl;
    private final Map<UUID, List<ItemStack>> bound = new HashMap<>();     // 귀속 곡괭이 (부활 때 돌려줌)

    Listeners(HPlugin pl) { this.pl = pl; }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        boolean first = pl.store.get(p.getUniqueId()) == null;
        Store.P rec = pl.store.get(p);
        if (first) { rec.dirty = true; pl.store.save(rec); pl.ranks.refresh(false); }
        e.joinMessage(Component.text(pl.nick(p) + "님이 접속했습니다.", NamedTextColor.YELLOW));
        if (!p.hasPlayedBefore() || !pl.game.started() && pl.game.phase != Game.Phase.END && !pl.base.inBase(p.getLocation()) && !p.hasPermission("harune.admin"))
            p.teleport(pl.base.spawn());
        pl.ranks.join(p);
        pl.game.push(p);
        // [기능:오류 시험 고침 시작] 나간 사이 끝난 효과 정리, 접속 3초 뒤부터 개인 후원 발동, 이름표 갱신
        pl.harass.cleanAttrs(p);
        pl.don.readyAt.put(p.getUniqueId(), System.currentTimeMillis() + 3000);
        pl.net.namesAll();
        // [기능:오류 시험 고침 끝]
        // 모드가 없으면 3초 뒤 명령어로 닉네임 안내 (모드가 있으면 인사 신호를 받을 때 창을 띄운다)
        Bukkit.getScheduler().runTaskLater(pl, () -> { if (p.isOnline() && !pl.net.hasMod(p)) pl.nicks.promptIfNeeded(p); }, 60L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        e.quitMessage(Component.text(pl.nick(p) + "님이 나갔습니다.", NamedTextColor.YELLOW));
        pl.shop.cancel(p, null);
        pl.net.forget(p.getUniqueId());
        Store.P r = pl.store.get(p);
        if (r.dirty) pl.store.save(r);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        boolean instant = pl.don.instant.remove(p.getUniqueId());
        pl.harass.onDeath(p, instant ? e.getDrops() : null);   // [기능:오류 시험 고침] 즉사면 압수 곡괭이도 떨어짐
        pl.fx.clear(p);
        pl.shop.cancel(p, null);
        e.getDrops().removeIf(Harass::isSeizedWood);
        for (int i = 0; i < p.getInventory().getSize(); i++) if (Harass.isSeizedWood(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
        if (instant) {
            e.setKeepInventory(false);
            e.setKeepLevel(false);
            e.deathMessage(Component.text(pl.nick(p) + "님이 즉사했습니다.", HPlugin.WARN));
            return;
        }
        // 인벤세이브권 1장
        for (ItemStack it : p.getInventory().getContents()) {
            if ("insurance".equals(Shop.tag(it))) {
                it.setAmount(it.getAmount() - 1);
                e.setKeepInventory(true);
                e.getDrops().clear();
                e.setKeepLevel(true);
                e.setDroppedExp(0);
                Bukkit.getScheduler().runTask(pl, () -> pl.tell(p, "인벤세이브권 1장을 써서 아이템과 경험치를 지켰습니다."));
                return;
            }
        }
        // 귀속 곡괭이는 떨어뜨리지 않고 부활 때 돌려준다
        List<ItemStack> keep = new ArrayList<>();
        e.getDrops().removeIf(it -> {
            if (Ench.pickaxe(it) && pl.ench.level(it, Ench.CE.BIND) > 0) { keep.add(it); return true; }
            return false;
        });
        if (!keep.isEmpty()) pl.harass.hold(p.getUniqueId(), keep);   // [기능:오류 시험 고침] 귀속 곡괭이도 파일에 저장
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        e.setRespawnLocation(pl.base.spawn());
        pl.don.readyAt.put(p.getUniqueId(), System.currentTimeMillis() + 3000);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (!p.isOnline()) return;
            List<ItemStack> l = bound.remove(p.getUniqueId());
            if (l != null) { for (ItemStack it : l) Base.give(p, it); pl.tell(p, "귀속 곡괭이가 돌아왔습니다."); }
            pl.harass.givePending(p);
        }, 2L);
    }
}
