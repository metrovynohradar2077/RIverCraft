package com.rivercraft.tools;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import javax.imageio.ImageIO;

/**
 * RiverCraft 7.3.3 asset author:
 *  1) Restores rich, high-contrast hand-crafted wood plank grain, knots, bevels & material variety
 *     in fishing_ship.png (256x512, full 256px horizontal period for zero repetition & zero plastic look).
 *  2) Fixes ship_wheel.bbmodel Z-orientation so the 8-spoke wheel & compass dial face -Z (toward the seated captain).
 *  3) Upgrades chart_table, galley, galley_counter, cabinet, and shelves Blockbench models for full player-relative
 *     scale (1.8-block player), aspect-matched props, and clean flush wall brackets.
 */
public final class BuildShipAssets733 {

    private record Cube(String name, String group, double x0, double y0, double z0,
                        double x1, double y1, double z1, int tileCol, int tileRow) {}

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        writeRichShipAtlas(root.resolve("src/main/resources/assets/rivercraft/textures/entity/fishing_ship.png"));

        Path bbDir = root.resolve("blockbench_models");
        writeModel(bbDir, "ship_wheel", buildShipWheelCaptainFacing(), new double[]{8.0, 10.0, 4.4}, buildAtlas(73301L));
        writeModel(bbDir, "chart_table", buildChartTable(), new double[]{8.0, 8.0, 8.0}, buildAtlas(73302L));
        writeModel(bbDir, "galley", buildGalleyStove(), new double[]{8.0, 8.0, 8.0}, buildAtlas(73303L));
        writeModel(bbDir, "galley_counter", buildGalleyCounter(), new double[]{8.0, 8.0, 8.0}, buildAtlas(73304L));
        writeModel(bbDir, "shelves", buildWallShelves(), new double[]{8.0, 8.0, 8.0}, buildAtlas(73305L));
        System.out.println("7.3.3 assets authored: rich fishing_ship.png + 5 Blockbench .bbmodel files.");
    }

    private static int hash(long seed, int x, int y, int px, int py) {
        int wx = Math.floorMod(x, px), wy = Math.floorMod(y, py);
        long h = seed ^ (wx * 0x9E3779B97F4A7C15L) ^ (wy * 0xC2B2AE3D27D4EB4FL);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return (int) ((h >>> 56) & 0xFF);
    }

    /**
     * Full 256px-wide seamless wood & maritime materials atlas (16px/block).
     * Rich wood grain fibers, plank-to-plank color variation, knots, dark chamfered seams & bevel highlights
     * so SeamlessMesh surfaces look like detailed dark-fantasy ship carpentry instead of flat plastic.
     */
    private static void writeRichShipAtlas(Path atlasPath) throws Exception {
        BufferedImage img = new BufferedImage(256, 512, BufferedImage.TYPE_INT_ARGB);

        // Band 0 (y=0..63): WOOD — Deep Rich Dark Astral Walnut Hull Planks (periodic 256x64, 4 planks x 16px)
        int[][] hullJoints = {{24, 112, 196}, {64, 152, 232}, {12, 92, 172}, {44, 136, 212}};
        int[] hullRowBase = {-5, 5, -2, 4};
        for (int y = 0; y < 64; y++) {
            int plank = y / 16;
            int py = y % 16;
            for (int x = 0; x < 256; x++) {
                // Determine which individual plank segment (for natural board-to-board tone variation)
                int seg = 0;
                for (int j : hullJoints[plank]) if (x >= j) seg++;
                int boardTone = hullRowBase[plank] + ((hash(1100L, seg, plank, 16, 4) % 15) - 7);
                // Expressive horizontal fiber streaks & gentle wavy wood grain
                double wave = Math.sin((x * 2.0 * Math.PI / 256.0) * 6.0 + plank * 2.3 + seg * 1.4) * 1.8;
                double fiber = Math.sin((py + wave) * 1.65) * 6.5
                    + Math.cos((x * 2.0 * Math.PI / 256.0) * 10.0 + py * 0.55) * 3.5;
                // Natural timber knot every ~85px
                int kx = (plank * 67 + 42) % 256, ky = 7 + (plank % 2);
                int dkx = Math.min(Math.abs(x - kx), 256 - Math.abs(x - kx));
                double kDist = Math.hypot(dkx * 0.45, py - ky);
                int knot = kDist < 3.6 ? (int) (-16 * (1.0 - kDist / 3.6)) : 0;
                int fine = (hash(1201L, x / 2, y, 128, 64) % 9) - 4;
                int shade = boardTone + (int) Math.round(fiber) + knot + fine;
                // Crisp beveled plank seams (horizontal caulk grooves + upper edge highlight)
                if (py == 0) shade -= 26;
                else if (py == 1) shade += 11;
                else if (py == 14) shade -= 6;
                else if (py == 15) shade -= 15;
                // Staggered vertical plank butt joints + recessed dark treenails
                for (int j : hullJoints[plank]) {
                    if (x == j) shade -= 22;
                    else if (x == (j + 1) % 256) shade += 9;
                    else if ((x == (j + 3) % 256 || x == (j + 253) % 256) && (py == 4 || py == 11)) shade -= 16;
                }
                img.setRGB(x, y, rgb(70 + shade, 48 + shade * 4 / 5, 34 + shade * 3 / 4));
            }
        }

        // Band 1 (y=64..127): PLANKS — Warm Weathered Sea-Oak Deck & Floor Planks (clearly lighter & distinct from hull!)
        int[][] deckJoints = {{16, 80, 144, 208}, {48, 112, 176, 240}, {32, 96, 160, 224}, {4, 68, 132, 196}};
        int[] deckRowBase = {4, -4, 3, -5};
        for (int y = 0; y < 64; y++) {
            int plank = y / 16;
            int py = y % 16;
            for (int x = 0; x < 256; x++) {
                int seg = 0;
                for (int j : deckJoints[plank]) if (x >= j) seg++;
                int boardTone = deckRowBase[plank] + ((hash(2100L, seg, plank, 16, 4) % 17) - 8);
                double wave = Math.sin((x * 2.0 * Math.PI / 256.0) * 8.0 + plank * 1.9 + seg) * 1.6;
                double fiber = Math.sin((py + wave) * 1.8) * 6.0
                    + Math.cos((x * 2.0 * Math.PI / 256.0) * 12.0 + py * 0.45) * 3.8;
                int fine = (hash(2201L, x / 2, y, 128, 64) % 9) - 4;
                int shade = boardTone + (int) Math.round(fiber) + fine;
                // Deep dark tar-caulked maritime deck seams + bright chamfered board highlight
                if (py == 0) shade -= 28;
                else if (py == 1) shade += 12;
                else if (py == 15) shade -= 14;
                for (int j : deckJoints[plank]) {
                    if (x == j) shade -= 24;
                    else if (x == (j + 1) % 256) shade += 9;
                    else if ((x == (j + 3) % 256 || x == (j + 253) % 256) && (py == 4 || py == 11)) shade -= 14;
                }
                // Warm golden-oak tint contrasting naturally with deep walnut hull & dark-oak furniture
                img.setRGB(x, 64 + y, rgb(122 + shade, 89 + shade * 4 / 5, 61 + shade * 3 / 4));
            }
        }

        // Band 2 (y=128..191): BRONZE — Hammered Aged Nautical Brass/Bronze (32x16 riveted plates)
        for (int y = 0; y < 64; y++) {
            int py = y % 16;
            for (int x = 0; x < 256; x++) {
                int px = x % 32;
                int n = (hash(3003L, px, py, 32, 16) % 13) - 6;
                int sheen = (int) Math.round(Math.sin((px + py * 1.6) * 2.0 * Math.PI / 32.0) * 11.0);
                int bevel = (py == 0) ? -20 : (py == 1 ? 15 : (py == 15 ? -12 : 0));
                if (px == 0) bevel -= 14;
                else if (px == 1) bevel += 10;
                boolean rivet = (px == 3 || px == 28) && (py == 3 || py == 12);
                int d = n + sheen + bevel + (rivet ? 20 : 0);
                img.setRGB(x, 128 + y, rgb(172 + d, 136 + d * 4 / 5, 74 + d * 3 / 5));
            }
        }

        // Band 3 (y=192..255): CANVAS — Crisp Woven Sailcloth with Stitched Panel Seams (32x32)
        for (int y = 0; y < 64; y++) {
            int py = y % 32;
            for (int x = 0; x < 256; x++) {
                int px = x % 32;
                int weave = ((x + y) & 1) == 0 ? 6 : -6;
                int n = (hash(4004L, px, py, 32, 32) % 9) - 4;
                int seam = (px == 0 || py == 0) ? -16 : ((px == 1 || py == 1) ? 6 : 0);
                int d = weave + n + seam;
                img.setRGB(x, 192 + y, rgb(216 + d, 206 + d, 184 + d));
            }
        }

        // Band 4 (y=256..319): GOLD — Chased Flagship Antique Gilt (32x32)
        for (int y = 0; y < 64; y++) {
            int py = y % 32;
            for (int x = 0; x < 256; x++) {
                int px = x % 32;
                int n = (hash(5005L, px, py, 32, 32) % 11) - 5;
                int lustre = (int) Math.round(Math.sin((px * 2.0 + py) * Math.PI / 16.0) * 12.0);
                boolean border = py == 0 || py == 31;
                boolean diamond = Math.abs((px % 16) - 8) + Math.abs((py % 16) - 8) == 5;
                int d = n + lustre + (border ? -16 : 0) + (diamond ? 18 : 0);
                img.setRGB(x, 256 + y, rgb(208 + d, 168 + d * 4 / 5, 72 + d / 2));
            }
        }

        // Band 5 (y=320..383): GLASS — Sea-Teal Leaded Astral Window Glass (16x16 diamond panes)
        for (int y = 0; y < 64; y++) {
            int py = y % 16;
            for (int x = 0; x < 256; x++) {
                int px = x % 16;
                boolean lead = (px == 0 || py == 0 || (px + py) % 16 == 8 || Math.floorMod(px - py, 16) == 8);
                if (lead) {
                    int n = (hash(6006L, px, py, 16, 16) % 7) - 3;
                    img.setRGB(x, 320 + y, rgb(30 + n, 42 + n, 50 + n));
                } else {
                    int cx = Math.abs((px % 8) - 4), cy = Math.abs((py % 8) - 4);
                    int glow = Math.max(0, 6 - (cx + cy)) * 6;
                    int n = (hash(6007L, px, py, 16, 16) % 7) - 3;
                    img.setRGB(x, 320 + y, rgb(42 + glow / 2 + n, 128 + glow + n, 142 + glow + n));
                }
            }
        }

        // Band 6 (y=384..447): IRON — Blackened Forged Riveted Iron (32x16 plates)
        for (int y = 0; y < 64; y++) {
            int py = y % 16;
            for (int x = 0; x < 256; x++) {
                int px = x % 32;
                int n = (hash(7007L, px, py, 32, 16) % 11) - 5;
                int brush = (py % 4 == 0) ? 4 : 0;
                int r = 46 + n + brush, g = 51 + n + brush, b = 60 + n + brush;
                if (py == 0 || px == 0) { r -= 16; g -= 16; b -= 16; }
                else if (py == 1 || px == 1) { r += 11; g += 12; b += 14; }
                boolean rivet = (px == 3 || px == 28) && (py == 3 || py == 12);
                if (rivet) { r = 84; g = 90; b = 102; }
                else if ((px == 4 || px == 29) && (py == 4 || py == 13)) { r = 22; g = 25; b = 31; }
                img.setRGB(x, 384 + y, rgb(r, g, b));
            }
        }

        // Band 7 (y=448..511): TEAL — Maritime Woven Tapestry Carpet (64x64)
        for (int y = 0; y < 64; y++) {
            boolean border = y < 4 || y >= 60;
            boolean innerGold = y == 5 || y == 58;
            for (int x = 0; x < 256; x++) {
                int px = x % 64;
                int n = (hash(8008L, px, y, 64, 64) % 9) - 4;
                int r, g, b;
                if (border) {
                    r = 22 + n; g = 64 + n; b = 72 + n;
                } else if (innerGold) {
                    r = 192 + n; g = 152 + n; b = 74 + n;
                } else {
                    int weave = ((x + y) & 1) == 0 ? 5 : -5;
                    int dx = (px % 16) - 8, dy = (y % 16) - 8;
                    int manh = Math.abs(dx) + Math.abs(dy);
                    if (manh == 5) {
                        r = 22 + n; g = 88 + n; b = 96 + n;
                    } else if (manh == 0) {
                        r = 188 + n; g = 150 + n; b = 76 + n;
                    } else {
                        r = 32 + weave + n; g = 114 + weave + n; b = 122 + weave + n;
                    }
                }
                img.setRGB(x, 448 + y, rgb(r, g, b));
            }
        }

        ImageIO.write(img, "PNG", atlasPath.toFile());
    }

    private static BufferedImage buildAtlas(long seed) {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Random rng = new Random(seed);
        fillWood(img, 0, 0, 68, 46, 33, true, rng);         // (0,0) dark astral walnut
        fillWood(img, 16, 0, 116, 84, 58, false, rng);      // (1,0) warm weathered sea-oak
        fillMetal(img, 32, 0, 186, 148, 76, true, rng);     // (2,0) aged brass
        fillCloth(img, 48, 0, 34, 124, 132, true, rng);     // (3,0) maritime teal velvet

        fillCloth(img, 0, 16, 24, 86, 94, false, rng);      // (0,1) deep teal drape
        fillCloth(img, 16, 16, 214, 200, 172, false, rng);  // (1,1) cream parchment / linen
        fillRope(img, 32, 16, 166, 136, 94, rng);           // (2,1) hemp rope
        fillMetal(img, 48, 16, 46, 52, 62, false, rng);     // (3,1) blackened wrought iron

        fillCarvedWood(img, 0, 32, 80, 56, 40, rng);        // (0,2) recessed carved wood panel
        fillMetal(img, 16, 32, 180, 98, 56, false, rng);    // (1,2) hammered copper
        fillMetal(img, 32, 32, 168, 174, 182, false, rng);  // (2,2) pewter / steel
        fillGlow(img, 48, 32, 82, 224, 220, rng);           // (3,2) astral compass glow

        fillWood(img, 0, 48, 48, 32, 22, true, rng);        // (0,3) deep walnut trim
        fillGlow(img, 16, 48, 232, 150, 52, rng);           // (1,3) warm firebox embers / amber
        fillChart(img, 32, 48, rng);                        // (2,3) nautical sea chart
        fillGlow(img, 48, 48, 66, 184, 196, rng);           // (3,3) astral glass / bottle
        return img;
    }

    private static void fillWood(BufferedImage img, int ox, int oy, int br, int bg, int bb, boolean dark, Random rng) {
        for (int y = 0; y < 16; y++) {
            int rowShift = (y % 4 == 0) ? -18 : (y % 4 == 1 ? 8 : 0);
            for (int x = 0; x < 16; x++) {
                int grain = (int) (Math.sin((x + y * 0.4) * 0.65) * 6.5) + rng.nextInt(9) - 4;
                int edge = (x == 0 || x == 15) ? -9 : 0;
                int seam = ((y == 3 || y == 11) && x == 7) ? -14 : 0;
                int d = rowShift + grain + edge + seam - (dark ? 2 : 0);
                img.setRGB(ox + x, oy + y, rgb(br + d, bg + d * 4 / 5, bb + d * 3 / 4));
            }
        }
    }

    private static void fillCarvedWood(BufferedImage img, int ox, int oy, int br, int bg, int bb, Random rng) {
        fillWood(img, ox, oy, br, bg, bb, false, rng);
        for (int y = 2; y < 14; y++) {
            for (int x = 2; x < 14; x++) {
                boolean rim = (x == 2 || x == 13 || y == 2 || y == 13);
                boolean hi = (x == 3 || y == 3) && x < 13 && y < 13;
                if (rim) img.setRGB(ox + x, oy + y, rgb(br - 24, bg - 18, bb - 14));
                else if (hi) img.setRGB(ox + x, oy + y, rgb(br + 16, bg + 12, bb + 9));
            }
        }
    }

    private static void fillMetal(BufferedImage img, int ox, int oy, int br, int bg, int bb, boolean brass, Random rng) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int n = rng.nextInt(9) - 4;
                int bevel = (x == 0 || y == 0) ? 16 : ((x == 15 || y == 15) ? -18 : 0);
                int sheen = ((x + y) % 7 == 0) ? 9 : 0;
                boolean rivet = (x == 2 || x == 13) && (y == 2 || y == 13);
                int r = br + n + bevel + sheen, g = bg + n + bevel + sheen, b = bb + n + bevel + sheen;
                if (rivet) { r += brass ? 20 : 16; g += 16; b += 12; }
                img.setRGB(ox + x, oy + y, rgb(r, g, b));
            }
        }
    }

    private static void fillCloth(BufferedImage img, int ox, int oy, int br, int bg, int bb, boolean goldTrim, Random rng) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int weave = ((x + y) % 2 == 0) ? 6 : -5;
                int fold = (int) (Math.sin(x * 0.8) * 6);
                int n = rng.nextInt(7) - 3;
                if (goldTrim && (y == 1 || y == 14)) img.setRGB(ox + x, oy + y, rgb(188 + n, 152 + n, 76 + n));
                else img.setRGB(ox + x, oy + y, rgb(br + weave + fold + n, bg + weave + fold + n, bb + weave + fold + n));
            }
        }
    }

    private static void fillRope(BufferedImage img, int ox, int oy, int br, int bg, int bb, Random rng) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int strand = ((x + y * 2) % 4 == 0) ? -16 : (((x + y * 2) % 4 == 2) ? 10 : 0);
                int n = rng.nextInt(7) - 3;
                img.setRGB(ox + x, oy + y, rgb(br + strand + n, bg + strand + n, bb + strand * 3 / 4 + n));
            }
        }
    }

    private static void fillGlow(BufferedImage img, int ox, int oy, int br, int bg, int bb, Random rng) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double dist = Math.hypot(x - 7.5, y - 7.5) / 10.5;
                int boost = (int) ((1.0 - Math.min(1.0, dist)) * 40) + rng.nextInt(7) - 3;
                img.setRGB(ox + x, oy + y, rgb(br + boost, bg + boost, bb + boost));
            }
        }
    }

    private static void fillChart(BufferedImage img, int ox, int oy, Random rng) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int n = rng.nextInt(7) - 3;
                boolean border = x == 1 || x == 14 || y == 1 || y == 14;
                boolean grid = (x == 5 || x == 10 || y == 5 || y == 10) && x > 1 && x < 14 && y > 1 && y < 14;
                boolean island = Math.hypot(x - 7.5, y - 7.5) < 3.4 && ((x + y) % 2 == 0);
                if (border) img.setRGB(ox + x, oy + y, rgb(142 + n, 110 + n, 68 + n));
                else if (island) img.setRGB(ox + x, oy + y, rgb(64 + n, 128 + n, 134 + n));
                else if (grid) img.setRGB(ox + x, oy + y, rgb(186 + n, 168 + n, 134 + n));
                else img.setRGB(ox + x, oy + y, rgb(216 + n, 200 + n, 164 + n));
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. SHIP WHEEL (7.3.3 Fixed Orientation: Wheel & Compass Face -Z Captain!)
    // +Z = Bow (pedestal/binnacle forward at z=6.4..14.0), -Z = Stern/Captain (wheel at z=3.8..5.4)!
    // -------------------------------------------------------------------------
    private static List<Cube> buildShipWheelCaptainFacing() {
        List<Cube> c = new ArrayList<>();
        // Forward pedestal & brass compass binnacle (z = 6.4..14.0, compass dial facing -Z toward captain!)
        c.add(new Cube("deck_plate", "base", 4.2, 0.0, 6.4, 11.8, 0.9, 14.0, 3, 1));
        c.add(new Cube("plinth_brass", "base", 4.8, 0.9, 7.0, 11.2, 1.7, 13.4, 2, 0));
        c.add(new Cube("pedestal_post", "base", 5.6, 1.7, 7.8, 10.4, 9.0, 12.6, 0, 0));
        c.add(new Cube("pedestal_panel_bow", "base", 6.2, 2.6, 12.5, 9.8, 8.0, 13.0, 0, 2));
        c.add(new Cube("pedestal_collar", "base", 5.1, 8.6, 7.4, 10.9, 9.5, 13.0, 2, 0));
        c.add(new Cube("binnacle_body", "base", 6.1, 9.5, 8.4, 9.9, 10.7, 12.4, 2, 0));
        c.add(new Cube("binnacle_dome", "base", 6.6, 10.7, 8.9, 9.4, 11.3, 11.9, 2, 0));
        // Luminous astral compass dial facing -Z right toward the captain's eyes!
        c.add(new Cube("compass_dial", "glow", 6.8, 9.8, 8.2, 9.2, 10.6, 8.6, 3, 2));

        // Horizontal forged-iron axle connecting pedestal (+Z) aft to the wheel hub (-Z, z = 3.2..8.4)
        c.add(new Cube("axle_shaft", "base", 7.1, 9.3, 3.2, 8.9, 10.7, 8.4, 3, 1));

        // Central turned brass & walnut wheel hub facing -Z (captain side) at (8.0, 10.0, 4.6)
        double cx = 8.0, cy = 10.0, wz0 = 3.8, wz1 = 5.4;
        c.add(new Cube("hub_wood", "base", cx - 1.35, cy - 1.20, wz0 - 0.1, cx + 1.35, cy + 1.20, wz1 + 0.1, 0, 3));
        c.add(new Cube("hub_cap", "base", cx - 0.90, cy - 0.80, wz0 - 0.8, cx + 0.90, cy + 0.80, wz0 - 0.1, 2, 0));
        c.add(new Cube("hub_ring", "base", cx - 1.45, cy - 1.30, wz0 + 0.3, cx + 1.45, cy + 1.30, wz1 - 0.3, 2, 0));

        // 16-segment 1:1 circular wooden wheel rim (in 1.12x1.26 bounds: rX=5.15, rY=4.58 -> perfect circle!)
        double rX = 5.15, rY = 4.58;
        for (int i = 0; i < 16; i++) {
            double ang = i * (2.0 * Math.PI / 16.0);
            double px = cx + Math.cos(ang) * rX;
            double py = cy + Math.sin(ang) * rY;
            int col = (i % 4 == 0) ? 2 : 1;
            c.add(new Cube("rim_" + i, "base", px - 0.92, py - 0.84, wz0, px + 0.92, py + 0.84, wz1, col, 0));
        }
        for (int i = 0; i < 8; i++) {
            double ang = i * (Math.PI / 4.0);
            double px = cx + Math.cos(ang) * 4.15;
            double py = cy + Math.sin(ang) * 3.68;
            c.add(new Cube("inring_" + i, "base", px - 0.48, py - 0.44, wz0 + 0.25, px + 0.48, py + 0.44, wz1 - 0.25, 2, 0));
        }

        // 8 Symmetric Turned Spokes + 8 Protruding Grip Handles
        c.add(new Cube("spoke_v", "base", cx - 0.45, cy - 6.15, wz0 + 0.30, cx + 0.45, cy + 5.95, wz1 - 0.30, 0, 0));
        c.add(new Cube("spoke_h", "base", cx - 6.95, cy - 0.40, wz0 + 0.30, cx + 6.95, cy + 0.40, wz1 - 0.30, 0, 0));
        for (int i = 0; i < 8; i++) {
            double ang = i * (Math.PI / 4.0);
            double cos = Math.cos(ang), sin = Math.sin(ang);
            if (i % 2 == 1) {
                for (int s = 1; s <= 3; s++) {
                    double frac = 0.30 + s * 0.22;
                    double sx = cx + cos * rX * frac, sy = cy + sin * rY * frac;
                    c.add(new Cube("dspoke_" + i + "_" + s, "base",
                        sx - 0.46, sy - 0.42, wz0 + 0.34, sx + 0.46, sy + 0.42, wz1 - 0.34, 0, 0));
                }
            }
            double gx = cx + cos * (rX + 1.35), gy = cy + sin * (rY + 1.15);
            c.add(new Cube("grip_" + i, "base",
                clamp16(gx - 0.56), clamp16(gy - 0.50), wz0 + 0.22,
                clamp16(gx + 0.56), clamp16(gy + 0.50), wz1 - 0.22, 1, 0));
            double tx = cx + cos * (rX + 1.82), ty = cy + sin * (rY + 1.52);
            c.add(new Cube("grip_tip_" + i, "base",
                clamp16(tx - 0.36), clamp16(ty - 0.32), wz0 + 0.34,
                clamp16(tx + 0.36), clamp16(ty + 0.32), wz1 - 0.34, 2, 0));
        }
        return c;
    }

    // -------------------------------------------------------------------------
    // 2. CAPTAIN'S CHART TABLE (7.3.3 Full-Scale Commanding Captain's Desk)
    // Rendered at 2.00(X) x 0.94(Y) x 0.96(Z) on T3/T4 (aspect X:Z = 2.08:1):
    //   All circular/square props (compass, inkwell, scroll end) compensate uZ = ~2.0*uX!
    // -------------------------------------------------------------------------
    private static List<Cube> buildChartTable() {
        List<Cube> c = new ArrayList<>();
        // Heavy dark-oak corner legs with brass shoes & lower cross stretchers
        double[][] legs = {{0.8, 1.2}, {13.6, 1.2}, {0.8, 12.6}, {13.6, 12.6}};
        for (int i = 0; i < 4; i++) {
            double lx = legs[i][0], lz = legs[i][1];
            c.add(new Cube("leg_" + i, "base", lx, 0.0, lz, lx + 1.6, 12.4, lz + 2.2, 0, 0));
            c.add(new Cube("shoe_" + i, "base", lx - 0.1, 0.0, lz - 0.1, lx + 1.7, 1.4, lz + 2.3, 2, 0));
        }
        c.add(new Cube("stretcher_l", "base", 1.1, 2.2, 3.4, 2.1, 3.6, 12.6, 0, 3));
        c.add(new Cube("stretcher_r", "base", 13.9, 2.2, 3.4, 14.9, 3.6, 12.6, 0, 3));
        c.add(new Cube("stretcher_b", "base", 2.4, 2.2, 2.0, 13.6, 3.6, 3.6, 0, 3));
        // Under-desk chart storage shelf
        c.add(new Cube("lower_shelf", "base", 2.0, 3.6, 2.6, 14.0, 4.4, 12.0, 1, 0));
        c.add(new Cube("shelf_scroll", "base", 4.5, 4.4, 4.5, 11.5, 5.8, 7.6, 1, 1));
        // Deep captain's drawer apron with 3 brass-handled chart drawers facing +Z
        c.add(new Cube("apron_body", "base", 1.0, 9.6, 1.4, 15.0, 12.8, 14.2, 0, 0));
        c.add(new Cube("drawer_l", "base", 1.6, 10.1, 13.9, 5.6, 12.4, 14.9, 0, 2));
        c.add(new Cube("drawer_m", "base", 6.0, 10.1, 13.9, 10.0, 12.4, 14.9, 0, 2));
        c.add(new Cube("drawer_r", "base", 10.4, 10.1, 13.9, 14.4, 12.4, 14.9, 0, 2));
        c.add(new Cube("pull_l", "base", 3.1, 10.9, 14.8, 4.1, 11.7, 15.4, 2, 0));
        c.add(new Cube("pull_m", "base", 7.5, 10.9, 14.8, 8.5, 11.7, 15.4, 2, 0));
        c.add(new Cube("pull_r", "base", 11.9, 10.9, 14.8, 12.9, 11.7, 15.4, 2, 0));
        // Broad beveled sea-oak tabletop with dark walnut edging & corner brass plates
        c.add(new Cube("tabletop_wood", "base", 0.2, 12.8, 0.4, 15.8, 14.3, 15.6, 1, 0));
        c.add(new Cube("tabletop_rim_f", "base", 0.2, 13.0, 15.1, 15.8, 14.3, 15.8, 0, 3));
        c.add(new Cube("tabletop_rim_b", "base", 0.2, 13.0, 0.2, 15.8, 14.7, 1.2, 0, 3));
        // Large unfolded nautical sea chart across center of desk (held down by brass weights!)
        c.add(new Cube("sea_chart", "base", 3.8, 14.3, 2.2, 12.2, 14.55, 13.8, 2, 3));
        c.add(new Cube("weight_fl", "base", 3.9, 14.55, 12.2, 4.6, 15.1, 13.5, 2, 0));
        c.add(new Cube("weight_br", "base", 11.4, 14.55, 2.4, 12.1, 15.1, 3.7, 2, 0));
        // Aspect-matched brass ship's compass on left desk (1.4u X x 2.8u Z -> true world circle!)
        c.add(new Cube("compass_rim", "base", 1.2, 14.3, 6.2, 2.8, 15.0, 9.4, 2, 0));
        c.add(new Cube("compass_dial", "glow", 1.45, 14.9, 6.7, 2.55, 15.15, 8.9, 3, 2));
        // Divider calipers next to chart
        c.add(new Cube("dividers_a", "base", 1.5, 14.3, 10.6, 2.8, 14.6, 11.4, 2, 2));
        c.add(new Cube("dividers_b", "base", 1.5, 14.3, 11.6, 2.6, 14.6, 12.4, 2, 2));
        // Rolled parchment maps & brass inkwell + quill on right desk
        c.add(new Cube("scroll_1", "base", 12.9, 14.3, 2.4, 14.2, 15.5, 8.4, 1, 1));
        c.add(new Cube("scroll_band", "base", 12.85, 14.3, 4.8, 14.25, 15.55, 5.8, 3, 0));
        c.add(new Cube("inkwell", "base", 13.2, 14.3, 10.2, 14.2, 15.4, 12.2, 3, 1));
        c.add(new Cube("quill_stem", "base", 13.5, 15.3, 10.8, 13.9, 16.0, 11.6, 1, 1));
        return c;
    }

    // -------------------------------------------------------------------------
    // 3. GALLEY STOVE (7.3.3 Full-Scale Cast-Iron Ship's Kitchen Range)
    // Rendered turned toward aisle: 1.62(X) x 1.12(Y) x 0.98(Z) -> rich & commanding!
    // -------------------------------------------------------------------------
    private static List<Cube> buildGalleyStove() {
        List<Cube> c = new ArrayList<>();
        // Heavy cast-iron hearth plinth & forged corner feet
        c.add(new Cube("hearth_base", "base", 0.4, 0.0, 0.8, 15.6, 1.3, 15.2, 3, 1));
        // Main blackened iron range body & side dark-oak heat-shield wood framing
        c.add(new Cube("stove_body", "base", 0.8, 1.3, 1.4, 15.2, 11.4, 14.4, 3, 1));
        c.add(new Cube("side_trim_l", "base", 0.5, 1.3, 1.2, 1.4, 11.4, 14.6, 0, 3));
        c.add(new Cube("side_trim_r", "base", 14.6, 1.3, 1.2, 15.5, 11.4, 14.6, 0, 3));
        // Left firebox door with brass grate bars & glowing embers inside ("embers" part)
        c.add(new Cube("firebox_frame", "base", 1.8, 3.6, 14.0, 8.6, 9.6, 15.1, 2, 0));
        c.add(new Cube("firebox_inner", "base", 2.4, 4.2, 14.3, 8.0, 9.0, 15.2, 3, 1));
        c.add(new Cube("firebox_embers", "embers", 2.6, 4.4, 14.5, 7.8, 8.8, 15.35, 1, 3));
        c.add(new Cube("firebox_bar1", "base", 3.8, 4.2, 15.1, 4.3, 9.0, 15.5, 3, 1));
        c.add(new Cube("firebox_bar2", "base", 6.1, 4.2, 15.1, 6.6, 9.0, 15.5, 3, 1));
        // Ash pan drawer underneath firebox + right oven door with brass latch
        c.add(new Cube("ash_drawer", "base", 2.0, 1.7, 14.1, 8.4, 3.2, 15.0, 3, 1));
        c.add(new Cube("ash_pull", "base", 4.6, 2.2, 15.0, 5.8, 2.8, 15.5, 2, 0));
        c.add(new Cube("oven_door", "base", 9.6, 2.2, 14.1, 14.2, 9.4, 15.0, 0, 2));
        c.add(new Cube("oven_latch", "base", 10.1, 5.2, 15.0, 10.9, 6.8, 15.6, 2, 0));
        // Heavy cast-iron range top plate + brass warming rail
        c.add(new Cube("cooktop", "base", 0.3, 11.4, 0.8, 15.7, 12.6, 15.2, 3, 1));
        c.add(new Cube("front_rail", "base", 0.8, 11.7, 15.2, 15.2, 12.3, 15.9, 2, 0));
        // Left & right burner rings
        c.add(new Cube("burner_l", "base", 2.6, 12.6, 4.4, 7.0, 13.0, 11.2, 3, 1));
        c.add(new Cube("burner_r", "base", 9.4, 12.6, 4.8, 13.4, 13.0, 10.8, 3, 1));
        // Big bubbling copper ship's soup cauldron on left burner (proportional ~0.48 x 0.48!)
        c.add(new Cube("cauldron_body", "base", 2.8, 13.0, 4.8, 6.8, 15.4, 10.8, 1, 2));
        c.add(new Cube("cauldron_rim", "base", 2.6, 15.2, 4.5, 7.0, 15.8, 11.1, 2, 0));
        c.add(new Cube("cauldron_stew", "base", 3.1, 15.4, 5.1, 6.5, 15.65, 10.5, 3, 0));
        // Cast-iron skillet pan on right burner
        c.add(new Cube("skillet_pan", "base", 9.8, 13.0, 5.4, 13.0, 13.7, 10.4, 3, 1));
        c.add(new Cube("skillet_handle", "base", 11.0, 13.2, 10.4, 11.8, 13.7, 14.4, 2, 0));
        // Cast-iron chimney flue & brass collar rising at rear-right
        c.add(new Cube("flue_collar", "base", 11.4, 12.6, 1.0, 14.6, 13.4, 4.4, 2, 0));
        c.add(new Cube("flue_pipe", "base", 11.8, 13.4, 1.4, 14.2, 16.0, 4.0, 3, 1));
        return c;
    }

    // -------------------------------------------------------------------------
    // 4. GALLEY COUNTER (7.3.3 Full-Scale Kitchen Prep Table & Buffet)
    // Aspect-matched for 1.72(X) x 0.98(Y) x 0.92(Z) (ratio ~1.87 : 1)
    // -------------------------------------------------------------------------
    private static List<Cube> buildGalleyCounter() {
        List<Cube> c = new ArrayList<>();
        c.add(new Cube("plinth", "base", 0.4, 0.0, 0.8, 15.6, 1.3, 15.2, 0, 3));
        c.add(new Cube("cabinet_body", "base", 0.7, 1.3, 1.2, 15.3, 11.6, 14.6, 0, 0));
        c.add(new Cube("drawer_l", "base", 1.2, 8.2, 14.1, 7.6, 11.0, 15.2, 0, 2));
        c.add(new Cube("drawer_r", "base", 8.4, 8.2, 14.1, 14.8, 11.0, 15.2, 0, 2));
        c.add(new Cube("pull_l", "base", 3.6, 9.2, 15.1, 5.4, 10.0, 15.8, 2, 0));
        c.add(new Cube("pull_r", "base", 10.6, 9.2, 15.1, 12.4, 10.0, 15.8, 2, 0));
        c.add(new Cube("door_l", "base", 1.2, 1.8, 14.1, 7.6, 7.6, 15.1, 0, 2));
        c.add(new Cube("door_r", "base", 8.4, 1.8, 14.1, 14.8, 7.6, 15.1, 0, 2));
        c.add(new Cube("butcher_top", "base", 0.1, 11.6, 0.5, 15.9, 13.1, 15.5, 1, 0));
        c.add(new Cube("backsplash", "base", 0.3, 13.1, 0.7, 15.7, 14.7, 2.0, 0, 3));
        c.add(new Cube("spice_rail", "base", 1.0, 14.3, 2.0, 15.0, 14.9, 2.8, 2, 0));
        // Aspect-corrected hammered copper pot (3.6u X x 6.6u Z -> ~0.39 x 0.38 square!)
        c.add(new Cube("copper_pot", "base", 9.8, 13.1, 5.2, 13.4, 15.2, 11.8, 1, 2));
        c.add(new Cube("pot_lid", "base", 10.0, 15.2, 5.6, 13.2, 15.7, 11.4, 2, 0));
        c.add(new Cube("pot_knob", "base", 11.2, 15.7, 7.8, 12.0, 16.0, 9.2, 2, 0));
        // Butcher cutting board, steel cleaver & neat spice bottles
        c.add(new Cube("cut_board", "base", 1.6, 13.1, 5.2, 6.2, 13.6, 12.6, 1, 1));
        c.add(new Cube("cleaver_blade", "base", 2.6, 13.6, 7.4, 4.4, 13.9, 10.8, 2, 2));
        c.add(new Cube("cleaver_handle", "base", 4.4, 13.6, 8.4, 5.8, 14.0, 9.8, 0, 3));
        c.add(new Cube("spice_jar_1", "base", 7.2, 13.1, 3.2, 8.3, 14.9, 5.4, 3, 3));
        c.add(new Cube("spice_jar_2", "base", 7.2, 13.1, 6.6, 8.3, 14.6, 8.6, 1, 3));
        return c;
    }

    // -------------------------------------------------------------------------
    // 5. WALL SHELVES (7.3.3 Clean Flush Backplate & Integrated Corbel Brackets)
    // Faces +Z inward into the room; back sits strictly flush at z = 0.0 (zero wall clipping!).
    // -------------------------------------------------------------------------
    private static List<Cube> buildWallShelves() {
        List<Cube> c = new ArrayList<>();
        // Flush back wall mounting board & carved underside support brackets (z = 0.0..12.0)
        c.add(new Cube("back_board", "base", 0.4, 3.4, 0.0, 15.6, 9.8, 1.4, 0, 3));
        c.add(new Cube("bracket_l_v", "base", 1.4, 0.4, 0.0, 2.8, 5.6, 3.6, 0, 0));
        c.add(new Cube("bracket_l_s", "base", 1.4, 3.2, 3.6, 2.8, 5.6, 9.6, 0, 0));
        c.add(new Cube("bracket_r_v", "base", 13.2, 0.4, 0.0, 14.6, 5.6, 3.6, 0, 0));
        c.add(new Cube("bracket_r_s", "base", 13.2, 3.2, 3.6, 14.6, 5.6, 9.6, 0, 0));
        // Thick weathered sea-oak shelf plank with subtle brass edge lip
        c.add(new Cube("shelf_plank", "base", 0.2, 5.6, 0.0, 15.8, 7.4, 13.6, 1, 0));
        c.add(new Cube("shelf_lip", "base", 0.2, 5.8, 13.4, 15.8, 7.2, 14.4, 2, 0));
        // Standing maritime logbooks & bound ledgers (varied thickness & height, grounded cleanly on y=7.4)
        c.add(new Cube("book_1", "base", 1.2, 7.4, 2.2, 2.6, 14.2, 11.4, 0, 2));
        c.add(new Cube("book_2", "base", 2.7, 7.4, 2.6, 3.9, 13.4, 11.0, 0, 1));
        c.add(new Cube("book_3", "base", 4.0, 7.4, 2.0, 5.4, 14.8, 11.6, 0, 3));
        c.add(new Cube("book_4", "base", 5.5, 7.4, 2.8, 6.6, 12.8, 10.6, 2, 0));
        // Neatly stacked horizontal sea logs + rolled chart scroll in center
        c.add(new Cube("flat_book", "base", 7.4, 7.4, 2.6, 10.6, 9.2, 11.6, 0, 0));
        c.add(new Cube("scroll_tube", "base", 7.8, 9.2, 3.4, 10.2, 11.2, 10.8, 1, 1));
        // Small brass-stoppered ship apothecary bottles on right
        c.add(new Cube("bottle_a", "base", 11.6, 7.4, 4.2, 13.0, 12.6, 9.6, 3, 3));
        c.add(new Cube("bottle_a_cap", "base", 11.9, 12.6, 5.4, 12.7, 13.8, 8.4, 2, 0));
        c.add(new Cube("bottle_b", "base", 13.4, 7.4, 5.0, 14.6, 11.4, 9.4, 1, 2));
        c.add(new Cube("bottle_b_cap", "base", 13.7, 11.4, 6.0, 14.3, 12.4, 8.4, 2, 0));
        return c;
    }

    private static void writeModel(Path bbDir, String name, List<Cube> cubes, double[] hinge, BufferedImage tex) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(tex, "PNG", baos);
        String b64 = Base64.getEncoder().encodeToString(baos.toByteArray());

        StringBuilder sb = new StringBuilder(16384);
        sb.append("{\n");
        sb.append("  \"meta\": { \"format_version\": \"4.10\", \"model_format\": \"free\", \"box_uv\": false },\n");
        sb.append("  \"name\": \"").append(name).append("\",\n");
        sb.append("  \"model_identifier\": \"rivercraft_").append(name).append("\",\n");
        sb.append("  \"resolution\": { \"width\": 64, \"height\": 64 },\n");

        List<String> baseIds = new ArrayList<>(), glowIds = new ArrayList<>(), lidIds = new ArrayList<>(), emberIds = new ArrayList<>();
        sb.append("  \"elements\": [\n");
        for (int i = 0; i < cubes.size(); i++) {
            Cube c = cubes.get(i);
            String id = UUID.nameUUIDFromBytes((name + "_733_" + i + "_" + c.name).getBytes(StandardCharsets.UTF_8)).toString();
            switch (c.group) {
                case "glow" -> glowIds.add(id);
                case "lid" -> lidIds.add(id);
                case "embers" -> emberIds.add(id);
                default -> baseIds.add(id);
            }
            int u0 = c.tileCol * 16 + 1, v0 = c.tileRow * 16 + 1, u1 = u0 + 14, v1 = v0 + 14;
            sb.append("    {\n");
            sb.append("      \"name\": \"").append(c.name).append("\",\n");
            sb.append("      \"type\": \"cube\",\n");
            sb.append("      \"box_uv\": false,\n");
            sb.append("      \"from\": [").append(f(c.x0)).append(", ").append(f(c.y0)).append(", ").append(f(c.z0)).append("],\n");
            sb.append("      \"to\": [").append(f(c.x1)).append(", ").append(f(c.y1)).append(", ").append(f(c.z1)).append("],\n");
            sb.append("      \"origin\": [8, 0, 8],\n");
            sb.append("      \"faces\": {\n");
            String[] dirs = {"north", "east", "south", "west", "up", "down"};
            for (int d = 0; d < dirs.length; d++) {
                sb.append("        \"").append(dirs[d]).append("\": { \"uv\": [")
                    .append(u0).append(", ").append(v0).append(", ").append(u1).append(", ").append(v1)
                    .append("], \"texture\": 0 }").append(d + 1 < dirs.length ? "," : "").append("\n");
            }
            sb.append("      },\n");
            sb.append("      \"uuid\": \"").append(id).append("\"\n");
            sb.append("    }").append(i + 1 < cubes.size() ? "," : "").append("\n");
        }
        sb.append("  ],\n");
        sb.append("  \"outliner\": [\n");
        List<String> groups = new ArrayList<>();
        groups.add(groupJson("base", new double[]{8, 0, 8}, baseIds));
        if (!lidIds.isEmpty()) groups.add(groupJson("lid", hinge, lidIds));
        if (!glowIds.isEmpty()) groups.add(groupJson("glow", new double[]{8, 8, 8}, glowIds));
        if (!emberIds.isEmpty()) groups.add(groupJson("embers", new double[]{8, 8, 8}, emberIds));
        sb.append(String.join(",\n", groups)).append("\n");
        sb.append("  ],\n");
        sb.append("  \"textures\": [\n");
        sb.append("    {\n");
        sb.append("      \"path\": \"textures/furniture_").append(name).append(".png\",\n");
        sb.append("      \"name\": \"furniture_").append(name).append(".png\",\n");
        sb.append("      \"id\": \"0\",\n");
        sb.append("      \"mode\": \"bitmap\",\n");
        sb.append("      \"visible\": true,\n");
        sb.append("      \"source\": \"data:image/png;base64,").append(b64).append("\"\n");
        sb.append("    }\n");
        sb.append("  ]\n");
        sb.append("}\n");

        Files.writeString(bbDir.resolve(name + ".bbmodel"), sb.toString(), StandardCharsets.UTF_8);
    }

    private static String groupJson(String name, double[] origin, List<String> ids) {
        StringBuilder sb = new StringBuilder();
        sb.append("    {\n");
        sb.append("      \"name\": \"").append(name).append("\",\n");
        sb.append("      \"origin\": [").append(f(origin[0])).append(", ").append(f(origin[1])).append(", ").append(f(origin[2])).append("],\n");
        sb.append("      \"uuid\": \"").append(UUID.nameUUIDFromBytes(("grp_" + name).getBytes(StandardCharsets.UTF_8))).append("\",\n");
        sb.append("      \"export\": true,\n");
        sb.append("      \"children\": [");
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append("\"").append(ids.get(i)).append("\"");
        }
        sb.append("]\n    }");
        return sb.toString();
    }

    private static double clamp16(double v) { return Math.max(0.05, Math.min(15.95, v)); }
    private static String f(double v) { return String.format(Locale.ROOT, "%.2f", v); }
    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
    private static int rgb(int r, int g, int b) { return (0xFF << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b); }
}
