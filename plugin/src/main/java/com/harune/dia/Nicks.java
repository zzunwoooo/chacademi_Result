package com.harune.dia;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 한글 닉네임. 처음 접속했는데 닉네임이 없으면 닉네임 창(모드)을 띄운다. 모드가 없으면 /닉네임 안내.
 * 시작 뒤에는 본인이 바꿀 수 없다 (관리자 /닉네임변경 만).
 */
final class Nicks {
    private final HPlugin pl;

    Nicks(HPlugin pl) { this.pl = pl; }

    private int min() { return pl.getConfig().getInt("nickname.min", 2); }
    private int max() { return pl.getConfig().getInt("nickname.max", 8); }

    String rule() {
        return pl.getConfig().getString("nickname.rule-text", "한글·숫자 {min}~{max}글자")
                .replace("{min}", String.valueOf(min())).replace("{max}", String.valueOf(max()));
    }

    String of(Player p) {
        String n = pl.store.get(p).nick;
        return n == null || n.isBlank() ? p.getName() : n;
    }

    String of(Store.P r) { return r.nick == null || r.nick.isBlank() ? r.name : r.nick; }

    boolean has(Player p) {
        String n = pl.store.get(p).nick;
        return n != null && !n.isBlank();
    }

    private static String clean(String raw) {
        return raw == null ? "" : Normalizer.normalize(raw.strip(), Normalizer.Form.NFC);
    }

    String check(UUID self, String raw) {
        String n = clean(raw);
        int len = n.codePointCount(0, n.length());
        if (len < min() || len > max()) return min() + "~" + max() + "글자로 정해 주세요.";
        if (!Pattern.compile(pl.getConfig().getString("nickname.pattern", "^[가-힣0-9]+$")).matcher(n).matches())
            return "완성된 한글과 숫자만 쓸 수 있습니다.";
        String lower = n.toLowerCase(Locale.ROOT);
        for (String bad : pl.getConfig().getStringList("nickname.banned"))
            if (!bad.isBlank() && lower.contains(bad.toLowerCase(Locale.ROOT))) return "쓸 수 없는 단어가 들어 있습니다.";
        for (Store.P o : pl.store.list()) {
            if (o.id.equals(self)) continue;
            if (n.equalsIgnoreCase(o.nick) || n.equalsIgnoreCase(o.name)) return "이미 다른 사람이 쓰고 있는 이름입니다.";
        }
        return null;
    }

    boolean save(Player p, String raw) {
        if (has(p) && pl.game.phase != Game.Phase.WAIT && !p.hasPermission("harune.admin")) {
            fail(p, "시작한 뒤에는 닉네임을 바꿀 수 없습니다.");
            return false;
        }
        String err = check(p.getUniqueId(), raw);
        if (err != null) { fail(p, err); return false; }
        Store.P d = pl.store.get(p);
        d.nick = clean(raw);
        d.dirty = true;
        pl.store.save(d);
        pl.net.closeNick(p);
        pl.ranks.refresh(false);
        pl.tell(p, "닉네임을 " + d.nick + "(으)로 정했습니다.");
        return true;
    }

    private void fail(Player p, String reason) {
        if (pl.net.hasMod(p)) pl.net.nickError(p, reason); else pl.err(p, reason);
    }

    String adminSet(Player t, String raw) {
        Store.P d = pl.store.get(t);
        if (raw == null) d.nick = "";
        else {
            String err = check(t.getUniqueId(), raw);
            if (err != null) return err;
            d.nick = clean(raw);
        }
        d.dirty = true;
        pl.store.save(d);
        if (raw != null) pl.net.closeNick(t);
        pl.ranks.refresh(false);
        return null;
    }

    void open(Player p, boolean first) {
        if (pl.net.hasMod(p)) pl.net.openNick(p, first, pl.store.get(p).nick, rule(), max());
        else pl.tell(p, "닉네임을 정해 주세요: /닉네임 <이름>  (" + rule() + ")");
    }

    void promptIfNeeded(Player p) {
        if (pl.game.phase == Game.Phase.END) return;   // [기능:오류 시험 고침] 끝난 뒤엔 결과 화면 위에 닉네임 창을 띄우지 않음
        if (!has(p) && pl.participant(p) && pl.getConfig().getBoolean("nickname.force-on-join", true)) open(p, true);
    }

    Player find(String nameOrNick) {
        if (nameOrNick == null) return null;
        for (Player o : Bukkit.getOnlinePlayers())
            if (nameOrNick.equalsIgnoreCase(pl.store.get(o).nick) || nameOrNick.equalsIgnoreCase(o.getName())) return o;
        return null;
    }

    /** 접속하지 않은 사람까지 닉네임·계정 이름으로 찾는다 */
    Store.P findRec(String nameOrNick) {
        for (Store.P o : pl.store.list())
            if (nameOrNick.equalsIgnoreCase(o.nick) || nameOrNick.equalsIgnoreCase(o.name)) return o;
        return null;
    }
}
