package com.harune.dia;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** 다이아 교환소 (기획 6장) · 귀환 스크롤 · 인벤세이브권 */
final class Shop implements Listener {
    static NamespacedKey KEY_ITEM;

    record Goods(String id, String cat, String name, String desc, Material icon, Supplier<List<ItemStack>> give) { }

    private final HPlugin pl;
    final List<Goods> goods = new ArrayList<>();
    private final Map<UUID, BukkitTask> channeling = new HashMap<>();

    Shop(HPlugin pl) {
        this.pl = pl;
        KEY_ITEM = new NamespacedKey(pl, "item");
        add("bread", "식량", "빵 8개", "", Material.BREAD, () -> List.of(new ItemStack(Material.BREAD, 8)));
        add("steak", "식량", "스테이크 8개", "", Material.COOKED_BEEF, () -> List.of(new ItemStack(Material.COOKED_BEEF, 8)));
        add("golden_carrot", "식량", "황금 당근 8개", "", Material.GOLDEN_CARROT, () -> List.of(new ItemStack(Material.GOLDEN_CARROT, 8)));
        add("torch", "채굴 보조", "횃불 32개", "", Material.TORCH, () -> List.of(new ItemStack(Material.TORCH, 32)));
        add("water", "채굴 보조", "물 양동이", "", Material.WATER_BUCKET, () -> List.of(new ItemStack(Material.WATER_BUCKET)));
        add("shield", "장비", "방패", "", Material.SHIELD, () -> List.of(new ItemStack(Material.SHIELD)));
        add("iron_set", "장비", "철 갑옷 세트", "투구·흉갑·각반·부츠", Material.IRON_CHESTPLATE, () -> List.of(new ItemStack(Material.IRON_HELMET),
                new ItemStack(Material.IRON_CHESTPLATE), new ItemStack(Material.IRON_LEGGINGS), new ItemStack(Material.IRON_BOOTS)));
        add("diamond_set", "장비", "다이아 갑옷 세트", "투구·흉갑·각반·부츠", Material.DIAMOND_CHESTPLATE, () -> List.of(new ItemStack(Material.DIAMOND_HELMET),
                new ItemStack(Material.DIAMOND_CHESTPLATE), new ItemStack(Material.DIAMOND_LEGGINGS), new ItemStack(Material.DIAMOND_BOOTS)));
        add("return_scroll", "이동", "귀환 스크롤", "사용하면 3초 뒤 거점으로 이동합니다. 3초 안에 피해를 받으면 취소됩니다.", Material.PAPER, () -> List.of(returnScroll(1)));
        add("insurance", "보험", "인벤세이브권", "사망할 때 1장을 쓰고 아이템과 경험치를 지킵니다. 즉사 후원에는 적용되지 않습니다.", Material.HEART_OF_THE_SEA, () -> List.of(insurance(1)));
        add("night_vision", "물약", "야간 투시 물약 (8분)", "", Material.POTION, () -> List.of(potion(PotionType.LONG_NIGHT_VISION)));
        add("swiftness", "물약", "신속 물약 (8분)", "", Material.POTION, () -> List.of(potion(PotionType.LONG_SWIFTNESS)));
        add("haste", "물약", "성급함 물약 (5분)", "채굴 속도가 빨라집니다.", Material.POTION, () -> List.of(haste()));
    }

    private void add(String id, String cat, String name, String desc, Material icon, Supplier<List<ItemStack>> give) {
        goods.add(new Goods(id, cat, name, desc, icon, give));
    }

    int price(String id) { return pl.getConfig().getInt("shop." + id, 1); }

    // ── 특수 아이템 ─────────────────────────────────────────
    static ItemStack tagged(Material m, int amount, String id, String name, String... lore) {
        ItemStack it = new ItemStack(m, amount);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(name, HPlugin.DIA).decoration(TextDecoration.ITALIC, false));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        meta.lore(l);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(KEY_ITEM, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    static ItemStack returnScroll(int n) {
        return tagged(Material.PAPER, n, "return_scroll", "귀환 스크롤", "들고 우클릭: 3초 뒤 거점으로 이동", "3초 안에 피해를 받으면 취소");
    }

    static ItemStack insurance(int n) {
        return tagged(Material.HEART_OF_THE_SEA, n, "insurance", "인벤세이브권", "가지고 있으면 사망할 때 1장을 자동으로 씁니다", "아이템과 경험치를 지킵니다", "즉사(4,444개 · 10,000개)에는 적용되지 않습니다");
    }

    static String tag(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(KEY_ITEM, PersistentDataType.STRING);
    }

    private static ItemStack potion(PotionType t) {
        ItemStack it = new ItemStack(Material.POTION);
        PotionMeta m = (PotionMeta) it.getItemMeta();
        m.setBasePotionType(t);
        it.setItemMeta(m);
        return it;
    }

    private static ItemStack haste() {
        ItemStack it = new ItemStack(Material.POTION);
        PotionMeta m = (PotionMeta) it.getItemMeta();
        m.addCustomEffect(new PotionEffect(PotionEffectType.HASTE, 20 * 300, 0), true);
        m.setColor(Color.fromRGB(0xD9C043));
        m.customName(Component.text("성급함 물약 (5분)", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
        it.setItemMeta(m);
        return it;
    }

    // ── 교환소 창 ───────────────────────────────────────────
    static final class Holder implements InventoryHolder {
        Inventory inv;
        final Map<Integer, String> slots = new HashMap<>();
        @Override public Inventory getInventory() { return inv; }
    }

    void open(Player p) {
        if (pl.fx.active(null, "shop_closed")) { pl.err(p, "교환소가 휴업 중입니다. 잠시 뒤 다시 와 주세요."); return; }
        Holder h = new Holder();
        long have = Game.countDiamonds(p.getInventory().getContents());
        h.inv = Bukkit.createInventory(h, 54, Component.text("다이아 교환소 · 가진 다이아 " + have + "개"));
        // 분류별로 한 줄씩
        String[] cats = {"식량", "채굴 보조", "장비", "이동", "보험", "물약"};
        int[] rowStart = {10, 14, 19, 23, 25, 37};
        Map<String, Integer> next = new HashMap<>();
        for (int i = 0; i < cats.length; i++) next.put(cats[i], rowStart[i]);
        for (Goods g : goods) {
            int slot = next.get(g.cat());
            next.put(g.cat(), slot + 1);
            ItemStack icon = g.give().get().get(0).clone();
            icon.setAmount(1);
            ItemMeta m = icon.getItemMeta();
            m.displayName(Component.text(g.name(), NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text(g.cat(), NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false));
            if (!g.desc().isEmpty()) lore.add(Component.text(g.desc(), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.empty());
            lore.add(Component.text("가격  다이아 " + price(g.id()) + "개", HPlugin.DIA).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("누르면 삽니다", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            m.lore(lore);
            icon.setItemMeta(m);
            h.inv.setItem(slot, icon);
            h.slots.put(slot, g.id());
        }
        ItemStack info = new ItemStack(Material.DIAMOND);
        ItemMeta im = info.getItemMeta();
        im.displayName(Component.text("가진 다이아 " + have + "개", HPlugin.DIA).decoration(TextDecoration.ITALIC, false));
        im.lore(List.of(Component.text("교환소에 쓴 다이아는 납품 수에 들어가지 않습니다", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        info.setItemMeta(im);
        h.inv.setItem(49, info);
        p.openInventory(h.inv);
        p.playSound(p.getLocation(), Sound.BLOCK_BARREL_OPEN, 0.6f, 1.2f);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) return;
        String id = h.slots.get(e.getSlot());
        if (id == null) return;
        buy(p, id);
        Bukkit.getScheduler().runTask(pl, () -> { if (p.getOpenInventory().getTopInventory().getHolder() instanceof Holder) open(p); });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    void buy(Player p, String id) {
        if (pl.fx.active(null, "shop_closed")) { pl.err(p, "교환소가 휴업 중입니다."); p.closeInventory(); return; }
        Goods g = goods.stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
        if (g == null) return;
        int cost = price(id);
        long have = Game.countDiamonds(p.getInventory().getContents());
        if (have < cost) { pl.err(p, "다이아가 부족합니다. (필요 " + cost + "개, 가진 " + have + "개)"); p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1f); return; }
        Base.takeDiamonds(p, cost);
        for (ItemStack it : g.give().get()) Base.give(p, it);
        pl.dia(p, g.name() + "을(를) 샀습니다. (다이아 -" + cost + ")");
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.4f);
    }

    // ── 귀환 스크롤 ─────────────────────────────────────────
    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack it = e.getItem();
        if (!"return_scroll".equals(tag(it))) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (channeling.containsKey(p.getUniqueId())) return;
        if (pl.base.inBase(p.getLocation())) { pl.err(p, "이미 거점 안에 있습니다."); return; }
        Location start = p.getLocation();
        pl.tell(p, "3초 뒤 거점으로 이동합니다. 피해를 받으면 취소됩니다.");
        p.playSound(p.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 0.4f, 1.6f);
        int[] t = {0};
        channeling.put(p.getUniqueId(), Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (!p.isOnline() || p.isDead()) { cancel(p, null); return; }
            t[0]++;
            p.getWorld().spawnParticle(org.bukkit.Particle.PORTAL, p.getLocation().add(0, 1, 0), 12, 0.4, 0.8, 0.4, 0.2);
            p.sendActionBar(Component.text("귀환 중 " + (3 - t[0] / 20) + "초", HPlugin.DIA));
            if (t[0] >= 60) {
                // 쓴 스크롤 1장 빼기
                boolean used = false;
                for (ItemStack s : p.getInventory().getContents()) if ("return_scroll".equals(tag(s))) { s.setAmount(s.getAmount() - 1); used = true; break; }
                cancel(p, null);
                if (!used) { pl.err(p, "귀환 스크롤이 없어 취소되었습니다."); return; }   // [기능:오류 시험 고침] 버리고 공짜로 쓰기 막음
                p.teleport(pl.base.spawn());
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1f);
                pl.tell(p, "거점으로 돌아왔습니다.");
            }
        }, 1L, 1L));
    }

    void cancel(Player p, String msg) {
        BukkitTask t = channeling.remove(p.getUniqueId());
        if (t != null) t.cancel();
        if (msg != null) pl.err(p, msg);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && channeling.containsKey(p.getUniqueId())) cancel(p, "피해를 받아 귀환이 취소되었습니다.");
    }
}
