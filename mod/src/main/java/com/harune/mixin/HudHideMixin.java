package com.harune.mixin;

import com.harune.ui.St;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 이 서버에서는 기본 오른쪽 점수판을 숨긴다 — 같은 내용을 모드 화면이 보여 줌 */
@Mixin(InGameHud.class)
public class HudHideMixin {
    @Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void harune$hideSidebar(DrawContext ctx, RenderTickCounter tick, CallbackInfo ci) {
        if (St.has) ci.cancel();
    }

    // [기능:바닐라 효과 아이콘 숨김 시작] 오른쪽 위 효과 네모가 후원 목록을 가려서 숨김 — 대신 모드 효과 목록에 이름·초로 보여 줌
    @Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void harune$hideEffects(DrawContext ctx, RenderTickCounter tick, CallbackInfo ci) {
        if (St.has) ci.cancel();
    }
    // [기능:바닐라 효과 아이콘 숨김 끝]

    // [기능:오류 시험 고침] 「칸 봉인」 표시는 핫바 위에
    @Inject(method = "renderHotbar", at = @At("TAIL"), require = 0)
    private void harune$sealed(DrawContext ctx, RenderTickCounter tick, CallbackInfo ci) {
        com.harune.client.HaruneClient.sealedSlots(ctx);
    }
}
