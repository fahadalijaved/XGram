import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.io.File;
import java.util.Random;
import javax.imageio.*;
import javax.imageio.stream.FileImageOutputStream;

/**
 * The chat wallpapers of the two Christmas themes (XgramThemePack.CHRISTMAS_KEYS), 720 x 1480 like the other pack
 * pictures: christmas.jpg is cream wrapping paper with baubles, holly, candy canes, stars and snowflakes in thin lines;
 * christmas_night.jpg is a snowy pine forest under a moon. Both stay calm in the middle, where the bubbles are.
 *
 *   java tools/xgram/christmas/ChristmasWallpapers.java app/src/main/assets/xgram_wallpapers
 */
public class ChristmasWallpapers {
  static final int W = 720, H = 1480, SS = 2;

  public static void main (String[] args) throws Exception {
    save(paper(), new File(args[0], "christmas.jpg"));
    save(night(), new File(args[0], "christmas_night.jpg"));
  }

  static BufferedImage canvas () {
    return new BufferedImage(W * SS, H * SS, BufferedImage.TYPE_INT_RGB);
  }

  static Graphics2D graphics (BufferedImage image) {
    Graphics2D g = image.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    return g;
  }

  static Color alpha (int rgb, double a) {
    return new Color((rgb >> 16) & 0xff, (rgb >> 8) & 0xff, rgb & 0xff, (int) Math.round(255 * a));
  }

  static void save (BufferedImage big, File file) throws Exception {
    BufferedImage small = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = small.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(big, 0, 0, W, H, null);
    g.dispose();
    // A little grain keeps the gradients from banding
    Random random = new Random(4);
    for (int y = 0; y < H; y++) {
      for (int x = 0; x < W; x++) {
        int c = small.getRGB(x, y), n = (int) Math.round(random.nextGaussian() * 1.2);
        small.setRGB(x, y, clamp(((c >> 16) & 0xff) + n) << 16 | clamp(((c >> 8) & 0xff) + n) << 8 | clamp((c & 0xff) + n));
      }
    }
    ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    ImageWriteParam param = writer.getDefaultWriteParam();
    param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
    param.setCompressionQuality(.88f);
    if (file.exists() && !file.delete()) {
      throw new IllegalStateException("cannot replace " + file);
    }
    try (FileImageOutputStream out = new FileImageOutputStream(file)) {
      writer.setOutput(out);
      writer.write(null, new IIOImage(small, null, null), param);
    }
    System.out.println(file + " " + file.length() / 1024 + " KB");
  }

  static int clamp (int v) {
    return Math.max(0, Math.min(255, v));
  }

  // Wrapping paper

  static final int RED = 0xc62632, GREEN = 0x1f7a4d, GOLD = 0xc9962e;

  static BufferedImage paper () {
    BufferedImage image = canvas();
    Graphics2D g = graphics(image);
    g.scale(SS, SS);
    g.setPaint(new GradientPaint(0, 0, new Color(0xfbf3e2), W, H, new Color(0xf5e6cd)));
    g.fillRect(0, 0, W, H);
    // A staggered grid, each motif turned a little; the order moves on two places every other row, so no two alike touch
    Random random = new Random(12);
    final double stepX = 120, stepY = 104;
    for (int row = -1; row * stepY < H + stepY; row++) {
      for (int col = -1; col * stepX < W + stepX; col++) {
        double x = col * stepX + (row % 2 == 0 ? 0 : stepX / 2) + (random.nextDouble() - .5) * 14;
        double y = row * stepY + 30 + (random.nextDouble() - .5) * 14;
        AffineTransform saved = g.getTransform();
        g.translate(x, y);
        g.rotate((random.nextDouble() - .5) * .9);
        switch (Math.floorMod(col + Math.floorDiv(row, 2) * 2 + Math.floorMod(row, 2) * 3, 6)) {
          case 0: bauble(g, RED); break;
          case 1: holly(g); break;
          case 2: snowflake(g, GOLD); break;
          case 3: cane(g); break;
          case 4: star(g, GOLD); break;
          default: bauble(g, GREEN); break;
        }
        g.setTransform(saved);
      }
    }
    g.dispose();
    return image;
  }

  static final double LINE = .34, FILL = .10;

  static void outline (Graphics2D g, Shape shape, int color, boolean fill) {
    if (fill) {
      g.setColor(alpha(color, FILL));
      g.fill(shape);
    }
    g.setColor(alpha(color, LINE));
    g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(shape);
  }

  static void bauble (Graphics2D g, int color) {
    outline(g, new Ellipse2D.Double(-19, -15, 38, 38), color, true);
    outline(g, new RoundRectangle2D.Double(-5, -22, 10, 7, 3, 3), color, false);
    outline(g, new Arc2D.Double(-4, -31, 8, 9, -40, 260, Arc2D.OPEN), color, false);
    Path2D band = new Path2D.Double();
    band.moveTo(-18, 0);
    for (int i = 0; i < 6; i++) {
      band.lineTo(-18 + 6 * i + 3, i % 2 == 0 ? 6 : 0);
    }
    band.lineTo(18.5, 4);
    outline(g, band, color, false);
  }

  static void holly (Graphics2D g) {
    for (int side = -1; side <= 1; side += 2) {
      Path2D leaf = new Path2D.Double();
      leaf.moveTo(0, 4);
      leaf.curveTo(side * 5, -6, side * 9, -5, side * 11, -12);
      leaf.curveTo(side * 14, -6, side * 19, -8, side * 22, -14);
      leaf.curveTo(side * 23, -7, side * 28, -7, side * 33, -11);
      leaf.curveTo(side * 30, -4, side * 32, 0, side * 27, 3);
      leaf.curveTo(side * 21, 1, side * 19, 6, side * 14, 9);
      leaf.curveTo(side * 10, 5, side * 6, 7, 0, 4);
      leaf.closePath();
      outline(g, leaf, GREEN, true);
      outline(g, new Line2D.Double(side * 5, 2, side * 24, -5), GREEN, false);
    }
    for (double[] p : new double[][] {{-5, 10}, {5, 10}, {0, 2}}) {
      Shape berry = new Ellipse2D.Double(p[0] - 5, p[1] - 5, 10, 10);
      g.setColor(new Color(0xf8ecd7));
      g.fill(berry);
      outline(g, berry, RED, true);
    }
  }

  static void cane (Graphics2D g) {
    Path2D path = new Path2D.Double();
    path.moveTo(-10, 28);
    path.lineTo(-10, -10);
    path.curveTo(-10, -30, 16, -30, 16, -10);
    path.lineTo(16, -5);
    Shape body = new BasicStroke(11, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(path);
    Shape clip = g.getClip();
    g.clip(body);
    g.setColor(alpha(RED, .22));
    g.setStroke(new BasicStroke(6));
    for (int i = -60; i < 60; i += 13) {
      g.draw(new Line2D.Double(-30, i + 14, 30, i - 14));
    }
    g.setClip(clip);
    outline(g, body, RED, false);
  }

  static void star (Graphics2D g, int color) {
    Path2D path = new Path2D.Double();
    for (int i = 0; i < 10; i++) {
      double r = i % 2 == 0 ? 20 : 9, a = Math.PI * i / 5 - Math.PI / 2;
      if (i == 0) {
        path.moveTo(Math.cos(a) * r, Math.sin(a) * r);
      } else {
        path.lineTo(Math.cos(a) * r, Math.sin(a) * r);
      }
    }
    path.closePath();
    outline(g, path, color, true);
  }

  static void snowflake (Graphics2D g, int color) {
    Path2D path = new Path2D.Double();
    for (int i = 0; i < 6; i++) {
      double a = Math.PI * i / 3;
      path.moveTo(0, 0);
      path.lineTo(Math.cos(a) * 23, Math.sin(a) * 23);
      for (double at : new double[] {10, 16}) {
        for (int side = -1; side <= 1; side += 2) {
          path.moveTo(Math.cos(a) * at, Math.sin(a) * at);
          path.lineTo(Math.cos(a) * at + Math.cos(a + side * Math.PI / 3.4) * 7, Math.sin(a) * at + Math.sin(a + side * Math.PI / 3.4) * 7);
        }
      }
    }
    outline(g, path, color, false);
  }

  // Night

  static BufferedImage night () {
    BufferedImage image = canvas();
    Graphics2D g = graphics(image);
    g.scale(SS, SS);
    g.setPaint(new LinearGradientPaint(0, 0, 0, H, new float[] {0f, .55f, 1f}, new Color[] {new Color(0x0a1a1c), new Color(0x10302a), new Color(0x1b4a3d)}));
    g.fillRect(0, 0, W, H);
    // The moon and its glow
    double mx = 560, my = 210;
    g.setPaint(new RadialGradientPaint(new Point2D.Double(mx, my), 330, new float[] {0f, .25f, 1f}, new Color[] {alpha(0xfff1cf, .34), alpha(0xffe9b8, .13), alpha(0xffe9b8, 0)}));
    g.fill(new Ellipse2D.Double(mx - 330, my - 330, 660, 660));
    g.setColor(new Color(0xf6e8c8));
    g.fill(new Ellipse2D.Double(mx - 46, my - 46, 92, 92));
    g.setColor(alpha(0xd9c496, .35));
    g.fill(new Ellipse2D.Double(mx - 22, my - 26, 24, 22));
    g.fill(new Ellipse2D.Double(mx + 6, my + 4, 16, 15));
    Random random = new Random(24);
    for (int i = 0; i < 90; i++) {
      double x = random.nextDouble() * W, y = Math.pow(random.nextDouble(), 1.4) * H * .6, r = .7 + random.nextDouble() * 1.1;
      if (Math.hypot(x - mx, y - my) > 70) {
        g.setColor(alpha(0xffffff, .15 + .4 * random.nextDouble()));
        g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
      }
    }
    // Three rows of hills with pines, the nearest lowest and darkest, snow on their tops
    ridge(g, random, 1130, 22, 0x1d5445, 0x2f6e5c, 26, 64, 104, .35);
    ridge(g, random, 1230, 28, 0x123c33, 0x2a6454, 17, 96, 160, .6);
    ridge(g, random, 1352, 20, 0xe9f1ee, 0x0c2a25, 9, 150, 250, .95);
    // Falling snow, larger and softer near
    for (int i = 0; i < 150; i++) {
      double near = random.nextDouble() * random.nextDouble(), r = 1 + 4 * near;
      double x = random.nextDouble() * W, y = random.nextDouble() * H;
      g.setColor(alpha(0xffffff, .10 + .34 * near));
      g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    }
    g.dispose();
    return image;
  }

  /** A hill line at {@code y}, in {@code hill}, with {@code count} pines in {@code pine} standing on it. */
  static void ridge (Graphics2D g, Random random, double y, double wave, int hill, int pine, int count, double minH, double maxH, double snow) {
    double phase = random.nextDouble() * 6;
    for (int i = 0; i < count; i++) {
      double x = (i + .5 + (random.nextDouble() - .5) * .8) * W / count;
      double h = minH + (maxH - minH) * random.nextDouble();
      if (count < 12 && x > W * .3 && x < W * .7) {
        h *= .62; // the near row stays low in the middle
      }
      pine(g, x, y + Math.sin(x / 130 + phase) * wave + 14, h, pine, snow);
    }
    Path2D ground = new Path2D.Double();
    ground.moveTo(0, H);
    for (int x = 0; x <= W; x += 8) {
      ground.lineTo(x, y + Math.sin(x / 130.0 + phase) * wave);
    }
    ground.lineTo(W, H);
    ground.closePath();
    g.setPaint(new GradientPaint(0, (float) y, new Color(hill), 0, (float) y + 190, hill == 0xe9f1ee ? new Color(0xc3d6d1) : new Color(hill).darker()));
    g.fill(ground);
  }

  static void pine (Graphics2D g, double x, double base, double h, int color, double snow) {
    double w = h * .44;
    g.setColor(new Color(color).darker());
    g.fill(new Rectangle2D.Double(x - h * .025, base - h * .1, h * .05, h * .12));
    for (int layer = 0; layer < 4; layer++) {
      double top = base - h + h * .2 * layer, bottom = top + h * .33, half = w * (.36 + .215 * layer) / 1;
      Path2D tier = new Path2D.Double();
      tier.moveTo(x, top);
      tier.quadTo(x + half * .35, bottom - h * .1, x + half, bottom);
      tier.quadTo(x, bottom - h * .05, x - half, bottom);
      tier.quadTo(x - half * .35, bottom - h * .1, x, top);
      tier.closePath();
      g.setColor(new Color(color));
      g.fill(tier);
      // Snow on the tier's shoulders
      Path2D cap = new Path2D.Double();
      cap.moveTo(x, top - 1);
      cap.quadTo(x + half * .3, top + h * .13, x + half * .52, top + h * .2);
      cap.quadTo(x + half * .3, top + h * .165, x + half * .14, top + h * .19);
      cap.quadTo(x, top + h * .13, x - half * .16, top + h * .17);
      cap.quadTo(x - half * .32, top + h * .15, x - half * .5, top + h * .195);
      cap.quadTo(x - half * .28, top + h * .12, x, top - 1);
      cap.closePath();
      g.setColor(alpha(0xeef5f2, snow * .8));
      g.fill(cap);
    }
  }
}
