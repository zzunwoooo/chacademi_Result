package com.harune.dia;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 개인 기록. plugins/HaruneDiamond/players/<UUID>.yml. 접속하지 않은 사람도 순위에 들어가야 하므로 시작할 때 전부 읽는다 */
final class Store {
    static final class P {
        final UUID id;
        String name = "", nick = "";
        long delivered;      // 공동 목표에 넣은 다이아
        long reachedAt;      // 지금 납품 수에 도달한 시각 (같은 수면 먼저 도달한 사람이 위)
        boolean dirty;
        P(UUID id) { this.id = id; }
    }

    private final HPlugin pl;
    private final Map<UUID, P> all = new LinkedHashMap<>();

    Store(HPlugin pl) {
        this.pl = pl;
        File[] files = dir().listFiles((d, n) -> n.endsWith(".yml"));
        if (files != null) for (File f : files) {
            try {
                UUID id = UUID.fromString(f.getName().replace(".yml", ""));
                YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
                P p = new P(id);
                p.name = y.getString("name", "");
                p.nick = y.getString("nick", "");
                p.delivered = y.getLong("delivered");
                p.reachedAt = y.getLong("reached-at");
                all.put(id, p);
            } catch (IllegalArgumentException ignored) { }
        }
    }

    private File dir() {
        File d = new File(pl.getDataFolder(), "players");
        d.mkdirs();
        return d;
    }

    P get(Player p) {
        P r = all.computeIfAbsent(p.getUniqueId(), P::new);
        if (!p.getName().equals(r.name)) { r.name = p.getName(); r.dirty = true; }
        return r;
    }

    P get(UUID id) { return all.get(id); }

    Collection<P> list() { return all.values(); }

    void save(P p) {
        YamlConfiguration y = new YamlConfiguration();
        y.set("name", p.name);
        y.set("nick", p.nick);
        y.set("delivered", p.delivered);
        y.set("reached-at", p.reachedAt);
        try { y.save(new File(dir(), p.id + ".yml")); p.dirty = false; }
        catch (IOException e) { pl.getLogger().warning("기록 저장 실패 " + p.name + ": " + e.getMessage()); }
    }

    void saveAll() { for (P p : all.values()) if (p.dirty) save(p); }
}
