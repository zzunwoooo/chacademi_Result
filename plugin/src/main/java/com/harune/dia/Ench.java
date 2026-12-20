package com.harune.dia;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 곡괭이 인챈트 (기획 7장): 커스텀 인챈트 10종 + 강화대(다이아 뽑기) + 마법 부여대(30% 섞임) + 모루 합치기.
 * 커스텀 인챈트는 아이템 저장 칸(PDC harune:ench = "explode:2,magnet:1")에 적고, 설명 줄에 바닐라처럼 "폭발 채굴 II" 로 보여 준다.
 */
final class Ench implements Listener {
    enum CE {
        EXPLODE("폭발 채굴", 3, 6), VEIN("광맥 추적", 2, 6), SENSE("다이아 감지", 3, 6), LUCK("횡재", 3, 5),
        MAGNET("자석", 1, 5), LAVA("용암 굳히기", 1, 5), EYE("광부의 눈", 1, 5), TEAM("연대의 곡괭이", 2, 4),
        RUSH("다이아 러시", 1, 4), BIND("귀속", 1, 2);
        final String label; final int max, weight;
        CE(String l, int m, int w) { label = l; max = m; weight = w; }
        String id() { return name().toLowerCase(); }
        static CE of(String id) { for (CE c : values()) if (c.id().equals(id) || c.label.replace(" ", "").equals(id.replace(" ", ""))) return c; return null; }
    }

    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V"};
    static String roman(int n) { return n >= 0 && n < ROMAN.length ? ROMAN[n] : String.valueOf(n); }

    private final HPlugin pl;
    private final NamespacedKey KEY, TEAM_KEY;
    private final Random rnd = new Random();
    private final Set<UUID> breaking = new HashSet<>();      // 폭발·광맥으로 함께 캐는 중 (되돌이 막기)
    private final Set<UUID> eyeOn = new HashSet<>();
    private int tickCount;

    Ench(HPlugin pl) {
        this.pl = pl;
        KEY = new NamespacedKey(pl, "ench");
        TEAM_KEY = new NamespacedKey(pl, "team_speed");
    }

    // ── 읽고 쓰기 ───────────────────────────────────────────
    static boolean pickaxe(ItemStack it) { return it != null && it.getType().name().endsWith("_PICKAXE"); }

    Map<CE, Integer> read(ItemStack it) {
        Map<CE, Integer> m = new LinkedHashMap<>();
        if (it == null || !it.hasItemMeta()) return m;
        String s = it.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        if (s == null || s.isBlank()) return m;
        for (String part : s.split(",")) {
            String[] kv = part.split(":");
            CE c = CE.of(kv[0]);
            if (c != null) try { m.put(c, Math.min(c.max, Integer.parseInt(kv[1]))); } catch (RuntimeException ignored) { }
        }
        return m;
    }

    int level(ItemStack it, CE c) { return read(it).getOrDefault(c, 0); }

    void write(ItemStack it, Map<CE, Integer> m) {
        ItemMeta meta = it.getItemMeta();
        StringBuilder sb = new StringBuilder();
        List<Component> lore = new ArrayList<>();
        for (var e : m.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey().id()).append(':').append(e.getValue());
            String text = e.getKey().label + (e.getKey().max > 1 ? " " + roman(e.getValue()) : "");
            lore.add(Component.text(text, NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        }
        if (m.isEmpty()) meta.getPersistentDataContainer().remove(KEY);
        else meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, sb.toString());
        meta.lore(lore.isEmpty() ? null : lore);
        if (!m.isEmpty() && meta.getEnchants().isEmpty() && !(meta instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta)) meta.setEnchantmentGlintOverride(true);
        it.setItemMeta(meta);
    }

    /** 커스텀 인챈트 하나를 규칙대로 붙인다 (7-4). 돌려주는 값: 결과 안내 글 */
    String applyCustom(ItemStack it, CE c, int lvl) {
        Map<CE, Integer> m = read(it);
        Integer cur = m.get(c);
        String name = c.label + (c.max > 1 ? " " + roman(lvl) : "");
        if (cur != null) {
            if (cur >= lvl) return name + " (이미 " + roman(cur) + " 이상이라 변화 없음)";
            m.put(c, lvl);
            write(it, m);
            return name + " (" + roman(cur) + " → " + roman(lvl) + ")";
        }
        if (m.size() >= pl.getConfig().getInt("enchant.max-custom", 2)) return name + " (커스텀 인챈트가 이미 " + m.size() + "종이라 붙지 않음)";
        m.put(c, lvl);
        write(it, m);
        return name;
    }

    String applyVanilla(ItemStack it, Enchantment en, int lvl, String label) {
        int cur = it.getEnchantmentLevel(en);
        String name = label + " " + roman(lvl);
        if (cur >= lvl) return name + " (이미 " + roman(cur) + " 이상이라 변화 없음)";
        it.addUnsafeEnchantment(en, lvl);
        return cur > 0 ? name + " (" + roman(cur) + " → " + roman(lvl) + ")" : name;
    }

    // ── 뽑기 표 (7-2) ───────────────────────────────────────
    private int pickGrade(int max) {
        double r = rnd.nextDouble() * 100;
        if (max == 3) return r < 60 ? 1 : r < 90 ? 2 : 3;
        if (max == 2) return r < 70 ? 1 : 2;
        return 1;
    }

    private static int pickFrom(Random rnd, int[] w) {
        int sum = 0;
        for (int x : w) sum += x;
        int r = rnd.nextInt(sum);
        for (int i = 0; i < w.length; i++) { r -= w[i]; if (r < 0) return i; }
        return w.length - 1;
    }

    CE randomCustom() {
        CE[] all = CE.values();
        int[] w = new int[all.length];
        for (int i = 0; i < all.length; i++) w[i] = all[i].weight;
        return all[pickFrom(rnd, w)];
    }

    /** 강화대 한 번. 돌려주는 값 [결과 글, 전체 알림 여부("1"/"0")] */
    String[] stationRoll(ItemStack it) {
        int[] w = {25, 15, 12, 48};
        switch (pickFrom(rnd, w)) {
            case 0 -> {
                int lvl = 1 + pickFrom(rnd, new int[]{30, 28, 22, 13, 7});
                return new String[]{applyVanilla(it, Enchantment.EFFICIENCY, lvl, "효율"), lvl == 5 ? "1" : "0"};
            }
            case 1 -> {
                int lvl = 1 + pickFrom(rnd, new int[]{50, 33, 17});
                return new String[]{applyVanilla(it, Enchantment.UNBREAKING, lvl, "내구성"), "0"};
            }
            case 2 -> {
                int lvl = 1 + pickFrom(rnd, new int[]{55, 30, 15});
                return new String[]{applyVanilla(it, Enchantment.FORTUNE, lvl, "행운"), lvl == 3 ? "1" : "0"};
            }
            default -> {
                CE c = randomCustom();
                int lvl = pickGrade(c.max);
                boolean big = c == CE.BIND || (c == CE.EXPLODE || c == CE.LUCK) && lvl == 3;
                return new String[]{applyCustom(it, c, lvl), big ? "1" : "0"};
            }
        }
    }

    // ── 강화대 창 ───────────────────────────────────────────
    static final class Station implements InventoryHolder {
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    void openStation(Player p) {
        if (pl.fx.active(null, "shop_closed")) { pl.err(p, "강화대가 휴업 중입니다. 잠시 뒤 다시 와 주세요."); return; }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!pickaxe(hand)) { pl.err(p, "곡괭이를 손에 들고 눌러 주세요."); return; }
        int cost = pl.getConfig().getInt("enchant.station-cost", 5);
        Station h = new Station();
        h.inv = Bukkit.createInventory(h, 27, Component.text("강화대 · 다이아 " + cost + "개로 1회 뽑기"));
        ItemStack show = hand.clone();
        h.inv.setItem(11, show);
        ItemStack btn = new ItemStack(Material.DIAMOND);
        ItemMeta m = btn.getItemMeta();
        m.displayName(Component.text("뽑기  (다이아 " + cost + "개)", HPlugin.DIA).decoration(TextDecoration.ITALIC, false));
        m.lore(List.of(
                Component.text("손에 든 곡괭이에 인챈트 1개를 무작위로 붙입니다", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text("바닐라 52% · 커스텀 48%", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text("같거나 낮은 등급이 나오면 변화가 없습니다", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text("커스텀 인챈트는 최대 " + pl.getConfig().getInt("enchant.max-custom", 2) + "종", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        btn.setItemMeta(m);
        h.inv.setItem(15, btn);
        p.openInventory(h.inv);
    }

    @EventHandler
    public void onStationClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Station)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory() || e.getSlot() != 15) return;
        if (pl.fx.active(null, "shop_closed")) { pl.err(p, "강화대가 휴업 중입니다."); p.closeInventory(); return; }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!pickaxe(hand)) { pl.err(p, "곡괭이를 손에 들고 있어야 합니다."); p.closeInventory(); return; }
        int cost = pl.getConfig().getInt("enchant.station-cost", 5);
        long have = Game.countDiamonds(p.getInventory().getContents());
        if (have < cost) { pl.err(p, "다이아가 부족합니다. (필요 " + cost + "개, 가진 " + have + "개)"); return; }
        Base.takeDiamonds(p, cost);
        hand = p.getInventory().getItemInMainHand();       // 다이아를 빼면서 손 칸이 바뀌지 않았는지 다시 읽는다
        if (!pickaxe(hand)) { Base.give(p, new ItemStack(Material.DIAMOND, cost)); return; }
        String[] r = stationRoll(hand);
        p.getInventory().setItemInMainHand(hand);
        pl.dia(p, "강화 결과: " + r[0]);
        p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1.1f);
        pl.net.toast(p, "강화 결과 · " + r[0], true);
        if (r[1].equals("1") && !r[0].contains("변화 없음") && !r[0].contains("붙지 않음")) {
            pl.allNotice(pl.nick(p) + "님이 강화대에서 " + r[0] + "을(를) 뽑았습니다!");
            for (Player o : Bukkit.getOnlinePlayers()) o.playSound(o.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.5f, 1.4f);
        }
        Bukkit.getScheduler().runTask(pl, () -> openStation(p));
    }

    @EventHandler
    public void onStationDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Station) e.setCancelled(true); }

    // ── 마법 부여대 (7-3) ───────────────────────────────────
    @EventHandler(ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent e) {
        Material type = e.getItem().getType();
        boolean pick = pickaxe(e.getItem()), book = type == Material.BOOK;
        e.getEnchantsToAdd().remove(Enchantment.SILK_TOUCH);              // 섬세한 손길은 나오지 않는다
        if (e.getEnchantsToAdd().isEmpty()) e.getEnchantsToAdd().put(pick || book ? Enchantment.EFFICIENCY : Enchantment.UNBREAKING, Math.min(3, e.whichButton() + 1));
        if (!pick && !book) return;
        if (rnd.nextDouble() >= pl.getConfig().getDouble("enchant.table-chance", 0.30)) return;
        CE c = randomCustom();
        int cap = Math.min(c.max, e.whichButton() + 1);
        int lvl = Math.min(cap, pickGrade(c.max));
        Player p = e.getEnchanter();
        Inventory inv = e.getInventory();
        Bukkit.getScheduler().runTask(pl, () -> {
            ItemStack out = inv.getItem(0);
            if (out == null || out.getType() == Material.AIR) return;
            String r = applyCustom(out, c, lvl);
            inv.setItem(0, out);
            pl.dia(p, "커스텀 인챈트가 함께 붙었습니다: " + r);
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
        });
    }

    // ── 모루 (7-3, 7-4) ─────────────────────────────────────
    @EventHandler(priority = EventPriority.HIGH)
    public void onAnvil(PrepareAnvilEvent e) {
        ItemStack left = e.getInventory().getFirstItem(), right = e.getInventory().getSecondItem();
        if (left == null || right == null) return;
        Map<CE, Integer> add = read(right);
        if (add.isEmpty()) return;
        if (!pickaxe(left) && left.getType() != Material.ENCHANTED_BOOK) return;
        ItemStack result = e.getResult();
        boolean created = false;
        if (result == null || result.getType() == Material.AIR) { result = left.clone(); created = true; }
        Map<CE, Integer> m = read(left);
        int max = pl.getConfig().getInt("enchant.max-custom", 2);
        boolean changed = false;
        for (var x : add.entrySet()) {
            Integer cur = m.get(x.getKey());
            if (cur == null) {
                if (m.size() >= max) continue;
                m.put(x.getKey(), x.getValue());
                changed = true;
            } else {
                int nl = cur.equals(x.getValue()) ? Math.min(x.getKey().max, cur + 1) : Math.max(cur, x.getValue());
                if (nl != cur) { m.put(x.getKey(), nl); changed = true; }
            }
        }
        if (!changed && created) return;
        write(result, m);
        e.setResult(result);
        if (created || e.getView().getRepairCost() <= 0) e.getView().setRepairCost(Math.max(2, m.size() * 2));
    }

    // ── 효과 ───────────────────────────────────────────────
    private boolean stoneLike(Material m) {
        return m == Material.STONE || m == Material.DEEPSLATE || m == Material.COBBLED_DEEPSLATE || m == Material.TUFF
                || m == Material.ANDESITE || m == Material.DIORITE || m == Material.GRANITE;
    }

    static boolean ore(Material m) { return m.name().endsWith("_ORE") || m == Material.ANCIENT_DEBRIS; }

    private static String oreKey(Material m) { return m.name().replace("DEEPSLATE_", ""); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (breaking.contains(p.getUniqueId())) return;
        ItemStack tool = p.getInventory().getItemInMainHand();
        if (!pickaxe(tool)) return;
        Map<CE, Integer> m = read(tool);
        if (m.isEmpty()) return;
        Block b = e.getBlock();
        Material type = b.getType();
        boolean inBase = pl.base.inBase(b.getLocation());

        if (m.containsKey(CE.LUCK) && (type == Material.STONE || type == Material.DEEPSLATE)) {   // [기능:오류 시험 고침] 안산암 등은 놓고 캐기 반복이 돼서 뺌
            double chance = new double[]{0, 0.003, 0.006, 0.01}[m.get(CE.LUCK)];
            if (rnd.nextDouble() < chance) {
                b.getWorld().dropItemNaturally(b.getLocation().toCenterLocation(), new ItemStack(Material.DIAMOND));
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 2f);
                p.sendActionBar(Component.text("횡재! 다이아 1개", HPlugin.DIA));
            }
        }
        if (m.containsKey(CE.RUSH) && (type == Material.DIAMOND_ORE || type == Material.DEEPSLATE_DIAMOND_ORE)) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 160, 1, true, true, true));
            p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 160, 0, true, true, true));
        }
        if (m.containsKey(CE.LAVA)) {
            Bukkit.getScheduler().runTask(pl, () -> {
                for (BlockFace f : new BlockFace[]{BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
                    Block n = b.getRelative(f);
                    if (n.getType() == Material.LAVA) n.setType(Material.STONE);
                }
            });
        }
        if (inBase) return;
        List<Block> extra = new ArrayList<>();
        if (m.containsKey(CE.EXPLODE)) extra.addAll(area(p, b, m.get(CE.EXPLODE)));
        if (m.containsKey(CE.VEIN) && ore(type)) extra.addAll(vein(b, m.get(CE.VEIN) == 1 ? 4 : 8));
        if (extra.isEmpty()) return;
        Bukkit.getScheduler().runTask(pl, () -> {
            breaking.add(p.getUniqueId());
            try {
                for (Block x : extra) {
                    if (!p.isOnline() || !pickaxe(p.getInventory().getItemInMainHand())) break;
                    if (x.getType().isAir() || x.isLiquid() || pl.base.inBase(x.getLocation())) continue;
                    float h = x.getType().getHardness();
                    if (h < 0 || h >= 50) continue;
                    if (!x.isPreferredTool(p.getInventory().getItemInMainHand()) && h > 1.0f) continue;
                    p.breakBlock(x);
                }
            } finally { breaking.remove(p.getUniqueId()); }
        });
    }

    /** 폭발 채굴 범위: 바라보는 면 기준 I 2×2 / II 3×3 / III 3×3 깊이 2 */
    private List<Block> area(Player p, Block b, int lvl) {
        BlockFace face = p.getTargetBlockFace(6);
        if (face == null) face = BlockFace.UP;
        BlockFace u, v;
        switch (face) {
            case UP, DOWN -> { u = BlockFace.EAST; v = BlockFace.SOUTH; }
            case NORTH, SOUTH -> { u = BlockFace.EAST; v = BlockFace.UP; }
            default -> { u = BlockFace.SOUTH; v = BlockFace.UP; }
        }
        BlockFace back = face.getOppositeFace();
        List<Block> out = new ArrayList<>();
        int depth = lvl == 3 ? 2 : 1;
        for (int d = 0; d < depth; d++) {
            Block base = b.getRelative(back, d);
            if (lvl == 1) {
                for (int i = 0; i <= 1; i++) for (int j = 0; j <= 1; j++) {
                    Block x = base.getRelative(u, i).getRelative(v, j - (v == BlockFace.UP ? 0 : 0));
                    if (!x.equals(b)) out.add(x);
                }
            } else {
                for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
                    Block x = base.getRelative(u, i).getRelative(v, j);
                    if (!x.equals(b)) out.add(x);
                }
            }
        }
        return out;
    }

    /** 광맥 추적: 붙어 있는 같은 광석(심층암 광석 포함) 최대 n개 */
    private List<Block> vein(Block start, int n) {
        String key = oreKey(start.getType());
        List<Block> out = new ArrayList<>();
        Set<Block> seen = new HashSet<>();
        ArrayDeque<Block> q = new ArrayDeque<>();
        q.add(start);
        seen.add(start);
        while (!q.isEmpty() && out.size() < n) {
            Block c = q.poll();
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                Block x = c.getRelative(dx, dy, dz);
                if (seen.contains(x)) continue;
                seen.add(x);
                if (ore(x.getType()) && oreKey(x.getType()).equals(key)) {
                    if (out.size() < n) out.add(x);
                    q.add(x);
                }
            }
        }
        return out;
    }

    /** 자석: 캔 아이템을 바로 인벤토리로 (다이아 알레르기 중에는 다이아 제외) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent e) {
        Player p = e.getPlayer();
        if (level(p.getInventory().getItemInMainHand(), CE.MAGNET) <= 0) return;
        boolean allergy = pl.fx.active(p, "allergy");
        List<Item> keep = new ArrayList<>();
        for (Item it : e.getItems()) {
            ItemStack s = it.getItemStack();
            if (allergy && (s.getType() == Material.DIAMOND || s.getType() == Material.DIAMOND_BLOCK)) { keep.add(it); continue; }
            Map<Integer, ItemStack> left = p.getInventory().addItem(s);
            if (!left.isEmpty()) { it.setItemStack(left.values().iterator().next()); keep.add(it); }
        }
        e.getItems().retainAll(keep);
    }

    /** 손에 든 곡괭이 효과 (0.5초마다): 광부의 눈 · 연대의 곡괭이 · 다이아 감지 */
    void tickHeld() {
        tickCount++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            ItemStack hand = p.getInventory().getItemInMainHand();
            Map<CE, Integer> m = pickaxe(hand) ? read(hand) : Map.of();
            // 광부의 눈
            if (m.containsKey(CE.EYE)) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 260, 0, true, false, false));
                eyeOn.add(p.getUniqueId());
            } else if (eyeOn.remove(p.getUniqueId())) {
                PotionEffect cur = p.getPotionEffect(PotionEffectType.NIGHT_VISION);
                if (cur != null && cur.isAmbient() && cur.getDuration() <= 260) p.removePotionEffect(PotionEffectType.NIGHT_VISION);
            }
            // 연대의 곡괭이
            AttributeInstance speed = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
            if (speed != null) {
                double want = 0;
                if (m.containsKey(CE.TEAM)) {
                    int near = 0;
                    for (Player o : p.getWorld().getPlayers())
                        if (o != p && !o.isDead() && pl.participant(o) && o.getLocation().distanceSquared(p.getLocation()) <= 64) near++;
                    int lvl = m.get(CE.TEAM);
                    want = Math.min(lvl == 1 ? 0.30 : 0.50, near * (lvl == 1 ? 0.05 : 0.10));
                }
                AttributeModifier cur = speed.getModifier(TEAM_KEY);
                if (cur == null ? want > 0 : Math.abs(cur.getAmount() - want) > 1e-6) {
                    if (cur != null) speed.removeModifier(TEAM_KEY);
                    if (want > 0) speed.addModifier(new AttributeModifier(TEAM_KEY, want, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.ANY));
                }
            }
            // 다이아 감지 (2초마다)
            if (m.containsKey(CE.SENSE) && tickCount % 4 == 0) {
                int r = new int[]{0, 6, 10, 14}[m.get(CE.SENSE)];
                double best = Double.MAX_VALUE;
                Block at = p.getLocation().getBlock();
                for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) {
                    int d2 = dx * dx + dy * dy + dz * dz;
                    if (d2 > r * r || d2 >= best) continue;
                    Material t = at.getRelative(dx, dy, dz).getType();
                    if (t == Material.DIAMOND_ORE || t == Material.DEEPSLATE_DIAMOND_ORE) best = d2;
                }
                p.sendActionBar(best == Double.MAX_VALUE
                        ? Component.text("다이아 감지 · 반경 " + r + "칸 안에 다이아 원석이 없습니다", NamedTextColor.GRAY)
                        : Component.text("다이아 감지 · 가장 가까운 다이아 원석까지 " + Math.round(Math.sqrt(best)) + "칸", HPlugin.DIA));
            }
        }
    }

    /** /하루네 인챈트 <이름> <단계> : 시험용 지급 */
    String give(Player p, String name, int lvl) {
        CE c = CE.of(name);
        if (c == null) return "모르는 인챈트입니다. (" + String.join(", ", java.util.Arrays.stream(CE.values()).map(x -> x.label.replace(" ", "")).toList()) + ")";
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!pickaxe(hand) && hand.getType() != Material.ENCHANTED_BOOK) return "곡괭이를 손에 들고 쓰세요.";
        Map<CE, Integer> m = read(hand);
        m.put(c, Math.max(1, Math.min(c.max, lvl)));
        write(hand, m);
        p.getInventory().setItemInMainHand(hand);
        return c.label + " " + roman(m.get(c)) + " 을(를) 붙였습니다.";
    }
}
