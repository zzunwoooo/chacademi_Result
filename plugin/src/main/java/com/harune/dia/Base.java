package com.harune.dia;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Map;

/**
 * 거점 (기획 3-2): 납품함 · 교환소 · 강화대 · 마법 부여대 · 순위판 · 규칙 안내판. (광산 입구는 12/20 오너 지시로 뺌)
 * 거점 안에서는 블록이 부서지지 않고 몬스터가 생기지 않는다. 사망하면 거점에서 부활. 시작 전에는 거점 밖으로 못 나간다.
 * /하루네 거점짓기 = 서 있는 자리를 가운데로 거점을 짓고 위치를 config 에 적는다.
 */
final class Base implements Listener {
    private final HPlugin pl;
    private Location center;
    private int radius;

    Base(HPlugin pl) { this.pl = pl; }

    void load() {
        var c = pl.getConfig();
        World w = Bukkit.getWorld(c.getString("base.world", "world"));
        if (w == null) w = Bukkit.getWorlds().get(0);
        center = new Location(w, c.getInt("base.x") + 0.5, c.getInt("base.y"), c.getInt("base.z") + 0.5);
        if (c.getInt("base.y") == 0) center = w.getSpawnLocation().toCenterLocation().add(0, -0.5, 0);
        radius = c.getInt("base.radius", 24);
    }

    Location spawn() { return center.clone().add(0, 0, 0); }

    boolean inBase(Location l) {
        if (l == null || center == null || l.getWorld() != center.getWorld()) return false;
        double dx = l.getX() - center.getX(), dz = l.getZ() - center.getZ();
        return dx * dx + dz * dz <= radius * radius && l.getY() > center.getY() - 12;
    }

    Location rel(int dx, int dy, int dz) { return center.clone().add(dx, dy, dz); }
    // 순위판: 서북쪽 벽 앞 낮은 자리, 거점 가운데를 봄 (12/20: 스폰 정면 위에서 옮김 — 화면 위 가운데와 겹쳤음)
    Location boardLoc() { return center == null ? null : rel(-8, 1, -5).toBlockLocation().add(0.5, 0, 0.5).setDirection(new org.bukkit.util.Vector(8, 0, 5)); }
    Block deliverBlock() { return rel(0, 0, -5).getBlock(); }
    Block shopBlock() { return rel(-5, 0, 0).getBlock(); }
    Block stationBlock() { return rel(5, 0, 0).getBlock(); }

    // ── 거점 짓기 ────────────────────────────────────────────
    String build(Player p) { return build(p.getLocation()); }

    String build(Location at) {
        Location c = at.getBlock().getLocation();
        World w = c.getWorld();
        pl.getConfig().set("base.world", w.getName());
        pl.getConfig().set("base.x", c.getBlockX());
        pl.getConfig().set("base.y", c.getBlockY());
        pl.getConfig().set("base.z", c.getBlockZ());
        pl.saveConfig();
        load();
        w.setSpawnLocation(c);
        int cx = c.getBlockX(), cy = c.getBlockY(), cz = c.getBlockZ();
        // 바닥 21×21 + 위 공간 비우기
        for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > 10.6) continue;
            for (int y = -4; y <= -1; y++) w.getBlockAt(cx + x, cy + y, cz + z).setType(y == -1 ? floor(x, z, d) : Material.STONE_BRICKS, false);
            for (int y = 0; y <= 8; y++) w.getBlockAt(cx + x, cy + y, cz + z).setType(Material.AIR, false);
            if (d > 9.6) w.getBlockAt(cx + x, cy, cz + z).setType(Material.POLISHED_DEEPSLATE_WALL, false);
        }
        // 가로등
        for (int[] l : new int[][]{{7, 7}, {-7, 7}, {7, -7}, {-7, -7}}) {
            for (int y = 0; y < 3; y++) w.getBlockAt(cx + l[0], cy + y, cz + l[1]).setType(Material.DARK_OAK_FENCE, false);
            w.getBlockAt(cx + l[0], cy + 3, cz + l[1]).setType(Material.LANTERN, false);
        }
        // 납품함 (북쪽)
        Block box = deliverBlock();
        box.setType(Material.BARREL, false);
        setFacing(box, BlockFace.SOUTH);
        w.getBlockAt(cx - 1, cy, cz - 5).setType(Material.DIAMOND_BLOCK, false);
        w.getBlockAt(cx + 1, cy, cz - 5).setType(Material.DIAMOND_BLOCK, false);
        // 교환소 (서쪽)
        shopBlock().setType(Material.CARTOGRAPHY_TABLE, false);
        w.getBlockAt(cx - 5, cy, cz - 1).setType(Material.EMERALD_BLOCK, false);
        w.getBlockAt(cx - 5, cy, cz + 1).setType(Material.EMERALD_BLOCK, false);
        // 강화대 (동쪽) + 마법 부여대·모루
        stationBlock().setType(Material.SMITHING_TABLE, false);
        w.getBlockAt(cx + 6, cy, cz + 4).setType(Material.ENCHANTING_TABLE, false);
        for (int x = 4; x <= 8; x++) for (int z = 2; z <= 6; z++) {
            boolean ring = x == 4 || x == 8 || z == 2 || z == 6;
            if (ring && !(z == 2 && x == 6) && !(x == 4 && z == 4)) {
                w.getBlockAt(cx + x, cy, cz + z).setType(Material.BOOKSHELF, false);
                w.getBlockAt(cx + x, cy + 1, cz + z).setType(Material.BOOKSHELF, false);
            }
        }
        w.getBlockAt(cx + 5, cy, cz - 3).setType(Material.ANVIL, false);
        w.getBlockAt(cx + 6, cy, cz - 3).setType(Material.CRAFTING_TABLE, false);
        w.getBlockAt(cx + 7, cy, cz - 3).setType(Material.FURNACE, false);
        // 글자 표시 (다시 지으면 옛 것 지움)
        for (Entity e : w.getNearbyEntities(c, 16, 10, 16))
            if (e.getScoreboardTags().contains("harune_label") || e.getScoreboardTags().contains("harune_board")) e.remove();
        label(rel(0, 1, -5).add(0, 0.6, 0), "납품함", "다이아를 넣어 공동 목표에 보탭니다\n/납품 [개수]");
        label(rel(-5, 1, 0).add(0, 0.6, 0), "교환소", "다이아로 아이템을 삽니다");
        label(rel(5, 1, 0).add(0, 0.6, 0), "강화대", "다이아 " + pl.getConfig().getInt("enchant.station-cost", 5) + "개로 곡괭이 인챈트 뽑기\n곡괭이를 들고 누르세요");
        label(rel(6, 2, 4).add(0, 0.4, 0), "마법 부여대", "커스텀 인챈트가 섞여 나옵니다");
        rules(rel(-8, 2, 6));
        pl.ranks.updateBoard();
        return "거점을 지었습니다: " + w.getName() + " " + cx + ", " + cy + ", " + cz + " (반지름 " + radius + ")";
    }

    private static Material floor(int x, int z, double d) {
        if (d < 2.2) return Material.CUT_COPPER;
        if ((x + z & 1) == 0) return Material.POLISHED_ANDESITE;
        return Material.SMOOTH_STONE;
    }

    private static void setFacing(Block b, BlockFace f) {
        BlockData d = b.getBlockData();
        if (d instanceof Directional dir) { dir.setFacing(f); b.setBlockData(dir, false); }
    }

    // [기능:광산 입구 없애기 시작] 12/20 오너 "광산 입구는 없어도 됨" — 이미 판 계단 굴을 둘레 땅과 같은 블록으로 메움
    String fillMine() {
        if (center == null) return "거점이 없습니다.";
        World w = center.getWorld();
        int x0 = center.getBlockX(), y0 = center.getBlockY(), z0 = center.getBlockZ() + 11;
        int y = y0, z = z0, step = 0, n = 0;
        while (y > -54 && step < 200) {
            for (int dx = -1; dx <= 1; dx++) for (int dy = 0; dy <= 3; dy++) n += plug(w, x0 + dx, y + dy, z, x0 + 4);
            y--; z++; step++;
        }
        for (int dx = -3; dx <= 3; dx++) for (int dz = 0; dz <= 6; dz++) for (int dy = 0; dy <= 3; dy++) n += plug(w, x0 + dx, y + dy, z + dz, x0 + 6);
        for (Entity e : w.getNearbyEntities(rel(0, 2, 11), 3, 3, 3))
            if (e.getScoreboardTags().contains("harune_label")) e.remove();
        return "광산 입구를 메웠습니다. (" + n + "칸, 안내 글 삭제)";
    }

    /** 한 칸을 옆 자연 땅(벽 바깥 nx 칸)과 같은 블록으로. 광석은 돌로 바꿔 공짜 다이아 막음 */
    private static int plug(World w, int x, int y, int z, int nx) {
        Block b = w.getBlockAt(x, y, z);
        Material m = w.getBlockAt(nx, y, z).getType();
        if (m.name().endsWith("_ORE")) m = y < 0 ? Material.DEEPSLATE : Material.STONE;
        else if (!m.isBlock() || m.isAir() && y < 60 || m == Material.TORCH || m == Material.LANTERN || m.name().contains("CHEST") || m == Material.SPAWNER)
            m = y < 0 ? Material.DEEPSLATE : Material.STONE;
        if (b.getType() == m) return 0;
        b.setType(m, false);
        return 1;
    }
    // [기능:광산 입구 없애기 끝]

    private void mine(World w, int x0, int y0, int z0) {
        int y = y0, z = z0, step = 0;
        while (y > -54 && step < 200) {
            for (int dx = -1; dx <= 1; dx++) {
                Block floor = w.getBlockAt(x0 + dx, y - 1, z);
                if (!floor.getType().isSolid() || floor.isLiquid()) floor.setType(Material.COBBLED_DEEPSLATE, false);
                for (int dy = 0; dy <= 3; dy++) w.getBlockAt(x0 + dx, y + dy, z).setType(Material.AIR, false);
                // 벽에 물·용암이 흘러들지 않게 막기
                for (int dy = -1; dy <= 4; dy++) for (int side : new int[]{-2, 2}) {
                    Block wall = w.getBlockAt(x0 + side, y + dy, z);
                    if (wall.isLiquid() || wall.getType() == Material.AIR && y < y0 - 3) wall.setType(Material.COBBLED_DEEPSLATE, false);
                }
                Block roof = w.getBlockAt(x0 + dx, y + 4, z);
                if (roof.isLiquid() || roof.getType() == Material.GRAVEL || roof.getType() == Material.SAND) roof.setType(Material.COBBLED_DEEPSLATE, false);
            }
            if (step % 8 == 4) w.getBlockAt(x0 - 1, y, z).setType(Material.TORCH, false);
            y--; z++; step++;
        }
        // 아래 쉼터 7×7
        for (int dx = -3; dx <= 3; dx++) for (int dz = 0; dz <= 6; dz++) {
            w.getBlockAt(x0 + dx, y - 1, z + dz).setType(Material.COBBLED_DEEPSLATE, false);
            for (int dy = 0; dy <= 3; dy++) w.getBlockAt(x0 + dx, y + dy, z + dz).setType(Material.AIR, false);
        }
        w.getBlockAt(x0, y, z + 3).setType(Material.LANTERN, false);
    }

    private void label(Location at, String title, String sub) {
        at.getWorld().spawn(at, TextDisplay.class, t -> {
            t.addScoreboardTag("harune_label");
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(org.bukkit.Color.fromARGB(150, 12, 18, 30));
            t.text(Component.text(title, HPlugin.GOLD).append(Component.text("\n" + sub, NamedTextColor.WHITE)));
            t.setPersistent(true);
        });
    }

    private void rules(Location at) {
        at.getWorld().spawn(at, TextDisplay.class, t -> {
            t.addScoreboardTag("harune_label");
            t.setBillboard(Display.Billboard.CENTER);
            t.setLineWidth(260);
            t.setBackgroundColor(org.bukkit.Color.fromARGB(170, 12, 18, 30));
            t.text(Component.text("규칙 안내", HPlugin.GOLD).append(Component.text(
                    "\n· 목표 다이아를 모두 함께 채웁니다" +
                    "\n· 납품은 거점 안에서만 됩니다" +
                    "\n· 목표에 닿으면 5분을 버텨야 졸업" +
                    "\n· 후원으로 목표가 오르내리고 괴롭히기가 발동합니다" +
                    "\n· 즉사 후원은 인벤세이브권도 소용없습니다" +
                    "\n· /순위  /납품  /명령어", NamedTextColor.WHITE)));
            t.setPersistent(true);
        });
    }

    // ── 납품 ────────────────────────────────────────────────
    static final class DeliverBox implements InventoryHolder {
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    String deliverBlockedReason(Player p) {
        if (!pl.game.running()) return pl.game.phase == Game.Phase.PAUSE ? "일시정지 중에는 납품할 수 없습니다." : "진행 중에만 납품할 수 있습니다.";
        if (!inBase(p.getLocation())) return "납품은 거점 안에서만 할 수 있습니다.";
        if (pl.fx.active(null, "deliver_broken")) return "납품함이 고장 났습니다. 잠시 뒤 다시 시도해 주세요.";
        return null;
    }

    /** /납품 [개수]. wanted < 0 = 전부 */
    void deliver(Player p, long wanted) {
        String why = deliverBlockedReason(p);
        if (why != null) { pl.err(p, why); return; }
        long have = Game.countDiamonds(p.getInventory().getStorageContents()) + countOff(p);
        if (have <= 0) { pl.err(p, "가진 다이아가 없습니다."); return; }
        long n = wanted < 0 ? have : Math.min(wanted, have);
        if (n <= 0) { pl.err(p, "넣을 개수를 1개 이상으로 적어 주세요."); return; }
        takeDiamonds(p, n);
        pl.game.addDelivered(p, pl.store.get(p), n);
        pl.dia(p, "다이아 " + n + "개를 납품했습니다. 내 납품 " + pl.store.get(p).delivered + "개");
    }

    private long countOff(Player p) {
        ItemStack off = p.getInventory().getItemInOffHand();
        return Game.countDiamonds(new ItemStack[]{off});
    }

    /** 인벤토리(왼손 포함)에서 다이아 n개를 뺀다. 블록을 깨야 하면 남는 다이아는 돌려준다 */
    static void takeDiamonds(Player p, long n) {
        PlayerInventory inv = p.getInventory();
        long need = n;
        ItemStack[] all = inv.getContents();
        for (int i = 0; i < all.length && need > 0; i++) {
            ItemStack it = all[i];
            if (it == null || it.getType() != Material.DIAMOND || !Game.plainItem(it)) continue;
            int take = (int) Math.min(need, it.getAmount());
            it.setAmount(it.getAmount() - take);
            inv.setItem(i, it.getAmount() <= 0 ? null : it);
            need -= take;
        }
        all = inv.getContents();
        for (int i = 0; i < all.length && need > 0; i++) {
            ItemStack it = all[i];
            if (it == null || it.getType() != Material.DIAMOND_BLOCK || !Game.plainItem(it)) continue;
            while (it.getAmount() > 0 && need > 0) {
                it.setAmount(it.getAmount() - 1);
                need -= 9;
            }
            inv.setItem(i, it.getAmount() <= 0 ? null : it);
        }
        if (need < 0) give(p, new ItemStack(Material.DIAMOND, (int) -need));
    }

    static void give(Player p, ItemStack it) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(it);
        for (ItemStack l : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), l);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null || e.getHand() != EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        Player p = e.getPlayer();
        if (b.equals(deliverBlock())) {
            e.setCancelled(true);
            String why = deliverBlockedReason(p);
            if (why != null) { pl.err(p, why); return; }
            DeliverBox h = new DeliverBox();
            h.inv = Bukkit.createInventory(h, 27, Component.text("납품함 · 다이아를 넣고 닫으세요"));
            p.openInventory(h.inv);
        } else if (b.equals(shopBlock())) {
            e.setCancelled(true);
            pl.shop.open(p);
        } else if (b.equals(stationBlock())) {
            e.setCancelled(true);
            pl.ench.openStation(p);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof DeliverBox) || !(e.getPlayer() instanceof Player p)) return;
        ItemStack[] items = e.getInventory().getContents();
        long n = Game.countDiamonds(items);
        String why = deliverBlockedReason(p);
        for (ItemStack it : items) {
            if (it == null) continue;
            boolean dia = (it.getType() == Material.DIAMOND || it.getType() == Material.DIAMOND_BLOCK) && Game.plainItem(it);
            if (!dia || why != null) give(p, it);
        }
        e.getInventory().clear();
        if (n <= 0) return;
        if (why != null) { pl.err(p, why + " 넣은 다이아를 돌려드렸습니다."); return; }
        pl.game.addDelivered(p, pl.store.get(p), n);
        pl.dia(p, "다이아 " + n + "개를 납품했습니다. 내 납품 " + pl.store.get(p).delivered + "개");
    }

    // ── 보호 ────────────────────────────────────────────────
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (inBase(e.getBlock().getLocation()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (inBase(e.getBlock().getLocation()) && !builder(e.getPlayer())) e.setCancelled(true);
    }

    private boolean builder(Player p) { return p.hasPermission("harune.admin") && p.getGameMode() == org.bukkit.GameMode.CREATIVE; }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) { e.blockList().removeIf(b -> inBase(b.getLocation())); }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) { e.blockList().removeIf(b -> inBase(b.getLocation())); }

    // [기능:거점 몬스터 막기 시작] 12/20 실제 화면 검수: 밤에 밖에서 생긴 좀비가 걸어 들어와 거점 안에서 죽음
    // 1초마다 거점 안(테두리 2칸 여유)의 적대 몹을 지움. 괴롭히기·명령으로 부른 몹은 남김
    void guardMobs() {
        if (center == null) return;
        double r = radius + 2;
        for (Entity e : center.getWorld().getNearbyEntities(center, r, 16, r)) {
            if (!(e instanceof org.bukkit.entity.Enemy)) continue;
            var why = e.getEntitySpawnReason();
            if (why == CreatureSpawnEvent.SpawnReason.CUSTOM || why == CreatureSpawnEvent.SpawnReason.COMMAND) continue;
            Location l = e.getLocation();
            double dx = l.getX() - center.getX(), dz = l.getZ() - center.getZ();
            if (dx * dx + dz * dz > r * r || l.getY() < center.getY() - 12) continue;
            l.getWorld().spawnParticle(org.bukkit.Particle.POOF, l.add(0, 0.8, 0), 8, 0.3, 0.4, 0.3, 0.02);
            e.remove();
        }
    }
    // [기능:거점 몬스터 막기 끝]

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM || e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.COMMAND) return;
        if (e.getEntity() instanceof org.bukkit.entity.Monster && inBase(e.getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        Entity d = e.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Entity s) d = s;
        if (d instanceof Player && d != e.getEntity()) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (pl.game.started() || pl.game.phase == Game.Phase.END) return;
        Player p = e.getPlayer();
        if (p.hasPermission("harune.admin") || !e.hasChangedBlock()) return;
        if (!inBase(e.getTo()) && inBase(e.getFrom())) {
            e.setCancelled(true);
            p.sendActionBar(Component.text("시작 전에는 거점 밖으로 나갈 수 없습니다.", HPlugin.WARN));
        } else if (!inBase(e.getTo())) e.setTo(spawn());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        World.Environment to = e.getTo() == null || e.getTo().getWorld() == null ? null : e.getTo().getWorld().getEnvironment();
        if (to == World.Environment.NETHER && !pl.getConfig().getBoolean("game.allow-nether", true)
                || to == World.Environment.THE_END && !pl.getConfig().getBoolean("game.allow-end", false)) {
            e.setCancelled(true);
            pl.err(e.getPlayer(), "이번 행사에서는 들어갈 수 없는 곳입니다.");
        }
    }
}
