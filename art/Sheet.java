import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import javax.imageio.ImageIO;
public class Sheet { public static void main(String[] a) throws Exception {
  File[] fs = new File(a[0]).listFiles((d,n)->n.startsWith(a[2])); java.util.Arrays.sort(fs);
  int cols = Integer.parseInt(a[3]), cell = Integer.parseInt(a[4]); int rows=(fs.length+cols-1)/cols;
  BufferedImage o = new BufferedImage(cols*cell, rows*cell, BufferedImage.TYPE_INT_RGB); Graphics2D g=o.createGraphics();
  g.setColor(new Color(40,44,52)); g.fillRect(0,0,o.getWidth(),o.getHeight());
  g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
  for (int i=0;i<fs.length;i++){ BufferedImage im=ImageIO.read(fs[i]); double k=Math.min((cell-24.0)/im.getWidth(),(cell-24.0)/im.getHeight()); k=Math.min(k,Double.parseDouble(a[5]));
   int w=(int)(im.getWidth()*k),h=(int)(im.getHeight()*k); int x=(i%cols)*cell+(cell-w)/2,y=(i/cols)*cell+(cell-h)/2-6; g.drawImage(im,x,y,w,h,null);
   g.setColor(Color.LIGHT_GRAY); g.setFont(new Font("Malgun Gothic",Font.PLAIN,11)); g.drawString(fs[i].getName().replace(".png",""),(i%cols)*cell+4,(i/cols)*cell+cell-4);}
  ImageIO.write(o,"png",new File(a[1])); } }
