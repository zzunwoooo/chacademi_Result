package com.harune.dia;

import bot.colla.donation.event.DonationEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** donation 플러그인(SOOP 별풍선)이 알려 주는 후원을 대기열에 세운다. 후원 받은 스트리머(그 플레이어)가 개인 이벤트 대상 */
final class DonationHook implements Listener {
    private final HPlugin pl;

    DonationHook(HPlugin pl) { this.pl = pl; }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDonation(DonationEvent e) {
        if (!pl.getConfig().getBoolean("donation.enabled", true)) return;
        e.setCancelled(true);                         // donation 플러그인의 기본 동작(콘솔 명령)은 막는다
        if (e.isTestDonation() && !pl.getConfig().getBoolean("donation.allow-test", true)) return;
        int count = e.getAmount();                    // 별풍선 개수 (100원 단위)
        Player target = e.getPlayer();
        if (!pl.don.enqueue(e.getNickname(), target.getUniqueId(), pl.nick(target), count, false))
            pl.getLogger().info("표에 없는 후원 개수라 넘김: " + count + "개 (" + e.getNickname() + " → " + pl.nick(target) + ")");
    }
}
