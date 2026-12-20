package com.harune.client;

import com.harune.ui.HudUi;
import com.harune.ui.NickUi;
import com.harune.ui.St;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

/**
 * 닉네임 창. 그리기는 NickUi. 글자 입력은 화면 밖에 둔 게임 입력 칸이 받는다(한글 조합은 게임이 처리).
 * first = 처음 정하는 것: 정할 때까지 닫을 수 없다.
 */
public final class NickScreen extends Screen {
    private final McG g = new McG();
    final NickUi ui;
    private final int max;
    private TextFieldWidget field;

    public NickScreen(boolean first, String current, String rule, int max) {
        super(Text.literal("닉네임"));
        this.max = Math.max(1, max);
        MinecraftClient mc = MinecraftClient.getInstance();
        String self = mc.player == null ? "" : mc.player.getUuidAsString();
        this.ui = new NickUi(new NickUi.Host() {
            @Override public void submit(String name) {
                JsonObject o = new JsonObject();
                o.addProperty("t", "nick");
                o.addProperty("name", name);
                if (ClientPlayNetworking.canSend(JsonPayload.ID)) ClientPlayNetworking.send(new JsonPayload(o.toString()));
            }
            @Override public void close() { NickScreen.this.close(); }
            @Override public void clickSound() {
                MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1f));
            }
        }, first, current, rule, self);
    }

    @Override
    protected void init() {
        String keep = field != null ? field.getText() : ui.input;
        field = new TextFieldWidget(textRenderer, -400, -100, 300, 20, Text.empty());
        field.setMaxLength(max);
        field.setText(keep);
        addSelectableChild(field);
        setInitialFocus(field);
    }

    void showError(String text) { ui.showError(text); }

    @Override public boolean shouldPause() { return false; }
    @Override public boolean shouldCloseOnEsc() { return !ui.first; }
    @Override public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) { }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        g.begin(ctx);
        if (field != null) {
            ui.input = field.getText();
            if (getFocused() != field) setFocused(field);
        }
        if (St.has) { HaruneClient.vanillaEffects(MinecraftClient.getInstance()); HudUi.draw(g); }   // [기능:오류 시험 고침] 창이 떠 있어도 효과 시간이 흐르게
        ui.draw(g);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return false;
        ui.mouseDown(g.toV(x), g.toV(y));
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        ui.mouseUp();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 257 || key == 335) {
            if (field != null) ui.input = field.getText();
            ui.submit();
            return true;
        }
        if (key == 256 && ui.first) return true;
        return super.keyPressed(key, scan, mods);
    }
}
