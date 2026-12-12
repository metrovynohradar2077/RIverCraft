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
 * RiverCraft 7.3.2 asset author:
 *  1) Unifies fishing_ship.png (256x512, 8 seamless 256x64 bands) to the shared Dark Fantasy
 *     Astral Oak / Weathered Sea-Oak / Aged Brass / Blackened Iron / Maritime Teal / Leaded Astral Glass palette,
 *     strictly periodic at 64x64 / 32x16 / 16x16 so continuous hull tiling has zero grid seams.
 *  2) Redesigns ship_wheel.bbmodel (true circular 8-spoke wheel, symmetric rim, turned grips, compact binnacle),
 *     cabinet.bbmodel (tall dark-oak captain's cabinet with hinged right door in "lid" group for open animation),
 *     captains_chair.bbmodel, mess_table.bbmodel (aspect-matched 1:1 modular bay), and galley_counter.bbmodel
 *     (aspect-corrected copper pot & spice jars).
 */
public final class BuildShipAssets732 {

    private record Cube(String name, String group, double x0, double y0, double z0,
                        double x1, double y1, double z1, int tileCol, int tileRow) {}

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        writeUnifiedShipAtlas(root.resolve("src/main/resources/assets/rivercraft/textures/entity/fishing_ship.png"));

        Path bbDir = root.resolve("blockbench_models");
        writeModel(bbDir, "ship_wheel", buildShipWheel(), new double[]{8.0, 10.0, 11.4}, buildAtlas(73201L));
        writeModel(bbDir, "cabinet", buildCabinet(), new double[]{14.0, 7.5, 13.8}, buildAtlas(73202L));
        writeModel(bbDir, "captains_chair", buildCaptainsChair(), new double[]{8.0, 8.0, 8.0}, buildAtlas(73203L));
        writeModel(bbDir, "mess_table", buildMessTable(), new double[]{8.0, 8.0, 8.0}, buildAtlas(73204L));
        writeModel(bbDir, "galley_counter", buildGalleyCounter(), new double[]{8.0, 8.0, 8.0}, buildAtlas(73205L));
        System.out.println("7.3.2 assets authored: unified fishing_ship.png + 5 refined Blockbench .bbmodel files.");
    }

    /** Deterministic periodic hash for seamless texture noise across exact tile periods. */
    private static int pnoise(long seed, int x, int y, int px, int py) {
        int wx = Math.floorMod(x, px), wy = Math.floorMod(y, py);
        long h = seed ^ (wx * 0x9E3779B97F4A7C15L) ^ (wy * 0xC2B2AE3D27D4EB4FL);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return (int) ((h >>> 57) & 15) - 7;
    }

    private static void writeUnifiedShipAtlas(Path atlasPath) throws Exception {
        BufferedImage img = new BufferedImage(256, 512, BufferedImage.TYPE_INT_ARGB);

        // Band 0 (y=0..63): WOOD — Seamless Dark Astral Oak Hull & Structural Timber (periodic 64x64, 16px planks)
        for (int y = 0; y < 64; y++) {
            int plank = y / 16;
            int py = y % 16;
            int jointX = (plank * 32 + 16) % 64;
            int plankTone = (plank % 2 == 0) ? 2 : -2;
            for (int x = 0; x < 256; x++) {
                int px = x % 64;
                int grain = (int) Math.round(Math.sin((px * 2.0 * Math.PI / 64.0) * 2.0 + plank * 1.7 + py * 0.18) * 3.5);
                int n = pnoise(1001L, px, y, 64, 64) / 2;
                int shade = plankTone + grain + n;
                if (py == 0) shade -= 15;
                else if (py == 1) shade += 6;
                else if (py == 15) shade -= 7;
                if (px == jointX) shade -= 13;
                else if (px == (jointX + 1) % 64) shade += 4;
                // Subtle recessed treenail pegs near plank butt joints
                boolean peg = (px == (jointX + 3) % 64 || px == (jointX + 61) % 64) && (py == 4 || py == 11);
                if (peg) shade -= 11;
                img.setRGB(x, y, rgb(66 + shade, 46 + shade * 4 / 5, 34 + shade * 3 / 4));
            }
        }

        // Band 1 (y=64..127): PLANKS — Harmonized Weathered Sea-Oak Deck & Interior Floor (periodic 64x64, 16px planks)
        for (int y = 0; y < 64; y++) {
            int plank = y / 16;
            int py = y % 16;
            int jointX = (plank * 24 + 8) % 64;
            int plankTone = switch (plank) { case 0 -> 3; case 1 -> -2; case 2 -> 1; default -> -3; };
            for (int x = 0; x < 256; x++) {
                int px = x % 64;
                int grain = (int) Math.round(Math.sin((px * 2.0 * Math.PI / 64.0) * 3.0 + plank * 2.1 + py * 0.22) * 3.8);
                int n = pnoise(2002L, px, y, 64, 64) / 2;
                int shade = plankTone + grain + n;
                if (py == 0) shade -= 16; // crisp pitch-caulked deck seam
                else if (py == 1) shade += 5;
                else if (py == 15) shade -= 6;
                if (px == jointX) shade -= 12;
                else if (px == (jointX + 1) % 64) shade += 4;
                img.setRGB(x, 64 + y, rgb(104 + shade, 77 + shade * 4 / 5, 56 + shade * 3 / 4));
            }
        }

        // Band 2 (y=128..191): BRONZE — Burnished Antique Nautical Brass/Bronze (periodic 32x16 plates)
        for (int y = 0; y < 64; y++) {
            int py = y % 16;
            for (int x = 0; x < 256; x++) {
                int px = x % 32;
                int n = pnoise(3003L, px, py, 32, 16);
                int sheen = (int) Math.round(Math.sin((px + py * 1.5) * 2.0 * Math.PI / 32.0) * 8.0);
                int bevel = (py == 0) ? -14 : (py == 1 ? 11 : (py == 15 ? -8 : 0));
                if (px == 0) bevel -= 8;
                else if (px == 1) bevel += 6;
                boolean rivet = (px == 3 || px == 28) && (py == 3 || py == 12);
                int d = n + sheen + bevel + (rivet ? 16 : 0);
                img.setRGB(x, 128 + y, rgb(164 + d, 130 + d * 4 / 5, 72 + d * 3 / 5));
            }
        }

        // Band 3 (y=192..255): CANVAS — Woven Warm Sailcloth & Hemp Linen (periodic 32x32)
        for (int y = 0; y < 64; y++) {
            int py = y % 32;
            for (int x = 0; x < 256; x++) {
                int px = x % 32;
                int weave = ((x + y) & 1) == 0 ? 4 : -4;
                int n = pnoise(4004L, px, py, 32, 32) / 2;
                int seam = (px == 0 || py == 0) ? -11 : ((px == 1 || py == 1) ? 4 : 0);
                int d = weave + n + seam;
                img.setRGB(x, 192 + y, rgb(212 + d, 202 + d, 180 + d));
            }
        }

        // Band 4 (y=256..319): GOLD — Noble Antique Flagship Gilt (periodic 32x32 chased trim)
        for (int y = 0; y < 64; y++) {
            int py = y % 32;
            for (int x = 0; x < 256; x++) {
                int px = x % 32;
                int n = pnoise(5005L, px, py, 32, 32) / 2;
                int lustre = (int) Math.round(Math.sin((px * 2.0 + py) * Math.PI / 16.0) * 9.0);
                boolean border = py == 1 || py == 30;
                boolean diamond = Math.abs((px % 16) - 8) + Math.abs((py % 16) - 8) == 5;
                int d = n + lustre + (border ? -12 : 0) + (diamond ? 14 : 0);
                img.setRGB(x, 256 + y, rgb(204 + d, 165 + d * 4 / 5, 72 + d / 2));
            }
        }

        // Band 5 (y=320..383): GLASS — Atmospheric Sea-Teal Leaded Astral Window Glass (periodic 16x16)
        for (int y = 0; y < 64; y++) {
            int py = y % 16;
            for (int x = 0; x < 256; x++) {
                int px = x % 16;
                boolean lead = (px == 0 || py == 0 || (px + py) % 16 == 8 || Math.floorMod(px - py, 16) == 8);
                if (lead) {
                    int n = pnoise(6006L, px, py, 16, 16) / 3;
                    img.setRGB(x, 320 + y, rgb(32 + n, 46 + n, 54 + n));
                } else {
                    int cx = Math.abs((px % 8) - 4), cy = Math.abs((py % 8) - 4);
                    int glow = Math.max(0, 6 - (cx + cy)) * 5;
                    int n = pnoise(6007L, px, py, 16, 16) / 2;
                    img.setRGB(x, 320 + y, rgb(44 + glow / 2 + n, 126 + glow + n, 138 + glow + n));
                }
            }
        }

        // Band 6 (y=384..447): IRON — Blackened Forged Riveted Iron (periodic 32x16 plates)
        for (int y = 0; y < 64; y++) {
            int py = y % 16;
            for (int x = 0; x < 256; x++) {
                int px = x % 32;
                int n = pnoise(7007L, px, py, 32, 16) / 2;
                int brush = (py % 4 == 0) ? 3 : 0;
                int r = 44 + n + brush, g = 49 + n + brush, b = 57 + n + brush;
                if (py == 0 || px == 0) { r -= 12; g -= 12; b -= 12; }
                else if (py == 1 || px == 1) { r += 8; g += 9; b += 11; }
                boolean rivet = (px == 3 || px == 28) && (py == 3 || py == 12);
                if (rivet) { r = 76; g = 82; b = 94; }
                else if ((px == 4 || px == 29) && (py == 4 || py == 13)) { r = 24; g = 27; b = 33; }
                img.setRGB(x, 384 + y, rgb(r, g, b));
            }
        }

        // Band 7 (y=448..511): TEAL — Maritime Woven Carpet / Tapestry (periodic 64x64)
        for (int y = 0; y < 64; y++) {
            boolean border = y < 4 || y >= 60;
            boolean innerGold = y == 5 || y == 58;
            for (int x = 0; x < 256; x++) {
                int px = x % 64;
                int n = pnoise(8008L, px, y, 64, 64) / 2;
                int r, g, b;
                if (border) {
                    r = 24 + n; g = 66 + n; b = 74 + n;
                } else if (innerGold) {
                    r = 186 + n; g = 148 + n; b = 74 + n;
                } else {
                    int weave = ((x + y) & 1) == 0 ? 4 : -4;
                    int dx = (px % 16) - 8, dy = (y % 16) - 8;
                    int manh = Math.abs(dx) + Math.abs(dy);
                    if (manh == 5) {
                        r = 24 + n; g = 92 + n; b = 100 + n;
                    } else if (manh == 0) {
                        r = 182 + n; g = 146 + n; b = 76 + n;
                    } else {
                        r = 32 + weave + n; g = 114 + weave + n; b = 122 + weave + n;
                    }
                }
                img.setRGB(x, 448 + y, rgb(r, g, b));
            }
        }

        ImageIO.write(img, "PNG", atlasPath.toFile());
    }

    /** Shared 64x64 furniture material atlas strictly matched to fishing_ship.png & existing 7.1.7.5 models. */
    private static BufferedImage buildAtlas(long seed) {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Random rng = new Random(seed);
        fillWood(img, 0, 0, 64, 44, 32, true, rng);         // (0,0) dark astral oak
        fillWood(img, 16, 0, 102, 74, 52, false, rng);      // (1,0) weathered sea-oak
        fillMetal(img, 32, 0, 182, 146, 76, true, rng);     // (2,0) aged brass
        fillCloth(img, 48, 0, 34, 124, 132, true, rng);     // (3,0) maritime teal velvet

        fillCloth(img, 0, 16, 24, 86, 94, false, rng);      // (0,1) deep teal drape
        fillCloth(img, 16, 16, 212, 198, 170, false, rng);  // (1,1) cream parchment / linen
        fillRope(img, 32, 16, 166, 136, 94, rng);           // (2,1) hemp rope
        fillMetal(img, 48, 16, 46, 51, 60, false, rng);     // (3,1) blackened wrought iron

        fillCarvedWood(img, 0, 32, 76, 53, 38, rng);        // (0,2) recessed carved wood panel
        fillMetal(img, 16, 32, 174, 96, 56, false, rng);    // (1,2) hammered copper
        fillMetal(img, 32, 32, 166, 172, 180, false, rng);  // (2,2) pewter / steel
        fillGlow(img, 48, 32, 82, 224, 220, rng);           // (3,2) astral compass glow

        fillWood(img, 0, 48, 48, 32, 23, true, rng);        // (0,3) deep walnut trim
        fillGlow(img, 16, 48, 228, 158, 58, rng);           // (1,3) warm amber candlelight
        fillChart(img, 32, 48, rng);                        // (2,3) rolled chart
        fillGlow(img, 48, 48, 66, 184, 196, rng);           // (3,3) astral glass vial
        return img;
    }

    private static void fillWood(BufferedImage img, int ox, int oy, int br, int bg, int bb, boolean dark, Random rng) {
        for (int y = 0; y < 16; y++) {
            int rowShift = (y % 4 == 0) ? -13 : (y % 4 == 1 ? 5 : 0);
            for (int x = 0; x < 16; x++) {
                int grain = (int) (Math.sin((x + y * 0.4) * 0.6) * 4.5) + rng.nextInt(7) - 3;
                int edge = (x == 0 || x == 15) ? -7 : 0;
                int seam = ((y == 3 || y == 11) && x == 7) ? -11 : 0;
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
                if (rim) img.setRGB(ox + x, oy + y, rgb(br - 22, bg - 16, bb - 12));
                else if (hi) img.setRGB(ox + x, oy + y, rgb(br + 14, bg + 10, bb + 8));
            }
        }
    }

    private static void fillMetal(BufferedImage img, int ox, int oy, int br, int bg, int bb, boolean brass, Random rng) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int n = rng.nextInt(9) - 4;
                int bevel = (x == 0 || y == 0) ? 15 : ((x == 15 || y == 15) ? -17 : 0);
                int sheen = ((x + y) % 7 == 0) ? 8 : 0;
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
                int weave = ((x + y) % 2 == 0) ? 5 : -4;
                int fold = (int) (Math.sin(x * 0.8) * 5);
                int n = rng.nextInt(7) - 3;
                if (goldTrim && (y == 1 || y == 14)) img.setRGB(ox + x, oy + y, rgb(186 + n, 150 + n, 76 + n));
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
                int boost = (int) ((1.0 - Math.min(1.0, dist)) * 38) + rng.nextInt(7) - 3;
                img.setRGB(ox + x, oy + y, rgb(br + boost, bg + boost, bb + boost));
            }
        }
    }

    private static void fillChart(BufferedImage img, int ox, int oy, Random rng) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int n = rng.nextInt(7) - 3;
                boolean border = x == 1 || x == 14 || y == 1 || y == 14;
                boolean coast = (x > 3 && x < 12 && y > 4 && y < 11 && ((x * 3 + y * 5) % 7 == 0));
                if (border) img.setRGB(ox + x, oy + y, rgb(146 + n, 118 + n, 76 + n));
                else if (coast) img.setRGB(ox + x, oy + y, rgb(64 + n, 128 + n, 134 + n));
                else img.setRGB(ox + x, oy + y, rgb(214 + n, 198 + n, 162 + n));
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. SHIP WHEEL (7.3.2 Complete Redesign — True 1:1 Circular 8-Spoke Helm!)
    // Rendered in AABB 1.12(X) x 1.26(Y) x 0.56(Z):
    //   X scale = 1.12/16 = 0.070 blk/u, Y scale = 1.26/16 = 0.07875 blk/u.
    //   Circle radius R_world = 0.365 blk -> rX = 5.21 u, rY = 4.63 u around (8.0, 10.0)
    //   Plus radial wooden grip handles extending out to R_world = 0.49 blk -> rX=7.0, rY=6.2!
    // -------------------------------------------------------------------------
    private static List<Cube> buildShipWheel() {
        List<Cube> c = new ArrayList<>();
        // Grounded forged-iron deck base plate & tapered dark-oak pedestal column (fore of the wheel, z = 2.0..8.5)
        c.add(new Cube("deck_plate", "base", 4.2, 0.0, 2.0, 11.8, 0.9, 9.6, 3, 1));
        c.add(new Cube("plinth_brass", "base", 4.8, 0.9, 2.6, 11.2, 1.7, 9.0, 2, 0));
        c.add(new Cube("pedestal_post", "base", 5.6, 1.7, 3.4, 10.4, 9.0, 8.2, 0, 0));
        c.add(new Cube("pedestal_panel_f", "base", 6.2, 2.6, 3.0, 9.8, 8.0, 3.5, 0, 2));
        c.add(new Cube("pedestal_collar", "base", 5.1, 8.6, 3.0, 10.9, 9.5, 8.6, 2, 0));
        // Compact brass compass binnacle hood atop pedestal (clear of wheel & seated captain sightline)
        c.add(new Cube("binnacle_body", "base", 6.1, 9.5, 3.6, 9.9, 10.7, 7.6, 2, 0));
        c.add(new Cube("binnacle_dome", "base", 6.6, 10.7, 4.1, 9.4, 11.3, 7.1, 2, 0));
        c.add(new Cube("compass_dial", "glow", 6.8, 9.8, 7.4, 9.2, 10.6, 7.8, 3, 2));

        // Horizontal forged-iron steering axle extending aft to wheel hub (z = 7.6..13.0)
        c.add(new Cube("axle_shaft", "base", 7.1, 9.3, 7.6, 8.9, 10.7, 12.8, 3, 1));

        // Central turned brass & walnut wheel hub at (8.0, 10.0, 11.4)
        double cx = 8.0, cy = 10.0, wz0 = 10.6, wz1 = 12.2;
        c.add(new Cube("hub_wood", "base", cx - 1.35, cy - 1.20, wz0 - 0.1, cx + 1.35, cy + 1.20, wz1 + 0.1, 0, 3));
        c.add(new Cube("hub_cap", "base", cx - 0.90, cy - 0.80, wz1 + 0.1, cx + 0.90, cy + 0.80, wz1 + 0.8, 2, 0));
        c.add(new Cube("hub_ring", "base", cx - 1.45, cy - 1.30, wz0 + 0.3, cx + 1.45, cy + 1.30, wz1 - 0.3, 2, 0));

        // Circular 16-facet wooden wheel rim built from crisp stepped ring blocks (rX = 5.15, rY = 4.58)
        double rX = 5.15, rY = 4.58;
        int rimSegs = 16;
        for (int i = 0; i < rimSegs; i++) {
            double ang = i * (2.0 * Math.PI / rimSegs);
            double px = cx + Math.cos(ang) * rX;
            double py = cy + Math.sin(ang) * rY;
            // Overlap adjacent rim segments slightly so the ring looks completely continuous & solid
            double hw = 0.92, hh = 0.84;
            int col = (i % 4 == 0) ? 2 : 1; // brass clamping bands at cardinal compass points, warm sea-oak rim
            c.add(new Cube("rim_" + i, "base", px - hw, py - hh, wz0, px + hw, py + hh, wz1, col, 0));
        }

        // Inner decorative brass ring lining inside the wooden rim (rX = 4.15, rY = 3.68)
        for (int i = 0; i < 8; i++) {
            double ang = i * (Math.PI / 4.0);
            double px = cx + Math.cos(ang) * 4.15;
            double py = cy + Math.sin(ang) * 3.68;
            c.add(new Cube("inring_" + i, "base", px - 0.48, py - 0.44, wz0 + 0.25, px + 0.48, py + 0.44, wz1 - 0.25, 2, 0));
        }

        // 8 Symmetric Turned Spokes + 8 Protruding Grip Handles (N, NE, E, SE, S, SW, W, NW)
        // Cardinal 4 spokes (straight continuous shafts from hub through rim to grip handle)
        c.add(new Cube("spoke_v", "base", cx - 0.45, cy - 6.15, wz0 + 0.30, cx + 0.45, cy + 5.95, wz1 - 0.30, 0, 0));
        c.add(new Cube("spoke_h", "base", cx - 6.95, cy - 0.40, wz0 + 0.30, cx + 6.95, cy + 0.40, wz1 - 0.30, 0, 0));

        // 4 Diagonal spokes (smoothly stepped along 45 deg diagonals) + 8 brass-tipped grip handles!
        for (int i = 0; i < 8; i++) {
            double ang = i * (Math.PI / 4.0);
            double cos = Math.cos(ang), sin = Math.sin(ang);
            if (i % 2 == 1) {
                // 3-step diagonal spoke linking hub to diagonal rim cleanly
                for (int s = 1; s <= 3; s++) {
                    double frac = 0.30 + s * 0.22;
                    double sx = cx + cos * rX * frac;
                    double sy = cy + sin * rY * frac;
                    c.add(new Cube("dspoke_" + i + "_" + s, "base",
                        sx - 0.46, sy - 0.42, wz0 + 0.34, sx + 0.46, sy + 0.42, wz1 - 0.34, 0, 0));
                }
            }
            // Turned wooden outer grip handle projecting cleanly outside the rim
            double gx = cx + cos * (rX + 1.35);
            double gy = cy + sin * (rY + 1.15);
            double gx0 = Math.max(0.05, Math.min(15.95, gx - 0.56));
            double gx1 = Math.max(0.05, Math.min(15.95, gx + 0.56));
            double gy0 = Math.max(0.10, Math.min(15.95, gy - 0.50));
            double gy1 = Math.max(0.10, Math.min(15.95, gy + 0.50));
            c.add(new Cube("grip_" + i, "base", gx0, gy0, wz0 + 0.22, gx1, gy1, wz1 - 0.22, 1, 0));
            // Brass grip ferrule tip
            double tx = cx + cos * (rX + 1.82);
            double ty = cy + sin * (rY + 1.52);
            double tx0 = Math.max(0.05, Math.min(15.95, tx - 0.36));
            double tx1 = Math.max(0.05, Math.min(15.95, tx + 0.36));
            double ty0 = Math.max(0.10, Math.min(15.95, ty - 0.32));
            double ty1 = Math.max(0.10, Math.min(15.95, ty + 0.32));
            c.add(new Cube("grip_tip_" + i, "base", tx0, ty0, wz0 + 0.34, tx1, ty1, wz1 - 0.34, 2, 0));
        }
        return c;
    }

    // -------------------------------------------------------------------------
    // 2. CAPTAIN'S CABINET (7.3.2 Tall Dark-Oak Wardrobe with Swinging Door!)
    // Right door & brass handle live in "lid" group, pivoting around hinge (14.0, 7.5, 13.8).
    // -------------------------------------------------------------------------
    private static List<Cube> buildCabinet() {
        List<Cube> c = new ArrayList<>();
        // Carved corner feet & dark walnut base plinth
        c.add(new Cube("foot_fl", "base", 0.7, 0.0, 12.2, 2.9, 1.1, 14.8, 0, 3));
        c.add(new Cube("foot_fr", "base", 13.1, 0.0, 12.2, 15.3, 1.1, 14.8, 0, 3));
        c.add(new Cube("foot_bl", "base", 0.7, 0.0, 1.2, 2.9, 1.1, 3.8, 0, 3));
        c.add(new Cube("foot_br", "base", 13.1, 0.0, 1.2, 15.3, 1.1, 3.8, 0, 3));
        c.add(new Cube("base_plinth", "base", 0.8, 1.1, 1.3, 15.2, 2.1, 14.5, 0, 3));
        // Solid cabinet shell (back, left, right, shelves) with subtle recessed interior behind right door
        c.add(new Cube("carcass_back", "base", 1.1, 2.1, 1.5, 14.9, 13.6, 12.6, 0, 0));
        c.add(new Cube("stile_l", "base", 1.0, 2.1, 12.6, 2.1, 13.6, 14.2, 0, 3));
        c.add(new Cube("stile_m", "base", 7.6, 2.1, 12.6, 8.4, 13.6, 14.0, 0, 3));
        c.add(new Cube("stile_r", "base", 13.9, 2.1, 12.6, 15.0, 13.6, 14.2, 0, 3));
        // Interior shelf glimpsed when door swings open
        c.add(new Cube("inner_shelf", "base", 8.4, 7.2, 12.6, 13.9, 7.9, 13.6, 1, 0));
        c.add(new Cube("inner_scroll", "base", 9.6, 7.9, 12.7, 12.4, 8.7, 13.5, 2, 3));
        // Fixed left carved door + brass drop handle & hinges
        c.add(new Cube("door_l", "base", 2.1, 2.4, 13.4, 7.5, 13.2, 14.4, 0, 2));
        c.add(new Cube("handle_l", "base", 6.2, 7.2, 14.4, 7.0, 9.2, 15.1, 2, 0));
        c.add(new Cube("hinge_l1", "base", 1.5, 3.5, 13.6, 2.5, 4.5, 14.5, 2, 0));
        c.add(new Cube("hinge_l2", "base", 1.5, 11.2, 13.6, 2.5, 12.2, 14.5, 2, 0));
        // Animated right carved door in "lid" group (hinges smoothly around X=14.0, Z=13.8 when opened!)
        c.add(new Cube("door_r", "lid", 8.5, 2.4, 13.4, 13.9, 13.2, 14.4, 0, 2));
        c.add(new Cube("handle_r", "lid", 9.0, 7.2, 14.4, 9.8, 9.2, 15.1, 2, 0));
        c.add(new Cube("hinge_r1", "base", 13.5, 3.5, 13.6, 14.5, 4.5, 14.5, 2, 0));
        c.add(new Cube("hinge_r2", "base", 13.5, 11.2, 13.6, 14.5, 12.2, 14.5, 2, 0));
        // Rich dark-oak crown cornice & subtle brass corner trim (NO garish yellow top!)
        c.add(new Cube("crown_wood", "base", 0.4, 13.6, 1.0, 15.6, 14.7, 15.0, 0, 3));
        c.add(new Cube("top_inlay", "base", 1.6, 14.7, 2.2, 14.4, 15.0, 13.8, 1, 0));
        c.add(new Cube("brass_band", "base", 0.5, 13.4, 14.3, 15.5, 13.8, 15.1, 2, 0));
        // Captain's personal items on top: brass spyglass, rolled sea chart & luminous astral vial
        c.add(new Cube("spyglass_tube", "base", 2.6, 15.0, 8.2, 8.0, 15.8, 9.4, 2, 0));
        c.add(new Cube("spyglass_lens", "base", 7.8, 15.1, 8.4, 8.6, 15.7, 9.2, 3, 1));
        c.add(new Cube("rolled_chart", "base", 9.4, 15.0, 4.2, 13.4, 15.8, 7.4, 2, 3));
        c.add(new Cube("astral_vial", "glow", 11.0, 15.0, 9.6, 12.6, 16.0, 11.2, 3, 3));
        return c;
    }

    // -------------------------------------------------------------------------
    // 3. CAPTAIN'S CHAIR (7.3.2 Grand Carved Captain's Armchair)
    // -------------------------------------------------------------------------
    private static List<Cube> buildCaptainsChair() {
        List<Cube> c = new ArrayList<>();
        double[][] legs = {{1.5, 1.5}, {12.5, 1.5}, {1.5, 12.5}, {12.5, 12.5}};
        for (int i = 0; i < 4; i++) {
            double lx = legs[i][0], lz = legs[i][1];
            c.add(new Cube("leg_" + i, "base", lx, 0.0, lz, lx + 2.0, 6.2, lz + 2.0, 0, 0));
            c.add(new Cube("foot_" + i, "base", lx - 0.15, 0.0, lz - 0.15, lx + 2.15, 1.1, lz + 2.15, 2, 0));
        }
        c.add(new Cube("stretcher_l", "base", 1.8, 2.2, 3.5, 3.2, 3.3, 12.5, 0, 3));
        c.add(new Cube("stretcher_r", "base", 12.8, 2.2, 3.5, 14.2, 3.3, 12.5, 0, 3));
        c.add(new Cube("stretcher_b", "base", 3.5, 2.2, 1.8, 12.5, 3.3, 3.2, 0, 3));
        c.add(new Cube("seat_frame", "base", 1.2, 5.8, 1.2, 14.8, 7.3, 14.8, 0, 0));
        c.add(new Cube("seat_brass", "base", 1.0, 6.1, 14.3, 15.0, 6.9, 15.0, 2, 0));
        c.add(new Cube("seat_cushion", "base", 2.2, 7.3, 2.4, 13.8, 8.6, 13.8, 3, 0));
        // Tall carved captain's backrest with crowned crest & brass finials
        c.add(new Cube("back_post_l", "base", 1.3, 7.3, 1.2, 3.2, 15.3, 3.2, 0, 0));
        c.add(new Cube("back_post_r", "base", 12.8, 7.3, 1.2, 14.7, 15.3, 3.2, 0, 0));
        c.add(new Cube("finial_l", "base", 1.1, 15.3, 1.0, 3.4, 16.0, 3.4, 2, 0));
        c.add(new Cube("finial_r", "base", 12.6, 15.3, 1.0, 14.9, 16.0, 3.4, 2, 0));
        c.add(new Cube("back_rail_top", "base", 3.2, 13.4, 1.4, 12.8, 15.1, 3.0, 0, 3));
        c.add(new Cube("back_crest", "base", 5.2, 15.1, 1.5, 10.8, 15.9, 2.9, 2, 0));
        c.add(new Cube("back_panel", "base", 3.2, 8.4, 1.7, 12.8, 13.4, 2.7, 0, 2));
        c.add(new Cube("back_tuft", "base", 5.2, 9.4, 2.5, 10.8, 12.6, 3.2, 3, 0));
        // Carved armrests with brass knuckles
        c.add(new Cube("arm_post_l", "base", 1.5, 7.3, 12.2, 3.2, 10.6, 13.8, 0, 0));
        c.add(new Cube("arm_post_r", "base", 12.8, 7.3, 12.2, 14.5, 10.6, 13.8, 0, 0));
        c.add(new Cube("arm_rail_l", "base", 1.0, 10.6, 2.6, 3.6, 11.7, 14.6, 1, 0));
        c.add(new Cube("arm_rail_r", "base", 12.4, 10.6, 2.6, 15.0, 11.7, 14.6, 1, 0));
        c.add(new Cube("arm_cap_l", "base", 1.0, 10.7, 14.4, 3.6, 11.6, 15.0, 2, 0));
        c.add(new Cube("arm_cap_r", "base", 12.4, 10.7, 14.4, 15.0, 11.6, 15.0, 2, 0));
        return c;
    }

    // -------------------------------------------------------------------------
    // 4. MESS TABLE BAY (7.3.2 Modular 1:1 Aspect Bay — zero plate/mug stretching!)
    // Rendered as 2 flush bays (Tier 3) or 3 flush bays (Tier 4), each ~0.88 x 0.78 x 1.00.
    // -------------------------------------------------------------------------
    private static List<Cube> buildMessTable() {
        List<Cube> c = new ArrayList<>();
        // Heavy trestle feet & cross-beam
        c.add(new Cube("foot_a", "base", 1.8, 0.0, 1.4, 14.2, 1.4, 3.4, 0, 3));
        c.add(new Cube("foot_b", "base", 1.8, 0.0, 12.6, 14.2, 1.4, 14.6, 0, 3));
        c.add(new Cube("leg_fl", "base", 2.4, 1.4, 1.6, 4.4, 12.2, 3.2, 0, 0));
        c.add(new Cube("leg_fr", "base", 11.6, 1.4, 1.6, 13.6, 12.2, 3.2, 0, 0));
        c.add(new Cube("leg_bl", "base", 2.4, 1.4, 12.8, 4.4, 12.2, 14.4, 0, 0));
        c.add(new Cube("leg_br", "base", 11.6, 1.4, 12.8, 13.6, 12.2, 14.4, 0, 0));
        c.add(new Cube("stretcher", "base", 6.8, 3.2, 2.2, 9.2, 4.8, 13.8, 0, 3));
        c.add(new Cube("stretcher_pin", "base", 6.4, 3.6, 7.2, 9.6, 4.4, 8.8, 2, 0));
        // Seamless full-length plank tabletop (z = 0..16 so adjacent bays butt cleanly without gaps!)
        c.add(new Cube("apron_l", "base", 1.8, 10.6, 0.0, 3.0, 12.2, 16.0, 0, 3));
        c.add(new Cube("apron_r", "base", 13.0, 10.6, 0.0, 14.2, 12.2, 16.0, 0, 3));
        c.add(new Cube("top_plank_l", "base", 0.4, 12.2, 0.0, 5.4, 13.7, 16.0, 1, 0));
        c.add(new Cube("top_plank_m", "base", 5.5, 12.2, 0.0, 10.5, 13.7, 16.0, 1, 0));
        c.add(new Cube("top_plank_r", "base", 10.6, 12.2, 0.0, 15.6, 13.7, 16.0, 1, 0));
        // Continuous woven turquoise table runner down the centerline
        c.add(new Cube("runner_mid", "base", 5.4, 13.7, 0.0, 10.6, 14.0, 16.0, 3, 0));
        // True 1:1 proportional place settings: square pewter plates, brass tankards & central candlestick
        c.add(new Cube("plate_l", "base", 1.6, 13.7, 5.2, 4.8, 14.2, 8.4, 2, 2));
        c.add(new Cube("plate_r", "base", 11.2, 13.7, 7.6, 14.4, 14.2, 10.8, 2, 2));
        c.add(new Cube("mug_l", "base", 2.4, 13.7, 9.8, 4.0, 15.2, 11.4, 2, 0));
        c.add(new Cube("mug_r", "base", 12.0, 13.7, 4.6, 13.6, 15.2, 6.2, 2, 0));
        c.add(new Cube("candle_base", "base", 7.1, 14.0, 7.1, 8.9, 14.6, 8.9, 2, 0));
        c.add(new Cube("candle_wax", "base", 7.5, 14.6, 7.5, 8.5, 15.6, 8.5, 1, 1));
        c.add(new Cube("candle_flame", "glow", 7.65, 15.6, 7.65, 8.35, 16.0, 8.35, 1, 3));
        return c;
    }

    // -------------------------------------------------------------------------
    // 5. GALLEY COUNTER (7.3.2 Aspect-Corrected for 1.50(X) x 0.88(Y) x 0.68(Z))
    // Since world X is ~2.2x world Z, a square pot has uZ = 2.2 * uX!
    // -------------------------------------------------------------------------
    private static List<Cube> buildGalleyCounter() {
        List<Cube> c = new ArrayList<>();
        c.add(new Cube("plinth", "base", 0.5, 0.0, 1.0, 15.5, 1.3, 15.0, 0, 3));
        c.add(new Cube("cabinet_body", "base", 0.8, 1.3, 1.4, 15.2, 11.6, 14.6, 0, 0));
        c.add(new Cube("drawer_l", "base", 1.3, 8.2, 14.1, 7.6, 11.0, 15.2, 0, 2));
        c.add(new Cube("drawer_r", "base", 8.4, 8.2, 14.1, 14.7, 11.0, 15.2, 0, 2));
        c.add(new Cube("pull_l", "base", 3.6, 9.2, 15.1, 5.4, 10.0, 15.8, 2, 0));
        c.add(new Cube("pull_r", "base", 10.6, 9.2, 15.1, 12.4, 10.0, 15.8, 2, 0));
        c.add(new Cube("door_l", "base", 1.3, 1.8, 14.1, 7.6, 7.6, 15.1, 0, 2));
        c.add(new Cube("door_r", "base", 8.4, 1.8, 14.1, 14.7, 7.6, 15.1, 0, 2));
        c.add(new Cube("butcher_top", "base", 0.2, 11.6, 0.6, 15.8, 13.1, 15.4, 1, 0));
        c.add(new Cube("backsplash", "base", 0.4, 13.1, 0.8, 15.6, 14.7, 2.2, 0, 3));
        c.add(new Cube("spice_rail", "base", 1.2, 14.3, 2.2, 14.8, 14.9, 3.0, 2, 0));
        // Aspect-corrected hammered copper pot (world ~0.34 x 0.34 square!)
        c.add(new Cube("copper_pot", "base", 9.6, 13.1, 5.4, 13.2, 15.2, 13.0, 1, 2));
        c.add(new Cube("pot_lid", "base", 9.8, 15.2, 5.8, 13.0, 15.8, 12.6, 2, 0));
        c.add(new Cube("pot_knob", "base", 11.0, 15.8, 8.4, 11.8, 16.0, 10.0, 2, 0));
        // Cutting board & iron cleaver + spice jar on left counter
        c.add(new Cube("cut_board", "base", 1.8, 13.1, 5.6, 6.4, 13.6, 13.2, 1, 1));
        c.add(new Cube("cleaver_blade", "base", 2.8, 13.6, 7.8, 4.4, 13.9, 11.6, 2, 2));
        c.add(new Cube("cleaver_handle", "base", 4.4, 13.6, 8.8, 5.8, 14.0, 10.4, 0, 3));
        c.add(new Cube("spice_jar_1", "base", 7.2, 13.1, 3.6, 8.4, 14.9, 6.2, 3, 3));
        c.add(new Cube("spice_jar_2", "base", 7.2, 13.1, 7.4, 8.4, 14.6, 9.8, 1, 3));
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

        List<String> baseIds = new ArrayList<>(), glowIds = new ArrayList<>(), lidIds = new ArrayList<>();
        sb.append("  \"elements\": [\n");
        for (int i = 0; i < cubes.size(); i++) {
            Cube c = cubes.get(i);
            String id = UUID.nameUUIDFromBytes((name + "_732_" + i + "_" + c.name).getBytes(StandardCharsets.UTF_8)).toString();
            switch (c.group) {
                case "glow" -> glowIds.add(id);
                case "lid" -> lidIds.add(id);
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

    private static String f(double v) { return String.format(Locale.ROOT, "%.2f", v); }
    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
    private static int rgb(int r, int g, int b) { return (0xFF << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b); }
}
