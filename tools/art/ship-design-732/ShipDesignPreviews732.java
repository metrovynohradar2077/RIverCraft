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
 * RiverCraft 7.3.2 comparative preview generator with 1.8-block Minecraft player scale silhouettes.
 * Renders directly from live ShipDeck, ShipHold & ShipFurnitureGeometry models:
 *  - Per-ship sheets (side, bow, stern, 3D perspective + 1.8-block player silhouette on deck)
 *  - Tier III & IV interior sheets (captain's cabin + lower deck rooms with player silhouette)
 *  - Redesigned furniture & helm wheel showcase next to a 1.8-block player silhouette
 *  - Side-by-side BEFORE (7.3.1) vs AFTER (7.3.2) comparison sheets
 */
public final class ShipDesignPreviews732 {
    private static final Color BG_TOP = new Color(0x0c1520);
    private static final Color BG_BOT = new Color(0x132231);
    private static final Color PANEL = new Color(0x152230);
    private static final Color BORDER = new Color(0x2d4359);
    private static final Color INK = new Color(0xf4ead5);
    private static final Color SUB = new Color(0x95b1bf);
    private static final Color PLAYER_SKIN = new Color(0xd9a882);
    private static final Color PLAYER_TUNIC = new Color(0x3ba8b8);
    private static final Color PLAYER_PANTS = new Color(0x2f4156);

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
        Path outDir = root.resolve("tools/art/ship-design-732");
        Files.createDirectories(outDir);

        renderFurnitureScaleShowcase(root, outDir.resolve("furniture-scale-732.png"));
        for (int tier = 1; tier <= 4; tier++) {
            renderShipSheet(tier, outDir.resolve(SLUGS[tier - 1] + "-732.png"));
            if (tier >= 3) {
                renderRoomsSheet(tier, outDir.resolve(SLUGS[tier - 1] + "-interiors-732.png"));
            }
        }
        renderCompareSheet(
            root.resolve("backups/7.3.1/ship-design-731"), outDir,
            outDir.resolve("compare-before-after-ships.png"),
            outDir.resolve("compare-before-after-interiors.png"));
        System.out.println("Generated all 7.3.2 comparative previews with 1.8-block player silhouettes in " + outDir);
    }

    /** Unified 7.3.2 Dark Fantasy palette colors matching fishing_ship.png & furniture textures. */
    private static Color matColor(int mat, boolean flagshipHull) {
        Color base = switch (mat) {
            case ShipDeck.WOOD -> new Color(0x422e22);
            case ShipDeck.PLANKS -> new Color(0x684d38);
            case ShipDeck.BRONZE -> new Color(0xa48248);
            case ShipDeck.CANVAS -> new Color(0xd4cab4);
            case ShipDeck.GOLD -> new Color(0xcca546);
            case ShipDeck.GLASS -> new Color(0x368f9c);
            case ShipDeck.IRON -> new Color(0x2c3139);
            case ShipDeck.TEAL -> new Color(0x216b74);
            default -> new Color(0x52392b);
        };
        if (flagshipHull && (mat == ShipDeck.WOOD || mat == ShipDeck.PLANKS)) {
            return new Color(
                (int) (base.getRed() * 0.80),
                (int) (base.getGreen() * 0.81),
                (int) (base.getBlue() * 0.86));
        }
        return base;
    }

    /** Adds a standard 1.80-block tall x 0.60-block wide Minecraft player silhouette standing at (cx, floorY, cz). */
    private static void addPlayerSilhouette(List<Box3D> list, double cx, double floorY, double cz) {
        // Legs: y = 0.00..0.72
        list.add(new Box3D(new AABB(cx - 0.24, floorY, cz - 0.12, cx - 0.02, floorY + 0.72, cz + 0.12), PLAYER_PANTS, true));
        list.add(new Box3D(new AABB(cx + 0.02, floorY, cz - 0.12, cx + 0.24, floorY + 0.72, cz + 0.12), PLAYER_PANTS, true));
        // Torso: y = 0.72..1.35
        list.add(new Box3D(new AABB(cx - 0.24, floorY + 0.72, cz - 0.13, cx + 0.24, floorY + 1.35, cz + 0.13), PLAYER_TUNIC, true));
        // Arms: x = ±0.24..±0.42
        list.add(new Box3D(new AABB(cx - 0.42, floorY + 0.74, cz - 0.11, cx - 0.24, floorY + 1.34, cz + 0.11), PLAYER_TUNIC.darker(), true));
        list.add(new Box3D(new AABB(cx + 0.24, floorY + 0.74, cz - 0.11, cx + 0.42, floorY + 1.34, cz + 0.11), PLAYER_TUNIC.darker(), true));
        // Head: y = 1.35..1.80 (0.45x0.45x0.45)
        list.add(new Box3D(new AABB(cx - 0.225, floorY + 1.35, cz - 0.225, cx + 0.225, floorY + 1.80, cz + 0.225), PLAYER_SKIN, true));
    }

    private static List<Box3D> collectShipBoxes(int tier, boolean includeSails, boolean includeInterior, boolean withPlayer) {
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
        // Architectural exterior elements matching ShipRenderer 7.3.2
        if (tier == 1) {
            list.add(new Box3D(new AABB(-.12, .22, l, .12, bulwarkTop, l + .10), matColor(ShipDeck.IRON, false), true));
            list.add(new Box3D(new AABB(-.09, deck + .46, l + .10, .09, bulwarkTop + .08, l + .30), matColor(ShipDeck.WOOD, false), true));
            double mz = l - .09, top = bulwarkTop + 2.85;
            list.add(new Box3D(new AABB(-.07, bulwarkTop, mz - .07, .07, top, mz + .07), matColor(ShipDeck.WOOD, false), true));
            list.add(new Box3D(new AABB(-1.12, top - .24, mz - .05, 1.12, top - .13, mz + .05), matColor(ShipDeck.WOOD, false), true));
            if (includeSails) {
                list.add(new Box3D(new AABB(-1.04, top - 1.98, mz + .08, 1.04, top - .22, mz + .28), new Color(0xdad1bc), true));
            }
        }
        if (tier == 2) {
            list.add(new Box3D(new AABB(-.10, .26, l, .10, bulwarkTop + .12, l + .56), matColor(ShipDeck.WOOD, false), true));
            list.add(new Box3D(new AABB(-.11, deck + .78, l + .56, .11, bulwarkTop + .14, l + .72), matColor(ShipDeck.BRONZE, false), true));
            double whY = deck + 2.28, whTop = deck + 2.42;
            list.add(new Box3D(new AABB(-1.56, whY, -4.54, 1.56, whTop, -3.69), matColor(ShipDeck.WOOD, false), true));
            list.add(new Box3D(new AABB(-2.10, whY, -3.69, 2.10, whTop, -2.72), matColor(ShipDeck.WOOD, false), true));
            list.add(new Box3D(new AABB(-1.18, whTop, -4.38, 1.18, whTop + .14, -2.88), matColor(ShipDeck.WOOD, false), true));
            list.add(new Box3D(new AABB(-1.26, bulwarkTop + .08, -4.43, 1.26, whY - .12, -4.39), matColor(ShipDeck.GLASS, false), false));
        }
        if (tier >= 2) {
            double mast = plan.mastZ(), top = plan.mastTop(), mainYard = plan.halfWidth() * (tier == 4 ? .92 : .88);
            int metal = tier == 4 ? ShipDeck.GOLD : ShipDeck.BRONZE;
            double courseY = tier == 4 ? top - 3.35 : tier == 3 ? top - 2.20 : top;
            list.add(new Box3D(new AABB(-mainYard - .18, courseY - .16, mast - .09, mainYard + .18, courseY, mast + .09), matColor(ShipDeck.WOOD, dark), true));
            if (tier >= 3) {
                double topYHalf = mainYard * .74;
                list.add(new Box3D(new AABB(-topYHalf - .14, top - .14, mast - .08, topYHalf + .14, top, mast + .08), matColor(ShipDeck.WOOD, dark), true));
            }
            double poleH = tier == 4 ? 3.00 : (tier == 3 ? 2.45 : 1.85);
            list.add(new Box3D(new AABB(-.07, top + .04, mast - .07, .07, top + poleH, mast + .07), matColor(ShipDeck.WOOD, dark), true));
            list.add(new Box3D(new AABB(-.14, top + poleH, mast - .14, .14, top + poleH + .28, mast + .14), matColor(metal, false), true));
            // Flag
            double flagL = tier == 4 ? 3.95 : (tier == 3 ? 3.25 : 2.55), flagH = tier == 4 ? 2.15 : (tier == 3 ? 1.80 : 1.42);
            list.add(new Box3D(new AABB(.09, top + poleH - flagH - .05, mast - .04, .09 + flagL, top + poleH - .05, mast + .04),
                tier == 4 ? new Color(0x8e2432) : new Color(0x28788a), true));
            // Bowsprit
            int steps = tier == 4 ? 6 : (tier == 3 ? 5 : 3);
            for (int s = 0; s < steps; s++) {
                double z0 = l + s * .54, y0 = bulwarkTop + .04 + s * .17, r = .11 - s * .013;
                list.add(new Box3D(new AABB(-r, y0, z0, r, y0 + r * 2, z0 + .54), matColor(ShipDeck.WOOD, dark), true));
            }
            if (includeSails) {
                Color sailC = tier == 4 ? new Color(0x2e3340) : (tier == 3 ? new Color(0x3a4350) : new Color(0xdad2be));
                if (tier == 2) {
                    list.add(new Box3D(new AABB(-mainYard, top - 3.63, mast + .10, mainYard, top - .08, mast + .48), sailC, true));
                } else {
                    double cDrop = tier == 4 ? 4.70 : 3.50;
                    double tDrop = tier == 4 ? 2.95 : 1.95;
                    list.add(new Box3D(new AABB(-mainYard, courseY - cDrop, mast + .10, mainYard, courseY - .06, mast + .62), sailC, true));
                    list.add(new Box3D(new AABB(-mainYard * .74, top - tDrop, mast + .10, mainYard * .74, top - .08, mast + .48), sailC, true));
                }
            }
        }
        if (tier >= 3) {
            int metal = tier == 4 ? ShipDeck.GOLD : ShipDeck.BRONZE;
            // Rising sheer line & sculpted beakhead prow
            double prowExt = tier == 4 ? 1.85 : 1.30;
            list.add(new Box3D(new AABB(-.15, ShipDeck.HULL_BOTTOM + .08, l + .10, .15, bulwarkTop + .18, l + prowExt), matColor(ShipDeck.WOOD, dark), true));
            list.add(new Box3D(new AABB(-.22, deck + .48, l + prowExt, .22, deck + 1.16, l + prowExt + .36), matColor(metal, false), true));
            // Cabin clerestory skylight cupola
            double s = ShipDeck.cabinShift(tier);
            double cAft = tier == 4 ? (-l + 3.65) : (-7.90 + s), cFore = -3.82 + s;
            list.add(new Box3D(new AABB(-1.35, ShipDeck.ROOF, cAft, 1.35, ShipDeck.ROOF + .24, cFore), matColor(ShipDeck.WOOD, dark), true));
            list.add(new Box3D(new AABB(-1.52, ShipDeck.ROOF + .24, cAft - .12, 1.52, ShipDeck.ROOF + .44, cFore + .12), matColor(metal, false), true));
            // Aux masts & larger sails
            double[] extraZ = tier == 3 ? new double[]{-5.80} : new double[]{-l * .42, l * .56};
            double[] extraTop = tier == 3 ? new double[]{9.30} : new double[]{10.50, 11.20};
            double[] extraW = tier == 3 ? new double[]{2.75} : new double[]{3.00, 3.45};
            double[] extraDrop = tier == 3 ? new double[]{3.85} : new double[]{4.15, 4.95};
            Color sailC = tier == 4 ? new Color(0x2e3340) : new Color(0x3a4350);
            for (int i = 0; i < extraZ.length; i++) {
                double z = extraZ[i], top = extraTop[i], w = extraW[i];
                list.add(new Box3D(new AABB(-w, top - .14, z - .09, w, top + .04, z + .09), matColor(ShipDeck.WOOD, dark), true));
                if (includeSails) {
                    list.add(new Box3D(new AABB(-w * .96, top - extraDrop[i], z + .10, w * .96, top - .08, z + .54), sailC, true));
                }
            }
            if (tier == 4) {
                double qTop = ShipDeck.ROOF + .31, capH = ShipDeck.ROOF + .95, qAft = -l, qFore = qAft + 3.43;
                list.add(new Box3D(new AABB(-2.92, qTop, qAft, -2.78, capH, qFore), matColor(ShipDeck.GOLD, false), true));
                list.add(new Box3D(new AABB(2.78, qTop, qAft, 2.92, capH, qFore), matColor(ShipDeck.GOLD, false), true));
                list.add(new Box3D(new AABB(-2.78, qTop, qAft, 2.78, capH, qAft + .14), matColor(ShipDeck.GOLD, false), true));
                list.add(new Box3D(new AABB(-1.85, bulwarkTop + .44, l + 1.72, 1.85, bulwarkTop + .54, l + 1.82), matColor(ShipDeck.WOOD, dark), true));
            }
        }
        // Helm wheel & captain's chair silhouette on deck
        var wheelZone = plan.stations().get(ShipDeck.Station.HELM.ordinal());
        double wz = (wheelZone.minZ + wheelZone.maxZ) * .5;
        list.add(new Box3D(new AABB(-.56, deck, wz - .28, .56, deck + 1.26, wz + .28), new Color(0xb58e4a), true));
        if (withPlayer) {
            // Stand a 1.80-block player silhouette right on the open upper deck for unmistakable scale!
            double px = tier == 1 ? -.55 : (tier == 2 ? -.90 : 0.85);
            double pz = tier == 1 ? .10 : (tier == 2 ? .30 : 2.10);
            addPlayerSilhouette(list, px, deck, pz);
        }
        return list;
    }

    private static void renderShipSheet(int tier, Path outPath) throws Exception {
        int W = 1920, H = 1120;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = beginCanvas(img, W, H, "RiverCraft 7.3.2 — " + NAMES[tier - 1],
            "Увеличенные мачты и паруса (+45–60%), улучшенный силуэт, единая палитра и силуэт игрока 1.8 блока для масштаба");

        var full = collectShipBoxes(tier, true, false, true);
        var noSails = collectShipBoxes(tier, false, false, true);

        drawPanel(g, 32, 86, 1140, 560, "3D-перспектива 3/4 (с парусами и игроком 1.8 бл.)",
            () -> render3D(g, full, 32, 116, 1140, 530, Math.toRadians(36), Math.toRadians(20)));
        drawPanel(g, 1192, 86, 696, 560, "Вид сбоку (профиль мачт, парусов и силуэта)",
            () -> render3D(g, full, 1192, 116, 696, 530, Math.toRadians(90), Math.toRadians(4)));
        drawPanel(g, 32, 666, 600, 420, "Вид с носа (пропорции, реи и гальюн)",
            () -> render3D(g, full, 32, 696, 600, 390, Math.toRadians(0), Math.toRadians(8)));
        drawPanel(g, 652, 666, 600, 420, "Вид с кормы (надстройка, окна и шкафут)",
            () -> render3D(g, full, 652, 696, 600, 390, Math.toRadians(180), Math.toRadians(12)));
        drawPanel(g, 1272, 666, 616, 420, "Вид сверху на палубу (без парусов + игрок 1.8 бл.)",
            () -> render3D(g, noSails, 1272, 696, 616, 390, Math.toRadians(26), Math.toRadians(54)));

        g.dispose();
        ImageIO.write(img, "PNG", outPath.toFile());
    }

    private static void renderRoomsSheet(int tier, Path outPath) throws Exception {
        int W = 1920, H = 1080;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = beginCanvas(img, W, H, "RiverCraft 7.3.2 Интерьеры — " + NAMES[tier - 1],
            "Мебель придвинута к стенам, шкаф капитана 9 слотов, посадка за стол столовой, декор склада и игрок 1.8 блока");

        var plan = ShipDeck.plan(tier);
        double deck = ShipDeck.floor(tier), shift = ShipDeck.cabinShift(tier);

        // Panel 1: Captain's Cabin (with 1.8-block player standing in center)
        List<Box3D> cabin = new ArrayList<>();
        cabin.add(new Box3D(new AABB(-1.88, deck - .08, -8.14 + shift, 1.88, deck, -3.65 + shift), matColor(ShipDeck.PLANKS, false), true));
        cabin.add(new Box3D(new AABB(-1.32, deck, -7.38 + shift, 1.32, deck + .02, -4.08 + shift), matColor(ShipDeck.TEAL, false), false));
        // Aft & side walls (cutaway front for clear visibility)
        cabin.add(new Box3D(new AABB(-2.06, deck, -8.32 + shift, 2.06, ShipDeck.CABIN_WALL_TOP, -8.14 + shift), matColor(ShipDeck.WOOD, false), true));
        cabin.add(new Box3D(new AABB(-2.06, deck, -8.14 + shift, -1.88, ShipDeck.CABIN_WALL_TOP, -3.65 + shift), matColor(ShipDeck.WOOD, false), true));
        for (var st : new ShipDeck.Station[]{ShipDeck.Station.CHART, ShipDeck.Station.JOURNAL, ShipDeck.Station.RACK, ShipDeck.Station.CABINET, ShipDeck.Station.CABINET_2}) {
            if (!st.available(plan, tier)) continue;
            var model = ShipFurnitureGeometry.Model.station(st);
            addModelBoxes(cabin, model, plan.furniture(st), 0f);
        }
        addPlayerSilhouette(cabin, 0.0, deck, -5.60 + shift);

        // Panel 2: Lower Deck Full Cutaway (all rooms + wall-aligned furniture + player in mess & cargo)
        List<Box3D> hold = new ArrayList<>();
        double[] sz = ShipDeck.hullStationsZ(tier), beams = ShipDeck.hullBeams(tier);
        for (int i = 0; i < beams.length; i++) {
            double b = beams[i] - .18;
            hold.add(new Box3D(new AABB(-b, ShipDeck.HOLD_FLOOR - .10, sz[i], b, ShipDeck.HOLD_FLOOR, sz[i + 1]), matColor(ShipDeck.PLANKS, false), true));
            hold.add(new Box3D(new AABB(-b - .18, ShipDeck.HOLD_FLOOR, sz[i], -b, ShipDeck.HOLD_CEILING, sz[i + 1]), matColor(ShipDeck.WOOD, false), true));
        }
        for (var p : plan.interior().solid()) hold.add(new Box3D(p.bounds(), matColor(p.material(), false), true));
        for (var p : plan.interior().trim()) hold.add(new Box3D(p.bounds(), matColor(p.material(), false), false));
        for (var f : plan.interior().fixtures()) addModelBoxes(hold, f.model(), f.bounds(), f.yawDegrees());
        for (var st : new ShipDeck.Station[]{ShipDeck.Station.BED, ShipDeck.Station.BED_2, ShipDeck.Station.BED_3, ShipDeck.Station.BED_4,
                ShipDeck.Station.GALLEY, ShipDeck.Station.HOLD, ShipDeck.Station.CABIN_CHEST, ShipDeck.Station.WORKBENCH}) {
            if (!st.available(plan, tier)) continue;
            var b = plan.furniture(st);
            var m = ShipFurnitureGeometry.Model.station(st);
            float yaw = ShipFurnitureGeometry.turnsTowardsAisle(tier, m, b) ? (b.getCenter().x > 0 ? -90f : 90f) : 0f;
            addModelBoxes(hold, m, b, yaw);
        }
        addPlayerSilhouette(hold, 0.0, ShipDeck.HOLD_FLOOR, -4.5);
        addPlayerSilhouette(hold, 0.0, ShipDeck.HOLD_FLOOR, 4.5);

        // Panel 3: Mess Hall + Galley Zoom with player
        List<Box3D> messZoom = new ArrayList<>();
        for (var bx : hold) {
            if (bx.b.maxZ >= -10.5 && bx.b.minZ <= -1.5) messZoom.add(bx);
        }
        // Panel 4: Cargo Hold + Workshop Zoom with player
        List<Box3D> cargoZoom = new ArrayList<>();
        for (var bx : hold) {
            if (bx.b.maxZ >= 1.2 && bx.b.minZ <= 14.5) cargoZoom.add(bx);
        }

        drawPanel(g, 32, 86, 620, 468, "Каюта капитана (шкаф 9 сл., стол, стойка + игрок 1.8 бл.)",
            () -> render3D(g, cabin, 32, 116, 620, 438, Math.toRadians(34), Math.toRadians(28)));
        drawPanel(g, 672, 86, 1216, 468, "Вся нижняя палуба (разрез с мебелью у стен и двумя игроками 1.8 бл.)",
            () -> render3D(g, hold, 672, 116, 1216, 438, Math.toRadians(42), Math.toRadians(34)));
        drawPanel(g, 32, 574, 916, 474, "Камбуз и столовая (модульный стол 1:1, скамьи с посадкой + игрок)",
            () -> render3D(g, messZoom, 32, 604, 916, 444, Math.toRadians(38), Math.toRadians(32)));
        drawPanel(g, 968, 574, 920, 474, "Грузовой склад и мастерская (декор у стен, проход свободен + игрок)",
            () -> render3D(g, cargoZoom, 968, 604, 920, 444, Math.toRadians(38), Math.toRadians(32)));

        g.dispose();
        ImageIO.write(img, "PNG", outPath.toFile());
    }

    /** Renders the redesigned 7.3.2 models in REAL world proportions side-by-side with a 1.80-block player silhouette! */
    private static void renderFurnitureScaleShowcase(Path root, Path outPath) throws Exception {
        int W = 1920, H = 980;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = beginCanvas(img, W, H, "RiverCraft 7.3.2 — Аудит масштаба мебели и нового штурвала рядом с игроком (1.80 блока)",
            "Каждая модель показана в реальных мировых размерах блока рядом со стандартным силуэтом игрока (1.80 × 0.60)");

        Object[][] cards = {
            {"Новый круглый штурвал (1.12 × 1.26 × 0.56)", ShipFurnitureGeometry.Model.SHIP_WHEEL, new AABB(-.56, 0, -.28, .56, 1.26, .28)},
            {"Капитанский шкаф 9 сл. (0.80 × 1.54 × 0.56)", ShipFurnitureGeometry.Model.CABINET, new AABB(-.40, 0, -.28, .40, 1.54, .28)},
            {"Капитанское кресло (0.68 × 1.14 × 0.58)", ShipFurnitureGeometry.Model.CAPTAINS_CHAIR, new AABB(-.34, 0, -.29, .34, 1.14, .29)},
            {"Секция обеденного стола 1:1 (0.86 × 0.79 × 1.00)", ShipFurnitureGeometry.Model.MESS_TABLE, new AABB(-.43, 0, -.50, .43, .79, .50)},
            {"Буфет камбуза 1:1 (1.50 × 0.88 × 0.68)", ShipFurnitureGeometry.Model.GALLEY_COUNTER, new AABB(-.75, 0, -.34, .75, .88, .34)},
            {"Корабельная скамья (0.60 × 0.84 × 0.60)", ShipFurnitureGeometry.Model.DECK_BENCH, new AABB(-.30, 0, -.30, .30, .84, .30)}
        };

        int cw = 604, ch = 415;
        for (int i = 0; i < cards.length; i++) {
            int col = i % 3, row = i / 3;
            int px = 32 + col * (cw + 22), py = 86 + row * (ch + 22);
            String title = (String) cards[i][0];
            var model = (ShipFurnitureGeometry.Model) cards[i][1];
            var bounds = (AABB) cards[i][2];
            List<Box3D> scene = new ArrayList<>();
            // Deck floor tile under model + player
            scene.add(new Box3D(new AABB(-1.2, -.06, -.9, 1.5, 0, .9), matColor(ShipDeck.PLANKS, false), true));
            addModelBoxes(scene, model, bounds, 0f);
            // 1.80-block player standing right beside the model at x = +0.95
            addPlayerSilhouette(scene, bounds.maxX + 0.52, 0.0, 0.0);
            drawPanel(g, px, py, cw, ch, title,
                () -> render3D(g, scene, px, py + 30, cw, ch - 30, Math.toRadians(28), Math.toRadians(20)));
        }

        g.dispose();
        ImageIO.write(img, "PNG", outPath.toFile());
    }

    private static void renderCompareSheet(Path beforeDir, Path afterDir, Path outShips, Path outInteriors) throws Exception {
        // Side-by-side BEFORE (7.3.1) vs AFTER (7.3.2) for all 4 ships
        int W = 1920, H = 1440;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = beginCanvas(img, W, H, "RiverCraft 7.3.1 (ДО) vs 7.3.2 (ПОСЛЕ) — Сравнение всех четырёх кораблей",
            "Слева: стабильная 7.3.1 | Справа: 7.3.2 (высокие мачты, большие паруса, улучшенный силуэт, палитра, силуэт игрока 1.8 бл.)");
        int rowH = 318;
        for (int t = 1; t <= 4; t++) {
            int y = 84 + (t - 1) * (rowH + 14);
            Path bPath = beforeDir.resolve(SLUGS[t - 1] + "-preview.png");
            Path aPath = afterDir.resolve(SLUGS[t - 1] + "-732.png");
            drawThumb(g, bPath, 32, y, 916, rowH, "ДО 7.3.1 · " + NAMES[t - 1]);
            drawThumb(g, aPath, 972, y, 916, rowH, "ПОСЛЕ 7.3.2 · " + NAMES[t - 1]);
        }
        g.dispose();
        ImageIO.write(img, "PNG", outShips.toFile());

        // Side-by-side BEFORE (7.3.1) vs AFTER (7.3.2) for Tier III & IV interiors
        int IH = 980;
        BufferedImage iImg = new BufferedImage(W, IH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D ig = beginCanvas(iImg, W, IH, "RiverCraft 7.3.1 (ДО) vs 7.3.2 (ПОСЛЕ) — Каюты и нижние палубы",
            "Слева: 7.3.1 | Справа: 7.3.2 (мебель вплотную к стенам, шкаф капитана, посадка в столовой, декор склада, масштаб игрока)");
        int iRowH = 420;
        for (int idx = 0; idx < 2; idx++) {
            int t = idx + 3;
            int y = 88 + idx * (iRowH + 20);
            drawThumb(ig, beforeDir.resolve(SLUGS[t - 1] + "-rooms.png"), 32, y, 916, iRowH, "ДО 7.3.1 · Интерьеры " + NAMES[t - 1]);
            drawThumb(ig, afterDir.resolve(SLUGS[t - 1] + "-interiors-732.png"), 972, y, 916, iRowH, "ПОСЛЕ 7.3.2 · Интерьеры " + NAMES[t - 1]);
        }
        ig.dispose();
        ImageIO.write(iImg, "PNG", outInteriors.toFile());
    }

    private static void drawThumb(Graphics2D g, Path file, int x, int y, int w, int h, String label) throws Exception {
        g.setColor(PANEL);
        g.fillRoundRect(x, y, w, h, 10, 10);
        g.setColor(BORDER);
        g.drawRoundRect(x, y, w, h, 10, 10);
        g.setColor(INK);
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.drawString(label, x + 12, y + 20);
        if (Files.exists(file)) {
            BufferedImage src = ImageIO.read(file.toFile());
            int aw = w - 12, ah = h - 32;
            double sc = Math.min(aw / (double) src.getWidth(), ah / (double) src.getHeight());
            int dw = (int) Math.round(src.getWidth() * sc), dh = (int) Math.round(src.getHeight() * sc);
            g.drawImage(src, x + 6 + (aw - dw) / 2, y + 26 + (ah - dh) / 2, dw, dh, null);
        }
    }

    private static void addModelBoxes(List<Box3D> list, ShipFurnitureGeometry.Model model, AABB b, float yawDeg) {
        if (model == null) return;
        BufferedImage tex = null;
        try {
            Path tp = Path.of("src/main/resources/assets/rivercraft/textures/ship/furniture_" + model.file + ".png");
            if (Files.exists(tp)) tex = ImageIO.read(tp.toFile());
        } catch (Exception ignored) {}
        boolean swap = Math.abs(Math.abs(yawDeg) - 90f) < 1f;
        var local = swap ? ShipFurnitureGeometry.turnedBounds(b) : b;
        var center = b.getCenter();
        for (var cube : model.mesh.cubes()) {
            if (cube.part().equals("embers")) continue;
            var f = cube.from();
            var t = cube.to();
            double x0 = local.minX + f[0] * local.getXsize() / 16.0;
            double y0 = local.minY + f[1] * local.getYsize() / 16.0;
            double z0 = local.minZ + f[2] * local.getZsize() / 16.0;
            double x1 = local.minX + t[0] * local.getXsize() / 16.0;
            double y1 = local.minY + t[1] * local.getYsize() / 16.0;
            double z1 = local.minZ + t[2] * local.getZsize() / 16.0;
            AABB cb;
            if (swap) {
                cb = yawDeg < 0
                    ? new AABB(center.x - z1, y0, center.z + x0, center.x - z0, y1, center.z + x1)
                    : new AABB(center.x + z0, y0, center.z - x1, center.x + z1, y1, center.z - x0);
            } else {
                cb = new AABB(x0, y0, z0, x1, y1, z1);
            }
            Color col = sampleCubeColor(tex, cube);
            list.add(new Box3D(cb, col, true));
        }
    }

    private static Color sampleCubeColor(BufferedImage tex, ShipFurnitureGeometry.Cube cube) {
        if (tex == null || cube.faces().isEmpty()) return new Color(0x6b4b34);
        var uv = cube.faces().get(0).uv();
        int u = Math.max(0, Math.min(tex.getWidth() - 1, Math.round((uv[0] + uv[2]) * 0.5f)));
        int v = Math.max(0, Math.min(tex.getHeight() - 1, Math.round((uv[1] + uv[3]) * 0.5f)));
        return new Color(tex.getRGB(u, v));
    }

    private static Graphics2D beginCanvas(BufferedImage img, int W, int H, String title, String subtitle) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setPaint(new GradientPaint(0, 0, BG_TOP, 0, H, BG_BOT));
        g.fillRect(0, 0, W, H);
        g.setColor(INK);
        g.setFont(new Font("SansSerif", Font.BOLD, 24));
        g.drawString(title, 32, 40);
        g.setColor(SUB);
        g.setFont(new Font("SansSerif", Font.PLAIN, 14));
        g.drawString(subtitle, 32, 64);
        return g;
    }

    private static void drawPanel(Graphics2D g, int x, int y, int w, int h, String label, Runnable content) {
        g.setColor(PANEL);
        g.fillRoundRect(x, y, w, h, 10, 10);
        g.setColor(BORDER);
        g.drawRoundRect(x, y, w, h, 10, 10);
        g.setColor(INK);
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.drawString(label, x + 14, y + 22);
        var clip = g.getClip();
        g.setClip(x + 2, y + 28, w - 4, h - 30);
        content.run();
        g.setClip(clip);
    }

    private static void render3D(Graphics2D g, List<Box3D> boxes, int x, int y, int w, int h, double yaw, double pitch) {
        if (boxes.isEmpty()) return;
        double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (var b : boxes) {
            minX = Math.min(minX, b.b.minX); maxX = Math.max(maxX, b.b.maxX);
            minY = Math.min(minY, b.b.minY); maxY = Math.max(maxY, b.b.maxY);
            minZ = Math.min(minZ, b.b.minZ); maxZ = Math.max(maxZ, b.b.maxZ);
        }
        double cx = (minX + maxX) * .5, cy = (minY + maxY) * .5, cz = (minZ + maxZ) * .5;
        double cosY = Math.cos(yaw), sinY = Math.sin(yaw), cosP = Math.cos(pitch), sinP = Math.sin(pitch);

        double pMinX = Double.POSITIVE_INFINITY, pMaxX = Double.NEGATIVE_INFINITY;
        double pMinY = Double.POSITIVE_INFINITY, pMaxY = Double.NEGATIVE_INFINITY;
        for (var b : boxes) {
            for (double vx : new double[]{b.b.minX, b.b.maxX})
                for (double vy : new double[]{b.b.minY, b.b.maxY})
                    for (double vz : new double[]{b.b.minZ, b.b.maxZ}) {
                        double dx = vx - cx, dy = vy - cy, dz = vz - cz;
                        double rx = dx * cosY - dz * sinY;
                        double rz = dx * sinY + dz * cosY;
                        double ry = dy * cosP - rz * sinP;
                        pMinX = Math.min(pMinX, rx); pMaxX = Math.max(pMaxX, rx);
                        pMinY = Math.min(pMinY, ry); pMaxY = Math.max(pMaxY, ry);
                    }
        }
        double spanX = Math.max(1e-3, pMaxX - pMinX), spanY = Math.max(1e-3, pMaxY - pMinY);
        double scale = Math.min((w - 28) / spanX, (h - 24) / spanY);
        double ox = x + w * .5 - (pMinX + pMaxX) * .5 * scale;
        double oy = y + h * .5 + (pMinY + pMaxY) * .5 * scale;

        int[][] faces = {
            {0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}
        };
        double[][] normals = {
            {0, 0, -1}, {0, 0, 1}, {0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {1, 0, 0}
        };
        float[] shades = {0.82f, 0.88f, 0.62f, 1.00f, 0.78f, 0.92f};

        List<Quad3D> quads = new ArrayList<>(boxes.size() * 3);
        for (var b : boxes) {
            double[] vx = {b.b.minX, b.b.maxX, b.b.minX, b.b.maxX, b.b.minX, b.b.maxX, b.b.minX, b.b.maxX};
            double[] vy = {b.b.minY, b.b.minY, b.b.maxY, b.b.maxY, b.b.minY, b.b.minY, b.b.maxY, b.b.maxY};
            double[] vz = {b.b.minZ, b.b.minZ, b.b.minZ, b.b.minZ, b.b.maxZ, b.b.maxZ, b.b.maxZ, b.b.maxZ};
            double[] sx = new double[8], sy = new double[8], sz = new double[8];
            for (int i = 0; i < 8; i++) {
                double dx = vx[i] - cx, dy = vy[i] - cy, dz = vz[i] - cz;
                double rx = dx * cosY - dz * sinY;
                double rz = dx * sinY + dz * cosY;
                double ry = dy * cosP - rz * sinP;
                double rd = dy * sinP + rz * cosP;
                sx[i] = ox + rx * scale;
                sy[i] = oy - ry * scale;
                sz[i] = rd;
            }
            for (int f = 0; f < 6; f++) {
                double nx = normals[f][0], ny = normals[f][1], nz = normals[f][2];
                double rnz = nx * sinY + nz * cosY;
                double viewDot = ny * sinP + rnz * cosP;
                if (viewDot <= 0.001) continue;
                int[] idx = faces[f];
                double[] qx = {sx[idx[0]], sx[idx[1]], sx[idx[2]], sx[idx[3]]};
                double[] qy = {sy[idx[0]], sy[idx[1]], sy[idx[2]], sy[idx[3]]};
                double depth = (sz[idx[0]] + sz[idx[1]] + sz[idx[2]] + sz[idx[3]]) * 0.25;
                float sh = shades[f];
                Color fill = new Color(
                    Math.min(255, (int) (b.c.getRed() * sh)),
                    Math.min(255, (int) (b.c.getGreen() * sh)),
                    Math.min(255, (int) (b.c.getBlue() * sh)));
                Color stroke = b.outline ? new Color(
                    Math.max(0, fill.getRed() - 28),
                    Math.max(0, fill.getGreen() - 28),
                    Math.max(0, fill.getBlue() - 28), 160) : null;
                quads.add(new Quad3D(qx, qy, depth, fill, stroke));
            }
        }
        quads.sort(Comparator.comparingDouble(q -> q.depth));
        g.setStroke(new BasicStroke(0.75f));
        for (var q : quads) {
            Polygon poly = new Polygon();
            for (int i = 0; i < 4; i++) poly.addPoint((int) Math.round(q.x[i]), (int) Math.round(q.y[i]));
            g.setColor(q.fill);
            g.fillPolygon(poly);
            if (q.stroke != null) {
                g.setColor(q.stroke);
                g.drawPolygon(poly);
            }
        }
    }
}
