package com.harune.dia;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 명령어 (기획 11장) */
final class Cmd implements CommandExecutor, TabCompleter {
    private final HPlugin pl;

    Cmd(HPlugin pl) { this.pl = pl; }

    private void ok(CommandSender s, String text) { if (s instanceof Player p) pl.tell(p, text); else s.sendMessage(text); }
    private void no(CommandSender s, String text) { if (s instanceof Player p) pl.err(p, text); else s.sendMessage(text); }

    private static Long num(String s) {
        try { return Long.parseLong(s.replace(",", "")); } catch (NumberFormatException e) { return null; }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        switch (c.getName()) {
            case "납품" -> {
                if (!(s instanceof Player p)) return true;
                if (a.length == 0 || a[0].equals("전부")) pl.base.deliver(p, -1);
                else { Long n = num(a[0]); if (n == null || n <= 0) no(s, "사용법: /납품 [개수]  (1개 이상)"); else pl.base.deliver(p, n); }
            }
            case "순위" -> pl.ranks.printTop(s, 30);
            case "닉네임" -> {
                if (!(s instanceof Player p)) return true;
                if (a.length == 0) pl.nicks.open(p, false); else pl.nicks.save(p, String.join("", a));
            }
            case "명령어" -> help(s);
            case "시작" -> { String e = pl.game.start(); if (e != null) no(s, e); else ok(s, "10초 뒤 시작합니다."); }
            case "일시정지" -> { String e = pl.game.togglePause(); if (e != null) no(s, e); }
            case "남은시간" -> {
                Long m = a.length > 0 ? num(a[0]) : null;
                if (m == null) { no(s, "사용법: /남은시간 <분>  (지금 " + Game.fmt(pl.game.remain) + ")"); return true; }
                pl.game.remain = Math.max(0, m * 60);
                pl.game.save();
                pl.game.pushAll();
                ok(s, "남은 제한 시간을 " + Game.fmt(pl.game.remain) + "(으)로 바꿨습니다.");
            }
            case "목표설정" -> {
                Long n = a.length > 0 ? num(a[0]) : null;
                if (n == null) { no(s, "사용법: /목표설정 <개수>  (지금 " + pl.game.goal + ")"); return true; }
                pl.game.setGoal(n);
                pl.allNotice("운영자가 목표를 " + pl.game.goal + "개로 바꿨습니다.");
            }
            case "납품추가" -> {
                Long n = a.length > 0 ? num(a[0]) : null;
                if (n == null) { no(s, "사용법: /납품추가 <개수> [닉네임]  (음수 가능)"); return true; }
                if (a.length > 1) {
                    Store.P r = pl.nicks.findRec(a[1]);
                    if (r == null) { no(s, "찾을 수 없는 사람입니다: " + a[1]); return true; }
                    pl.game.addDelivered(null, r, n);
                    ok(s, pl.nicks.of(r) + " 납품 " + (n >= 0 ? "+" : "") + n + " → 개인 " + r.delivered + " / 전체 " + pl.game.delivered);
                } else {
                    pl.game.delivered = Math.max(0, pl.game.delivered + n);
                    pl.game.checkGrace();
                    pl.game.save();
                    pl.game.pushAll();
                    pl.ranks.updateBoard();
                    ok(s, "전체 납품 " + (n >= 0 ? "+" : "") + n + " → " + pl.game.delivered + " (개인 기록은 그대로)");
                }
            }
            case "기여도초기화" -> { pl.game.resetContrib(); ok(s, "전원의 납품 기록과 전체 납품 수를 0으로 되돌렸습니다."); }
            case "후원" -> manual(s, a);
            case "이벤트" -> event(s, a);
            case "닉네임변경" -> {
                if (a.length < 2) { no(s, "사용법: /닉네임변경 <대상> <이름|해제>"); return true; }
                Player t = pl.nicks.find(a[0]);
                if (t == null) { no(s, "접속 중인 사람만 바꿀 수 있습니다: " + a[0]); return true; }
                String err = pl.nicks.adminSet(t, a[1].equals("해제") ? null : a[1]);
                if (err != null) no(s, err); else ok(s, t.getName() + " 닉네임 → " + pl.nick(t));
            }
            case "서열갱신" -> { pl.ranks.refresh(false); ok(s, "칭호와 순위판을 다시 계산했습니다."); }
            case "하루네" -> admin(s, a);
            default -> { }
        }
        return true;
    }

    private void help(CommandSender s) {
        ok(s, "/납품 [개수] · 거점에서 다이아 납품 (개수를 빼면 전부)");
        ok(s, "/순위 · 전체 납품 순위");
        ok(s, "/닉네임 <이름> · 표시 닉네임 등록 (시작 전)");
        if (s.hasPermission("harune.admin")) {
            ok(s, "관리: /시작 · /일시정지 · /남은시간 <분> · /목표설정 <개수> · /납품추가 <개수> [닉]");
            ok(s, "관리: /기여도초기화 · /후원 <후원자> <스트리머> <개수> · /이벤트 <이름> [닉]");
            ok(s, "관리: /닉네임변경 <대상> <이름|해제> · /서열갱신 · /하루네 도움말");
        }
    }

    private void manual(CommandSender s, String[] a) {
        if (!s.hasPermission("harune.admin") && !pl.getConfig().getBoolean("donation.manual-for-all", false)) { no(s, "관리자만 쓸 수 있는 명령입니다."); return; }
        if (a.length < 3) { no(s, "사용법: /후원 <후원자> <스트리머> <개수>  (개수: " + String.join(", ", Don.NAMES.keySet().stream().map(String::valueOf).toList()) + ")"); return; }
        Long n = num(a[2]);
        if (n == null || n > Integer.MAX_VALUE || n < 0 || !pl.don.accepts(n.intValue())) { no(s, "표에 있는 개수만 됩니다: " + String.join(", ", Don.NAMES.keySet().stream().map(String::valueOf).toList())); return; }
        UUID id;
        String nick;
        Player t = pl.nicks.find(a[1]);
        if (t != null) { id = t.getUniqueId(); nick = pl.nick(t); }
        else {
            Store.P r = pl.nicks.findRec(a[1]);
            if (r != null) { id = r.id; nick = pl.nicks.of(r); }
            else if (Don.isGlobal(n.intValue())) { id = null; nick = "전체"; }   // 전체 대상 후원은 스트리머 이름이 없어도 됨
            else { no(s, "찾을 수 없는 스트리머입니다: " + a[1]); return; }
        }
        pl.don.enqueue(a[0], id, nick, n.intValue(), true);
        ok(s, "후원을 대기열에 넣었습니다: " + a[0] + " → " + nick + " " + n + "개 (" + Don.NAMES.get(n.intValue()) + ")");
    }

    private void event(CommandSender s, String[] a) {
        if (a.length == 0) {
            ok(s, "개인: " + String.join(", ", pl.harass.personal.values().stream().map(e -> e.label().replace(" ", "")).toList()));
            ok(s, "단체: " + String.join(", ", pl.harass.group.values().stream().map(e -> e.label().replace(" ", "")).toList()));
            return;
        }
        String key = a[0].replace(" ", "");
        for (Harass.Ev e : pl.harass.personal.values()) if (e.id().equals(key) || e.label().replace(" ", "").equals(key)) {
            Player t = a.length > 1 ? pl.nicks.find(a[1]) : s instanceof Player p ? p : null;
            if (t == null) { no(s, "대상을 찾을 수 없습니다."); return; }
            pl.harass.personal(t, e.id());
            pl.net.bannerAll("운영", 0, "괴롭히기 · " + e.label(), "bad", "icons/" + e.id(), pl.nick(t));
            ok(s, e.label() + " → " + pl.nick(t));
            return;
        }
        for (Harass.Ev e : pl.harass.group.values()) if (e.id().equals(key) || e.label().replace(" ", "").equals(key)) {
            pl.harass.group(e.id());
            pl.net.bannerAll("운영", 0, "단체 괴롭히기 · " + e.label(), "bad", "icons/" + e.id(), "");
            ok(s, "단체 " + e.label() + " 발동");
            return;
        }
        no(s, "모르는 이벤트입니다. /이벤트 로 목록을 보세요.");
    }

    private void admin(CommandSender s, String[] a) {
        String sub = a.length == 0 ? "도움말" : a[0];
        switch (sub) {
            case "거점짓기" -> {
                if (s instanceof Player p) { ok(s, pl.base.build(p)); return; }
                org.bukkit.Location sp = Bukkit.getWorlds().get(0).getSpawnLocation();
                Long x = a.length >= 3 ? num(a[1]) : Long.valueOf(sp.getBlockX()), z = a.length >= 3 ? num(a[2]) : Long.valueOf(sp.getBlockZ());
                if (x == null || z == null) { no(s, "좌표는 숫자로"); return; }
                org.bukkit.World w = Bukkit.getWorlds().get(0);
                org.bukkit.block.Block top = w.getHighestBlockAt(x.intValue(), z.intValue(), org.bukkit.HeightMap.MOTION_BLOCKING_NO_LEAVES);
                ok(s, pl.base.build(top.getLocation().add(0, 1, 0)));
            }
            case "리로드" -> { pl.reload(); ok(s, "설정을 다시 읽었습니다."); }
            case "인챈트" -> {
                if (!(s instanceof Player p) || a.length < 2) { no(s, "사용법: /하루네 인챈트 <이름> [단계]  (손에 든 곡괭이)"); return; }
                Long l = a.length > 2 ? num(a[2]) : Long.valueOf(1L);
                ok(s, pl.ench.give(p, a[1], l == null ? 1 : l.intValue()));
            }
            case "강화" -> {
                if (!(s instanceof Player p)) return;
                if (!Ench.pickaxe(p.getInventory().getItemInMainHand())) { no(s, "곡괭이를 들고 쓰세요."); return; }
                ok(s, "강화 시험: " + pl.ench.stationRoll(p.getInventory().getItemInMainHand())[0]);
            }
            case "초기화" -> {
                if (a.length < 2 || !a[1].equals("확인")) { no(s, "행사 전 시험 기록을 지우고 처음 상태로 돌립니다. /하루네 초기화 확인"); return; }
                pl.don.clear();
                pl.game.resetAll();
                ok(s, "처음 상태로 돌렸습니다. (목표 " + pl.game.goal + ", 제한 시간 " + Game.fmt(pl.game.remain) + ", 시작 전)");
            }
            case "대기열비우기" -> { pl.don.clear(); ok(s, "후원 대기열을 비웠습니다."); }
            case "광산메우기" -> ok(s, pl.base.fillMine());   // [기능:광산 입구 없애기]
            case "상태" -> {
                Game g = pl.game;
                ok(s, "단계 " + g.phase + " · 납품 " + g.delivered + " / 목표 " + g.goal + " · 남은 " + Game.fmt(g.remain)
                        + (g.grace >= 0 ? " · 유예 " + Game.fmt(g.grace) : "") + " · 대기열 " + pl.don.size() + "건");
            }
            case "시험" -> selfTest(s);
            default -> {
                ok(s, "/하루네 거점짓기 · 서 있는 자리에 거점을 짓습니다");
                ok(s, "/하루네 리로드 · 설정 다시 읽기");
                ok(s, "/하루네 인챈트 <이름> [단계] · 손에 든 곡괭이에 커스텀 인챈트 붙이기 (시험용)");
                ok(s, "/하루네 강화 · 강화대 뽑기를 다이아 없이 한 번 (시험용)");
                ok(s, "/하루네 상태 · 진행 상태");
                ok(s, "/하루네 대기열비우기 · 후원 대기열 비우기");
                ok(s, "/하루네 초기화 확인 · 시험 기록을 지우고 시작 전 상태로");
            }
        }
    }

    /** 콘솔 점검: 이벤트·후원 표가 다 들어 있는지 */
    private void selfTest(CommandSender s) {
        ok(s, "개인 이벤트 " + pl.harass.personal.size() + "종 · 단체 이벤트 " + pl.harass.group.size() + "종 · 커스텀 인챈트 " + Ench.CE.values().length + "종 · 후원 " + Don.NAMES.size() + "종");
        ok(s, "교환소 " + pl.shop.goods.size() + "품목 · 거점 " + (pl.base.spawn() == null ? "없음" : pl.base.spawn().toVector()) + " · Citizens " + (Bukkit.getPluginManager().getPlugin("Citizens") != null));
        // 강화 확률 대략 확인 (1만 번)
        int[] hit = new int[4];
        for (int i = 0; i < 10000; i++) {
            org.bukkit.inventory.ItemStack it = new org.bukkit.inventory.ItemStack(org.bukkit.Material.DIAMOND_PICKAXE);
            String r = pl.ench.stationRoll(it)[0];
            if (r.startsWith("효율")) hit[0]++; else if (r.startsWith("내구성")) hit[1]++; else if (r.startsWith("행운")) hit[2]++; else hit[3]++;
        }
        ok(s, "강화 1만 번: 효율 " + hit[0] / 100.0 + "% · 내구성 " + hit[1] / 100.0 + "% · 행운 " + hit[2] / 100.0 + "% · 커스텀 " + hit[3] / 100.0 + "%");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String last = a.length == 0 ? "" : a[a.length - 1];
        switch (c.getName()) {
            case "이벤트" -> {
                if (a.length == 1) {
                    for (Harass.Ev e : pl.harass.personal.values()) out.add(e.label().replace(" ", ""));
                    for (Harass.Ev e : pl.harass.group.values()) out.add(e.label().replace(" ", ""));
                } else if (a.length == 2) for (Player p : Bukkit.getOnlinePlayers()) out.add(pl.nick(p));
            }
            case "후원" -> {
                if (a.length == 2) for (Player p : Bukkit.getOnlinePlayers()) out.add(pl.nick(p));
                if (a.length == 3) for (int n : Don.NAMES.keySet()) out.add(String.valueOf(n));
            }
            case "납품추가", "닉네임변경" -> { if (a.length == (c.getName().equals("납품추가") ? 2 : 1)) for (Player p : Bukkit.getOnlinePlayers()) out.add(pl.nick(p)); }
            case "하루네" -> {
                if (a.length == 1) out.addAll(List.of("거점짓기", "리로드", "인챈트", "강화", "상태", "대기열비우기", "초기화", "시험", "광산메우기"));
                else if (a.length == 2 && a[0].equals("인챈트")) for (Ench.CE ce : Ench.CE.values()) out.add(ce.label.replace(" ", ""));
            }
            default -> { }
        }
        out.removeIf(x -> !x.startsWith(last));
        return out;
    }
}
