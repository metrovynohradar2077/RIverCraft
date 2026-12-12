package com.rivercraft.fishing;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.AABB;

/** Close-up preview of the actual 7.2.8.1 decorative cargo geometry. */
public final class CargoGeometryPreview {
    private static final Color BG = new Color(0x101922);
    private static final Color PANEL = new Color(0x182632);
    private static final Color INK = new Color(0xf4ead5);
    private static final Color SUB = new Color(0x9db0ba);
    private static final double EPS = .006;

    private record Subject(String title, ShipDeck.CollisionPart collision) {}

    public static void main(String[] args) throws Exception {
        var plan = ShipDeck.plan(3);
        var subjects = new ArrayList<Subject>();
        subjects.add(new Subject("Дощатый ящик", plan.interior().collisionParts().stream()
            .filter(p -> p.name().equals("cargo_crate") && p.bounds().getYsize() < .60).findFirst().orElseThrow()));
        subjects.add(new Subject("Клепаная бочка", plan.interior().collisionParts().stream()
            .filter(p -> p.name().equals("cargo_cask")).findFirst().orElseThrow()));
        subjects.add(new Subject("Парусиновый тюк", plan.interior().collisionParts().stream()
            .filter(p -> p.name().equals("cargo_sack")).findFirst().orElseThrow()));

        int width = 1800, height = 720, panelWidth = 560;
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(BG);
            g.fillRect(0, 0, width, height);
            text(g, "RiverCraft 7.2.8.1 — детали грузового склада", 42, 54, 30, INK, true);
            text(g, "Фактические объёмы ShipHold: отдельные доски, крышки, крепления и прежние физические AABB", 42, 86, 17, SUB, false);
            for (int i = 0; i < subjects.size(); i++)
                drawSubject(g, plan.interior(), subjects.get(i), 36 + i * 588, 112, panelWidth, 560);
        } finally {
            g.dispose();
        }
        var out = Path.of(args[0]);
        Files.createDirectories(out);
        ImageIO.write(image, "PNG", out.resolve("cargo-details.png").toFile());
        System.out.println("Generated cargo-details.png from live ShipHold geometry");
    }

    private static void drawSubject(Graphics2D g, ShipHold.Layout layout, Subject subject,
                                    int px, int py, int pw, int ph) {
        g.setColor(PANEL);
        g.fillRoundRect(px, py, pw, ph, 12, 12);
        g.setColor(new Color(0x2a3e54));
        g.drawRoundRect(px, py, pw, ph, 12, 12);
        text(g, subject.title, px + 22, py + 38, 23, INK, true);

        var cp = subject.collision.bounds();
        var pieces = new ArrayList<ShipDeck.Piece>();
        for (var piece : java.util.stream.Stream.concat(layout.solid().stream(), layout.trim().stream()).toList()) {
            var b = piece.bounds();
            if (b.minX >= cp.minX - EPS && b.maxX <= cp.maxX + EPS
                && b.minY >= cp.minY - 1e-6 && b.maxY <= cp.maxY + 1e-6
                && b.minZ >= cp.minZ - EPS && b.maxZ <= cp.maxZ + EPS) pieces.add(piece);
        }
        pieces.sort(Comparator.comparingDouble(p -> {
            var c = p.bounds().getCenter();
            return c.x + c.y - c.z;
        }));

        double minU = Double.POSITIVE_INFINITY, maxU = Double.NEGATIVE_INFINITY;
        double minV = Double.POSITIVE_INFINITY, maxV = Double.NEGATIVE_INFINITY;
        for (var piece : pieces) for (var corner : corners(piece.bounds())) {
            double u = u(corner[0], corner[2]), v = v(corner[0], corner[1], corner[2]);
            minU = Math.min(minU, u); maxU = Math.max(maxU, u);
            minV = Math.min(minV, v); maxV = Math.max(maxV, v);
        }
        double scale = Math.min((pw - 70) / (maxU - minU), (ph - 135) / (maxV - minV));
        double ox = px + pw * .5 - (minU + maxU) * .5 * scale;
        double oy = py + 88 + (ph - 120) * .5 - (minV + maxV) * .5 * scale;
        for (var piece : pieces) drawPiece(g, piece, ox, oy, scale);
        text(g, pieces.size() + " визуальных деталей · AABB без изменений", px + 22, py + ph - 24, 15, SUB, false);
    }

    private static void drawPiece(Graphics2D g, ShipDeck.Piece piece, double ox, double oy, double scale) {
        var b = piece.bounds();
        var base = switch (piece.material()) {
            case ShipDeck.PLANKS -> new Color(0xa77b4e);
            case ShipDeck.BRONZE -> new Color(0xd0a557);
            case 3 -> new Color(0xc6bfa7);
            default -> new Color(0x745037);
        };
        // Camera looks from +X, +Y, -Z: draw front, right and top faces of every live cuboid.
        face(g, base, .78, ox, oy, scale,
            new double[]{b.minX, b.minY, b.minZ}, new double[]{b.maxX, b.minY, b.minZ},
            new double[]{b.maxX, b.maxY, b.minZ}, new double[]{b.minX, b.maxY, b.minZ});
        face(g, base, .63, ox, oy, scale,
            new double[]{b.maxX, b.minY, b.minZ}, new double[]{b.maxX, b.minY, b.maxZ},
            new double[]{b.maxX, b.maxY, b.maxZ}, new double[]{b.maxX, b.maxY, b.minZ});
        face(g, base, 1.0, ox, oy, scale,
            new double[]{b.minX, b.maxY, b.minZ}, new double[]{b.maxX, b.maxY, b.minZ},
            new double[]{b.maxX, b.maxY, b.maxZ}, new double[]{b.minX, b.maxY, b.maxZ});
    }

    private static void face(Graphics2D g, Color base, double shade, double ox, double oy, double scale,
                             double[]... points) {
        var polygon = new Polygon();
        for (var p : points) polygon.addPoint((int) Math.round(ox + u(p[0], p[2]) * scale),
            (int) Math.round(oy + v(p[0], p[1], p[2]) * scale));
        g.setColor(new Color((int) (base.getRed() * shade), (int) (base.getGreen() * shade), (int) (base.getBlue() * shade)));
        g.fillPolygon(polygon);
        g.setColor(new Color(0x2b1c14));
        g.setStroke(new BasicStroke(.8f));
        g.drawPolygon(polygon);
    }

    private static List<double[]> corners(AABB b) {
        var result = new ArrayList<double[]>(8);
        for (double x : new double[]{b.minX, b.maxX}) for (double y : new double[]{b.minY, b.maxY})
            for (double z : new double[]{b.minZ, b.maxZ}) result.add(new double[]{x, y, z});
        return result;
    }

    private static double u(double x, double z) { return (x + z) * .866025403784; }
    private static double v(double x, double y, double z) { return (x - z) * .5 - y; }

    private static void text(Graphics2D g, String value, int x, int y, int size, Color color, boolean bold) {
        g.setFont(new Font(Font.DIALOG, bold ? Font.BOLD : Font.PLAIN, size));
        g.setColor(color);
        g.drawString(value, x, y);
    }
}
