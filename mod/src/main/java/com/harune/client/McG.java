package com.harune.client;

import com.harune.ui.G;
import com.harune.ui.Paint;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.InputStream;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * 게임 안 그리기 도구. 화면 코드의 좌표(1920×1080 기준)를 실제 창 크기에 맞춰 그린다.
 * 그림과 글자는 지금 창 크기에 딱 맞는 픽셀 크기로 미리 만들어(조각) 올린 뒤 늘리지 않고 붙인다 → 어떤 창 크기에서도 선명하다.
 * 조각은 다시 쓰고, 오래 안 쓴 것부터 지운다.
 */
public final class McG implements G {
    private static final MinecraftClient MC = MinecraftClient.getInstance();
    private static final int MAX_PIECES = 700;

    private record Piece(Identifier id, int w, int h) { }
    private static final Map<String, Piece> PIECES = new LinkedHashMap<>(256, 0.75f, true);
    private static final List<Identifier> FREE = new ArrayList<>();
    private static final Map<String, BufferedImage> SOURCES = new HashMap<>();
    private static int counter;

    private DrawContext ctx;
    private double gs = 1, r = 1, vw = 1920, vh = 1080;

    public McG begin(DrawContext ctx) {
        this.ctx = ctx;
        Window w = MC.getWindow();
        double fbW = Math.max(1, w.getFramebufferWidth()), fbH = Math.max(1, w.getFramebufferHeight());
        gs = Math.max(1e-6, w.getScaleFactor());
        r = Math.min(fbW / 1920.0, fbH / 1080.0);
        vw = fbW / r;
        vh = fbH / r;
        return this;
    }

    /** 마우스 좌표(게임 GUI 단위)를 화면 코드 좌표로 */
    public double toV(double gui) { return gui * gs / r; }

    @Override public double vw() { return vw; }
    @Override public double vh() { return vh; }
    @Override public long now() { return System.currentTimeMillis(); }

    private static int white(double alpha) {
        int a = (int) Math.round(255 * Math.max(0, Math.min(1, alpha)));
        return (a << 24) | 0xFFFFFF;
    }

    private static BufferedImage source(String name) {
        if (SOURCES.containsKey(name)) return SOURCES.get(name);
        BufferedImage im = null;
        try {
            var res = MC.getResourceManager().getResource(Identifier.of("harune", "textures/ui/" + name + ".png"));
            if (res.isPresent()) try (InputStream in = res.get().getInputStream()) { im = ImageIO.read(in); }
        } catch (Exception ignored) { }
        SOURCES.put(name, im);
        return im;
    }

    @Override
    public double aspect(String name) {
        BufferedImage im = source(name);
        return im == null ? 1 : im.getWidth() / (double) im.getHeight();
    }

    private interface Painter { void paint(Graphics2D g); }

    private Piece piece(String key, int pw, int ph, Painter p) {
        Piece piece = PIECES.get(key);
        if (piece != null) return piece;
        BufferedImage bi = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = bi.createGraphics();
        Paint.hints(g);
        try { p.paint(g); } catch (Exception ignored) { }
        g.dispose();
        int[] data = ((DataBufferInt) bi.getRaster().getDataBuffer()).getData();
        NativeImage img = new NativeImage(pw, ph, true);
        for (int yy = 0; yy < ph; yy++) for (int xx = 0; xx < pw; xx++) img.setColorArgb(xx, yy, data[yy * pw + xx]);
        Identifier id = FREE.isEmpty() ? Identifier.of("harune", "piece/" + (counter++)) : FREE.remove(FREE.size() - 1);
        MC.getTextureManager().registerTexture(id, new NativeImageBackedTexture(img));
        piece = new Piece(id, pw, ph);
        PIECES.put(key, piece);
        if (PIECES.size() > MAX_PIECES) {
            Iterator<Map.Entry<String, Piece>> it = PIECES.entrySet().iterator();
            for (int i = 0; i < 100 && it.hasNext(); i++) { FREE.add(it.next().getValue().id()); it.remove(); }
        }
        return piece;
    }

    private void blit(Piece piece, double x, double y, double alpha) {
        if (alpha <= 0.003) return;
        long px = Math.round(x * r), py = Math.round(y * r);
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate((float) (px / gs), (float) (py / gs), 0f);
        m.scale((float) (1 / gs), (float) (1 / gs), 1f);
        ctx.drawTexture(RenderLayer::getGuiTextured, piece.id(), 0, 0, 0f, 0f, piece.w(), piece.h(), piece.w(), piece.h(), white(alpha));
        m.pop();
    }

    @Override
    public void img(String name, double x, double y, double w, double h, double alpha) {
        imgPart(name, 0, 0, 1, 1, x, y, w, h, alpha);
    }

    @Override
    public void imgPart(String name, double sx0, double sy0, double sx1, double sy1, double x, double y, double w, double h, double alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.003) return;
        BufferedImage src = source(name);
        if (src == null) return;
        long px = Math.round(x * r), py = Math.round(y * r);
        int pw = (int) (Math.round((x + w) * r) - px), ph = (int) (Math.round((y + h) * r) - py);
        if (pw <= 0 || ph <= 0 || pw > 4096 || ph > 4096) return;
        int ix0 = (int) Math.round(sx0 * src.getWidth()), iy0 = (int) Math.round(sy0 * src.getHeight());
        int ix1 = (int) Math.round(sx1 * src.getWidth()), iy1 = (int) Math.round(sy1 * src.getHeight());
        if (ix1 <= ix0 || iy1 <= iy0) return;
        Piece p = piece("i|" + name + "|" + ix0 + "," + iy0 + "," + ix1 + "," + iy1 + "|" + pw + "x" + ph, pw, ph,
                g -> g.drawImage(Paint.scaled(src.getSubimage(ix0, iy0, ix1 - ix0, iy1 - iy0), pw, ph), 0, 0, null));
        blit(p, x, y, alpha);
    }

    @Override
    public void rect(double x, double y, double w, double h, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
        double k = r / gs;
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate((float) (x * k), (float) (y * k), 0f);
        m.scale((float) (w * k), (float) (h * k), 1f);
        ctx.fill(0, 0, 1, 1, argb);
        m.pop();
    }

    @Override
    public void grad(double x, double y, double w, double h, int l, int rr) {
        if (w <= 0 || h <= 0) return;
        // 세로 띠 여러 개로 나눠 가로 그라데이션을 흉내 (게임 기본 채우기는 세로 그라데이션만 있음)
        int steps = Math.max(2, Math.min(96, (int) (w / 3)));
        for (int i = 0; i < steps; i++) {
            double t = (i + 0.5) / steps;
            rect(x + w * i / steps, y, w / steps + 0.6, h, lerp(l, rr, t));
        }
    }

    private static int lerp(int a, int b, double t) {
        int r = 0;
        for (int s = 0; s < 32; s += 8) {
            int ca = (a >>> s) & 0xFF, cb = (b >>> s) & 0xFF;
            r |= ((int) Math.round(ca + (cb - ca) * t) & 0xFF) << s;
        }
        return r;
    }

    @Override public double textW(String s, double px) { return Paint.width(s, px); }

    @Override
    public void text(String s, double x, double y, double px, int anchor, int argb) {
        String c = Paint.clean(s);
        if (c.isEmpty() || (argb >>> 24) == 0) return;
        double w = Paint.width(c, px), pad = 2, hh = px * 1.6;
        int pw = Math.max(1, (int) Math.ceil((w + pad * 2) * r)), ph = Math.max(1, (int) Math.ceil(hh * r));
        if (pw > 4096) return;
        int rgb = argb | 0xFF000000;
        Piece p = piece("t|" + c + "|" + Math.round(px * 4) + "|" + Integer.toHexString(rgb) + "|" + Math.round(r * 1000), pw, ph, g -> {
            g.scale(r, r);
            Paint.text(g, c, pad, hh / 2, px, rgb);
        });
        double left = anchor == 1 ? x - w / 2 : anchor == 2 ? x - w : x;
        blit(p, left - pad, y - hh / 2, ((argb >>> 24) & 0xFF) / 255.0);
    }

    @Override public double textWX(String s, double px, int st) { return Paint.width(s, px, st); }

    @Override
    public void textX(String s, double x, double y, double px, int anchor, int argb, int st) {
        String c = Paint.clean(s);
        if (c.isEmpty() || (argb >>> 24) == 0) return;
        double w = Paint.width(c, px, st), pad = (st & Paint.SHADOW) != 0 ? Paint.spread(px) + 2 : 2, hh = px * 1.6 + pad * 2;
        int pw = Math.max(1, (int) Math.ceil((w + pad * 2) * r)), ph = Math.max(1, (int) Math.ceil(hh * r));
        if (pw > 4096) return;
        int rgb = argb | 0xFF000000;
        double pd = pad;
        Piece p = piece("x|" + c + "|" + Math.round(px * 4) + "|" + st + "|" + Integer.toHexString(rgb) + "|" + Math.round(r * 1000), pw, ph, g -> {
            g.scale(r, r);
            Paint.text(g, c, pd, hh / 2, px, rgb, st);
        });
        double left = anchor == 1 ? x - w / 2 : anchor == 2 ? x - w : x;
        blit(p, left - pad, y - hh / 2, ((argb >>> 24) & 0xFF) / 255.0);
    }

    @Override
    public void wheel(String key, int[] colors, String[] labels, double cx, double cy, double rad, double deg, double alpha) {
        if (rad <= 0 || alpha <= 0.003) return;
        int px = Math.max(8, (int) Math.round(rad * 2 * r));
        if (px > 2048) return;
        Piece p = piece("w|" + key + "|" + px, px, px, g -> Paint.wheel(g, px, colors, labels));
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate((float) (cx * r / gs), (float) (cy * r / gs), 0f);
        m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees((float) deg));
        m.scale((float) (1 / gs), (float) (1 / gs), 1f);
        ctx.drawTexture(RenderLayer::getGuiTextured, p.id(), -px / 2, -px / 2, 0f, 0f, px, px, px, px, white(alpha));
        m.pop();
    }

    @Override
    public void box(double x, double y, double w, double h, double radius, double skew, int fill, int stroke) {
        if (w <= 0 || h <= 0) return;
        long px = Math.round(x * r), py = Math.round(y * r);
        int pw = (int) (Math.round((x + w) * r) - px), ph = (int) (Math.round((y + h) * r) - py);
        if (pw <= 0 || ph <= 0 || pw > 4096 || ph > 4096) return;
        double rr = radius * r, sk = skew * r;
        // [기능:오류 시험 고침] 서서히 나타나는 채움 상자는 불투명 그림 하나를 투명도로 그림 (프레임마다 새 그림 만들기 막음)
        if (stroke == 0 && (fill >>> 24) < 255 && (fill >>> 24) > 0) {
            int op = fill | 0xFF000000;
            Piece q = piece("b|" + pw + "x" + ph + "|" + Math.round(rr * 4) + "|" + Math.round(sk * 4) + "|" + Integer.toHexString(op) + "|0", pw, ph,
                    g -> Paint.box(g, pw, ph, rr, sk, op, 0));
            blit(q, x, y, (fill >>> 24) / 255.0);
            return;
        }
        Piece p = piece("b|" + pw + "x" + ph + "|" + Math.round(rr * 4) + "|" + Math.round(sk * 4) + "|" + Integer.toHexString(fill) + "|" + Integer.toHexString(stroke), pw, ph,
                g -> Paint.box(g, pw, ph, rr, sk, fill, stroke));
        blit(p, x, y, 1);
    }

    @Override
    public void tri(double x, double y, double w, double h, int argb) {
        long px = Math.round(x * r), py = Math.round(y * r);
        int pw = (int) (Math.round((x + w) * r) - px), ph = (int) (Math.round((y + h) * r) - py);
        if (pw <= 0 || ph <= 0) return;
        Piece p = piece("v|" + pw + "x" + ph + "|" + Integer.toHexString(argb), pw, ph, g -> Paint.tri(g, pw, ph, argb));
        blit(p, x, y, 1);
    }

    @Override
    public void tint(String name, double x, double y, double w, double h, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
        BufferedImage src = source(name);
        if (src == null) return;
        long px = Math.round(x * r), py = Math.round(y * r);
        int pw = (int) (Math.round((x + w) * r) - px), ph = (int) (Math.round((y + h) * r) - py);
        if (pw <= 0 || ph <= 0 || pw > 2048 || ph > 2048) return;
        int rgb = argb | 0xFF000000;
        Piece p = piece("c|" + name + "|" + pw + "x" + ph + "|" + Integer.toHexString(rgb), pw, ph, g -> {
            g.drawImage(Paint.scaled(src, pw, ph), 0, 0, null);
            g.setComposite(java.awt.AlphaComposite.SrcIn);
            g.setColor(new java.awt.Color(rgb));
            g.fillRect(0, 0, pw, ph);
        });
        blit(p, x, y, ((argb >>> 24) & 0xFF) / 255.0);
    }

    private long lastSound;

    @Override
    public void sound(String id, float pitch) {
        long now = System.currentTimeMillis();
        if (!id.equals("stop") && now - lastSound < 70) return;
        lastSound = now;
        var ev = switch (id) {
            case "tick" -> net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_HAT.value();
            case "tick2" -> net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_BIT.value();
            case "stop" -> net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();
            default -> null;
        };
        if (ev != null) MC.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(ev, pitch, id.equals("stop") ? 0.15f : id.equals("tick2") ? 0.06f : 0.08f));
    }

    @Override
    public void face(String uuid, double x, double y, double size, double alpha) {
        SkinTextures skin = DefaultSkinHelper.getSteve();
        try {
            if (MC.getNetworkHandler() != null && uuid != null && !uuid.isEmpty()) {
                PlayerListEntry e = MC.getNetworkHandler().getPlayerListEntry(UUID.fromString(uuid));
                if (e != null) skin = e.getSkinTextures();
            }
        } catch (IllegalArgumentException ignored) { }
        double k = r / gs;
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate((float) (x * k), (float) (y * k), 0f);
        m.scale((float) (size * k / 8.0), (float) (size * k / 8.0), 1f);
        int c = white(alpha);
        PlayerSkinDrawer.draw(ctx, skin.texture(), 0, 0, 8, true, false, c);
        m.pop();
    }
}
