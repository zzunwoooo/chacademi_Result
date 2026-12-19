package com.harune.mixin;

import com.harune.ui.St;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 「거꾸로 조작」 이벤트: 정해진 시간 동안 앞뒤·좌우 이동 입력을 뒤집는다 */
@Mixin(KeyboardInput.class)
public abstract class InputInvertMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void harune$invert(CallbackInfo ci) {
        if (System.currentTimeMillis() >= St.invertUntil) return;
        Input self = (Input) (Object) this;
        self.movementForward = -self.movementForward;
        self.movementSideways = -self.movementSideways;
    }
}
