package com.rivercraft.tools;

import java.awt.Color;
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
 * Authors the 8 new 7.3.1 Blockbench (.bbmodel) ship furniture & deck detail models
 * (64x64 pixel-art atlases matching the 7.1.7.5 RiverCraft dark-wood/aged-brass/blackened-iron/teal palette)
 * and populates the two unused duplicate bands (6 = blackened iron, 7 = teal tapestry/carpet)
 * in fishing_ship.png while preserving bands 0..5 byte-for-byte.
 */
public final class BuildShipAssets731 {

    private record Cube(String name, String group, double x0, double y0, double z0,
                        double x1, double y1, double z1, int tileCol, int tileRow) {}

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        upgradeShipAtlas(root.resolve("src/main/resources/assets/rivercraft/textures/entity/fishing_ship.png"));

        Path bbDir = root.resolve("blockbench_models");
        writeModel(bbDir, "captains_chair", buildCaptainsChair(), buildAtlas(101));
        writeModel(bbDir, "deck_bench", buildDeckBench(), buildAtlas(202));
        writeModel(bbDir, "ship_wheel", buildShipWheel(), buildAtlas(303));
        writeModel(bbDir, "repair_bench", buildRepairBench(), buildAtlas(404));
        writeModel(bbDir, "mess_table", buildMessTable(), buildAtlas(505));
        writeModel(bbDir, "galley_counter", buildGalleyCounter(), buildAtlas(606));
        writeModel(bbDir, "cabinet", buildCabinet(), buildAtlas(707));
        writeModel(bbDir, "tackle_rack", buildTackleRack(), buildAtlas(808));
        System.out.println("Authored 8 Blockbench .bbmodel files + upgraded fishing_ship.png bands 6 & 7.");
    }

    /**
     * Preserves bands 0..5 of fishing_ship.png pixel-for-pixel, upgrades unused duplicate
     * band 6 (y=384..447) to blackened riveted wrought iron and band 7 (y=448..511) to
     * deep maritime turquoise tapestry/carpet with subtle aged-gold woven trim.
     */
    private static void upgradeShipAtlas(Path atlasPath) throws Exception {
        BufferedImage img = ImageIO.read(atlasPath.toFile());
        if (img.getWidth() != 256 || img.getHeight() != 512) {
            throw new IllegalStateException("Unexpected fishing_ship.png size: " + img.getWidth() + "x" + img.getHeight());
        }
        Random rng = new Random(73101L);
        // Band 6 (y = 384..447): Blackened wrought iron with forged plates & rivets
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 256; x++) {
                int plateX = x % 32, plateY = y % 16;
                int base = 34 + rng.nextInt(10) - 5;
                int b = base + 5, g = base + 1, r = base;
                // Subtle brushed horizontal grain
                if (y % 4 == 0) { r += 3; g += 3; b += 4; }
                // Plate seams
                if (plateY == 0 || plateX == 0) { r -= 12; g -= 12; b -= 11; }
                else if (plateY == 1 || plateX == 1) { r += 8; g += 9; b += 11; }
                // Corner rivets
                boolean rivet = (plateX == 3 || plateX == 28) && (plateY == 3 || plateY == 12);
                if (rivet) { r = 68; g = 73; b = 82; }
                else if ((plateX == 4 || plateX == 29) && (plateY == 4 || plateY == 13)) { r = 20; g = 22; b = 26; }
                img.setRGB(x, 384 + y, rgb(r, g, b));
            }
        }
        // Band 7 (y = 448..511): Deep turquoise maritime tapestry/carpet with woven diamond & aged-gold border
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 256; x++) {
                boolean border = y < 4 || y >= 60;
                boolean innerGold = y == 5 || y == 58;
                int n = rng.nextInt(9) - 4;
                int r, g, b;
                if (border) {
                    r = 24 + n; g = 62 + n; b = 70 + n;
                } else if (innerGold) {
                    r = 186 + n; g = 148 + n; b = 72 + n;
                } else {
                    int weave = ((x + y) % 2 == 0) ? 5 : -4;
                    int px = (x % 16) - 8, py = (y % 16) - 8;
                    int manh = Math.abs(px) + Math.abs(py);
                    if (manh == 5) {
                        // Subtle darker teal diamond motif
                        r = 22 + n; g = 88 + n; b = 96 + n;
                    } else if (manh == 0) {
                        // Tiny gold woven star dot
                        r = 176 + n; g = 142 + n; b = 74 + n;
                    } else {
                        r = 28 + weave + n; g = 114 + weave + n; b = 120 + weave + n;
                    }
                }
                img.setRGB(x, 448 + y, rgb(r, g, b));
            }
        }
        ImageIO.write(img, "PNG", atlasPath.toFile());
    }

    /**
     * Generates a rich 64x64 pixel-art texture divided into 16 (4x4 grid) 16x16 material tiles:
     * (0,0) dark astral wood       (1,0) weathered oak planks   (2,0) aged brass/gold       (3,0) turquoise velvet/cloth
     * (0,1) dark teal drape        (1,1) warm linen/parchment   (2,1) canvas/hemp rope      (3,1) blackened wrought iron
     * (0,2) carved wood panel      (1,2) copper/terracotta pot  (2,2) pewter/silverware     (3,2) glowing amber/astral dial
     * (0,3) deep walnut trim       (1,3) amber lunar resin      (2,3) sea-chart parchment   (3,3) astral glass/bottle
     */
    private static BufferedImage buildAtlas(long seed) {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Random rng = new Random(seed);
        fillWood(img, 0, 0, 62, 42, 31, true, rng);         // (0,0) dark astral wood
        fillWood(img, 16, 0, 108, 76, 50, false, rng);      // (1,0) warm planks
        fillMetal(img, 32, 0, 186, 148, 72, true, rng);     // (2,0) aged brass
        fillCloth(img, 48, 0, 34, 128, 134, true, rng);     // (3,0) turquoise velvet

        fillCloth(img, 0, 16, 22, 86, 94, false, rng);      // (0,1) deep teal drape
        fillCloth(img, 16, 16, 212, 196, 164, false, rng);  // (1,1) linen / parchment
        fillRope(img, 32, 16, 168, 138, 94, rng);           // (2,1) hemp rope / canvas
        fillMetal(img, 48, 16, 46, 50, 58, false, rng);     // (3,1) blackened iron

        fillCarvedWood(img, 0, 32, 74, 50, 36, rng);        // (0,2) carved dark-wood panel
        fillMetal(img, 16, 32, 178, 96, 56, false, rng);    // (1,2) hammered copper
        fillMetal(img, 32, 32, 168, 174, 182, false, rng);  // (2,2) pewter/steel
        fillGlow(img, 48, 32, 86, 228, 224, rng);           // (3,2) astral compass glow

        fillWood(img, 0, 48, 46, 30, 22, true, rng);        // (0,3) deep walnut trim
        fillGlow(img, 16, 48, 224, 152, 54, rng);           // (1,3) amber lunar resin / candlelight
        fillChart(img, 32, 48, rng);                        // (2,3) rolled map / sea chart
        fillGlow(img, 48, 48, 64, 186, 198, rng);           // (3,3) astral bottle / glass
        return img;
    }

    private static void fillWood(BufferedImage img, int ox, int oy, int br, int bg, int bb, boolean dark, Random rng) {
        for (int y = 0; y < 16; y++) {
            int rowShift = (y % 4 == 0) ? -14 : (y % 4 == 1 ? 5 : 0);
            for (int x = 0; x < 16; x++) {
                int grain = (int) (Math.sin((x + y * 0.4) * 0.6) * 5) + rng.nextInt(7) - 3;
                int edge = (x == 0 || x == 15) ? -8 : 0;
                int seam = ((y == 3 || y == 11) && x == 7) ? -12 : 0;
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
                int bevel = (x == 0 || y == 0) ? 16 : ((x == 15 || y == 15) ? -18 : 0);
                int sheen = ((x + y) % 7 == 0) ? 8 : 0;
                boolean rivet = (x == 2 || x == 13) && (y == 2 || y == 13);
                int r = br + n + bevel + sheen, g = bg + n + bevel + sheen, b = bb + n + bevel + sheen;
                if (rivet) { r += brass ? 22 : 18; g += 18; b += 14; }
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
                if (goldTrim && (y == 1 || y == 14)) {
                    img.setRGB(ox + x, oy + y, rgb(192 + n, 154 + n, 76 + n));
                } else {
                    img.setRGB(ox + x, oy + y, rgb(br + weave + fold + n, bg + weave + fold + n, bb + weave + fold + n));
                }
            }
        }
    }

    private static void fillRope(BufferedImage img, int ox, int oy, int br, int bg, int bb, Random rng) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int twist = ((x + y) % 3 == 0) ? -18 : (((x + y) % 3 == 1) ? 10 : 0);
                int n = rng.nextInt(7) - 3;
                img.setRGB(ox + x, oy + y, rgb(br + twist + n, bg + twist + n, bb + twist * 3 / 4 + n));
            }
        }
    }

    private static void fillGlow(BufferedImage img, int ox, int oy, int br, int bg, int bb, Random rng) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double dist = Math.hypot(x - 7.5, y - 7.5) / 10.0;
                int boost = (int) ((1.0 - Math.min(1.0, dist)) * 45) - 10 + rng.nextInt(7) - 3;
                img.setRGB(ox + x, oy + y, rgb(br + boost, bg + boost, bb + boost));
            }
        }
    }

    private static void fillChart(BufferedImage img, int ox, int oy, Random rng) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int n = rng.nextInt(7) - 3;
                boolean border = x == 0 || x == 15 || y == 0 || y == 15;
                boolean sea = x > 2 && x < 13 && y > 2 && y < 13 && ((x + y) % 5 == 0 || Math.hypot(x - 8, y - 8) < 3.2);
                if (border) img.setRGB(ox + x, oy + y, rgb(138 + n, 112 + n, 76 + n));
                else if (sea) img.setRGB(ox + x, oy + y, rgb(54 + n, 126 + n, 134 + n));
                else img.setRGB(ox + x, oy + y, rgb(210 + n, 192 + n, 152 + n));
            }
        }
    }

    private static int rgb(int r, int g, int b) {
        return 0xFF000000 | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }

    // ================= 8 NEW HIGH-CRAFT BLOCKBENCH MODELS =================

    /** 1. Sculpted Nautical Captain's Chair (facing +Z toward wheel, seat top at Y=7.5..8.5, backrest to Y=16). */
    private static List<Cube> buildCaptainsChair() {
        var c = new ArrayList<Cube>();
        // Turned four-legged maritime frame with iron cross-stretchers & brass feet
        double[][] legs = {{1.5, 1.5}, {12.5, 1.5}, {1.5, 12.5}, {12.5, 12.5}};
        for (int i = 0; i < 4; i++) {
            double lx = legs[i][0], lz = legs[i][1];
            c.add(new Cube("leg_foot_" + i, "base", lx + 0.1, 0, lz + 0.1, lx + 1.9, 1.1, lz + 1.9, 2, 0));
            c.add(new Cube("leg_shaft_" + i, "base", lx, 1.1, lz, lx + 2.0, 6.4, lz + 2.0, 0, 0));
        }
        // Lower H-stretcher & central brass boss
        c.add(new Cube("stretcher_l", "base", 2.0, 2.2, 3.5, 3.2, 3.3, 12.5, 0, 3));
        c.add(new Cube("stretcher_r", "base", 12.8, 2.2, 3.5, 14.0, 3.3, 12.5, 0, 3));
        c.add(new Cube("stretcher_mid", "base", 3.2, 2.3, 7.2, 12.8, 3.2, 8.8, 3, 1));
        c.add(new Cube("stretcher_boss", "base", 7.1, 2.1, 7.0, 8.9, 3.4, 9.0, 2, 0));
        // Seat apron & moulded timber seat frame
        c.add(new Cube("seat_frame", "base", 1.0, 6.2, 1.0, 15.0, 7.6, 15.0, 0, 0));
        c.add(new Cube("seat_brass_f", "base", 1.2, 6.4, 14.8, 14.8, 7.2, 15.3, 2, 0));
        c.add(new Cube("seat_planks", "base", 1.4, 7.6, 1.4, 14.6, 8.2, 14.6, 1, 0));
        // Plush tufted turquoise velvet seat cushion
        c.add(new Cube("cushion_base", "base", 2.0, 8.2, 2.2, 14.0, 9.2, 14.0, 3, 0));
        c.add(new Cube("cushion_crown", "base", 2.8, 9.2, 2.8, 13.2, 9.6, 13.4, 0, 1));
        // High carved aft backrest (at z = 0.6..2.6 so captain sits facing +Z toward wheel)
        c.add(new Cube("back_stile_l", "base", 1.0, 7.6, 0.8, 3.0, 15.0, 2.6, 0, 0));
        c.add(new Cube("back_stile_r", "base", 13.0, 7.6, 0.8, 15.0, 15.0, 2.6, 0, 0));
        c.add(new Cube("finial_l", "base", 1.2, 15.0, 1.0, 2.8, 16.0, 2.4, 2, 0));
        c.add(new Cube("finial_r", "base", 13.2, 15.0, 1.0, 14.8, 16.0, 2.4, 2, 0));
        c.add(new Cube("back_rail_lo", "base", 3.0, 9.2, 1.0, 13.0, 10.6, 2.2, 0, 3));
        c.add(new Cube("back_splat_l", "base", 3.8, 10.6, 1.1, 6.2, 14.2, 2.1, 0, 2));
        c.add(new Cube("back_splat_c", "base", 6.8, 10.6, 1.0, 9.2, 14.6, 2.2, 3, 0));
        c.add(new Cube("back_splat_r", "base", 9.8, 10.6, 1.1, 12.2, 14.2, 2.1, 0, 2));
        c.add(new Cube("crest_rail", "base", 2.6, 14.0, 0.7, 13.4, 15.2, 2.5, 0, 0));
        c.add(new Cube("crest_arch", "base", 4.8, 15.2, 0.9, 11.2, 15.9, 2.3, 2, 0));
        // Carved side armrests with front turned supports & brass end-scrolls
        c.add(new Cube("arm_post_l", "base", 1.2, 7.6, 11.4, 2.8, 11.2, 13.0, 0, 0));
        c.add(new Cube("arm_post_r", "base", 13.2, 7.6, 11.4, 14.8, 11.2, 13.0, 0, 0));
        c.add(new Cube("arm_rail_l", "base", 0.8, 11.2, 2.4, 3.0, 12.4, 13.8, 1, 0));
        c.add(new Cube("arm_rail_r", "base", 13.0, 11.2, 2.4, 15.2, 12.4, 13.8, 1, 0));
        c.add(new Cube("arm_cap_l", "base", 1.0, 11.3, 13.8, 2.8, 12.3, 14.5, 2, 0));
        c.add(new Cube("arm_cap_r", "base", 13.2, 11.3, 13.8, 15.0, 12.3, 14.5, 2, 0));
        return c;
    }

    /** 2. Detailed Nautical Passenger Bench (trestle legs, iron braces, planked seat + cushion, slatted backrest at z=0..2.2). */
    private static List<Cube> buildDeckBench() {
        var c = new ArrayList<Cube>();
        // Trestle end legs with splayed bottom feet & iron corner brackets
        for (int i = 0; i < 2; i++) {
            double x0 = i == 0 ? 1.4 : 12.6;
            c.add(new Cube("foot_" + i, "base", x0 - 0.3, 0, 1.4, x0 + 2.3, 1.4, 14.6, 0, 3));
            c.add(new Cube("leg_f_" + i, "base", x0, 1.4, 11.6, x0 + 2.0, 8.2, 13.8, 0, 0));
            c.add(new Cube("leg_b_" + i, "base", x0, 1.4, 2.2, x0 + 2.0, 8.2, 4.4, 0, 0));
            c.add(new Cube("leg_bar_" + i, "base", x0 + 0.3, 3.2, 4.4, x0 + 1.7, 4.6, 11.6, 0, 3));
            c.add(new Cube("brace_" + i, "base", x0 + 0.2, 6.8, 1.8, x0 + 1.8, 8.2, 14.2, 3, 1));
        }
        // Long cross-stretcher with wedged tenons
        c.add(new Cube("stretcher", "base", 2.0, 3.0, 7.1, 14.0, 4.5, 8.9, 0, 0));
        c.add(new Cube("stretcher_pin_l", "base", 1.1, 3.2, 7.4, 2.0, 4.3, 8.6, 2, 0));
        c.add(new Cube("stretcher_pin_r", "base", 14.0, 3.2, 7.4, 14.9, 4.3, 8.6, 2, 0));
        // Three-plank bench seat with brass nail straps & teal runner pad
        c.add(new Cube("seat_plank_1", "base", 0.4, 8.2, 1.2, 15.6, 9.6, 5.4, 1, 0));
        c.add(new Cube("seat_plank_2", "base", 0.4, 8.2, 5.7, 15.6, 9.6, 10.3, 1, 0));
        c.add(new Cube("seat_plank_3", "base", 0.4, 8.2, 10.6, 15.6, 9.6, 14.8, 1, 0));
        c.add(new Cube("seat_strap_l", "base", 1.6, 9.6, 1.4, 2.6, 9.9, 14.6, 2, 0));
        c.add(new Cube("seat_strap_r", "base", 13.4, 9.6, 1.4, 14.4, 9.9, 14.6, 2, 0));
        c.add(new Cube("seat_cushion", "base", 3.0, 9.6, 3.2, 13.0, 10.3, 13.2, 3, 0));
        // Slatted outboard nautical backrest (low, refined, clear sightlines)
        c.add(new Cube("post_l", "base", 1.0, 9.6, 0.8, 2.6, 15.2, 2.4, 0, 0));
        c.add(new Cube("post_r", "base", 13.4, 9.6, 0.8, 15.0, 15.2, 2.4, 0, 0));
        c.add(new Cube("post_cap_l", "base", 1.1, 15.2, 0.9, 2.5, 16.0, 2.3, 2, 0));
        c.add(new Cube("post_cap_r", "base", 13.5, 15.2, 0.9, 14.9, 16.0, 2.3, 2, 0));
        c.add(new Cube("back_rail_hi", "base", 2.6, 13.4, 1.0, 13.4, 15.0, 2.2, 1, 0));
        c.add(new Cube("back_rail_lo", "base", 2.6, 11.0, 1.1, 13.4, 12.2, 2.1, 0, 2));
        for (int s = 0; s < 3; s++) {
            double sx = 4.4 + s * 3.1;
            c.add(new Cube("slat_" + s, "base", sx, 9.6, 1.15, sx + 1.0, 13.4, 2.05, 0, 3));
        }
        return c;
    }

    /** 3. Maritime Helm Wheel & Brass Compass Binnacle (pedestal + glowing compass dial + 8-spoke wheel). */
    private static List<Cube> buildShipWheel() {
        var c = new ArrayList<Cube>();
        // Heavy bolted bronze & iron deck plinth
        c.add(new Cube("plinth_base", "base", 4.0, 0, 4.2, 12.0, 1.2, 11.8, 3, 1));
        c.add(new Cube("plinth_trim", "base", 4.6, 1.2, 4.8, 11.4, 2.0, 11.2, 2, 0));
        // Fluted dark-wood binnacle column
        c.add(new Cube("column", "base", 5.6, 2.0, 5.8, 10.4, 9.2, 10.6, 0, 0));
        c.add(new Cube("col_band_lo", "base", 5.3, 3.6, 5.5, 10.7, 4.3, 10.9, 2, 0));
        c.add(new Cube("col_band_hi", "base", 5.3, 7.6, 5.5, 10.7, 8.3, 10.9, 2, 0));
        // Brass binnacle compass hood sitting forward of the wheel (+Z side)
        c.add(new Cube("binnacle_base", "base", 5.2, 9.2, 8.6, 10.8, 11.4, 12.4, 0, 3));
        c.add(new Cube("binnacle_hood", "base", 5.6, 11.4, 9.0, 10.4, 13.0, 12.2, 2, 0));
        c.add(new Cube("binnacle_dial", "glow", 6.3, 10.4, 8.4, 9.7, 12.0, 9.0, 3, 2));
        // Wheel axle & central brass hub (wheel plane around z = 5.4..7.2, center at x=8, y=10.6)
        c.add(new Cube("axle", "base", 6.9, 9.5, 5.4, 9.1, 11.7, 9.0, 3, 1));
        c.add(new Cube("hub_cap", "base", 6.6, 9.2, 4.8, 9.4, 12.0, 6.2, 2, 0));
        // Circular segmented outer wooden wheel rim + iron inner band + 8 radial spokes & turned grips
        double cx = 8.0, cy = 10.6, rRim = 4.2, rGrip = 5.35;
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4.0;
            double sx = Math.sin(ang), sy = Math.cos(ang);
            double mx = cx + sx * rRim, my = cy + sy * rRim;
            c.add(new Cube("rim_" + i, "base",
                clamp16(mx - 0.85), clamp16(my - 0.85), 5.3,
                clamp16(mx + 0.85), clamp16(my + 0.85), 6.5, 0, 0));
            double bx = cx + sx * (rRim - 0.45), by = cy + sy * (rRim - 0.45);
            c.add(new Cube("band_" + i, "base",
                clamp16(bx - 0.45), clamp16(by - 0.45), 5.5,
                clamp16(bx + 0.45), clamp16(by + 0.45), 6.3, 2, 0));
            double kx = cx + sx * 2.35, ky = cy + sy * 2.35;
            c.add(new Cube("spoke_" + i, "base",
                clamp16(kx - 0.42), clamp16(ky - 0.42), 5.55,
                clamp16(kx + 0.42), clamp16(ky + 0.42), 6.25, 1, 0));
            double gx = cx + sx * rGrip, gy = cy + sy * rGrip;
            c.add(new Cube("grip_" + i, "base",
                clamp16(gx - 0.42), clamp16(gy - 0.42), 5.55,
                clamp16(gx + 0.42), clamp16(gy + 0.42), 6.25, 2, 0));
        }
        return c;
    }

    /** 4. Shipwright Repair Station (replaces plain wooden cube at Station.REPAIR on Tiers II–IV). */
    private static List<Cube> buildRepairBench() {
        var c = new ArrayList<Cube>();
        // Four heavy timber legs with blackened-iron corner boots
        double[][] legs = {{0.8, 0.8}, {13.0, 0.8}, {0.8, 13.0}, {13.0, 13.0}};
        for (int i = 0; i < 4; i++) {
            double lx = legs[i][0], lz = legs[i][1];
            c.add(new Cube("boot_" + i, "base", lx - 0.1, 0, lz - 0.1, lx + 2.3, 1.5, lz + 2.3, 3, 1));
            c.add(new Cube("leg_" + i, "base", lx, 1.5, lz, lx + 2.2, 11.4, lz + 2.2, 0, 0));
        }
        // Lower shelf with spare astral repair planks & coiled tarred rope
        c.add(new Cube("shelf", "base", 1.2, 3.0, 1.2, 14.8, 4.2, 14.8, 1, 0));
        c.add(new Cube("spare_plank_1", "base", 2.0, 4.2, 2.2, 13.8, 5.3, 5.8, 0, 2));
        c.add(new Cube("spare_plank_2", "base", 2.4, 5.3, 2.6, 13.4, 6.4, 5.6, 1, 0));
        c.add(new Cube("rope_coil_1", "base", 8.6, 4.2, 7.6, 13.8, 6.2, 13.0, 2, 1));
        c.add(new Cube("rope_coil_2", "base", 9.4, 6.2, 8.4, 13.0, 7.4, 12.2, 2, 1));
        // Side slats & tool drawer
        c.add(new Cube("apron_f", "base", 2.8, 8.0, 13.4, 13.2, 11.4, 14.8, 0, 2));
        c.add(new Cube("drawer_pull", "base", 6.6, 9.3, 14.8, 9.4, 10.1, 15.4, 2, 0));
        c.add(new Cube("apron_b", "base", 2.8, 8.0, 1.2, 13.2, 11.4, 2.6, 0, 0));
        // Heavy scarred planked benchtop with iron vise on front corner
        c.add(new Cube("top_main", "base", 0.4, 11.4, 0.4, 15.6, 13.2, 15.6, 1, 0));
        c.add(new Cube("top_strap_l", "base", 0.3, 11.5, 0.3, 1.4, 13.3, 15.7, 3, 1));
        c.add(new Cube("top_strap_r", "base", 14.6, 11.5, 0.3, 15.7, 13.3, 15.7, 3, 1));
        c.add(new Cube("vise_jaw", "base", 1.8, 10.4, 15.2, 5.8, 13.5, 16.0, 3, 1));
        c.add(new Cube("vise_screw", "base", 3.3, 11.2, 15.6, 4.3, 12.2, 16.0, 2, 0));
        // Top tools: lunar-resin pot (amber glow!), mallet & handsaw
        c.add(new Cube("resin_pot", "base", 10.4, 13.2, 2.2, 14.2, 15.6, 6.0, 3, 1));
        c.add(new Cube("resin_glow", "glow", 11.0, 15.4, 2.8, 13.6, 15.9, 5.4, 1, 3));
        c.add(new Cube("mallet_head", "base", 2.6, 13.2, 4.4, 5.6, 15.4, 8.0, 2, 0));
        c.add(new Cube("mallet_handle", "base", 5.6, 13.7, 5.6, 11.4, 14.6, 6.7, 1, 0));
        c.add(new Cube("saw_blade", "base", 2.2, 13.2, 10.4, 10.6, 13.6, 12.6, 2, 2));
        c.add(new Cube("saw_grip", "base", 10.6, 13.2, 9.8, 13.2, 14.5, 13.2, 0, 0));
        return c;
    }

    /** 5. Maritime Mess Hall Dining Table (carved trestle base, teal runner, pewter plates, brass tankards & platter). */
    private static List<Cube> buildMessTable() {
        var c = new ArrayList<Cube>();
        // Twin carved trestle pedestals + splayed feet + iron-pinned central beam
        for (int i = 0; i < 2; i++) {
            double z0 = i == 0 ? 1.6 : 12.6;
            c.add(new Cube("trestle_foot_" + i, "base", 1.2, 0, z0 - 0.3, 14.8, 1.6, z0 + 2.1, 0, 3));
            c.add(new Cube("trestle_col_l_" + i, "base", 2.8, 1.6, z0, 5.2, 11.8, z0 + 1.8, 0, 0));
            c.add(new Cube("trestle_col_r_" + i, "base", 10.8, 1.6, z0, 13.2, 11.8, z0 + 1.8, 0, 0));
            c.add(new Cube("trestle_brace_" + i, "base", 5.2, 4.0, z0 + 0.3, 10.8, 5.6, z0 + 1.5, 0, 2));
            c.add(new Cube("trestle_iron_" + i, "base", 2.6, 10.4, z0 - 0.2, 13.4, 11.8, z0 + 2.0, 3, 1));
        }
        c.add(new Cube("stretcher", "base", 7.0, 3.6, 2.2, 9.0, 5.4, 13.8, 0, 0));
        c.add(new Cube("stretcher_wedge_a", "base", 6.6, 3.8, 1.0, 9.4, 5.2, 2.2, 2, 0));
        c.add(new Cube("stretcher_wedge_b", "base", 6.6, 3.8, 13.8, 9.4, 5.2, 15.0, 2, 0));
        // Thick multi-plank tabletop with brass corner plates
        c.add(new Cube("top_frame", "base", 0.4, 11.8, 0.4, 15.6, 13.4, 15.6, 0, 0));
        c.add(new Cube("top_planks", "base", 0.8, 13.2, 0.8, 15.2, 14.0, 15.2, 1, 0));
        // Woven turquoise & gold maritime table runner
        c.add(new Cube("runner_top", "base", 5.4, 14.0, 0.7, 10.6, 14.25, 15.3, 3, 0));
        c.add(new Cube("runner_drop_a", "base", 5.4, 11.0, 0.25, 10.6, 14.2, 0.75, 0, 1));
        c.add(new Cube("runner_drop_b", "base", 5.4, 11.0, 15.25, 10.6, 14.2, 15.75, 0, 1));
        // Pewter dining plates, central fish/bread platter, brass tankards & flickering table candle
        c.add(new Cube("plate_1", "base", 1.8, 14.0, 3.2, 4.8, 14.4, 6.2, 2, 2));
        c.add(new Cube("plate_2", "base", 11.2, 14.0, 4.0, 14.2, 14.4, 7.0, 2, 2));
        c.add(new Cube("plate_3", "base", 1.8, 14.0, 9.8, 4.8, 14.4, 12.8, 2, 2));
        c.add(new Cube("plate_4", "base", 11.2, 14.0, 9.4, 14.2, 14.4, 12.4, 2, 2));
        c.add(new Cube("platter", "base", 6.0, 14.25, 6.2, 10.0, 14.8, 10.4, 1, 2));
        c.add(new Cube("food_loaf", "base", 6.8, 14.8, 7.0, 9.2, 15.5, 9.6, 2, 1));
        c.add(new Cube("tankard_1", "base", 3.4, 14.0, 7.0, 4.8, 15.6, 8.4, 2, 0));
        c.add(new Cube("tankard_2", "base", 11.4, 14.0, 7.6, 12.8, 15.6, 9.0, 2, 0));
        c.add(new Cube("candle_holder", "base", 7.2, 14.25, 2.4, 8.8, 14.7, 4.0, 2, 0));
        c.add(new Cube("candle_wax", "base", 7.6, 14.7, 2.8, 8.4, 15.6, 3.6, 1, 1));
        c.add(new Cube("candle_flame", "glow", 7.75, 15.6, 2.95, 8.25, 16.0, 3.45, 1, 3));
        return c;
    }

    /** 6. Galley Prep Counter (cabinet base with drawers, butcher-block top, copper pot, cutting board, spice jars). */
    private static List<Cube> buildGalleyCounter() {
        var c = new ArrayList<Cube>();
        // Kick plinth & paneled timber carcass
        c.add(new Cube("plinth", "base", 0.8, 0, 0.8, 15.2, 1.4, 15.2, 0, 3));
        c.add(new Cube("carcass", "base", 0.6, 1.4, 0.6, 15.4, 11.6, 14.6, 0, 0));
        // Front paneled cabinet doors & upper spice drawers (facing +Z toward aisle)
        c.add(new Cube("door_l", "base", 1.4, 2.0, 14.4, 7.6, 8.2, 15.2, 0, 2));
        c.add(new Cube("door_r", "base", 8.4, 2.0, 14.4, 14.6, 8.2, 15.2, 0, 2));
        c.add(new Cube("drawer_l", "base", 1.4, 8.8, 14.4, 7.6, 11.2, 15.2, 0, 2));
        c.add(new Cube("drawer_r", "base", 8.4, 8.8, 14.4, 14.6, 11.2, 15.2, 0, 2));
        c.add(new Cube("handle_dl", "base", 6.2, 4.6, 15.2, 7.0, 5.8, 15.7, 2, 0));
        c.add(new Cube("handle_dr", "base", 9.0, 4.6, 15.2, 9.8, 5.8, 15.7, 2, 0));
        c.add(new Cube("handle_ul", "base", 3.6, 9.7, 15.2, 5.4, 10.4, 15.7, 2, 0));
        c.add(new Cube("handle_ur", "base", 10.6, 9.7, 15.2, 12.4, 10.4, 15.7, 2, 0));
        // Thick butcher-block worktop + rear splash rail
        c.add(new Cube("butcher_top", "base", 0.2, 11.6, 0.2, 15.8, 13.0, 15.6, 1, 0));
        c.add(new Cube("splash_rail", "base", 0.4, 13.0, 0.4, 15.6, 14.4, 1.4, 0, 3));
        c.add(new Cube("utensil_bar", "base", 1.2, 14.0, 1.4, 14.8, 14.5, 2.0, 2, 0));
        // Wooden cutting board + cleaver + copper stockpot + earthenware spice jars
        c.add(new Cube("cut_board", "base", 1.6, 13.0, 5.4, 7.2, 13.5, 12.4, 2, 1));
        c.add(new Cube("cleaver_blade", "base", 2.4, 13.5, 7.2, 5.4, 13.85, 9.6, 2, 2));
        c.add(new Cube("cleaver_grip", "base", 5.4, 13.5, 7.9, 6.8, 14.0, 8.9, 0, 3));
        c.add(new Cube("copper_pot", "base", 9.4, 13.0, 6.2, 14.4, 15.6, 11.4, 1, 2));
        c.add(new Cube("pot_lid", "base", 9.7, 15.6, 6.5, 14.1, 16.0, 11.1, 2, 0));
        c.add(new Cube("pot_ear_l", "base", 8.8, 14.6, 8.2, 9.4, 15.2, 9.4, 3, 1));
        c.add(new Cube("pot_ear_r", "base", 14.4, 14.6, 8.2, 15.0, 15.2, 9.4, 3, 1));
        c.add(new Cube("jar_1", "base", 2.0, 13.0, 2.2, 3.8, 15.0, 4.0, 1, 1));
        c.add(new Cube("jar_2", "base", 4.4, 13.0, 2.2, 6.0, 14.8, 3.8, 3, 3));
        c.add(new Cube("jar_3", "base", 6.6, 13.0, 2.2, 8.2, 15.2, 3.8, 1, 2));
        return c;
    }

    /** 7. Ornate Maritime Captain's Cabinet / Wardrobe (for Captain's Cabins III & IV and Cutter II). */
    private static List<Cube> buildCabinet() {
        var c = new ArrayList<Cube>();
        // Carved feet & stepped base plinth
        c.add(new Cube("foot_fl", "base", 0.8, 0, 12.6, 3.2, 1.2, 15.0, 0, 3));
        c.add(new Cube("foot_fr", "base", 12.8, 0, 12.6, 15.2, 1.2, 15.0, 0, 3));
        c.add(new Cube("foot_bl", "base", 0.8, 0, 1.0, 3.2, 1.2, 3.4, 0, 3));
        c.add(new Cube("foot_br", "base", 12.8, 0, 1.0, 15.2, 1.2, 3.4, 0, 3));
        c.add(new Cube("plinth", "base", 0.6, 1.2, 0.8, 15.4, 2.2, 15.2, 0, 0));
        // Main paneled body with side pilasters & brass corner mounts
        c.add(new Cube("body", "base", 1.0, 2.2, 1.2, 15.0, 13.6, 14.4, 0, 0));
        c.add(new Cube("pilaster_l", "base", 0.8, 2.2, 13.8, 2.2, 13.6, 15.0, 0, 3));
        c.add(new Cube("pilaster_r", "base", 13.8, 2.2, 13.8, 15.2, 13.6, 15.0, 0, 3));
        // Double paneled doors with brass hinges, escutcheon & ring pulls
        c.add(new Cube("door_l", "base", 2.3, 2.8, 14.2, 7.8, 12.8, 14.9, 0, 2));
        c.add(new Cube("door_r", "base", 8.2, 2.8, 14.2, 13.7, 12.8, 14.9, 0, 2));
        c.add(new Cube("hinge_lt", "base", 1.8, 10.8, 14.7, 3.2, 11.7, 15.2, 2, 0));
        c.add(new Cube("hinge_lb", "base", 1.8, 4.0, 14.7, 3.2, 4.9, 15.2, 2, 0));
        c.add(new Cube("hinge_rt", "base", 12.8, 10.8, 14.7, 14.2, 11.7, 15.2, 2, 0));
        c.add(new Cube("hinge_rb", "base", 12.8, 4.0, 14.7, 14.2, 4.9, 15.2, 2, 0));
        c.add(new Cube("pull_l", "base", 6.6, 7.2, 14.9, 7.4, 8.6, 15.5, 2, 0));
        c.add(new Cube("pull_r", "base", 8.6, 7.2, 14.9, 9.4, 8.6, 15.5, 2, 0));
        // Stepped crown cornice & captain's curios on top (rolled charts, brass spyglass, astral flask)
        c.add(new Cube("cornice_lo", "base", 0.4, 13.6, 0.6, 15.6, 14.4, 15.4, 0, 3));
        c.add(new Cube("cornice_brass", "base", 0.6, 14.4, 0.8, 15.4, 14.8, 15.2, 2, 0));
        c.add(new Cube("scroll_1", "base", 1.8, 14.8, 3.0, 4.2, 15.9, 12.4, 2, 3));
        c.add(new Cube("scroll_2", "base", 4.4, 14.8, 4.2, 6.2, 15.7, 11.8, 1, 1));
        c.add(new Cube("spyglass_1", "base", 7.4, 14.8, 6.2, 11.6, 15.7, 7.6, 2, 0));
        c.add(new Cube("spyglass_2", "base", 11.6, 14.9, 6.4, 13.6, 15.6, 7.4, 3, 1));
        c.add(new Cube("astral_flask", "glow", 11.8, 14.8, 10.2, 13.8, 16.0, 12.2, 3, 3));
        return c;
    }

    /** 8. Fishing Rod & Tackle Stand (angled rods with brass reels, line spools & tackle box). */
    private static List<Cube> buildTackleRack() {
        var c = new ArrayList<Cube>();
        // Sturdy dark-wood frame & lower tackle box
        c.add(new Cube("base_tray", "base", 0.6, 0, 1.6, 15.4, 1.4, 14.4, 0, 0));
        c.add(new Cube("upright_l", "base", 0.8, 1.4, 3.2, 2.4, 14.2, 5.2, 0, 0));
        c.add(new Cube("upright_r", "base", 13.6, 1.4, 3.2, 15.2, 14.2, 5.2, 0, 0));
        c.add(new Cube("rail_top", "base", 2.0, 11.8, 3.4, 14.0, 13.2, 5.0, 1, 0));
        c.add(new Cube("rail_mid", "base", 2.0, 6.2, 3.4, 14.0, 7.4, 5.0, 0, 3));
        c.add(new Cube("cap_l", "base", 0.7, 14.2, 3.1, 2.5, 15.0, 5.3, 2, 0));
        c.add(new Cube("cap_r", "base", 13.5, 14.2, 3.1, 15.3, 15.0, 5.3, 2, 0));
        // Latched wooden tackle box resting on base tray
        c.add(new Cube("tackle_box", "base", 1.8, 1.4, 7.2, 9.2, 5.2, 13.2, 0, 2));
        c.add(new Cube("tackle_lid", "base", 1.6, 5.2, 7.0, 9.4, 6.0, 13.4, 1, 0));
        c.add(new Cube("tackle_clasp", "base", 4.8, 4.4, 13.2, 6.2, 5.6, 13.8, 2, 0));
        // Stacked line spools on right of tray
        c.add(new Cube("spool_bot", "base", 10.4, 1.4, 8.2, 14.0, 2.2, 11.8, 0, 3));
        c.add(new Cube("spool_line", "base", 10.9, 2.2, 8.7, 13.5, 4.4, 11.3, 3, 0));
        c.add(new Cube("spool_top", "base", 10.4, 4.4, 8.2, 14.0, 5.2, 11.8, 0, 3));
        // Three upright fishing rods with cork/leather grips, brass reels, eyelets & teal bindings
        double[] rodX = {3.8, 7.6, 11.4};
        for (int i = 0; i < 3; i++) {
            double rx = rodX[i];
            c.add(new Cube("rod_butt_" + i, "base", rx, 1.4, 4.6, rx + 1.1, 4.6, 5.7, 2, 1));
            c.add(new Cube("rod_reel_" + i, "base", rx - 0.3, 4.0, 5.7, rx + 1.4, 5.6, 7.0, 2, 0));
            c.add(new Cube("rod_shaft_" + i, "base", rx + 0.2, 4.6, 4.8, rx + 0.9, 15.8 - i * 0.4, 5.5, 1, 0));
            c.add(new Cube("rod_wrap_" + i, "base", rx + 0.1, 8.6, 4.7, rx + 1.0, 9.8, 5.6, 3, 0));
            c.add(new Cube("rod_ring_" + i, "base", rx + 0.25, 13.6, 5.5, rx + 0.85, 14.2, 6.2, 2, 0));
        }
        return c;
    }

    private static double clamp16(double v) { return Math.max(0.0, Math.min(16.0, v)); }

    private static void writeModel(Path bbDir, String name, List<Cube> cubes, BufferedImage atlas) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(atlas, "PNG", baos);
        String b64 = Base64.getEncoder().encodeToString(baos.toByteArray());

        StringBuilder sb = new StringBuilder();
        sb.append("{\"meta\":{\"format_version\":\"4.10\",\"model_format\":\"free\",\"box_uv\":false},");
        sb.append("\"name\":\"").append(name).append("\",");
        sb.append("\"resolution\":{\"width\":64,\"height\":64},\"elements\":[");

        List<String> baseIds = new ArrayList<>();
        List<String> glowIds = new ArrayList<>();
        for (int i = 0; i < cubes.size(); i++) {
            Cube cu = cubes.get(i);
            String uid = UUID.nameUUIDFromBytes((name + ":" + cu.name).getBytes(StandardCharsets.UTF_8)).toString();
            if ("glow".equals(cu.group)) glowIds.add(uid); else baseIds.add(uid);
            int u0 = cu.tileCol * 16, v0 = cu.tileRow * 16, u1 = u0 + 16, v1 = v0 + 16;
            if (i > 0) sb.append(',');
            sb.append("{\"type\":\"cube\",\"uuid\":\"").append(uid).append("\",\"name\":\"").append(cu.name)
                .append("\",\"box_uv\":false,\"from\":[").append(f(cu.x0)).append(',').append(f(cu.y0)).append(',').append(f(cu.z0))
                .append("],\"to\":[").append(f(cu.x1)).append(',').append(f(cu.y1)).append(',').append(f(cu.z1))
                .append("],\"origin\":[8,8,8],\"faces\":{");
            String[] dirs = {"north", "south", "west", "east", "up", "down"};
            for (int d = 0; d < dirs.length; d++) {
                if (d > 0) sb.append(',');
                sb.append('"').append(dirs[d]).append("\":{\"uv\":[").append(u0).append(',').append(v0).append(',')
                    .append(u1).append(',').append(v1).append("],\"texture\":0}");
            }
            sb.append("}}");
        }
        sb.append("],\"outliner\":[");
        sb.append(groupJson("base", name, baseIds));
        if (!glowIds.isEmpty()) {
            sb.append(',').append(groupJson("glow", name, glowIds));
        }
        String texUid = UUID.nameUUIDFromBytes((name + ":tex").getBytes(StandardCharsets.UTF_8)).toString();
        sb.append("],\"textures\":[{\"id\":\"0\",\"name\":\"").append(name).append(".png\",\"relative_path\":\"textures/")
            .append(name).append(".png\",\"uuid\":\"").append(texUid)
            .append("\",\"mode\":\"bitmap\",\"saved\":true,\"source\":\"data:image/png;base64,").append(b64).append("\"}]}");

        Files.writeString(bbDir.resolve(name + ".bbmodel"), sb.toString(), StandardCharsets.UTF_8);
    }

    private static String groupJson(String gName, String modelName, List<String> ids) {
        String gid = UUID.nameUUIDFromBytes((modelName + ":group:" + gName).getBytes(StandardCharsets.UTF_8)).toString();
        StringBuilder sb = new StringBuilder();
        sb.append("{\"name\":\"").append(gName).append("\",\"uuid\":\"").append(gid)
            .append("\",\"origin\":[8,8,8],\"rotation\":[0,0,0],\"children\":[");
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(ids.get(i)).append('"');
        }
        sb.append("],\"isOpen\":true}");
        return sb.toString();
    }

    private static String f(double v) {
        double r = Math.round(v * 100.0) / 100.0;
        if (Math.abs(r - Math.rint(r)) < 1e-6) return Long.toString(Math.round(r));
        return String.format(Locale.ROOT, "%.2f", r).replaceAll("0+$", "").replaceAll("\\.$", "");
    }
}
