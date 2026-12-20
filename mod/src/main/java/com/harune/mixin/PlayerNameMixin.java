package com.harune.mixin;

import com.harune.ui.St;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 머리 위 이름표: [칭호 배지] + 한글 닉네임 (닉네임 색 = 칭호 색). 배지 그림은 harune:badge 글꼴 */
@Mixin(PlayerEntity.class)
public abstract class PlayerNameMixin {
    private static final Identifier FONT = Identifier.of("harune", "badge");
    private static final char[] GLYPH = {'', '', '', '', '', ''};

    @Inject(method = "getDisplayName", at = @At("HEAD"), cancellable = true, require = 0)
    private void harune$nameTag(CallbackInfoReturnable<Text> cir) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (!self.getWorld().isClient || St.names.isEmpty()) return;
        String u = self.getUuidAsString();
        String nick = St.names.get(u);
        int b = St.badges.getOrDefault(u, -1);
        if (nick == null && b < 0) return;   // [기능:오류 시험 고침] 목록에 없는 사람·NPC 는 원래 이름 그대로
        MutableText t = Text.empty();
        if (b >= 0 && b < GLYPH.length) {
            t.append(Text.literal(String.valueOf(GLYPH[b])).styled(s -> s.withFont(FONT).withColor(0xFFFFFF)));
            t.append(Text.literal(" "));
        }
        int col = b >= 0 && b < St.BADGE_COLOR.length ? St.BADGE_COLOR[b] & 0xFFFFFF : 0xFFFFFF;
        t.append(Text.literal(nick != null ? nick : "새 참가자").styled(s -> s.withColor(TextColor.fromRgb(col))));
        cir.setReturnValue(t);
    }
}
