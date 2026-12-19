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
}
