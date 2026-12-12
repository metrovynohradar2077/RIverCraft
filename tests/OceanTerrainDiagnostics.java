package com.rivercraft.fishing;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import javax.imageio.ImageIO;

/** Offline maps and measurements of the density model, before block decoration. */
public final class OceanTerrainDiagnostics {
    record Relief(double coastError, int peakRange, int highestY, double steepShore) {
        @Override public String toString() {
            return String.format(Locale.ROOT,
                "Relief: coast deviation %.2f blocks; island peak range %d blocks, highest Y %d; nearshore steps >6: %.2f%%",
                coastError, peakRange, highestY, steepShore * 100);
        }
    }

    static Relief measure(OceanLayout layout, short[] heights, float[] shore) {
        int grid = OceanLayoutTest.N, step = OceanLayoutTest.STEP;
        double totalError = 0;
        int coasts = 0, lowestPeak = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
        for (var island : layout.islandsInCells(-7, 7, -7, 7)) {
            if (island.r0 < 34) continue;
            int peak = OceanLayout.WATER_TOP;
            int reach = (int) Math.ceil(island.ext);
            for (int dz = -reach; dz <= reach; dz += step) for (int dx = -reach; dx <= reach; dx += step) {
                int i = ((int) island.cx + dx + OceanLayoutTest.REGION) / step;
                int j = ((int) island.cz + dz + OceanLayoutTest.REGION) / step;
                peak = Math.max(peak, heights[j * grid + i]);
            }
            lowestPeak = Math.min(lowestPeak, peak);
            highest = Math.max(highest, peak);
            if (island.hasBay()) continue;
            // Measure the standard deviation from each island's own ellipse, removing the uniform size offset.
            double sum = 0, sumSquares = 0;
            var points = OceanLayoutTest.coast(island);
            for (double[] point : points) {
                double dx = point[0] - island.cx, dz = point[1] - island.cz;
                double u = dx * island.cos + dz * island.sin;
                double v = -dx * island.sin + dz * island.cos;
                double error = Math.hypot(u / island.ar, v * island.ar) - island.r0;
                sum += error;
                sumSquares += error * error;
            }
            double mean = sum / points.size();
            totalError += Math.sqrt(sumSquares / points.size() - mean * mean);
            coasts++;
        }
        int steep = 0, wet = 0;
        for (int j = 0; j < grid - 1; j++) for (int i = 0; i < grid - 1; i++) {
            int k = j * grid + i;
            if (heights[k] > OceanLayout.WATER_TOP || shore[k] * step > 20) continue;
            for (int stride = 1; stride <= grid; stride += grid - 1) {
                int other = k + stride;
                if (heights[other] > OceanLayout.WATER_TOP) continue;
                wet++;
                if (Math.abs(heights[k] - heights[other]) > 6) steep++;
            }
        }
        return new Relief(totalError / coasts, highest - lowestPeak, highest, steep / (double) wet);
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 3) throw new IllegalArgumentException("Usage: OceanTerrainDiagnostics output-dir version seed...");
        Path output = Files.createDirectories(Path.of(args[0]));
        for (int i = 2; i < args.length; i++) {
            long seed = Long.parseLong(args[i]);
            render(output.resolve("ocean-" + seed + ".png"), args[1], seed);
        }
    }

    private static void render(Path file, String version, long seed) throws IOException {
        int size = 640, scale = 3, gap = 24, padding = 24, title = 69, row = size + 52;
        var image = new BufferedImage(2 * size + gap + 2 * padding, title + 2 * row, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(new Color(18, 23, 32));
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.setColor(new Color(226, 229, 230));
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 21));
            graphics.drawString("Forgotten Ocean  /  " + version + "  /  Seed " + seed, padding, 30);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
            graphics.drawString("X and Z from -960 to +957  |  North up  |  3 blocks per pixel  |  Cross marks the landing",
                padding, 54);
            String[] titles = {"Land elevation", "Land and water", "Water depth", "Biome zones"};
            String[] legends = {
                "Coast (Y63)  /  green slopes  /  warm grey summits (Y110+)",
                "Sand and green: dry land  /  blue: water",
                "Pale turquoise: 0 blocks  /  blue: 30  /  indigo: 65+  /  grey: land",
                "Green: Lighthouse  /  violet: Crystal  /  teal: Sunken  /  navy: Abyss"
            };
            var layout = OceanLayout.forSeed(seed);
            for (int v = 0; v < size; v++) for (int u = 0; u < size; u++) {
                int x = (u - size / 2) * scale, z = (v - size / 2) * scale;
                int y = layout.surfaceY(x, z);
                boolean dry = y > OceanLayout.WATER_TOP;
                double altitude = Math.min(1, (y - 63) / 47.0);
                double depth = Math.max(0, Math.min(1, (OceanLayout.WATER_TOP - y) / 65.0));
                int baseX = padding + u, baseY = title + v + 22;
                image.setRGB(baseX, baseY, dry ? ramp(altitude, 0xdac39a, 0x467061, 0xaaa3a0) : 0x183448);
                image.setRGB(baseX + size + gap, baseY, dry ? (y <= 65 ? 0xd5b787 : 0x527269) : 0x234353);
                image.setRGB(baseX, baseY + row, dry ? 0x59595b : ramp(depth, 0x94dccf, 0x285c81, 0x1b1d4a));
                int zone = layout.zone(x, z);
                int biome = switch (zone) {
                    case OceanLayout.LIGHTHOUSE -> 0x6ca484;
                    case OceanLayout.CRYSTAL -> 0xa980bc;
                    case OceanLayout.ABYSS -> 0x292f69;
                    default -> 0x407884;
                };
                image.setRGB(baseX + size + gap, baseY + row, dry ? biome : blend(biome, 0x101624, .35));
            }
            for (int i = 0; i < titles.length; i++) {
                int left = padding + i % 2 * (size + gap), top = title + i / 2 * row;
                graphics.drawString(titles[i], left, top + 15);
                graphics.drawString(legends[i], left, top + size + 42);
                int x = left + size / 2 + OceanLayout.START_LANDING[0] / scale;
                int y = top + 22 + size / 2 + OceanLayout.START_LANDING[1] / scale;
                graphics.drawLine(x - 4, y, x + 4, y);
                graphics.drawLine(x, y - 4, x, y + 4);
            }
        } finally {
            graphics.dispose();
        }
        ImageIO.write(image, "png", file.toFile());
    }

    private static int ramp(double t, int a, int b, int c) {
        return t < .5 ? blend(a, b, t * 2) : blend(b, c, t * 2 - 1);
    }

    private static int blend(int a, int b, double t) {
        int rgb = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int lo = a >> shift & 255, hi = b >> shift & 255;
            rgb |= (int) Math.round(lo + (hi - lo) * t) << shift;
        }
        return rgb;
    }
}
