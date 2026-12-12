package com.rivercraft.fishing;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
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

/**
 * Software 3D shaded perspective & orthographic technical preview generator for RiverCraft 7.3.1.
 * Reads actual ShipDeck, ShipHold and ShipFurnitureGeometry Blockbench cuboids (no fake concept art!)
 * to produce:
 *  - Per-ship 3D perspective + side + top + bow + stern + layout sheets (ship-1..4-preview.png)
 *  - Tier III & IV detailed interior room sheets (ship-3-rooms.png, ship-4-rooms.png)
 *  - 3D isometric showcase of the 8 new 7.3.1 Blockbench models (blockbench_models/previews/furniture_731.png)
 */
public final class ShipDesignPreviews731 {
    private static final Color BG_TOP = new Color(0x0c1520);
    private static final Color BG_BOT = new Color(0x132231);
    private static final Color PANEL = new Color(0x152230);
    private static final Color BORDER = new Color(0x2d4359);
    private static final Color INK = new Color(0xf4ead5);
    private static final Color SUB = new Color(0x95b1bf);

    private static final String[] NAMES = {
        "I — Рыбацкая шлюпка (Fishing Skiff)",
        "II — Рыбацкий катер (Fishing Cutter)",
        "III — Странник бездны (Abyss Wanderer)",
        "IV — Полуночный корсар (Midnight Corsair)"
    };
    private static final String[] SLUGS = {"ship-1-skiff", "ship-2-cutter", "ship-3-wanderer", "ship-4-corsair"};

    private record Box3D(AABB b, Color c, boolean outline) {}
    private record Quad3D(double[] x, double[] y, double depth, Color fill, Color stroke) {}

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path outDir = root.resolve("tools/art/ship-design-731");
        Files.createDirectories(outDir);
        Path bbPrev = root.resolve("blockbench_models/previews");
        Files.createDirectories(bbPrev.resolve("models"));

        renderNewFurnitureShowcase(root, bbPrev);
        for (int tier = 1; tier <= 4; tier++) {
            renderShipSheet(tier, outDir.resolve(SLUGS[tier - 1] + "-preview.png"));
            if (tier >= 3) {
                renderRoomsSheet(tier, outDir.resolve(SLUGS[tier - 1] + "-rooms.png"));
            }
        }
        System.out.println("Generated 7.3.1 3D perspective & room previews in " + outDir + " and " + bbPrev);
    }

    private static Color matColor(int mat, boolean darkHull) {
        Color base = switch (mat) {
            case ShipDeck.WOOD -> new Color(0x5c3e2a);
            case ShipDeck.PLANKS -> new Color(0x9a7048);
            case ShipDeck.BRONZE -> new Color(0xc7994c);
            case ShipDeck.CANVAS -> new Color(0xd6cab0);
            case ShipDeck.GOLD -> new Color(0xe3b852);
            case ShipDeck.GLASS -> new Color(0x46c9cc);
            case ShipDeck.IRON -> new Color(0x3a404a);
            case ShipDeck.TEAL -> new Color(0x237d85);
            default -> new Color(0x6b4b34);
        };
        if (darkHull && (mat == ShipDeck.WOOD || mat == ShipDeck.PLANKS)) {
            return new Color(
                (int) (base.getRed() * 0.62),
                (int) (base.getGreen() * 0.64),
                (int) (base.getBlue() * 0.72));
        }
        return base;
    }

    private static List<Box3D> collectShipBoxes(int tier, boolean includeSails, boolean includeInterior) {
        var plan = ShipDeck.plan(tier);
        boolean dark = tier == 4;
        var list = new ArrayList<Box3D>();
        double deck = ShipDeck.floor(tier), l = plan.halfLength(), bulwarkTop = deck + (tier >= 3 ? .93 : .94);

        for (var p : plan.structure()) {
            if (!includeInterior && plan.interior().solid().contains(p)) continue;
            list.add(new Box3D(p.bounds(), matColor(p.material(), dark), true));
        }
        if (tier < 3) {
            for (var fp : plan.footprint()) {
                for (var course : plan.hullCourses(fp)) {
                    list.add(new Box3D(course, matColor(ShipDeck.WOOD, dark).darker(), true));
                }
            }
        }
        // Key exterior architectural features from ShipRenderer (prow, wheelhouse, masts, yards, sails, quarterdeck balustrade, stern gallery)
        if (tier == 1) {
            list.add(new Box3D(new AABB(-.12, .22, l, .12, bulwarkTop, l + .10), matColor(ShipDeck.IRON, false), true));
            list.add(new Box3D(new AABB(-.09, deck + .46, l + .10, .09, bulwarkTop + .08, l + .28), matColor(ShipDeck.WOOD, false), true));
            double mz = l - .09, top = bulwarkTop + 2.32;
            list.add(new Box3D(new AABB(-.07, bulwarkTop, mz - .07, .07, top, mz + .07), matColor(ShipDeck.WOOD, false), true));
            list.add(new Box3D(new AABB(-.92, top - .24, mz - .05, .92, top - .13, mz + .05), matColor(ShipDeck.WOOD, false), true));
            if (includeSails) {
                list.add(new Box3D(new AABB(-.84, top - 1.50, mz + .06, .84, top - .20, mz + .22), new Color(0xe4dcc8), true));
            }
            list.add(new Box3D(new AABB(-1.30, deck, .64, -.86, deck + .98, 1.16), new Color(0x4a8e99), true));
        }
        if (tier == 2) {
            list.add(new Box3D(new AABB(-.10, .26, l, .10, bulwarkTop + .08, l + .46), matColor(ShipDeck.WOOD, false), true));
            list.add(new Box3D(new AABB(-.11, deck + .76, l + .46, .11, bulwarkTop + .10, l + .60), matColor(ShipDeck.BRONZE, false), true));
            // Cutter wheelhouse shelter
            double whY = deck + 2.26, whTop = deck + 2.40;
            list.add(new Box3D(new AABB(-1.56, whY, -4.54, 1.56, whTop, -3.69), matColor(ShipDeck.WOOD, false), true));
            list.add(new Box3D(new AABB(-2.06, whY, -3.69, 2.06, whTop, -2.72), matColor(ShipDeck.WOOD, false), true));
            list.add(new Box3D(new AABB(-1.26, bulwarkTop + .08, -4.43, 1.26, whY - .12, -4.39), matColor(ShipDeck.GLASS, false), false));
            for (int s : new int[]{-1, 1}) {
                list.add(new Box3D(new AABB(s * 1.36 - .07, bulwarkTop, -4.48, s * 1.36 + .07, whY, -4.34), matColor(ShipDeck.WOOD, false), true));
                list.add(new Box3D(new AABB(s * 1.92 - .07, deck, -2.91, s * 1.92 + .07, whY, -2.77), matColor(ShipDeck.WOOD, false), true));
            }
            list.add(new Box3D(new AABB(-.50, deck, -4.30, .50, deck + 1.06, -3.84), new Color(0x6e4a32), true));
            list.add(new Box3D(new AABB(-2.28, deck, -1.28, -1.84, deck + 1.08, -.70), new Color(0x4a8e99), true));
        }
        if (tier > 1) {
            double mast = plan.mastZ(), top = plan.mastTop(), beam = plan.halfWidth() * .78;
            list.add(new Box3D(new AABB(-beam - .17, top - .16, mast - .09, beam + .17, top, mast + .09), matColor(ShipDeck.WOOD, dark), true));
            int steps = tier >= 3 ? 4 : 2;
            for (int s = 0; s < steps; s++) {
                double z0 = l + s * .52, y0 = bulwarkTop + .02 + s * .14, r = .10 - s * .018;
                list.add(new Box3D(new AABB(-r, y0, z0, r, y0 + r * 2, z0 + .52), matColor(ShipDeck.WOOD, dark), true));
            }
            double poleH = tier == 4 ? 2.55 : (tier == 3 ? 2.15 : 1.65);
            list.add(new Box3D(new AABB(-.07, top + .04, mast - .07, .07, top + poleH, mast + .07), matColor(ShipDeck.WOOD, dark), false));
            if (includeSails) {
                Color sailC = tier == 4 ? new Color(0x2a3340) : new Color(0xdfd7c5);
                double drop = tier >= 3 ? 3.85 : 2.65;
                list.add(new Box3D(new AABB(-plan.halfWidth() * .80, top - drop, mast + .08,
                    plan.halfWidth() * .80, top - .10, mast + .48), sailC, true));
                // Flag above yard
                double fl = tier == 4 ? 3.40 : (tier == 3 ? 2.85 : 2.30);
                double fh = tier == 4 ? 1.85 : (tier == 3 ? 1.60 : 1.30);
                list.add(new Box3D(new AABB(.10, top + poleH - fh - .12, mast - .04, .10 + fl, top + poleH - .12, mast + .04),
                    tier == 4 ? new Color(0x1f6e78) : new Color(0x2e8e94), true));
            }
        }
        if (tier >= 3) {
            double prowExt = tier == 4 ? 1.24 : .82;
            list.add(new Box3D(new AABB(-.13, ShipDeck.HULL_BOTTOM + .12, l + .10, .13, bulwarkTop, l + prowExt), matColor(ShipDeck.WOOD, dark), true));
            if (tier == 4) {
                list.add(new Box3D(new AABB(-.24, deck + .18, l + prowExt, .24, deck + 1.15, l + prowExt + .38), matColor(ShipDeck.GOLD, false), true));
                list.add(new Box3D(new AABB(-1.45, bulwarkTop + .28, l + 1.18, 1.45, bulwarkTop + .38, l + 1.28), matColor(ShipDeck.WOOD, dark), true));
                // 3-bay Grand Stern Gallery Windows & 3 Admiral's Poop Lanterns
                list.add(new Box3D(new AABB(-2.04, deck + .98, -l - .08, 2.04, deck + 2.18, -l), matColor(ShipDeck.GOLD, false), true));
                list.add(new Box3D(new AABB(-1.82, deck + 1.10, -l - .10, 1.82, deck + 2.04, -l - .04), matColor(ShipDeck.GLASS, false), false));
                double qTop = ShipDeck.ROOF + .31, capH = ShipDeck.ROOF + .95;
                for (int s : new int[]{-1, 1}) {
                    list.add(new Box3D(new AABB(s < 0 ? -2.92 : 2.78, capH - .09, -l, s < 0 ? -2.78 : 2.92, capH, -l + 3.43), matColor(ShipDeck.GOLD, false), true));
                    list.add(new Box3D(new AABB(s > 0 ? 2.92 : -3.02, qTop - .18, -l + 1.38, s > 0 ? 3.02 : -2.92, qTop + .42, -l + 2.06), matColor(ShipDeck.GOLD, false), true));
                }
                list.add(new Box3D(new AABB(-2.78, capH - .09, -l, 2.78, capH, -l + .14), matColor(ShipDeck.GOLD, false), true));
                for (int lp = -1; lp <= 1; lp++) {
                    double lx = lp * 1.45, lTop = capH + (lp == 0 ? .90 : .62);
                    list.add(new Box3D(new AABB(lx - .16, lTop - .44, -l - .34, lx + .16, lTop, -l), new Color(0xf5c85c), true));
                }
            } else {
                list.add(new Box3D(new AABB(-.15, deck + .48, l + prowExt, .15, bulwarkTop, l + prowExt + .28), matColor(ShipDeck.BRONZE, false), true));
                for (double wx : new double[]{-1.08, 1.08})
                    list.add(new Box3D(new AABB(wx - .36, deck + 1.06, -l - .06, wx + .36, deck + 1.90, -l), matColor(ShipDeck.GLASS, false), true));
            }
            // Auxiliary yards & sails
            double[] ez = tier == 3 ? new double[]{-5.80} : new double[]{-l * .42, l * .56};
            double[] et = tier == 3 ? new double[]{7.20} : new double[]{8.0, 8.4};
            double[] ew = tier == 3 ? new double[]{2.35} : new double[]{2.45, 2.90};
            Color sailC = tier == 4 ? new Color(0x2a3340) : new Color(0xdfd7c5);
            for (int i = 0; i < ez.length; i++) {
                list.add(new Box3D(new AABB(-ew[i], et[i] - .13, ez[i] - .09, ew[i], et[i] + .04, ez[i] + .09), matColor(ShipDeck.WOOD, dark), true));
                if (includeSails) {
                    list.add(new Box3D(new AABB(-ew[i] * .95, et[i] - 2.85, ez[i] + .08, ew[i] * .95, et[i] - .10, ez[i] + .42), sailC, true));
                }
            }
            // Broadside cannons
            for (int s : new int[]{-1, 1}) {
                for (double cz : ShipDeck.cannonZ(tier)) {
                    double inX = ShipDeck.innerHullX(tier, cz);
                    double cx = s * (inX - .46);
                    list.add(new Box3D(new AABB(Math.min(cx, s * (inX + .36)), deck + .38, cz - .14,
                        Math.max(cx, s * (inX + .36)), deck + .64, cz + .14), matColor(ShipDeck.IRON, false), true));
                }
            }
        }
        // Stations & Seats
        for (var st : ShipDeck.Station.values()) {
            if (!st.available(plan, tier) || st.boardingSide() != 0 || st == ShipDeck.Station.HATCH) continue;
            var f = plan.furniture(st);
            if (!includeInterior && f.minY < deck - .5) continue;
            Color c = st.seat() >= 0 ? new Color(0x308a8e) : (st == ShipDeck.Station.HELM ? new Color(0xc7994c) : new Color(0x528f9c));
            list.add(new Box3D(f, c, true));
        }
        if (includeInterior) {
            for (var fix : plan.interior().fixtures()) list.add(new Box3D(fix.bounds(), new Color(0x3a9299), true));
            for (var sh : plan.interior().shelves()) list.add(new Box3D(sh, new Color(0x69b4bd), true));
            for (var lp : plan.interior().lanterns()) list.add(new Box3D(lp, new Color(0xf5cf62), true));
        }
        return list;
    }

    private static void renderShipSheet(int tier, Path out) throws Exception {
        int W = 1920, H = 1380;
        var img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, BG_TOP, 0, H, BG_BOT));
            g.fillRect(0, 0, W, H);

            var plan = ShipDeck.plan(tier);
            double l = plan.halfLength(), w = plan.halfWidth(), deck = ShipDeck.floor(tier);
            double maxY = tier == 1 ? deck + 3.6 : plan.mastTop() + (tier == 4 ? 2.9 : 2.3);
            double minY = plan.bottom() - .2;

            text(g, NAMES[tier - 1] + " — 3D-превью и технические проекции (RiverCraft 7.3.1)", 40, 50, 28, INK, true);
            text(g, String.format(java.util.Locale.ROOT,
                "Габариты: %.1f × %.1f бл.  ·  Мест: %d  ·  Палуба Y=%.2f  ·  Фактическая геометрия ShipDeck / ShipHold / Blockbench",
                l * 2, w * 2, plan.seats().size(), deck), 40, 78, 15, SUB, false);

            var extBoxes = collectShipBoxes(tier, true, false);
            var structBoxes = collectShipBoxes(tier, false, true);

            // Row 1: 3D Perspective (left 1160x530) + Bow & Stern Views (right 680x530 split)
            int p3x = 36, p3y = 100, p3w = 1140, p3h = 540;
            int pFrX = 1196, pFrY = 100, pFrW = 336, pFrH = 540;
            int pBkX = 1548, pBkY = 100, pBkW = 336, pBkH = 540;
            // Row 2: Side View (left 920x350) + Top Deck Plan (right 920x350)
            int pSdX = 36, pSdY = 660, pSdW = 914, pSdH = 340;
            int pTpX = 970, pTpY = 660, pTpW = 914, pTpH = 340;
            // Row 3: Internal Layout / Longitudinal Section (full 1848x330)
            int pLyX = 36, pLyY = 1020, pLyW = 1848, pLyH = 326;

            panel(g, p3x, p3y, p3w, p3h, "Общий вид в перспективе (3/4, нос-правый борт, фактическая геометрия + паруса)");
            panel(g, pFrX, pFrY, pFrW, pFrH, "Вид носа (спереди)");
            panel(g, pBkX, pBkY, pBkW, pBkH, "Вид кормы (сзади)");
            panel(g, pSdX, pSdY, pSdW, pSdH, "Вид сбоку (правый борт)");
            panel(g, pTpX, pTpY, pTpW, pTpH, "Вид сверху (главная палуба)");
            panel(g, pLyX, pLyY, pLyW, pLyH, "Схема внутренней планировки и продольный разрез");

            g.setClip(p3x + 2, p3y + 32, p3w - 4, p3h - 34);
            drawPerspective3D(g, extBoxes, p3x, p3y + 32, p3w, p3h - 34, 34.0, 21.0, l, maxY);

            g.setClip(pFrX + 2, pFrY + 32, pFrW - 4, pFrH - 34);
            drawEndView(g, extBoxes, pFrX, pFrY + 34, pFrW, pFrH - 42, w, minY, maxY, true);

            g.setClip(pBkX + 2, pBkY + 32, pBkW - 4, pBkH - 34);
            drawEndView(g, extBoxes, pBkX, pBkY + 34, pBkW, pBkH - 42, w, minY, maxY, false);

            g.setClip(pSdX + 2, pSdY + 32, pSdW - 4, pSdH - 34);
            drawSideView(g, extBoxes, pSdX, pSdY + 34, pSdW, pSdH - 42, l + (tier >= 3 ? 2.2 : 1.0), minY, maxY, false);

            g.setClip(pTpX + 2, pTpY + 32, pTpW - 4, pTpH - 34);
            drawTopView(g, structBoxes, pTpX, pTpY + 34, pTpW, pTpH - 42, l + 1.0, w, deck - .2, maxY);

            g.setClip(pLyX + 2, pLyY + 32, pLyW - 4, pLyH - 34);
            if (tier >= 3) {
                drawSideView(g, structBoxes, pLyX, pLyY + 34, pLyW, pLyH - 42, l + .4, minY, ShipDeck.ROOF + 1.15, true);
            } else {
                drawTopView(g, structBoxes, pLyX + 40, pLyY + 34, pLyW / 2 - 60, pLyH - 42, l + .4, w, deck - .1, deck + 2.0);
                drawSideView(g, structBoxes, pLyX + pLyW / 2 + 20, pLyY + 34, pLyW / 2 - 60, pLyH - 42, l + .6, minY, deck + 2.8, true);
            }
            g.setClip(null);
        } finally {
            g.dispose();
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void renderRoomsSheet(int tier, Path out) throws Exception {
        int W = 1920, H = 1320;
        var img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, BG_TOP, 0, H, BG_BOT));
            g.fillRect(0, 0, W, H);

            var plan = ShipDeck.plan(tier);
            double l = plan.halfLength(), w = plan.halfWidth(), deck = ShipDeck.floor(tier), shift = ShipDeck.cabinShift(tier);
            text(g, NAMES[tier - 1] + " — Интерьеры помещений (каюта, спальный отсек, камбуз, склад, мастерская)", 40, 50, 26, INK, true);
            text(g, "Все помещения построены по фактическим координатам ShipDeck / ShipHold / Blockbench (RiverCraft 7.3.1)", 40, 78, 15, SUB, false);

            var boxes = collectShipBoxes(tier, false, true);
            // Add cabin carpet & cabinets so they appear in cabin cutaway
            double rugHalf = tier == 4 ? 1.32 : 1.08;
            boxes.add(new Box3D(new AABB(-rugHalf, deck + .001, -7.38 + shift, rugHalf, deck + .012, -4.08 + shift), matColor(ShipDeck.TEAL, false), false));
            boxes.add(new Box3D(new AABB(1.16, deck, -8.12 + shift, 1.84, deck + 1.36, -7.56 + shift), new Color(0x6e4a32), true));
            if (tier == 4) {
                boxes.add(new Box3D(new AABB(-1.84, deck, -8.12 + shift, -1.16, deck + 1.36, -7.56 + shift), new Color(0x6e4a32), true));
            }
            for (var p : plan.interior().trim()) {
                boxes.add(new Box3D(p.bounds(), matColor(p.material(), false), false));
            }

            // Top row (Y 100..520): 3 panels — Captain's Cabin (3D cutaway) + Crew Quarters + Galley & Mess
            int r1y = 100, r1h = 410;
            panel(g, 36, r1y, 600, r1h, "Капитанская каюта (3D-разрез без крыши)");
            panel(g, 656, r1y, 600, r1h, "Спальный отсек (4 койки, тумбы, ковёр)");
            panel(g, 1276, r1y, 608, r1h, "Камбуз и столовая (печь, стол, буфет)");

            // Middle row (Y 530..880): Cargo Hold + Workshop
            int r2y = 530, r2h = 340;
            panel(g, 36, r2y, 914, r2h, "Грузовой склад (сундуки, бочки из клёпок, ящики, тюк)");
            panel(g, 970, r2y, 914, r2h, "Мастерская (верстак, стойка снастей, катушки, инструменты)");

            // Bottom row (Y 890..1290): Full Lower Deck Plan
            int r3y = 890, r3h = 398;
            panel(g, 36, r3y, 1848, r3h, "Общая схема нижней палубы — все 5 отсеков и свободный центральный проход");

            // 1. Captain's Cabin 3D cutaway (layered: floor -> back walls -> furniture so large floor slabs never occlude furniture)
            var cabinBoxes = filterRange(boxes, -2.2, 2.2, deck - .16, ShipDeck.CABIN_WALL_TOP - .05, -l, -3.5 + shift);
            g.setClip(38, r1y + 32, 596, r1h - 34);
            drawLayeredRoom3D(g, cabinBoxes, 38, r1y + 32, 596, r1h - 34, 38.0, 30.0, deck);

            // 2. Crew Quarters 3D cutaway
            double crewEnd = tier == 4 ? -10.50 : -7.35;
            var crewBoxes = filterRange(boxes, -w, w, ShipDeck.HOLD_FLOOR - .14, ShipDeck.HOLD_CEILING - .14, -l, crewEnd + .15);
            g.setClip(658, r1y + 32, 596, r1h - 34);
            drawLayeredRoom3D(g, crewBoxes, 658, r1y + 32, 596, r1h - 34, 36.0, 32.0, ShipDeck.HOLD_FLOOR);

            // 3. Galley & Mess 3D cutaway
            var gmBoxes = filterRange(boxes, -w, w, ShipDeck.HOLD_FLOOR - .14, ShipDeck.HOLD_CEILING - .14, crewEnd - .1, -1.8);
            g.setClip(1278, r1y + 32, 604, r1h - 34);
            drawLayeredRoom3D(g, gmBoxes, 1278, r1y + 32, 604, r1h - 34, -36.0, 32.0, ShipDeck.HOLD_FLOOR);

            // 4. Cargo Hold 3D cutaway
            double cargoEnd = tier == 4 ? 10.25 : 7.04;
            var cargoBoxes = filterRange(boxes, -w, w, ShipDeck.HOLD_FLOOR - .14, ShipDeck.HOLD_CEILING - .14, 1.8, cargoEnd + .1);
            g.setClip(38, r2y + 32, 910, r2h - 34);
            drawLayeredRoom3D(g, cargoBoxes, 38, r2y + 32, 910, r2h - 34, 35.0, 30.0, ShipDeck.HOLD_FLOOR);

            // 5. Workshop 3D cutaway
            var wsBoxes = filterRange(boxes, -w, w, ShipDeck.HOLD_FLOOR - .14, ShipDeck.HOLD_CEILING - .14, cargoEnd - .1, l - 1.5);
            g.setClip(972, r2y + 32, 910, r2h - 34);
            drawLayeredRoom3D(g, wsBoxes, 972, r2y + 32, 910, r2h - 34, -35.0, 30.0, ShipDeck.HOLD_FLOOR);

            // 6. Full Lower Deck Plan
            g.setClip(38, r3y + 32, 1844, r3h - 34);
            drawTopView(g, boxes, 38, r3y + 34, 1844, r3h - 42, l + .3, w, ShipDeck.HOLD_FLOOR - .15, ShipDeck.HOLD_CEILING - .05);
            g.setClip(null);
        } finally {
            g.dispose();
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    /** Renders a crisp 3D isometric sheet of the 8 newly authored 7.3.1 Blockbench models using their real textures! */
    private static void renderNewFurnitureShowcase(Path root, Path bbPrev) throws Exception {
        ShipFurnitureGeometry.Model[] added = {
            ShipFurnitureGeometry.Model.CAPTAINS_CHAIR, ShipFurnitureGeometry.Model.DECK_BENCH,
            ShipFurnitureGeometry.Model.SHIP_WHEEL, ShipFurnitureGeometry.Model.REPAIR_BENCH,
            ShipFurnitureGeometry.Model.MESS_TABLE, ShipFurnitureGeometry.Model.GALLEY_COUNTER,
            ShipFurnitureGeometry.Model.CABINET, ShipFurnitureGeometry.Model.TACKLE_RACK
        };
        String[] labels = {
            "Капитанское кресло", "Корабельная скамья", "Штурвал и нактоуз", "Верстак ремонта",
            "Стол столовой", "Буфет камбуза", "Капитанский шкаф", "Стойка снастей"
        };
        int W = 1600, H = 900;
        var sheet = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(0x121c27));
            g.fillRect(0, 0, W, H);
            text(g, "RiverCraft 7.3.1 — Новые модели Blockbench (8 моделей, 64×64 пиксель-арт)", 40, 50, 28, INK, true);
            text(g, "Отрисовка из реальных JSON-моделей и текстур src/main/resources/assets/rivercraft/", 40, 78, 15, SUB, false);

            int cw = 368, ch = 376, gap = 18;
            for (int i = 0; i < added.length; i++) {
                var model = added[i];
                BufferedImage tex = ImageIO.read(root.resolve("src/main/resources/assets/rivercraft/textures/ship/furniture_" + model.file + ".png").toFile());
                var single = new BufferedImage(520, 520, BufferedImage.TYPE_INT_RGB);
                Graphics2D sg = single.createGraphics();
                try {
                    sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    sg.setColor(new Color(0x162230));
                    sg.fillRect(0, 0, 520, 520);
                    renderBlockbenchModel(sg, model.mesh, tex, 0, 10, 520, 470);
                    text(sg, labels[i] + " (" + model.mesh.cubes().size() + " куб.)", 20, 498, 18, INK, true);
                } finally {
                    sg.dispose();
                }
                ImageIO.write(single, "PNG", bbPrev.resolve("models/" + model.file + ".png").toFile());

                int col = i % 4, row = i / 4;
                int px = 36 + col * (cw + gap), py = 104 + row * (ch + gap);
                panel(g, px, py, cw, ch, labels[i] + "  ·  " + model.mesh.cubes().size() + " куб.");
                g.setClip(px + 2, py + 32, cw - 4, ch - 34);
                renderBlockbenchModel(g, model.mesh, tex, px + 8, py + 36, cw - 16, ch - 44);
                g.setClip(null);
            }
        } finally {
            g.dispose();
        }
        ImageIO.write(sheet, "PNG", bbPrev.resolve("furniture_731.png").toFile());
    }

    private static void renderBlockbenchModel(Graphics2D g, ShipFurnitureGeometry.Mesh mesh, BufferedImage tex,
                                              int px, int py, int pw, int ph) {
        var boxes = new ArrayList<Box3D>();
        for (var cube : mesh.cubes()) {
            var f = cube.from();
            var t = cube.to();
            Color c = new Color(0x7c593c);
            if (!cube.faces().isEmpty()) {
                float[] uv = cube.faces().get(0).uv();
                int tx = Math.max(0, Math.min(63, (int) ((uv[0] + uv[2]) * 0.5f)));
                int ty = Math.max(0, Math.min(63, (int) ((uv[1] + uv[3]) * 0.5f)));
                c = new Color(tex.getRGB(tx, ty));
            }
            boxes.add(new Box3D(new AABB(f[0] / 16.0, f[1] / 16.0, f[2] / 16.0, t[0] / 16.0, t[1] / 16.0, t[2] / 16.0), c, true));
        }
        drawPerspective3D(g, boxes, px, py, pw, ph, -36.0, 26.0, 0.72, 1.05);
    }

    private static List<Box3D> filterRange(List<Box3D> src, double x0, double x1, double y0, double y1, double z0, double z1) {
        var out = new ArrayList<Box3D>();
        for (var it : src) {
            var b = it.b;
            if (b.maxX < x0 || b.minX > x1 || b.maxY < y0 || b.minY > y1 || b.maxZ < z0 || b.minZ > z1) continue;
            out.add(it);
        }
        return out;
    }

    private static void drawLayeredRoom3D(Graphics2D g, List<Box3D> boxes, int px, int py, int pw, int ph,
                                          double yawDeg, double pitchDeg, double floorY) {
        if (boxes.isEmpty()) return;
        // Split floor slabs into a background layer so large deck slabs never depth-occlude interior furniture.
        double minX = 1e9, maxX = -1e9, minY = 1e9, maxY = -1e9, minZ = 1e9, maxZ = -1e9;
        var floors = new ArrayList<Box3D>();
        var props = new ArrayList<Box3D>();
        for (var it : boxes) {
            minX = Math.min(minX, it.b.minX); maxX = Math.max(maxX, it.b.maxX);
            minY = Math.min(minY, it.b.minY); maxY = Math.max(maxY, it.b.maxY);
            minZ = Math.min(minZ, it.b.minZ); maxZ = Math.max(maxZ, it.b.maxZ);
            if (it.b.maxY <= floorY + .02) floors.add(it);
            else props.add(it);
        }
        drawPerspective3DBounds(g, floors, px, py, pw, ph, yawDeg, pitchDeg, minX, maxX, minY, maxY, minZ, maxZ);
        drawPerspective3DBounds(g, props, px, py, pw, ph, yawDeg, pitchDeg, minX, maxX, minY, maxY, minZ, maxZ);
    }

    private static void drawPerspective3D(Graphics2D g, List<Box3D> boxes, int px, int py, int pw, int ph,
                                          double yawDeg, double pitchDeg, double spanZ, double spanY) {
        if (boxes.isEmpty()) return;
        double minX = 1e9, maxX = -1e9, minY = 1e9, maxY = -1e9, minZ = 1e9, maxZ = -1e9;
        for (var it : boxes) {
            minX = Math.min(minX, it.b.minX); maxX = Math.max(maxX, it.b.maxX);
            minY = Math.min(minY, it.b.minY); maxY = Math.max(maxY, it.b.maxY);
            minZ = Math.min(minZ, it.b.minZ); maxZ = Math.max(maxZ, it.b.maxZ);
        }
        drawPerspective3DBounds(g, boxes, px, py, pw, ph, yawDeg, pitchDeg, minX, maxX, minY, maxY, minZ, maxZ);
    }

    private static void drawPerspective3DBounds(Graphics2D g, List<Box3D> boxes, int px, int py, int pw, int ph,
                                                double yawDeg, double pitchDeg,
                                                double minX, double maxX, double minY, double maxY, double minZ, double maxZ) {
        if (boxes.isEmpty()) return;
        double cx = (minX + maxX) * .5, cy = (minY + maxY) * .5, cz = (minZ + maxZ) * .5;
        double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
        double cyaw = Math.cos(yaw), syaw = Math.sin(yaw);
        double cp = Math.cos(pitch), sp = Math.sin(pitch);

        // Auto-fit scale from projected bounding-box corners
        double pMinX = 1e9, pMaxX = -1e9, pMinY = 1e9, pMaxY = -1e9;
        double[] xs = {minX, maxX}, ys = {minY, maxY}, zs = {minZ, maxZ};
        for (double x : xs) for (double y : ys) for (double z : zs) {
            double rx = (x - cx) * cyaw + (z - cz) * syaw;
            double rz = -(x - cx) * syaw + (z - cz) * cyaw;
            double ry = (y - cy) * cp - rz * sp;
            pMinX = Math.min(pMinX, rx); pMaxX = Math.max(pMaxX, rx);
            pMinY = Math.min(pMinY, ry); pMaxY = Math.max(pMaxY, ry);
        }
        double scale = Math.min((pw - 52) / Math.max(0.5, pMaxX - pMinX), (ph - 44) / Math.max(0.5, pMaxY - pMinY));
        double ox = px + pw * .5 - (pMinX + pMaxX) * .5 * scale;
        double oy = py + ph * .5 + (pMinY + pMaxY) * .5 * scale;

        var quads = new ArrayList<Quad3D>(boxes.size() * 3);
        int[][] faces = {
            {2, 3, 7, 6}, // +Y top
            {0, 4, 5, 1}, // -Y bottom
            {4, 6, 7, 5}, // +Z front
            {0, 1, 3, 2}, // -Z back
            {1, 5, 7, 3}, // +X right
            {0, 2, 6, 4}  // -X left
        };
        double[][] normals = {{0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}};
        float[] shades = {1.06f, 0.56f, 0.90f, 0.72f, 0.84f, 0.66f};

        for (var it : boxes) {
            var b = it.b;
            double[][] v = {
                {b.minX, b.minY, b.minZ}, {b.maxX, b.minY, b.minZ},
                {b.minX, b.maxY, b.minZ}, {b.maxX, b.maxY, b.minZ},
                {b.minX, b.minY, b.maxZ}, {b.maxX, b.minY, b.maxZ},
                {b.minX, b.maxY, b.maxZ}, {b.maxX, b.maxY, b.maxZ}
            };
            double[] pxv = new double[8], pyv = new double[8], pzv = new double[8];
            for (int i = 0; i < 8; i++) {
                double dx = v[i][0] - cx, dy = v[i][1] - cy, dz = v[i][2] - cz;
                double rx = dx * cyaw + dz * syaw;
                double rz = -dx * syaw + dz * cyaw;
                double ry = dy * cp - rz * sp;
                double depth = dy * sp + rz * cp;
                pxv[i] = ox + rx * scale;
                pyv[i] = oy - ry * scale;
                pzv[i] = depth;
            }
            for (int f = 0; f < 6; f++) {
                double[] n = normals[f];
                double rnz = -n[0] * syaw + n[2] * cyaw;
                double viewDot = n[1] * sp + rnz * cp;
                if (viewDot <= -0.02) continue;
                int[] idx = faces[f];
                double[] qx = {pxv[idx[0]], pxv[idx[1]], pxv[idx[2]], pxv[idx[3]]};
                double[] qy = {pyv[idx[0]], pyv[idx[1]], pyv[idx[2]], pyv[idx[3]]};
                double depth = (pzv[idx[0]] + pzv[idx[1]] + pzv[idx[2]] + pzv[idx[3]]) * .25;
                Color col = shade(it.c, shades[f]);
                quads.add(new Quad3D(qx, qy, depth, col, it.outline ? shade(it.c, 0.32f) : null));
            }
        }
        quads.sort(Comparator.comparingDouble(Quad3D::depth));
        for (var q : quads) {
            var poly = new Polygon();
            for (int i = 0; i < 4; i++) poly.addPoint((int) Math.round(q.x[i]), (int) Math.round(q.y[i]));
            g.setColor(q.fill);
            g.fillPolygon(poly);
            if (q.stroke != null) {
                g.setColor(q.stroke);
                g.drawPolygon(poly);
            }
        }
    }

    private static void drawTopView(Graphics2D g, List<Box3D> boxes, int px, int py, int pw, int ph,
                                    double l, double w, double minY, double maxY) {
        double scale = Math.min((pw - 56) / (l * 2.0 + 1.0), (ph - 44) / (w * 2.0 + 1.0));
        double cx = px + pw * .5, cy = py + ph * .5;
        var sorted = new ArrayList<Box3D>();
        for (var it : boxes) if (it.b.maxY >= minY && it.b.minY <= maxY) sorted.add(it);
        sorted.sort(Comparator.comparingDouble(a -> a.b.maxY));
        for (var it : sorted) {
            rect(g, (int) Math.round(cx + it.b.minZ * scale), (int) Math.round(cy + it.b.minX * scale),
                (int) Math.round(cx + it.b.maxZ * scale), (int) Math.round(cy + it.b.maxX * scale),
                it.c, it.outline ? shade(it.c, .35f) : null);
        }
    }

    private static void drawSideView(Graphics2D g, List<Box3D> boxes, int px, int py, int pw, int ph,
                                     double l, double minY, double maxY, boolean section) {
        double scale = Math.min((pw - 56) / (l * 2.0 + 1.0), (ph - 40) / (maxY - minY + .6));
        double cx = px + pw * .5, baseY = py + ph - 20 + minY * scale;
        int wy = (int) Math.round(baseY - ShipDeck.WATERLINE * scale);
        g.setColor(new Color(0x3a8eb8));
        g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[]{7, 5}, 0));
        g.drawLine(px + 12, wy, px + pw - 12, wy);
        g.setStroke(new BasicStroke(1f));
        var sorted = new ArrayList<Box3D>();
        for (var it : boxes) {
            if (section && (it.b.maxX < -0.75 || it.b.minX > 0.75)) continue;
            sorted.add(it);
        }
        sorted.sort(Comparator.comparingDouble(a -> section ? -Math.abs(a.b.getCenter().x) : a.b.maxX));
        for (var it : sorted) {
            rect(g, (int) Math.round(cx + it.b.minZ * scale), (int) Math.round(baseY - it.b.maxY * scale),
                (int) Math.round(cx + it.b.maxZ * scale), (int) Math.round(baseY - it.b.minY * scale),
                it.c, it.outline ? shade(it.c, .35f) : null);
        }
    }

    private static void drawEndView(Graphics2D g, List<Box3D> boxes, int px, int py, int pw, int ph,
                                    double w, double minY, double maxY, boolean front) {
        double scale = Math.min((pw - 32) / (w * 2.0 + 1.2), (ph - 42) / (maxY - minY + .6));
        double cx = px + pw * .5, baseY = py + ph - 20 + minY * scale;
        var sorted = new ArrayList<Box3D>(boxes);
        sorted.sort(Comparator.comparingDouble(a -> front ? a.b.maxZ : -a.b.minZ));
        for (var it : sorted) {
            double ax0 = front ? -it.b.maxX : it.b.minX, ax1 = front ? -it.b.minX : it.b.maxX;
            rect(g, (int) Math.round(cx + ax0 * scale), (int) Math.round(baseY - it.b.maxY * scale),
                (int) Math.round(cx + ax1 * scale), (int) Math.round(baseY - it.b.minY * scale),
                it.c, it.outline ? shade(it.c, .35f) : null);
        }
    }

    private static Color shade(Color c, float f) {
        return new Color(
            Math.max(0, Math.min(255, Math.round(c.getRed() * f))),
            Math.max(0, Math.min(255, Math.round(c.getGreen() * f))),
            Math.max(0, Math.min(255, Math.round(c.getBlue() * f))));
    }

    private static void panel(Graphics2D g, int x, int y, int w, int h, String title) {
        g.setColor(PANEL);
        g.fillRoundRect(x, y, w, h, 10, 10);
        g.setColor(BORDER);
        g.drawRoundRect(x, y, w, h, 10, 10);
        text(g, title, x + 14, y + 23, 14, INK, true);
    }

    private static void rect(Graphics2D g, int x0, int y0, int x1, int y1, Color fill, Color stroke) {
        int rw = Math.max(1, x1 - x0), rh = Math.max(1, y1 - y0);
        g.setColor(fill);
        g.fillRect(x0, y0, rw, rh);
        if (stroke != null && rw >= 3 && rh >= 3) {
            g.setColor(stroke);
            g.drawRect(x0, y0, rw, rh);
        }
    }

    private static void text(Graphics2D g, String s, int x, int y, int size, Color c, boolean bold) {
        g.setFont(new Font(Font.DIALOG, bold ? Font.BOLD : Font.PLAIN, size));
        g.setColor(c);
        g.drawString(s, x, y);
    }
}
