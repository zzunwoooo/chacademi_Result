package com.harune.dia;

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 명령어 (기획 11장)
 * [기능:명령어 정리 시작] 12/21 — 관리 보조 명령은 /하루네 아래로 모음, 자동완성에 설명 말풍선,
 * 닉네임은 한글 닉·마크 아이디 어느 쪽으로 쳐도 한글 닉으로 채워짐(접속 안 한 참가자 포함).
 */
final class Cmd implements CommandExecutor, TabCompleter, Listener {
    private final HPlugin pl;

    Cmd(HPlugin pl) { this.pl = pl; }

    /** 플레이어 명령 */
    static final Set<String> PLAYER = Set.of("납품", "순위", "닉네임", "명령어");
    /** 관리 명령 (기획안의 운영 명령) */
    static final Set<String> ADMIN = Set.of("시작", "일시정지", "남은시간", "목표설정", "납품추가", "기여도초기화", "후원", "하루네");

    /** /하루네 아래 명령: 이름 → { 사용법, 설명 } */
    static final Map<String, String[]> SUB = new LinkedHashMap<>();
    static {
        SUB.put("상태", new String[]{"/하루네 상태", "단계·납품·목표·남은 시간·대기 중 후원"});
        SUB.put("이벤트", new String[]{"/하루네 이벤트 <이름> [대상]", "괴롭히기 하나를 바로 발동 (시험용)"});
        SUB.put("닉네임", new String[]{"/하루네 닉네임 <대상> <이름|해제>", "닉네임 강제 변경"});
        SUB.put("서열갱신", new String[]{"/하루네 서열갱신", "칭호·순위판 다시 계산"});
        SUB.put("인챈트", new String[]{"/하루네 인챈트 <이름> [단계]", "손에 든 곡괭이에 커스텀 인챈트 (시험용)"});
        SUB.put("강화", new String[]{"/하루네 강화", "강화대 뽑기 1회, 다이아 안 씀 (시험용)"});
        SUB.put("대기열비우기", new String[]{"/하루네 대기열비우기", "쌓인 후원 대기열 비우기"});
        SUB.put("리로드", new String[]{"/하루네 리로드", "설정 다시 읽기"});
        SUB.put("거점짓기", new String[]{"/하루네 거점짓기", "서 있는 자리에 거점 짓기"});
        SUB.put("광산메우기", new String[]{"/하루네 광산메우기", "옛 광산 입구 굴 메우기"});
        SUB.put("시험", new String[]{"/하루네 시험", "이벤트·후원·인챈트 표 점검"});
        SUB.put("초기화", new String[]{"/하루네 초기화 확인", "시험 기록을 지우고 시작 전 상태로"});
    }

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
                else { Long n = num(a[0]); if (n == null || n <= 0) no(s, "사용법: /납품 [개수]  (빼면 전부)"); else pl.base.deliver(p, n); }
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
                if (n == null) { no(s, "사용법: /납품추가 <개수> [대상]  (빼려면 -개수)"); return true; }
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
            case "기여도초기화" -> {
                if (a.length < 1 || !a[0].equals("확인")) { no(s, "전원의 납품 기록과 전체 납품 수를 0으로 되돌립니다. /기여도초기화 확인"); return true; }
                pl.game.resetContrib(); ok(s, "전원의 납품 기록과 전체 납품 수를 0으로 되돌렸습니다.");
            }
            case "후원" -> manual(s, a);
            case "하루네" -> admin(s, a);
            default -> { }
        }
        return true;
    }

    // ── 도움말 ──────────────────────────────────────────────
    private Component cmdLine(String usage, String desc, TextColor c) {
        String fill = usage.replaceAll(" [<\\[].*$", "") + " ";
        return Component.text("  " + usage, c)
                .clickEvent(ClickEvent.suggestCommand(fill))
                .hoverEvent(HoverEvent.showText(Component.text(desc + "\n눌러서 입력창에 넣기", NamedTextColor.GRAY)))
                .append(Component.text("  " + desc, NamedTextColor.GRAY));
    }

    private void help(CommandSender s) {
        TextColor head = HPlugin.GOLD, me = HPlugin.DIA, ad = TextColor.color(0xF0B27A);
        s.sendMessage(HPlugin.line("⁙", "명령어 (눌러서 입력)", head));
        s.sendMessage(cmdLine("/납품 [개수]", "거점에서 다이아 납품, 개수를 빼면 전부", me));
        s.sendMessage(cmdLine("/순위", "전체 납품 순위", me));
        s.sendMessage(cmdLine("/닉네임 [이름]", "표시 닉네임 등록, 시작 전에만", me));
        if (!s.hasPermission("harune.admin")) return;
        s.sendMessage(HPlugin.line("⁙", "진행 (관리)", head));
        s.sendMessage(cmdLine("/시작", "10초 카운트다운 뒤 시작", ad));
        s.sendMessage(cmdLine("/일시정지", "멈춤, 다시 치면 이어서", ad));
        s.sendMessage(cmdLine("/남은시간 <분>", "남은 제한 시간 바꾸기", ad));
        s.sendMessage(cmdLine("/목표설정 <개수>", "목표 다이아 바꾸기", ad));
        s.sendMessage(cmdLine("/납품추가 <개수> [대상]", "납품 수 더하기·빼기, 대상을 넣으면 그 사람 기록도", ad));
        s.sendMessage(cmdLine("/후원 <후원자> <대상> <개수>", "후원 직접 넣기 (API 누락 때)", ad));
        s.sendMessage(cmdLine("/기여도초기화 확인", "전원 납품 기록을 0으로", ad));
        s.sendMessage(HPlugin.line("⁙", "운영 도구 (/하루네)", head));
        for (String[] v : SUB.values()) s.sendMessage(cmdLine(v[0], v[1], ad));
    }

    private void manual(CommandSender s, String[] a) {
        if (!s.hasPermission("harune.admin") && !pl.getConfig().getBoolean("donation.manual-for-all", false)) { no(s, "관리자만 쓸 수 있는 명령입니다."); return; }
        if (a.length < 3) { no(s, "사용법: /후원 <후원자> <대상> <개수>  (개수: " + String.join(", ", Don.NAMES.keySet().stream().map(String::valueOf).toList()) + ")"); return; }
        Long n = num(a[2]);
        if (n == null || n > Integer.MAX_VALUE || n < 0 || !pl.don.accepts(n.intValue())) { no(s, "표에 있는 개수만 됩니다: " + String.join(", ", Don.NAMES.keySet().stream().map(String::valueOf).toList())); return; }
        UUID id;
        String nick;
        Player t = pl.nicks.find(a[1]);
        if (t != null) { id = t.getUniqueId(); nick = pl.nick(t); }
        else {
            Store.P r = pl.nicks.findRec(a[1]);
            if (r != null) { id = r.id; nick = pl.nicks.of(r); }
            else if (Don.isGlobal(n.intValue())) { id = null; nick = "전체"; }   // 전체 대상 후원은 대상 이름이 없어도 됨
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
            if (t == null) { no(s, "대상을 찾을 수 없습니다. (접속 중인 사람만)"); return; }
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
        no(s, "모르는 이벤트입니다. /하루네 이벤트 로 목록을 보세요.");
    }

    private void admin(CommandSender s, String[] a) {
        String sub = a.length == 0 ? "도움말" : a[0];
        String[] r = a.length > 1 ? java.util.Arrays.copyOfRange(a, 1, a.length) : new String[0];
        switch (sub) {
            case "상태" -> {
                Game g = pl.game;
                ok(s, "단계 " + g.phase + " · 납품 " + g.delivered + " / 목표 " + g.goal + " · 남은 " + Game.fmt(g.remain)
                        + (g.grace >= 0 ? " · 유예 " + Game.fmt(g.grace) : "") + " · 대기열 " + pl.don.size() + "건");
            }
            case "이벤트" -> event(s, r);
            case "닉네임" -> {
                if (r.length < 2) { no(s, "사용법: /하루네 닉네임 <대상> <이름|해제>"); return; }
                Player t = pl.nicks.find(r[0]);
                if (t == null) { no(s, "접속 중인 사람만 바꿀 수 있습니다: " + r[0]); return; }
                String err = pl.nicks.adminSet(t, r[1].equals("해제") ? null : r[1]);
                if (err != null) no(s, err); else ok(s, t.getName() + " 닉네임 → " + pl.nick(t));
            }
            case "서열갱신" -> { pl.ranks.refresh(false); ok(s, "칭호와 순위판을 다시 계산했습니다."); }
            case "거점짓기" -> {
                if (s instanceof Player p) { ok(s, pl.base.build(p)); return; }
                org.bukkit.Location sp = Bukkit.getWorlds().get(0).getSpawnLocation();
                Long x = r.length >= 2 ? num(r[0]) : Long.valueOf(sp.getBlockX()), z = r.length >= 2 ? num(r[1]) : Long.valueOf(sp.getBlockZ());
                if (x == null || z == null) { no(s, "좌표는 숫자로"); return; }
                org.bukkit.World w = Bukkit.getWorlds().get(0);
                org.bukkit.block.Block top = w.getHighestBlockAt(x.intValue(), z.intValue(), org.bukkit.HeightMap.MOTION_BLOCKING_NO_LEAVES);
                ok(s, pl.base.build(top.getLocation().add(0, 1, 0)));
            }
            case "리로드" -> { pl.reload(); ok(s, "설정을 다시 읽었습니다."); }
            case "인챈트" -> {
                if (!(s instanceof Player p) || r.length < 1) { no(s, "사용법: /하루네 인챈트 <이름> [단계]  (손에 든 곡괭이)"); return; }
                Long l = r.length > 1 ? num(r[1]) : Long.valueOf(1L);
                ok(s, pl.ench.give(p, r[0], l == null ? 1 : l.intValue()));
            }
            case "강화" -> {
                if (!(s instanceof Player p)) return;
                if (!Ench.pickaxe(p.getInventory().getItemInMainHand())) { no(s, "곡괭이를 들고 쓰세요."); return; }
                ok(s, "강화 시험: " + pl.ench.stationRoll(p.getInventory().getItemInMainHand())[0]);
            }
            case "초기화" -> {
                if (r.length < 1 || !r[0].equals("확인")) { no(s, "행사 전 시험 기록을 지우고 처음 상태로 돌립니다. /하루네 초기화 확인"); return; }
                pl.don.clear();
                pl.game.resetAll();
                ok(s, "처음 상태로 돌렸습니다. (목표 " + pl.game.goal + ", 제한 시간 " + Game.fmt(pl.game.remain) + ", 시작 전)");
            }
            case "대기열비우기" -> { pl.don.clear(); ok(s, "후원 대기열을 비웠습니다."); }
            case "광산메우기" -> ok(s, pl.base.fillMine());   // [기능:광산 입구 없애기]
            case "시험" -> selfTest(s);
            default -> {
                s.sendMessage(HPlugin.line("⁙", "운영 도구 (눌러서 입력)", HPlugin.GOLD));
                for (String[] v : SUB.values()) s.sendMessage(cmdLine(v[0], v[1], TextColor.color(0xF0B27A)));
            }
        }
    }

    /** 콘솔 점검: 이벤트·후원 표가 다 들어 있는지 */
    private void selfTest(CommandSender s) {
        ok(s, "개인 이벤트 " + pl.harass.personal.size() + "종 · 단체 이벤트 " + pl.harass.group.size() + "종 · 커스텀 인챈트 " + Ench.CE.values().length + "종 · 후원 " + Don.NAMES.size() + "종");
        ok(s, "교환소 " + pl.shop.goods.size() + "품목 · 거점 " + (pl.base.spawn() == null ? "없음" : pl.base.spawn().toVector()) + " · Citizens " + (Bukkit.getPluginManager().getPlugin("Citizens") != null));
        int[] hit = new int[4];
        for (int i = 0; i < 10000; i++) {
            org.bukkit.inventory.ItemStack it = new org.bukkit.inventory.ItemStack(org.bukkit.Material.DIAMOND_PICKAXE);
            String r = pl.ench.stationRoll(it)[0];
            if (r.startsWith("효율")) hit[0]++; else if (r.startsWith("내구성")) hit[1]++; else if (r.startsWith("행운")) hit[2]++; else hit[3]++;
        }
        ok(s, "강화 1만 번: 효율 " + hit[0] / 100.0 + "% · 내구성 " + hit[1] / 100.0 + "% · 행운 " + hit[2] / 100.0 + "% · 커스텀 " + hit[3] / 100.0 + "%");
    }

    // ── 자동완성 ────────────────────────────────────────────
    /** 자동완성 한 줄: 채울 글자 + 마우스를 올리면 뜨는 설명 */
    record Sug(String text, String tip) { }

    static String norm(String s) { return s == null ? "" : Normalizer.normalize(s, Normalizer.Form.NFC).toLowerCase(Locale.ROOT); }

    /** 닉네임 후보: 접속 중 + 기록 있는 참가자. 한글 닉·마크 아이디 어느 쪽을 쳐도 한글 닉으로 채움 */
    private void nicks(List<Sug> out, String typed, boolean withAll) {
        String t = norm(typed);
        Map<UUID, Sug> seen = new LinkedHashMap<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            String n = pl.nick(p);
            if (t.isEmpty() || norm(n).contains(t) || norm(p.getName()).startsWith(t))
                seen.put(p.getUniqueId(), new Sug(n, p.getName() + " · 접속 중"));
        }
        for (Store.P r : new ArrayList<>(pl.store.list())) {
            if (seen.containsKey(r.id)) continue;
            String n = pl.nicks.of(r);
            if (n == null || n.isBlank()) continue;
            if (t.isEmpty() || norm(n).contains(t) || norm(r.name).startsWith(t))
                seen.put(r.id, new Sug(n, r.name + " · 접속 안 함 · 납품 " + r.delivered));
        }
        out.addAll(seen.values());
        if (withAll && "전체".startsWith(typed)) out.add(new Sug("전체", "전원 대상 후원일 때"));
    }

    private static void opts(List<Sug> out, String typed, Object... pairs) {
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            String v = String.valueOf(pairs[i]);
            if (v.startsWith(typed)) out.add(new Sug(v, String.valueOf(pairs[i + 1])));
        }
    }

    /** 명령 이름 + 지금까지 친 칸 → 후보 */
    List<Sug> suggest(CommandSender s, String cmd, String[] a) {
        List<Sug> out = new ArrayList<>();
        if (a.length == 0) return out;
        String last = a[a.length - 1];
        int n = a.length;
        if (ADMIN.contains(cmd) && !s.hasPermission("harune.admin")
                && !(cmd.equals("후원") && pl.getConfig().getBoolean("donation.manual-for-all", false))) return out;
        switch (cmd) {
            case "납품" -> { if (n == 1) opts(out, last, "전부", "가진 다이아 전부 (블록은 9개)", "64", "64개만", "10", "10개만"); }
            case "남은시간" -> { if (n == 1) opts(out, last, "480", "8시간 (처음 값)", "60", "1시간", "30", "30분", "10", "10분", "0", "바로 끝"); }
            case "목표설정" -> {
                if (n == 1) {
                    long g = pl.game.goal;
                    opts(out, last, g, "지금 목표", g + 10, "지금 +10", Math.max(1, g - 10), "지금 -10", 100, "처음 값");
                }
            }
            case "납품추가" -> {
                if (n == 1) opts(out, last, "1", "1개 더하기", "10", "10개 더하기", "-1", "1개 빼기", "-10", "10개 빼기");
                else if (n == 2) nicks(out, last, false);
            }
            case "기여도초기화" -> { if (n == 1) opts(out, last, "확인", "정말 0으로 되돌리기"); }
            case "후원" -> {
                if (n == 1) opts(out, last, "운영", "후원자 이름 (아무 글자나)");
                else if (n == 2) nicks(out, last, true);
                else if (n == 3) for (Map.Entry<Integer, String> e : Don.NAMES.entrySet())
                    opts(out, last, e.getKey(), e.getValue() + (Don.isGlobal(e.getKey()) ? " · 전원" : " · 받은 사람"));
            }
            case "하루네" -> {
                if (n == 1) { for (Map.Entry<String, String[]> e : SUB.entrySet()) opts(out, last, e.getKey(), e.getValue()[1]); }
                else switch (a[0]) {
                    case "이벤트" -> {
                        if (n == 2) {
                            for (Harass.Ev e : pl.harass.personal.values()) opts(out, last, e.label().replace(" ", ""), "개인 괴롭히기");
                            for (Harass.Ev e : pl.harass.group.values()) opts(out, last, e.label().replace(" ", ""), "단체 괴롭히기 · 전원");
                        } else if (n == 3) {
                            boolean personal = pl.harass.personal.values().stream().anyMatch(e -> e.label().replace(" ", "").equals(a[1]));
                            if (personal) nicks(out, last, false);
                        }
                    }
                    case "닉네임" -> {
                        if (n == 2) nicks(out, last, false);
                        else if (n == 3) opts(out, last, "해제", "닉네임 지우고 마크 아이디로");
                    }
                    case "인챈트" -> {
                        if (n == 2) for (Ench.CE ce : Ench.CE.values()) opts(out, last, ce.label.replace(" ", ""), "최대 " + ce.max + "단계");
                        else if (n == 3) {
                            Ench.CE ce = Ench.CE.of(a[1]);
                            for (int i = 1; ce != null && i <= ce.max; i++) opts(out, last, i, i + "단계");
                        }
                    }
                    case "초기화" -> { if (n == 2) opts(out, last, "확인", "정말 시작 전 상태로"); }
                    default -> { }
                }
            }
            default -> { }
        }
        return out;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        return suggest(s, c.getName(), a).stream().map(Sug::text).toList();
    }

    /** 페이퍼 자동완성: 후보마다 설명 말풍선을 붙임 */
    @EventHandler
    public void onAsyncTab(AsyncTabCompleteEvent e) {
        if (!e.isCommand()) return;
        String buf = e.getBuffer();
        if (!buf.startsWith("/")) return;
        String[] parts = buf.substring(1).split(" ", -1);
        if (parts.length < 2) return;   // 명령 이름은 서버 기본 목록에 맡김
        String cmd = parts[0].substring(parts[0].indexOf(':') + 1);
        if (!PLAYER.contains(cmd) && !ADMIN.contains(cmd)) return;
        String[] a = java.util.Arrays.copyOfRange(parts, 1, parts.length);
        List<AsyncTabCompleteEvent.Completion> list = new ArrayList<>();
        try {
            for (Sug g : suggest(e.getSender(), cmd, a))
                list.add(AsyncTabCompleteEvent.Completion.completion(g.text(), Component.text(g.tip())));
        } catch (Throwable ignored) { return; }   // 비동기라 목록이 바뀌는 순간이면 기본 자동완성으로
        e.completions(list);
        e.setHandled(true);
    }

    /** 명령 목록에서 'harunediamond:납품' 같은 겹친 이름 숨기기 */
    @EventHandler
    public void onCommandList(PlayerCommandSendEvent e) {
        e.getCommands().removeIf(n -> n.contains(":"));
    }
    // [기능:명령어 정리 끝]
}
