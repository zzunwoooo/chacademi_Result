package com.harune.client;

import com.harune.ui.HudUi;
import com.harune.ui.St;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.util.Identifier;

/**
 * 하루네 연대책임 다이아서버 클라이언트 모드.
 * 서버가 보내는 신호를 받아 St 에 적고, ui/HudUi 가 그린다.
 * 서버에 연결되면 1초마다 "hello" 를 보내 모드가 있다고 알린다 → 서버는 보스바 대신 신호를 보낸다.
 */
public final class HaruneClient implements ClientModInitializer {
    private static int helloTick;
    /** 처음 닉네임 창 정보 {지금 이름, 규칙, 최대 글자}. 다른 화면에 덮여 닫혀도 다시 띄운다 */
    private static String[] firstNick;
    private static final McG HUD_G = new McG();
    private static final Identifier LOCK = Identifier.of("harune", "textures/ui/icons/seal.png");

    @Override
    public void onInitializeClient() {
        com.harune.ui.St.minimap = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("journeymap");   // [기능:12/21 수정사항]
        PayloadTypeRegistry.playS2C().register(JsonPayload.ID, JsonPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(JsonPayload.ID, JsonPayload.CODEC);

        ClientPlayNetworking.registerGlobalReceiver(JsonPayload.ID, (payload, context) -> {
            final String json = payload.json();
            context.client().execute(() -> handle(context.client(), json));
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> { St.clear(); helloTick = 0; firstNick = null; });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { St.clear(); firstNick = null; });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player != null && !St.has && helloTick++ % 20 == 0 && ClientPlayNetworking.canSend(JsonPayload.ID)) {
                JsonObject o = new JsonObject();
                o.addProperty("t", "hello");
                ClientPlayNetworking.send(new JsonPayload(o.toString()));
            }
            if (firstNick != null && client.player != null && client.currentScreen == null)
                client.setScreen(new NickScreen(true, firstNick[0], firstNick[1], Integer.parseInt(firstNick[2])));
        });

        HudRenderCallback.EVENT.register((ctx, tick) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (!St.has || mc.player == null || mc.options.hudHidden || mc.currentScreen instanceof NickScreen) return;
            vanillaEffects(mc);
            HudUi.draw(HUD_G.begin(ctx));
        });
    }

    // [기능:바닐라 효과 목록 시작] 바닐라 아이콘은 숨기고 이름·남은 시간을 모드 목록으로
    public static void vanillaEffects(MinecraftClient mc) {
        St.vfx.clear();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (net.minecraft.entity.effect.StatusEffectInstance e : mc.player.getStatusEffects()) {
            if (!e.shouldShowIcon()) continue;
            String n = e.getEffectType().value().getName().getString();
            if (e.getAmplifier() > 0) n += " " + (e.getAmplifier() + 1);
            long ms = e.isInfinite() ? -1 : e.getDuration() * 50L;
            long max = Math.max(ms, St.vfxMax.getOrDefault(n, 0L));
            St.vfxMax.put(n, max);
            seen.add(n);
            St.vfx.add(new St.VFx(n, ms, max));
        }
        St.vfxMax.keySet().retainAll(seen);
    }
    // [기능:바닐라 효과 목록 끝]

    /** 「칸 봉인」: 잠긴 핫바 칸 위에 붉은 막과 자물쇠 */
    // [기능:오류 시험 고침] 핫바를 다 그린 뒤(HudHideMixin) 맨 앞에 그림 — 전에는 핫바에 가려 안 보였음
    public static void sealedSlots(DrawContext ctx) {
        long now = System.currentTimeMillis();
        if (!St.has || now >= St.sealedUntil) return;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, 0, 300);
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        int x0 = w / 2 - 91, y0 = h - 22;
        for (int s : St.sealed) {
            if (s < 0 || s > 8) continue;
            int x = x0 + 3 + s * 20, y = y0 + 3;
            ctx.fill(x - 1, y - 1, x + 17, y + 17, 0x99B0101E);
            ctx.drawTexture(RenderLayer::getGuiTextured, LOCK, x + 2, y + 2, 0f, 0f, 12, 12, 12, 12);
        }
        ctx.getMatrices().pop();
    }

    private static void handle(MinecraftClient mc, String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            long now = System.currentTimeMillis();
            switch (o.get("t").getAsString()) {
                case "state" -> St.state(o, now);
                case "names" -> St.names(o);
                case "banner" -> St.banner(o, now);
                case "queue" -> St.queue(o);
                case "effects" -> St.effects(o, now);
                case "fx" -> St.fx(o, now);
                case "sealed" -> St.sealed(o, now);
                case "alert" -> St.alert(o, now);
                case "death" -> St.death(o, now);
                case "result" -> St.result(o, now);
                case "toast" -> St.toast(o.get("text").getAsString(), o.has("ok") && o.get("ok").getAsBoolean(), now);
                case "open" -> {
                    if (!"nick".equals(o.get("screen").getAsString())) return;
                    boolean first = o.get("first").getAsBoolean();
                    String cur = o.get("current").getAsString(), rule = o.get("rule").getAsString();
                    int max = o.get("max").getAsInt();
                    if (first) firstNick = new String[]{cur, rule, String.valueOf(max)};
                    if (first || mc.currentScreen == null) mc.setScreen(new NickScreen(first, cur, rule, max));
                }
                case "close" -> {
                    firstNick = null;
                    if (mc.currentScreen instanceof NickScreen) mc.setScreen(null);
                }
                case "nickerr" -> {
                    if (mc.currentScreen instanceof NickScreen ns) ns.showError(o.get("text").getAsString());
                }
                default -> { }
            }
        } catch (RuntimeException ignored) { }
    }
}
