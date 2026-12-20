package com.harune.dia;

import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.MemoryNPCDataStore;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.npc.NPCRegistry;
import net.citizensnpcs.trait.SkinTrait;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Bat;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 괴롭히기 이벤트 (기획 10장). 개인 21종(200개·2,000개) · 단체 19종(1,000개).
 * 직전에 나온 이벤트는 바로 다시 나오지 않는다. 지형을 바꾸는 이벤트는 대상이 거점 안이면 다시 뽑는다.
 * 같은 시간제 이벤트가 또 걸리면 남은 시간에 이어 붙인다.
 */
final class Harass implements Listener {
    record Ev(String id, String label, boolean terrain, Consumer<Player> run) { }

    private final HPlugin pl;
    private final Random rnd = new Random();
    final Map<String, Ev> personal = new LinkedHashMap<>();
    final Map<String, Ev> group = new LinkedHashMap<>();
    private String lastPersonal = "", lastGroup = "";

    private final Set<UUID> spawned = new HashSet<>();                  // 이벤트가 세운 엔티티 (끝나면 치움)
    private final Map<UUID, ItemStack> stolen = new HashMap<>();        // 도둑 엔더맨 → 훔친 아이템
    private final Map<UUID, List<ItemStack>> seized = new HashMap<>();  // 곡괭이 압수
    private final Map<Location, BlockData> changed = new HashMap<>();   // 빙판·거미줄로 바꾼 블록 원래 모습
    private final Map<Location, Long> iceAt = new HashMap<>();
    private final Map<UUID, List<Location>> fakes = new HashMap<>();    // 가짜 다이아로 보여 준 자리
    private NPCRegistry npcs;
    private final NamespacedKey HEAVY, FROZEN, FROZEN_J;
    private BukkitTask iceTask;

    Harass(HPlugin pl) {
        this.pl = pl;
        HEAVY = new NamespacedKey(pl, "heavy");
        FROZEN = new NamespacedKey(pl, "frozen");
        FROZEN_J = new NamespacedKey(pl, "frozen_jump");
        // 개인 21종
        p("thief", "엔더맨 도둑", false, this::thief);
        p("rocket", "로켓 발사", false, this::rocket);
        p("shuffle", "짐 폭탄", false, this::shuffle);
        p("seal", "칸 봉인", false, this::seal);
        p("reverse", "거꾸로 조작", false, this::reverse);
        p("chicken", "닭 폭탄 비", true, this::chickens);
        p("sinkhole", "싱크홀", true, this::sinkhole);
        p("airstrike", "공습 경보", true, this::airstrike);
        p("cursed", "저주받은 곡괭이", false, this::cursed);
        p("fakedia", "가짜 다이아", false, this::fakeDiamonds);
        p("doppel", "도플갱어", false, this::doppel);
        p("anvil", "모루 낙하", false, this::anvil);
        p("seize", "곡괭이 압수", false, this::seize);
        p("revive", "되살아나는 돌", false, x -> timed(x, "revive_stone", "되살아나는 돌", "revive", 20));
        p("allergy", "다이아 알레르기", false, x -> timed(x, "allergy", "다이아 알레르기", "allergy", 20));
        p("fans", "주민 팬클럽", false, this::fans);
        p("torch", "횃불 도둑", false, this::torchThief);
        p("bugs", "벌레 굴", false, x -> timed(x, "bugs", "벌레 굴", "bugs", 20));
        p("creeper", "가짜 크리퍼", false, this::fakeCreeper);
        p("cavein", "천장 붕괴", true, this::caveIn);
        p("tied", "2인3각", false, this::tied);
        // 단체 19종 (각 사람에게 한 번씩 실행. 전체에 한 번만 하는 것은 groupOnce)
        g("blackout", "단체 정전", x -> { potion(x, PotionEffectType.BLINDNESS, 15, 0); potion(x, PotionEffectType.DARKNESS, 15, 0); pl.net.fx(x, "blackout", 15000); });
        g("heavy", "무거운 발", x -> attr(x, Attribute.JUMP_STRENGTH, HEAVY, "heavy", "무거운 발", 20));
        g("strike", "파업 선언", null);
        g("hunger", "꼬르륵", x -> { x.setFoodLevel(x.getFoodLevel() / 2); x.setSaturation(0); });
        g("swap", "자리 섞기", null);
        g("monsters", "몬스터 택배", this::monsterDelivery);
        g("vulnerable", "취약 시간", x -> pl.fx.set(x, "vulnerable", "취약 시간", "vulnerable", 15000, null));
        g("gravity", "중력 이상", x -> potion(x, PotionEffectType.SLOWNESS, 15, 3));
        g("slippery", "미끄러운 손", this::slip);
        g("deliver_broken", "납품함 고장", null);
        g("shop_closed", "교환소 휴업", null);
        g("bats", "박쥐 떼", this::bats);
        g("ice", "빙판길", null);
        g("hotbar", "핫바 돌려막기", null);
        g("cobweb", "거미줄 비", this::cobwebs);
        g("nausea", "멀미", x -> potion(x, PotionEffectType.NAUSEA, 10, 0));
        g("xptax", "경험치 세금", x -> x.setLevel(x.getLevel() / 2));
        // [기능:12/21 수정사항] 서열 뒤집기는 하루네 요청으로 뺌
        g("freeze", "얼음", this::freeze);
        loadReturns();
    }

    private void p(String id, String label, boolean terrain, Consumer<Player> r) { personal.put(id, new Ev(id, label, terrain, r)); }
    private void g(String id, String label, Consumer<Player> r) { group.put(id, new Ev(id, label, false, r)); }

    // ── 뽑기·실행 ───────────────────────────────────────────
    List<Player> targets() {
        List<Player> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers())
            if (pl.participant(p) && !p.isDead() && (p.getGameMode() == org.bukkit.GameMode.SURVIVAL || p.getGameMode() == org.bukkit.GameMode.ADVENTURE)) out.add(p);
        return out;
    }

    /** 개인 이벤트 하나를 뽑아 실행. 돌려주는 값 = 실행한 이벤트 */
    Ev personal(Player p, String force) {
        Ev ev = force != null ? personal.get(force) : null;
        for (int tries = 0; ev == null && tries < 40; tries++) {
            List<Ev> pool = new ArrayList<>(personal.values());
            Ev c = pool.get(rnd.nextInt(pool.size()));
            if (c.id().equals(lastPersonal)) continue;
            if (c.terrain() && pl.base.inBase(p.getLocation())) continue;
            if (c.id().equals("tied") && nearestMate(p) == null) continue;
            if (c.id().equals("thief") && firstItem(p) < 0) continue;
            if (c.id().equals("seize") && !hasPickaxe(p)) continue;
            ev = c;
        }
        if (ev == null) ev = personal.get("shuffle");
        lastPersonal = ev.id();
        if (pl.base.inBase(p.getLocation())) { hold(p, ev.id()); return ev; }   // [기능:12/21 수정사항] 거점 안에서는 미룸
        try { ev.run().accept(p); } catch (Throwable t) { pl.getLogger().warning("이벤트 오류 " + ev.id() + ": " + t); t.printStackTrace(); }
        return ev;
    }

    Ev group(String force) {
        Ev ev = force != null ? group.get(force) : null;
        for (int tries = 0; ev == null && tries < 40; tries++) {
            List<Ev> pool = new ArrayList<>(group.values());
            Ev c = pool.get(rnd.nextInt(pool.size()));
            if (!c.id().equals(lastGroup)) ev = c;
        }
        lastGroup = ev.id();
        List<Player> all = targets();
        // [기능:12/21 수정사항] 거점 안 사람은 빼고, 사람마다 걸리는 것은 거점 밖으로 나갈 때 걸림
        List<Player> inside = new ArrayList<>();
        for (Player p : all) if (pl.base.inBase(p.getLocation())) inside.add(p);
        all.removeAll(inside);
        if (ev.run() != null) for (Player p : inside) hold(p, "g:" + ev.id());
        try {
            switch (ev.id()) {
                case "strike" -> pl.fx.set(null, "strike", "파업 선언", "strike", 15000, null);
                case "deliver_broken" -> pl.fx.set(null, "deliver_broken", "납품함 고장", "deliver_broken", 60000, null);
                case "shop_closed" -> {
                    pl.fx.set(null, "shop_closed", "교환소 휴업", "shop_closed", 60000, null);
                    for (Player o : Bukkit.getOnlinePlayers()) {
                        var h = o.getOpenInventory().getTopInventory().getHolder();
                        if (h instanceof Shop.Holder || h instanceof Ench.Station) o.closeInventory();
                    }
                }
                case "swap" -> swapPlaces(all);
                case "ice" -> ice();
                case "hotbar" -> hotbarSwap(all);
                case "flip" -> {
                    pl.ranks.flipUntil = Math.max(System.currentTimeMillis(), pl.ranks.flipUntil) + 60000;
                    pl.fx.set(null, "flip", "서열 뒤집기", "flip", 60000, () -> pl.ranks.refresh(false));
                    pl.ranks.refresh(false);
                }
                default -> { for (Player p : all) try { ev.run().accept(p); } catch (Throwable t) { pl.getLogger().warning("이벤트 오류 " + ev.id() + " " + p.getName() + ": " + t); } }
            }
        } catch (Throwable t) { pl.getLogger().warning("이벤트 오류 " + ev.id() + ": " + t); t.printStackTrace(); }
        return ev;
    }

    // [기능:12/21 수정사항 시작] 거점 안에서 걸린 괴롭히기는 미뤘다가 밖으로 나가면 하나씩 발동
    final Map<java.util.UUID, java.util.ArrayDeque<String>> held = new java.util.HashMap<>();

    private void hold(Player p, String key) {
        held.computeIfAbsent(p.getUniqueId(), k -> new java.util.ArrayDeque<>()).add(key);
        Ev ev = key.startsWith("g:") ? group.get(key.substring(2)) : personal.get(key);
        pl.net.toast(p, "거점 안이라 괴롭히기 「" + (ev == null ? key : ev.label()) + "」가 미뤄졌습니다. 거점을 나가면 걸립니다.", false);
    }

    /** 1.5초마다: 거점 밖으로 나온 사람에게 미뤄 둔 것을 하나씩 */
    void releaseHeld() {
        if (held.isEmpty() || !pl.game.running()) return;
        for (var it = held.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (en.getValue().isEmpty()) { it.remove(); continue; }
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || p.isDead() || pl.base.inBase(p.getLocation())) continue;
            String key = en.getValue().poll();
            boolean g = key.startsWith("g:");
            Ev ev = g ? group.get(key.substring(2)) : personal.get(key);
            if (ev == null || ev.run() == null) continue;
            try { ev.run().accept(p); } catch (Throwable t) { pl.getLogger().warning("이벤트 오류 " + ev.id() + ": " + t); }
            pl.net.toast(p, "미뤄진 괴롭히기 발동 · " + ev.label(), false);
        }
    }
    // [기능:12/21 수정사항 끝]

    // ── 공통 도우미 ─────────────────────────────────────────
    private void timed(Player p, String flag, String label, String icon, int sec) {
        pl.fx.set(p, flag, label, icon, sec * 1000L, () -> { if (p.isOnline()) pl.net.effects(p); });
    }

    /** 물약 효과. 이미 있으면 남은 시간에 이어 붙인다 */
    private void potion(Player p, PotionEffectType t, int sec, int amp) {
        PotionEffect cur = p.getPotionEffect(t);
        int ticks = sec * 20 + (cur != null && cur.getAmplifier() == amp ? cur.getDuration() : 0);
        p.addPotionEffect(new PotionEffect(t, ticks, amp, false, true, false));   // 아이콘 끔: 모드 효과 목록에 이미 나옴
    }

    private void attr(Player p, Attribute a, NamespacedKey key, String flag, String label, int sec) {
        AttributeInstance ai = p.getAttribute(a);
        if (ai != null && ai.getModifier(key) == null)
            ai.addModifier(new AttributeModifier(key, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
        pl.fx.set(p, flag, label, flag, sec * 1000L, () -> { Player now = Bukkit.getPlayer(p.getUniqueId()); if (now == null) return; AttributeInstance x = now.getAttribute(a); if (x != null) x.removeModifier(key); });
    }

    private void title(Player p, String big, String small) {
        p.showTitle(Title.title(Component.text(big, HPlugin.WARN), Component.text(small, NamedTextColor.WHITE),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ofMillis(200))));
    }

    private void later(long ticks, Runnable r) { Bukkit.getScheduler().runTaskLater(pl, r, ticks); }

    private Player nearestMate(Player p) {
        Player best = null;
        double bd = Double.MAX_VALUE;
        for (Player o : targets()) {
            if (o == p || o.getWorld() != p.getWorld()) continue;
            double d = o.getLocation().distanceSquared(p.getLocation());
            if (d < bd) { bd = d; best = o; }
        }
        return best;
    }

    /** 주변 빈 자리 (발 아래가 단단하거나 공중이어도 됨) */
    private Location around(Location c, double rMin, double rMax, boolean needGround) {
        World w = c.getWorld();
        for (int i = 0; i < 20; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = rMin + rnd.nextDouble() * (rMax - rMin);
            Location l = c.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            for (int dy = 0; dy <= 3; dy++) for (int sign : new int[]{1, -1}) {
                Location t = l.clone().add(0, dy * sign, 0);
                Block b = t.getBlock();
                if (b.isPassable() && b.getRelative(0, 1, 0).isPassable() && (!needGround || b.getRelative(0, -1, 0).getType().isSolid()))
                    return b.getLocation().add(0.5, 0, 0.5);
            }
        }
        return c.clone();
    }

    private int firstItem(Player p) {
        PlayerInventory inv = p.getInventory();
        if (!inv.getItemInMainHand().getType().isAir()) return inv.getHeldItemSlot();
        for (int i = 0; i < 9; i++) if (inv.getItem(i) != null && !inv.getItem(i).getType().isAir()) return i;
        return -1;
    }

    private boolean hasPickaxe(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if (Ench.pickaxe(it)) return true;
        return false;
    }

    private <T extends Entity> T track(T e) {
        spawned.add(e.getUniqueId());
        if (!(e instanceof Enderman)) e.setPersistent(false);   // [기능:오류 시험 고침] 멀어져 못 치운 닭·박쥐·주민이 영영 남지 않게
        return e;
    }

    private void removeLater(Entity e, long ticks) {
        later(ticks, () -> { if (e.isValid()) e.remove(); spawned.remove(e.getUniqueId()); });
    }

    // ── 개인 이벤트 ─────────────────────────────────────────
    private void thief(Player p) {
        int slot = firstItem(p);
        if (slot < 0) { pl.tell(p, "엔더맨이 훔칠 게 없어 그냥 돌아갔습니다."); return; }
        ItemStack it = p.getInventory().getItem(slot);
        p.getInventory().setItem(slot, null);
        Location at = around(p.getLocation(), 2, 4, true);
        Enderman e = track(p.getWorld().spawn(at, Enderman.class, CreatureSpawnEvent.SpawnReason.CUSTOM, x -> {
            x.customName(Component.text("도둑 엔더맨", HPlugin.WARN));
            x.setCustomNameVisible(true);
            x.setGlowing(true);
            x.setRemoveWhenFarAway(false);
        }));
        stolen.put(e.getUniqueId(), it);
        AttributeInstance sp = e.getAttribute(Attribute.MOVEMENT_SPEED);
        if (sp != null) sp.setBaseValue(0.38);
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_SCREAM, 1f, 1.2f);
        pl.tell(p, "엔더맨이 아이템을 훔쳐 갔습니다! 60초 안에 잡으면 돌려받습니다.");
        // 플레이어에게서 멀어지게 계속 달아난다
        BukkitTask run = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (!e.isValid() || !p.isOnline() || p.getWorld() != e.getWorld()) return;
            Vector away = e.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
            if (away.lengthSquared() < 0.01) away = new Vector(1, 0, 0);
            Location to = e.getLocation().add(away.normalize().multiply(6));
            e.getPathfinder().moveTo(to, 1.4);
        }, 10L, 20L);
        later(20L * 60, () -> {
            run.cancel();
            ItemStack left = stolen.remove(e.getUniqueId());
            if (left != null && !e.isValid()) {   // [기능:오류 시험 고침] 엔더맨이 멀리(안 불러온 곳) 있으면 주인에게 직접
                if (p.isOnline()) { Base.give(p, left); pl.tell(p, "엔더맨이 사라졌습니다. 훔친 아이템을 돌려받았습니다."); }
                else { pending.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>()).add(left); saveReturns(); }
            } else if (left != null) {
                e.getWorld().dropItemNaturally(e.getLocation(), left);
                e.getWorld().spawnParticle(Particle.PORTAL, e.getLocation().add(0, 1, 0), 40, 0.3, 1, 0.3, 0.5);
                if (p.isOnline()) pl.tell(p, "엔더맨이 사라졌습니다. 사라진 자리에 아이템이 떨어졌습니다.");
            }
            if (e.isValid()) e.remove();
            spawned.remove(e.getUniqueId());
        });
    }

    @EventHandler
    public void onThiefDeath(EntityDeathEvent e) {
        ItemStack it = stolen.remove(e.getEntity().getUniqueId());
        if (it == null) return;
        e.getDrops().clear();
        e.getDrops().add(it);
        e.setDroppedExp(0);
        Player k = e.getEntity().getKiller();
        if (k != null) pl.allNotice(pl.nick(k) + "님이 도둑 엔더맨을 잡았습니다.");
    }

    @EventHandler
    public void onTarget(EntityTargetEvent e) {
        if (stolen.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    private void rocket(Player p) {
        Location l = p.getLocation();
        if (l.getWorld().getEnvironment() == World.Environment.NORMAL) {
            Block top = l.getWorld().getHighestBlockAt(l);
            if (top.getY() > l.getY() + 1) {
                p.teleport(top.getLocation().add(0.5, 1, 0.5).setDirection(l.getDirection()));
                pl.tell(p, "머리 위가 막혀 있어 지표면으로 옮긴 뒤 발사합니다.");
            }
        }
        title(p, "로켓 발사!", "물 양동이를 준비하세요");
        p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 0.8f);
        later(8, () -> {
            if (!p.isOnline() || p.isDead()) return;
            p.setVelocity(new Vector(0, 3.2, 0));
            for (int i = 0; i < 12; i++) later(i * 2L, () -> p.getWorld().spawnParticle(Particle.FIREWORK, p.getLocation(), 8, 0.2, 0.2, 0.2, 0.05));
        });
    }

    private void shuffle(Player p) {
        PlayerInventory inv = p.getInventory();
        List<ItemStack> items = new ArrayList<>(Arrays.asList(inv.getStorageContents()));
        Collections.shuffle(items, rnd);
        inv.setStorageContents(items.toArray(new ItemStack[0]));
        p.playSound(p.getLocation(), Sound.ITEM_BUNDLE_DROP_CONTENTS, 1f, 0.9f);
        pl.tell(p, "인벤토리가 뒤섞였습니다!");
    }

    private void seal(Player p) {
        Set<Integer> s = pl.fx.sealed.get(p.getUniqueId());
        if (s == null || !pl.fx.active(p, "seal")) {
            List<Integer> slots = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8));
            Collections.shuffle(slots, rnd);
            s = new HashSet<>(slots.subList(0, 3));
            pl.fx.sealed.put(p.getUniqueId(), s);
        }
        pl.fx.set(p, "seal", "칸 봉인", "seal", 30000, () -> pl.fx.sealed.remove(p.getUniqueId()));
        pl.net.sealed(p, s);
        List<Integer> shown = new ArrayList<>(s);
        Collections.sort(shown);
        pl.tell(p, "핫바 " + shown.stream().map(i -> String.valueOf(i + 1)).reduce((a, b) -> a + ", " + b).orElse("") + "번 칸이 30초 동안 봉인됩니다.");
    }

    private void reverse(Player p) {
        long end = pl.fx.set(p, "reverse", "거꾸로 조작", "reverse", 10000, () -> { if (p.isOnline()) pl.net.fx(p, "reverse", 0); });
        pl.net.fx(p, "reverse", end - System.currentTimeMillis());
    }

    private void chickens(Player p) {
        List<Chicken> all = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Location at = around(p.getLocation(), 1.5, 5, false).add(0, 4 + rnd.nextInt(3), 0);
            if (!at.getBlock().isPassable()) at = p.getLocation().add(rnd.nextDouble() * 2 - 1, 2, rnd.nextDouble() * 2 - 1);
            final boolean bomb = i < 3;
            Chicken c = track(p.getWorld().spawn(at, Chicken.class, CreatureSpawnEvent.SpawnReason.CUSTOM, x -> {
                if (bomb) { x.setGlowing(true); x.customName(Component.text("폭탄", HPlugin.WARN)); x.setCustomNameVisible(true); }
            }));
            all.add(c);
        }
        p.playSound(p.getLocation(), Sound.ENTITY_CHICKEN_AMBIENT, 1f, 0.7f);
        later(100, () -> {
            for (int i = 0; i < 3; i++) {
                Chicken c = all.get(i);
                if (!c.isValid()) continue;
                Location at = c.getLocation();
                c.remove();
                if (!pl.base.inBase(at)) at.getWorld().createExplosion(at, 1.8f, false, true);
                else at.getWorld().spawnParticle(Particle.EXPLOSION, at, 1);
            }
        });
        for (int i = 3; i < all.size(); i++) removeLater(all.get(i), 20L * 20);
    }

    private void sinkhole(Player p) {
        for (int i = 0; i < 3; i++) {
            final int n = 3 - i;
            later(i * 20L, () -> { if (p.isOnline()) { title(p, "싱크홀 " + n, "발밑이 꺼집니다"); p.playSound(p.getLocation(), Sound.BLOCK_GRAVEL_BREAK, 1f, 0.6f); } });
        }
        later(60, () -> {
            if (!p.isOnline() || p.isDead()) return;
            Block feet = p.getLocation().getBlock();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 1; dy <= 5; dy++) {
                Block b = feet.getRelative(dx, -dy, dz);
                if (b.getType() == Material.BEDROCK || pl.base.inBase(b.getLocation()) || b.getState() instanceof org.bukkit.block.Container) continue;   // [기능:오류 시험 고침] 상자는 남김
                b.setType(Material.AIR);
            }
            p.getWorld().spawnParticle(Particle.BLOCK, p.getLocation(), 60, 1, 0.5, 1, Material.DIRT.createBlockData());
            p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 0.6f);
        });
    }

    private void airstrike(Player p) {
        title(p, "공습 경보", "주변을 조심하세요");
        for (int i = 0; i < 4; i++) later(i * 8L, () -> p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.5f));
        for (int i = 0; i < 7; i++) {
            later(30 + i * 10L, () -> {
                if (!p.isOnline()) return;
                Location at = around(p.getLocation(), 3, 7, false);
                if (pl.base.inBase(at)) { at.getWorld().spawnParticle(Particle.EXPLOSION, at, 1); return; }
                at.getWorld().createExplosion(at, 2.2f, false, true);
            });
        }
    }

    private void cursed(Player p) { potion(p, PotionEffectType.MINING_FATIGUE, 20, 1); }

    private void fakeDiamonds(Player p) {
        pl.fx.set(p, "fakedia", "가짜 다이아", "fakedia", 30000, () -> clearFakes(p));
        BukkitTask[] t = new BukkitTask[1];
        t[0] = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (!p.isOnline() || !pl.fx.active(p, "fakedia")) { t[0].cancel(); return; }
            clearFakes(p);
            List<Location> list = new ArrayList<>();
            Block c = p.getLocation().getBlock();
            for (int i = 0; i < 400 && list.size() < 24; i++) {
                Block b = c.getRelative(rnd.nextInt(13) - 6, rnd.nextInt(9) - 4, rnd.nextInt(13) - 6);
                Material m = b.getType();
                if (m != Material.STONE && m != Material.DEEPSLATE && m != Material.TUFF) continue;
                boolean open = false;
                for (var f : new org.bukkit.block.BlockFace[]{org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.DOWN, org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST})
                    if (b.getRelative(f).isPassable()) { open = true; break; }
                if (!open) continue;
                p.sendBlockChange(b.getLocation(), (m == Material.STONE ? Material.DIAMOND_ORE : Material.DEEPSLATE_DIAMOND_ORE).createBlockData());
                list.add(b.getLocation());
            }
            fakes.put(p.getUniqueId(), list);
        }, 0L, 60L);
    }

    private void clearFakes(Player p) {
        List<Location> list = fakes.remove(p.getUniqueId());
        if (list == null || !p.isOnline()) return;
        for (Location l : list) p.sendBlockChange(l, l.getBlock().getBlockData());
    }

    private void doppel(Player p) {
        if (Bukkit.getPluginManager().getPlugin("Citizens") == null) { pl.getLogger().warning("Citizens 가 없어 도플갱어 대신 짐 폭탄"); shuffle(p); return; }
        if (npcs == null) npcs = CitizensAPI.createAnonymousNPCRegistry(new MemoryNPCDataStore());
        List<NPC> list = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            NPC n = npcs.createNPC(EntityType.PLAYER, pl.nick(p));
            n.getOrAddTrait(SkinTrait.class).setSkinName(p.getName(), true);
            n.setProtected(true);
            n.spawn(around(p.getLocation(), 2, 4, true));
            list.add(n);
        }
        p.playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1f, 1f);
        BukkitTask t = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            for (NPC n : list) if (n.isSpawned() && p.isOnline() && n.getEntity().getWorld() == p.getWorld())
                n.getNavigator().setTarget(around(p.getLocation(), 1.5, 3.5, true));
        }, 10L, 30L);
        later(20L * 20, () -> { t.cancel(); for (NPC n : list) { n.destroy(); } });
    }

    private void anvil(Player p) {
        title(p, "머리 위 조심!", "2초 뒤 모루가 떨어집니다");
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_PLACE, 1f, 1.6f);
        later(40, () -> {
            if (!p.isOnline() || p.isDead()) return;
            Location l = p.getLocation().add(0, 2, 0);
            int h = 2;
            while (h < 10 && l.clone().add(0, 1, 0).getBlock().isPassable()) { l.add(0, 1, 0); h++; }
            FallingBlock fb = track(p.getWorld().spawn(l.getBlock().getLocation().add(0.5, 0, 0.5), FallingBlock.class, x -> {
                x.setBlockData(Material.ANVIL.createBlockData());
                x.setHurtEntities(true);
                x.setDamagePerBlock(2f);
                x.setMaxDamage(40);
                x.setDropItem(false);
                x.addScoreboardTag("harune_fall");
            }));
            removeLater(fb, 200);
        });
    }

    @EventHandler
    public void onLand(EntityChangeBlockEvent e) {
        if (stolen.containsKey(e.getEntity().getUniqueId())) { e.setCancelled(true); return; }   // [기능:오류 시험 고침] 도둑 엔더맨이 블록을 집거나 내려놓지 못하게
        if (e.getEntity() instanceof FallingBlock fb && fb.getScoreboardTags().contains("harune_fall")) {
            e.setCancelled(true);
            fb.getWorld().playSound(fb.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1f);
            fb.remove();
        }
    }

    private void seize(Player p) {
        if (seized.containsKey(p.getUniqueId()) && pl.fx.active(p, "pick_seized")) {
            pl.fx.set(p, "pick_seized", "곡괭이 압수", "seize", 20000, null);
            return;
        }
        PlayerInventory inv = p.getInventory();
        List<ItemStack> taken = new ArrayList<>();
        int hand = inv.getHeldItemSlot();
        boolean handHad = Ench.pickaxe(inv.getItemInMainHand());
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (Ench.pickaxe(it) && !"seized_wood".equals(Shop.tag(it))) { taken.add(it); inv.setItem(i, null); }
        }
        seized.put(p.getUniqueId(), taken);
        ItemStack wood = Shop.tagged(Material.WOODEN_PICKAXE, 1, "seized_wood", "압수 대용 나무 곡괭이", "20초 뒤 원래 곡괭이로 돌아옵니다");
        if (handHad || inv.getItemInMainHand().getType().isAir()) inv.setItem(hand, wood); else Base.give(p, wood);
        p.playSound(p.getLocation(), Sound.BLOCK_WOOD_BREAK, 1f, 0.7f);
        pl.tell(p, "곡괭이를 압수당했습니다. 20초 뒤 돌려받습니다.");
        pl.fx.set(p, "pick_seized", "곡괭이 압수", "seize", 20000, () -> returnSeized(p.getUniqueId()));
    }

    private void returnSeized(UUID id) {
        List<ItemStack> list = seized.remove(id);
        if (list == null) return;
        Player p = Bukkit.getPlayer(id);
        if (p == null) { pending.computeIfAbsent(id, k -> new ArrayList<>()).addAll(list); saveReturns(); return; }
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if ("seized_wood".equals(Shop.tag(inv.getItem(i)))) inv.setItem(i, null);
        if (p.isDead()) { pending.computeIfAbsent(id, k -> new ArrayList<>()).addAll(list); saveReturns(); return; }
        for (ItemStack it : list) Base.give(p, it);
        pl.tell(p, "압수했던 곡괭이를 돌려받았습니다.");
    }

    /** 곡괭이 압수 도중 사망·퇴장하면 다음 접속·부활 때 돌려준다 */
    private final Map<UUID, List<ItemStack>> pending = new HashMap<>();

    private File returnsFile() { return new File(pl.getDataFolder(), "returns.yml"); }

    private void loadReturns() {
        if (!returnsFile().isFile()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(returnsFile());
        for (String k : y.getKeys(false)) {
            List<ItemStack> l = new ArrayList<>();
            for (Object o : y.getList(k, List.of())) if (o instanceof ItemStack it) l.add(it);
            try { pending.put(UUID.fromString(k), l); } catch (IllegalArgumentException ignored) { }
        }
    }

    private void saveReturns() {
        YamlConfiguration y = new YamlConfiguration();
        for (var e : pending.entrySet()) y.set(e.getKey().toString(), e.getValue());
        try { y.save(returnsFile()); } catch (IOException ex) { pl.getLogger().warning("돌려줄 곡괭이 저장 실패: " + ex.getMessage()); }
    }

    /** 부활 때 돌려줄 것 (파일에 저장: 죽은 채 서버가 꺼져도 남음) */
    void hold(UUID id, List<ItemStack> l) { pending.computeIfAbsent(id, k -> new ArrayList<>()).addAll(l); saveReturns(); }   // [기능:오류 시험 고침]

    void givePending(Player p) {
        List<ItemStack> l = pending.remove(p.getUniqueId());
        if (l == null) return;
        saveReturns();
        for (ItemStack it : l) Base.give(p, it);
        pl.tell(p, "압수했던 곡괭이를 돌려받았습니다.");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) { later(40, () -> { if (e.getPlayer().isOnline() && !e.getPlayer().isDead()) givePending(e.getPlayer()); }); }

    private void fans(Player p) {
        List<Villager> list = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Villager v = track(p.getWorld().spawn(p.getLocation(), Villager.class, CreatureSpawnEvent.SpawnReason.CUSTOM, x -> {
                x.customName(Component.text("팬", NamedTextColor.LIGHT_PURPLE));
                x.setCustomNameVisible(true);
                x.setInvulnerable(true);
                x.setAI(false);
                x.setCollidable(true);
                x.setPersistent(false);
            }));
            list.add(v);
        }
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_CELEBRATE, 1f, 1f);
        int[] t = {0};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            t[0]++;
            if (!p.isOnline() || p.isDead()) return;
            Location eye = p.getLocation();
            Vector f = eye.getDirection().setY(0);
            if (f.lengthSquared() < 0.01) f = new Vector(0, 0, 1);
            f.normalize();
            Vector side = new Vector(-f.getZ(), 0, f.getX());
            double[] off = {-1.5, -0.5, 0.5, 1.5};
            for (int i = 0; i < list.size(); i++) {
                Villager v = list.get(i);
                if (!v.isValid()) continue;
                Location to = eye.clone().add(f.clone().multiply(1.4)).add(side.clone().multiply(off[i] * 0.7));
                if (!to.getBlock().isPassable()) to = eye.clone().add(f.clone().multiply(0.8));
                to.setDirection(f.clone().multiply(-1));
                v.teleport(to);
                if (t[0] % 20 == 0) v.getWorld().spawnParticle(Particle.HEART, v.getLocation().add(0, 2.2, 0), 1);
            }
        }, 1L, 2L);
        later(20L * 20, () -> { task.cancel(); for (Villager v : list) { v.remove(); spawned.remove(v.getUniqueId()); } });
    }

    private void torchThief(Player p) {
        int removed = 0;
        Block c = p.getLocation().getBlock();
        for (int dx = -12; dx <= 12; dx++) for (int dy = -12; dy <= 12; dy++) for (int dz = -12; dz <= 12; dz++) {
            Block b = c.getRelative(dx, dy, dz);
            Material m = b.getType();
            if ((m == Material.TORCH || m == Material.WALL_TORCH || m == Material.SOUL_TORCH || m == Material.SOUL_WALL_TORCH)
                    && !pl.base.inBase(b.getLocation())) { b.setType(Material.AIR, false); removed++; }
        }
        int total = 0;
        for (ItemStack it : p.getInventory().getContents()) if (it != null && it.getType() == Material.TORCH) total += it.getAmount();
        int take = total / 2;
        if (take > 0) p.getInventory().removeItem(new ItemStack(Material.TORCH, take));   // [기능:오류 시험 고침] 0개면 오류
        p.playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 1f, 1f);
        pl.tell(p, "횃불 도둑이 다녀갔습니다. 주변 횃불 " + removed + "개, 가진 횃불 " + take + "개가 사라졌습니다.");
    }

    private void fakeCreeper(Player p) {
        pl.fx.set(p, "creeper", "가짜 크리퍼", "creeper", 10000, null);
        for (int i = 0; i < 5; i++) {
            later(i * 40L + rnd.nextInt(20), () -> {
                if (!p.isOnline()) return;
                Vector back = p.getLocation().getDirection().setY(0).normalize().multiply(-2 - rnd.nextDouble() * 2);
                Location at = p.getLocation().add(back).add(rnd.nextDouble() * 2 - 1, 0, rnd.nextDouble() * 2 - 1);
                p.playSound(at, Sound.ENTITY_CREEPER_PRIMED, 1f, 1f);
            });
        }
    }

    private void caveIn(Player p) {
        title(p, "천장 붕괴!", "3초 뒤 천장이 무너집니다");
        p.playSound(p.getLocation(), Sound.BLOCK_GRAVEL_HIT, 1f, 0.5f);
        later(60, () -> {
            if (!p.isOnline() || p.isDead()) return;
            Block head = p.getLocation().getBlock();
            int ceil = -1;
            for (int dy = 2; dy <= 7; dy++) if (head.getRelative(0, dy, 0).getType().isSolid()) { ceil = dy; break; }
            if (ceil > 0) {
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                    Block b = head.getRelative(dx, ceil, dz);
                    float h = b.getType().getHardness();
                    if (!b.getType().isSolid() || h < 0 || h >= 50 || pl.base.inBase(b.getLocation())) continue;
                    if (b.getState() instanceof org.bukkit.block.Container) continue;
                    b.setType(Material.GRAVEL);
                }
            } else {
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                    Location at = head.getLocation().add(dx + 0.5, 8, dz + 0.5);
                    if (!at.getBlock().isPassable()) continue;
                    p.getWorld().spawn(at, FallingBlock.class, x -> x.setBlockData(Material.GRAVEL.createBlockData()));
                }
            }
            p.playSound(p.getLocation(), Sound.BLOCK_GRAVEL_BREAK, 1f, 0.6f);
        });
    }

    private void tied(Player p) {
        Player mate = nearestMate(p);
        if (mate == null) { shuffle(p); return; }
        pl.fx.set(p, "tied", "2인3각 · " + pl.nick(mate), "tied", 30000, null);
        pl.fx.set(mate, "tied", "2인3각 · " + pl.nick(p), "tied", 30000, null);
        pl.tell(p, pl.nick(mate) + "님과 30초 동안 묶였습니다.");
        pl.tell(mate, pl.nick(p) + "님과 30초 동안 묶였습니다.");
        int[] t = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (++t[0] > 600 || !p.isOnline() || !mate.isOnline() || p.isDead() || mate.isDead() || p.getWorld() != mate.getWorld()) { task[0].cancel(); return; }
            Location a = p.getLocation(), b = mate.getLocation();
            double d = a.distance(b);
            if (t[0] % 4 == 0) {
                Vector step = b.toVector().subtract(a.toVector()).multiply(1.0 / 10);
                for (int i = 1; i < 10; i++) p.getWorld().spawnParticle(Particle.DUST, a.clone().add(0, 1, 0).add(step.clone().multiply(i)), 1,
                        new Particle.DustOptions(org.bukkit.Color.fromRGB(0xC8A060), 0.8f));
            }
            if (d > 30) { mate.teleport(a); return; }
            if (d > 8) {
                Vector pull = b.toVector().subtract(a.toVector()).normalize().multiply(Math.min(0.6, (d - 8) * 0.12));
                p.setVelocity(p.getVelocity().add(pull.clone().setY(Math.max(0, pull.getY()) + 0.02)));
                mate.setVelocity(mate.getVelocity().add(pull.clone().multiply(-1).setY(0.02)));
            }
        }, 1L, 1L);
    }

    // ── 단체 이벤트 ─────────────────────────────────────────
    private void monsterDelivery(Player p) {
        int n = 3 + rnd.nextInt(2);
        for (int i = 0; i < n; i++) {
            Location at = around(p.getLocation(), 3, 6, true);
            p.getWorld().spawnEntity(at, rnd.nextBoolean() ? EntityType.ZOMBIE : EntityType.SKELETON, CreatureSpawnEvent.SpawnReason.CUSTOM);
        }
    }

    private void slip(Player p) {
        ItemStack it = p.getInventory().getItemInMainHand();
        if (it.getType().isAir()) return;
        p.getInventory().setItemInMainHand(null);
        org.bukkit.entity.Item drop = p.getWorld().dropItem(p.getEyeLocation(), it);
        drop.setVelocity(p.getLocation().getDirection().multiply(0.35));
        drop.setPickupDelay(30);
    }

    private void bats(Player p) {
        for (int i = 0; i < 10; i++) {
            Bat b = track(p.getWorld().spawn(p.getLocation().add(rnd.nextDouble() * 2 - 1, 1.5, rnd.nextDouble() * 2 - 1), Bat.class, CreatureSpawnEvent.SpawnReason.CUSTOM));
            removeLater(b, 20L * 20);
        }
    }

    private void cobwebs(Player p) {
        List<Location> made = new ArrayList<>();
        for (int i = 0; i < 60 && made.size() < 8; i++) {
            Block b = p.getLocation().getBlock().getRelative(rnd.nextInt(7) - 3, rnd.nextInt(3), rnd.nextInt(7) - 3);
            if (!b.getType().isAir() || pl.base.inBase(b.getLocation())) continue;
            b.setType(Material.COBWEB, false);
            made.add(b.getLocation());
            changed.put(b.getLocation(), Material.AIR.createBlockData());
        }
        later(20L * 20, () -> {
            for (Location l : made) {
                if (l.getBlock().getType() == Material.COBWEB) l.getBlock().setType(Material.AIR, false);
                changed.remove(l);
            }
        });
    }

    private void freeze(Player p) {
        AttributeInstance sp = p.getAttribute(Attribute.MOVEMENT_SPEED), jp = p.getAttribute(Attribute.JUMP_STRENGTH);
        if (sp != null && sp.getModifier(FROZEN) == null) sp.addModifier(new AttributeModifier(FROZEN, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
        if (jp != null && jp.getModifier(FROZEN_J) == null) jp.addModifier(new AttributeModifier(FROZEN_J, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
        p.setFreezeTicks(Math.max(p.getFreezeTicks(), 150));
        p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));
        pl.fx.set(p, "freeze", "얼음", "freeze", 5000, () -> {
            Player now = Bukkit.getPlayer(p.getUniqueId());
            if (now == null) return;
            AttributeInstance a = now.getAttribute(Attribute.MOVEMENT_SPEED), b = now.getAttribute(Attribute.JUMP_STRENGTH);
            if (a != null) a.removeModifier(FROZEN);
            if (b != null) b.removeModifier(FROZEN_J);
        });
    }

    private void swapPlaces(List<Player> all) {
        if (all.size() < 2) return;
        for (int i = 0; i < 3; i++) {
            final int n = 3 - i;
            later(i * 20L, () -> { for (Player p : all) if (p.isOnline()) { title(p, "자리 섞기 " + n, "곧 다른 사람과 자리가 바뀝니다"); p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f); } });
        }
        later(60, () -> {
            List<Player> live = new ArrayList<>();
            for (Player p : all) if (p.isOnline() && !p.isDead()) live.add(p);
            if (live.size() < 2) return;
            List<Location> locs = new ArrayList<>();
            for (Player p : live) locs.add(p.getLocation());
            // 모두가 다른 사람 자리로 (한 칸씩 밀기 + 섞기)
            List<Integer> idx = new ArrayList<>();
            for (int i = 0; i < live.size(); i++) idx.add(i);
            Collections.shuffle(idx, rnd);
            for (int i = 0; i < idx.size(); i++) {
                Player p = live.get(idx.get(i));
                Location to = locs.get(idx.get((i + 1) % idx.size()));
                p.teleport(to);
                pl.fx.set(p, "invuln", null, null, 3000, null);
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            }
        });
    }

    private void hotbarSwap(List<Player> all) {
        List<Player> live = new ArrayList<>(all);
        if (live.size() < 2) return;
        Collections.shuffle(live, rnd);
        List<ItemStack> hands = new ArrayList<>();
        for (Player p : live) hands.add(p.getInventory().getItemInMainHand());
        for (int i = 0; i < live.size(); i++) {
            Player p = live.get(i);
            p.getInventory().setItemInMainHand(hands.get((i + 1) % hands.size()));
            p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1f, 1.2f);
        }
    }

    private void ice() {
        long end = pl.fx.set(null, "ice", "빙판길", "ice", 20000, this::revertIce);
        if (iceTask != null) return;
        iceTask = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            long now = System.currentTimeMillis();
            if (!pl.fx.active(null, "ice")) return;
            for (Player p : targets()) {
                Block under = p.getLocation().add(0, -0.2, 0).getBlock();
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    Block b = under.getRelative(dx, 0, dz);
                    Location l = b.getLocation();
                    if (changed.containsKey(l)) { iceAt.put(l, now); continue; }
                    if (!b.getType().isSolid() || !b.getType().isOccluding() || b.getState() instanceof org.bukkit.block.TileState || pl.base.inBase(l)) continue;
                    if (b.getType() == Material.BEDROCK || b.getType().name().contains("ORE") || b.getType() == Material.PACKED_ICE) continue;
                    changed.put(l, b.getBlockData().clone());
                    iceAt.put(l, now);
                    b.setType(Material.PACKED_ICE, false);
                }
            }
            // 지나간 자리는 2초 뒤 원래대로
            List<Location> back = new ArrayList<>();
            for (var e : iceAt.entrySet()) if (now - e.getValue() > 2000) back.add(e.getKey());
            for (Location l : back) restore(l);
        }, 2L, 4L);
    }

    private void restore(Location l) {
        BlockData d = changed.remove(l);
        iceAt.remove(l);
        if (d != null && l.getBlock().getType() == Material.PACKED_ICE) l.getBlock().setBlockData(d, false);
    }

    private void revertIce() {
        if (iceTask != null) { iceTask.cancel(); iceTask = null; }
        for (Location l : new ArrayList<>(iceAt.keySet())) restore(l);
    }

    void shutdown() {
        revertIce();
        for (var e : new ArrayList<>(changed.entrySet()))
            if (e.getKey().getBlock().getType() == Material.COBWEB) e.getKey().getBlock().setType(Material.AIR, false);
        changed.clear();
        for (Map.Entry<UUID, ItemStack> e : stolen.entrySet()) {
            Entity en = Bukkit.getEntity(e.getKey());
            if (en != null) en.getWorld().dropItemNaturally(en.getLocation(), e.getValue());
        }
        stolen.clear();
        for (UUID id : spawned) { Entity en = Bukkit.getEntity(id); if (en != null) en.remove(); }
        spawned.clear();
        for (UUID id : new ArrayList<>(seized.keySet())) returnSeized(id);
        for (UUID id : new ArrayList<>(fakes.keySet())) { Player p = Bukkit.getPlayer(id); if (p != null) clearFakes(p); }
        if (npcs != null) npcs.deregisterAll();
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (Attribute a : new Attribute[]{Attribute.JUMP_STRENGTH, Attribute.MOVEMENT_SPEED}) {
                AttributeInstance ai = p.getAttribute(a);
                if (ai == null) continue;
                ai.removeModifier(HEAVY); ai.removeModifier(FROZEN); ai.removeModifier(FROZEN_J);
            }
        }
    }

    // [기능:오류 시험 고침 시작] 접속할 때: 효과가 끝났는데 남아 있는 속도·점프 0 을 지운다 (나간 사이 끝난 경우)
    void cleanAttrs(Player p) {
        AttributeInstance sp = p.getAttribute(Attribute.MOVEMENT_SPEED), jp = p.getAttribute(Attribute.JUMP_STRENGTH);
        if (!pl.fx.active(p, "heavy") && jp != null) jp.removeModifier(HEAVY);
        if (!pl.fx.active(p, "freeze")) { if (sp != null) sp.removeModifier(FROZEN); if (jp != null) jp.removeModifier(FROZEN_J); }
    }
    // [기능:오류 시험 고침 끝]

    /** 사망하면 그 사람에게 걸린 압수 곡괭이는 부활 때 돌려준다 */
    void onDeath(Player p) { onDeath(p, null); }

    /** drops 가 있으면(즉사) 압수 곡괭이를 돌려주지 않고 떨어뜨린다 */
    void onDeath(Player p, List<ItemStack> drops) {
        if (drops != null && seized.containsKey(p.getUniqueId())) { drops.addAll(seized.remove(p.getUniqueId())); saveReturns(); }   // [기능:오류 시험 고침]
        if (seized.containsKey(p.getUniqueId())) {
            pending.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>()).addAll(seized.remove(p.getUniqueId()));
            saveReturns();
        }
        clearFakes(p);
    }

    /** 사망할 때 떨어지는 것에서 압수 대용 나무 곡괭이는 뺀다 */
    static boolean isSeizedWood(ItemStack it) { return "seized_wood".equals(Shop.tag(it)); }
}
