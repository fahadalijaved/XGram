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
 * christmas_night.jpg is a snowy pine forest under a moon. The two New Year themes (NEW_YEAR_KEYS) have new_year.jpg,
 * champagne-colored paper with clocks, party hats, streamers and confetti, and new_year_night.jpg, fireworks over a city at
 * night. All stay calm in the middle, where the bubbles are.
 *
 *   java tools/xgram/christmas/ChristmasWallpapers.java app/src/main/assets/xgram_wallpapers
 */
public class ChristmasWallpapers {
  static final int W = 720, H = 1480, SS = 2;

  public static void main (String[] args) throws Exception {
    save(paper(), new File(args[0], "christmas.jpg"));
    save(night(), new File(args[0], "christmas_night.jpg"));
    save(party(), new File(args[0], "new_year.jpg"));
    save(city(), new File(args[0], "new_year_night.jpg"));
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

  // Party paper

  static final int BLUE = 0x2f54c8, PINK = 0xd0487f;

  static BufferedImage party () {
    BufferedImage image = canvas();
    Graphics2D g = graphics(image);
    g.scale(SS, SS);
    g.setPaint(new GradientPaint(0, 0, new Color(0xfcf6e8), W, H, new Color(0xf4e5c6)));
    g.fillRect(0, 0, W, H);
    Random random = new Random(31);
    // Confetti between the motifs
    int[] colors = {GOLD, BLUE, PINK, GREEN};
    for (int i = 0; i < 210; i++) {
      AffineTransform saved = g.getTransform();
      g.translate(random.nextDouble() * W, random.nextDouble() * H);
      g.rotate(random.nextDouble() * Math.PI);
      g.setColor(alpha(colors[random.nextInt(4)], .20));
      if (i % 3 == 0) {
        g.fill(new Ellipse2D.Double(-3, -3, 6, 6));
      } else {
        g.fill(new RoundRectangle2D.Double(-5, -2, 10, 4, 1.5, 1.5));
      }
      g.setTransform(saved);
    }
    final double stepX = 144, stepY = 122;
    for (int row = -1; row * stepY < H + stepY; row++) {
      for (int col = -1; col * stepX < W + stepX; col++) {
        double x = col * stepX + (Math.floorMod(row, 2) == 0 ? 0 : stepX / 2) + (random.nextDouble() - .5) * 14;
        double y = row * stepY + 34 + (random.nextDouble() - .5) * 14;
        AffineTransform saved = g.getTransform();
        g.translate(x, y);
        g.rotate((random.nextDouble() - .5) * .7);
        switch (Math.floorMod(col + Math.floorDiv(row, 2) * 2 + Math.floorMod(row, 2) * 3, 5)) {
          case 0: clock(g); break;
          case 1: burst(g, BLUE); break;
          case 2: hat(g); break;
          case 3: streamer(g, PINK); break;
          default: burst(g, GOLD); break;
        }
        g.setTransform(saved);
      }
    }
    g.dispose();
    return image;
  }

  /** A clock a moment before midnight. */
  static void clock (Graphics2D g) {
    outline(g, new Ellipse2D.Double(-23, -23, 46, 46), GOLD, true);
    outline(g, new Ellipse2D.Double(-4, -32, 8, 8), GOLD, false);
    for (int i = 0; i < 12; i++) {
      double a = Math.PI * i / 6, from = i % 3 == 0 ? 15 : 18;
      outline(g, new Line2D.Double(Math.cos(a) * from, Math.sin(a) * from, Math.cos(a) * 19, Math.sin(a) * 19), GOLD, false);
    }
    outline(g, new Line2D.Double(0, 0, -1.5, -10), BLUE, false);
    outline(g, new Line2D.Double(0, 0, -5, -14.5), BLUE, false);
  }

  static void hat (Graphics2D g) {
    Path2D cone = new Path2D.Double();
    cone.moveTo(0, -30);
    cone.lineTo(20, 20);
    cone.quadTo(0, 28, -20, 20);
    cone.closePath();
    outline(g, cone, BLUE, true);
    outline(g, new Ellipse2D.Double(-5, -38, 10, 10), GOLD, true);
    for (double[] p : new double[][] {{-3, -10}, {6, 3}, {-8, 9}}) {
      outline(g, new Ellipse2D.Double(p[0] - 2.5, p[1] - 2.5, 5, 5), GOLD, true);
    }
  }

  static void streamer (Graphics2D g, int color) {
    Path2D path = new Path2D.Double();
    path.moveTo(-32, -8);
    for (int i = 0; i < 4; i++) {
      path.curveTo(-26 + i * 16, -26, -14 + i * 16, 14, -16 + i * 16, -6);
    }
    outline(g, path, color, false);
  }

  static void burst (Graphics2D g, int color) {
    for (int i = 0; i < 12; i++) {
      double a = Math.PI * i / 6, from = i % 2 == 0 ? 9 : 7, to = i % 2 == 0 ? 25 : 16;
      outline(g, new Line2D.Double(Math.cos(a) * from, Math.sin(a) * from, Math.cos(a) * to, Math.sin(a) * to), color, false);
      if (i % 2 == 1) {
        outline(g, new Ellipse2D.Double(Math.cos(a) * 23 - 1.2, Math.sin(a) * 23 - 1.2, 2.4, 2.4), color, false);
      }
    }
  }

  // City

  static BufferedImage city () {
    BufferedImage image = canvas();
    Graphics2D g = graphics(image);
    g.scale(SS, SS);
    g.setPaint(new LinearGradientPaint(0, 0, 0, H, new float[] {0f, .5f, .84f, 1f}, new Color[] {new Color(0x090d24), new Color(0x141a44), new Color(0x33296b), new Color(0x4a3277)}));
    g.fillRect(0, 0, W, H);
    Random random = new Random(20);
    for (int i = 0; i < 110; i++) {
      double x = random.nextDouble() * W, y = Math.pow(random.nextDouble(), 1.3) * H * .7, r = .6 + random.nextDouble();
      g.setColor(alpha(0xffffff, .12 + .35 * random.nextDouble()));
      g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    }
    // The bursts keep to the top and the edges; the middle has only faint ones
    firework(g, random, 190, 215, 150, 0xffd66b, .95);
    firework(g, random, 560, 150, 105, 0xff7ab6, .85);
    firework(g, random, 610, 430, 120, 0x7ad7ff, .7);
    firework(g, random, 70, 560, 95, 0xc9a2ff, .5);
    firework(g, random, 660, 880, 90, 0xffd66b, .4);
    firework(g, random, 120, 985, 80, 0xff7ab6, .36);
    // Two rows of houses, the near one dark with lit windows
    skyline(g, random, 1270, 0x271f58, 58, 150, .16);
    skyline(g, random, 1360, 0x0f1130, 74, 190, .75);
    g.dispose();
    return image;
  }

  static void firework (Graphics2D g, Random random, double cx, double cy, double reach, int color, double strength) {
    g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) (reach * 1.25), new float[] {0f, 1f}, new Color[] {alpha(color, .16 * strength), alpha(color, 0)}));
    g.fill(new Ellipse2D.Double(cx - reach * 1.25, cy - reach * 1.25, reach * 2.5, reach * 2.5));
    for (int ring = 0; ring < 3; ring++) {
      int count = 14 + ring * 8;
      double length = reach * (.42 + .29 * ring);
      for (int i = 0; i < count; i++) {
        double a = 2 * Math.PI * i / count + ring * .2 + (random.nextDouble() - .5) * .08, l = length * (.92 + .16 * random.nextDouble());
        double from = l * (.42 + .1 * ring), fall = l * l / reach * .11;
        double x0 = cx + Math.cos(a) * from, y0 = cy + Math.sin(a) * from, x1 = cx + Math.cos(a) * l, y1 = cy + Math.sin(a) * l + fall;
        g.setPaint(new GradientPaint((float) x0, (float) y0, alpha(color, 0), (float) x1, (float) y1, alpha(color, .8 * strength)));
        g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new QuadCurve2D.Double(x0, y0, (x0 + x1) / 2, (y0 + y1) / 2 - fall * .3, x1, y1));
        g.setColor(alpha(i % 4 == 0 ? 0xffffff : color, strength));
        double dot = 1.9 + (ring == 2 ? .5 : 0);
        g.fill(new Ellipse2D.Double(x1 - dot, y1 - dot, 2 * dot, 2 * dot));
      }
    }
  }

  static void skyline (Graphics2D g, Random random, double base, int color, double minH, double maxH, double windows) {
    double x = -20;
    while (x < W + 20) {
      double w = 46 + random.nextDouble() * 58, h = minH + (maxH - minH) * random.nextDouble();
      if (x + w / 2 > W * .28 && x + w / 2 < W * .72) {
        h *= .7;
      }
      g.setColor(new Color(color));
      g.fill(new Rectangle2D.Double(x, base - h, w + 1, H - base + h));
      switch (random.nextInt(4)) {
        case 0:
          g.fill(new Rectangle2D.Double(x + w * .46, base - h - 30, 3.2, 32));
          break;
        case 1: {
          Path2D roof = new Path2D.Double();
          roof.moveTo(x, base - h + 1);
          roof.lineTo(x + w / 2, base - h - 22);
          roof.lineTo(x + w, base - h + 1);
          roof.closePath();
          g.fill(roof);
          break;
        }
        case 2:
          g.fill(new Rectangle2D.Double(x + w * .2, base - h - 13, w * .6, 14));
          break;
        default:
          break;
      }
      for (double wy = base - h + 14; wy < H; wy += 19) {
        for (double wx = x + 9; wx < x + w - 12; wx += 14) {
          if (random.nextDouble() < .36) {
            g.setColor(alpha(random.nextInt(5) == 0 ? 0xffb27a : 0xffdf94, windows * (.45 + .5 * random.nextDouble())));
            g.fill(new Rectangle2D.Double(wx, wy, 5.5, 8));
          }
        }
      }
      x += w + (random.nextInt(3) == 0 ? 7 : 0);
    }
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
