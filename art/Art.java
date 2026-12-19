import java.awt.*;
import java.awt.font.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * 코덱스로 뽑은 그림을 게임용으로 다듬는다.
 *   icons <원본 폴더> <출력 폴더>        : 투명 바깥 잘라내고 긴 변 128px
 *   badges <원본 폴더> <HUD 폴더> <글꼴 폴더> : 배지 바탕 잘라내고 한글 칭호를 써 넣음 (HUD 용 높이 64, 글꼴 용 높이 36)
 */
public class Art {
    static int[] bbox(BufferedImage im, int thr) {
        int x0 = im.getWidth(), y0 = im.getHeight(), x1 = -1, y1 = -1;
        for (int y = 0; y < im.getHeight(); y++) for (int x = 0; x < im.getWidth(); x++) {
            if ((im.getRGB(x, y) >>> 24) >= thr) { x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y); }
        }
        return x1 < 0 ? new int[]{0, 0, im.getWidth(), im.getHeight()} : new int[]{x0, y0, x1 + 1, y1 + 1};
    }

    static BufferedImage scale(BufferedImage src, int w, int h) {
        BufferedImage cur = src;
        while (cur.getWidth() >= w * 2 && cur.getHeight() >= h * 2) cur = step(cur, cur.getWidth() / 2, cur.getHeight() / 2);
        return step(cur, w, h);
    }

    static BufferedImage step(BufferedImage s, int w, int h) {
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = o.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(s, 0, 0, w, h, null);
        g.dispose();
        return o;
    }

    /** 옅은 빛 번짐(반투명)은 지우고 또렷한 부분만 남긴다 */
    static BufferedImage hard(BufferedImage im, int lo, int hi) {
        BufferedImage o = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < im.getHeight(); y++) for (int x = 0; x < im.getWidth(); x++) {
            int c = im.getRGB(x, y), a = c >>> 24;
            int na = a <= lo ? 0 : a >= hi ? 255 : (a - lo) * 255 / (hi - lo);
            o.setRGB(x, y, (na << 24) | (c & 0xFFFFFF));
        }
        return o;
    }

    static BufferedImage crop(BufferedImage im, int thr, int pad) {
        int[] b = bbox(im, thr);
        int x0 = Math.max(0, b[0] - pad), y0 = Math.max(0, b[1] - pad), x1 = Math.min(im.getWidth(), b[2] + pad), y1 = Math.min(im.getHeight(), b[3] + pad);
        return im.getSubimage(x0, y0, x1 - x0, y1 - y0);
    }

    public static void main(String[] a) throws Exception {
        if (a[0].equals("icons")) {
            File out = new File(a[2]); out.mkdirs();
            for (File f : new File(a[1]).listFiles((d, n) -> n.endsWith(".png"))) {
                BufferedImage im;
                try { im = ImageIO.read(f); } catch (Exception ex) { System.out.println("!! 못 읽음 " + f.getName()); continue; }
                BufferedImage c = crop(im, 40, 4);
                double k = 128.0 / Math.max(c.getWidth(), c.getHeight());
                int w = Math.max(1, (int) Math.round(c.getWidth() * k)), h = Math.max(1, (int) Math.round(c.getHeight() * k));
                ImageIO.write(scale(c, w, h), "png", new File(out, f.getName()));
            }
            System.out.println("아이콘 끝");
            return;
        }
        String[][] B = {{"badge_top", "대주주"}, {"badge_upper", "상위권"}, {"badge_middle", "중위권"}, {"badge_lower", "하위권"}, {"badge_slave", "꼴찌 노예"}, {"badge_none", "미납"}};
        File hud = new File(a[2]), font = new File(a[3]); hud.mkdirs(); font.mkdirs();
        for (String[] b : B) {
            BufferedImage im = hard(ImageIO.read(new File(a[1], b[0] + ".png")), 150, 235);
            BufferedImage c = crop(im, 200, 0);
            // 높이 160 기준. 모든 배지를 같은 비율(4.2:1)로: 양 끝 장식은 그대로 두고 가운데 판만 늘이거나 줄인다
            int H = 160, W0 = (int) Math.round(c.getWidth() * (H / (double) c.getHeight()));
            BufferedImage raw = scale(c, W0, H);
            int W = (int) Math.round(H * 4.2), cap = (int) Math.round(H * (b[0].equals("badge_top") ? 1.25 : 0.9));
            BufferedImage big = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
            {
                Graphics2D q = big.createGraphics();
                q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                q.drawImage(raw.getSubimage(0, 0, cap, H), 0, 0, null);
                q.drawImage(raw.getSubimage(W0 - cap, 0, cap, H), W - cap, 0, null);
                q.drawImage(raw.getSubimage(cap, 0, W0 - 2 * cap, H), cap, 0, W - 2 * cap, H, null);
                q.dispose();
            }
            Graphics2D g = big.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            double maxW = W - 2.0 * cap + H * 0.3, px = H * 0.56;
            Font f = new Font("Malgun Gothic", Font.BOLD, 1).deriveFont((float) px);
            FontRenderContext frc = g.getFontRenderContext();
            while (f.getStringBounds(b[1], frc).getWidth() > maxW) f = f.deriveFont(f.getSize2D() - 1);
            GlyphVector gv = f.createGlyphVector(frc, b[1]);
            Rectangle2D vb = gv.getVisualBounds();
            double tx = (W - vb.getWidth()) / 2 - vb.getX(), ty = H / 2.0 - vb.getCenterY();
            Shape s = gv.getOutline((float) tx, (float) ty);
            g.setStroke(new BasicStroke((float) (H * 0.07), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(0, 0, 0, 210));
            g.draw(s);
            g.setColor(Color.WHITE);
            g.fill(s);
            g.dispose();
            ImageIO.write(scale(big, (int) Math.round(W * 64.0 / H), 64), "png", new File(hud, b[0] + ".png"));
            ImageIO.write(scale(big, (int) Math.round(W * 36.0 / H), 36), "png", new File(font, b[0] + ".png"));
            System.out.println(b[0] + " " + W + "x" + H);
        }
    }
}
