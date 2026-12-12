package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deterministic terrain model of the Forgotten Ocean.
 * The class has no Minecraft dependencies, so the same code drives world generation
 * ({@link OceanDensity}) and the automatic generation tests.
 *
 * The world is divided into staggered square cells of {@link #CELL} blocks. Every cell holds at most one
 * "feature" (island, archipelago, trench ...) whose complete extent plus {@link #MARGIN} blocks
 * of clearance stays inside the cell, so the coast-to-coast gap between neighbouring cells is
 * never narrower than 2 x MARGIN. Cell (0, 0) is always the starting island.
 */
final class OceanLayout {
    static final int WATER_TOP = 62;      // highest water block; the surface is at y = 63.0
    static final int CELL = 320, HALF = CELL / 2, MARGIN = 28;
    static final double COAST_NOISE = .20; // coast radius varies by +-20 percent
    static final int ZONE_RIM = 45;

    /** Biome zones, mapped to temperature values of the multi-noise biome source. */
    static final int LIGHTHOUSE = 0, CRYSTAL = 1, OPEN = 2, ABYSS = 3;
    static final double[] ZONE_TEMPERATURE = {-.52, -.15, .15, .52};

    enum Kind { START, FOREST, BAY, ARCHIPELAGO, ROCKY, LONE, ROCKS, TRENCH, OPEN }

    // -------------------------------------------------------------------------------------
    // Noise helpers
    // -------------------------------------------------------------------------------------
    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
    private static long hash(long seed, long a, long b) {
        return mix(seed * 0x9E3779B97F4A7C15L + a * 0xC2B2AE3D27D4EB4FL + mix(b + 0x165667B19E3779F9L));
    }
    private static double lattice(long seed, int x, int z) {
        return (hash(seed, x, z) >>> 11) * 0x1.0p-53 * 2 - 1;
    }
    private static double fade(double t) { return t * t * t * (t * (t * 6 - 15) + 10); }
    static double value(long seed, double x, double z) {
        int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
        double fx = fade(x - xi), fz = fade(z - zi);
        double a = lattice(seed, xi, zi), b = lattice(seed, xi + 1, zi);
        double c = lattice(seed, xi, zi + 1), d = lattice(seed, xi + 1, zi + 1);
        double top = a + (b - a) * fx, bottom = c + (d - c) * fx;
        return top + (bottom - top) * fz;
    }
    static double fbm(long seed, double x, double z, int octaves) {
        double sum = 0, amp = 1, norm = 0;
        for (int i = 0; i < octaves; i++) {
            sum += amp * value(seed + i * 7919L, x, z);
            norm += amp;
            x *= 2.03; z *= 2.03; amp *= .5;
        }
        return sum / norm;
    }
    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    // -------------------------------------------------------------------------------------
    // Islands
    // -------------------------------------------------------------------------------------
    static final class Island {
        final Kind kind;
        final double cx, cz, r0, ar, cos, sin, slope, cap, hill, shelf;
        final long ns;
        final boolean reef, gentle;
        final double bx, bz, rb;   // bay (only for BAY and START)
        final double ext;          // conservative coast radius
        final int zone;

        Island(Kind kind, double cx, double cz, double r0, double ar, double rot, double slope, double cap,
               double hill, double shelf, boolean reef, boolean gentle, long ns,
               double bx, double bz, double rb, int zone) {
            this.kind = kind; this.cx = cx; this.cz = cz; this.r0 = r0; this.ar = ar;
            this.cos = Math.cos(rot); this.sin = Math.sin(rot);
            this.slope = slope; this.cap = cap; this.hill = hill; this.shelf = shelf;
            this.reef = reef; this.gentle = gentle; this.ns = ns;
            this.bx = bx; this.bz = bz; this.rb = rb; this.zone = zone;
            this.ext = r0 * (1 + COAST_NOISE) * ar;
        }
        boolean hasBay() { return rb > 0; }

        /** Signed coast field in blocks: positive on land, negative in water. */
        double field(double x, double z) {
            double dx = x - cx, dz = z - cz;
            double u = dx * cos + dz * sin, v = -dx * sin + dz * cos;
            double d = Math.hypot(u / ar, v * ar);
            double scale = r0 * .39 + 3;
            double broad = value(ns, u / scale, v / scale);
            double coves = value(ns + 19, (u + broad * scale * .6) / (scale * .44), v / (scale * .44));
            double details = value(ns + 37, x / (scale * .22), z / (scale * .22));
            double contour = .66 * broad + .25 * coves + .09 * details;
            // Convert radial distance in ellipse space to blocks, so the shelf ends continuously
            // even on the long axis. The noise stays within the cell's existing coast envelope.
            double f = (r0 * (1 + COAST_NOISE * contour) - d)
                * (d > 0 ? Math.hypot(dx, dz) / d : 1);
            if (!hasBay()) return f;
            double bay = Math.hypot(x - bx, z - bz) - rb * (1 + .065 * value(ns + 91, x / 24, z / 24));
            double join = Math.max(0, 1 - Math.abs(f - bay) / 9);
            // The outer shore and bay bank both recede in the mouth of the harbour.
            double mouth = Math.min(0, Math.max(f, bay));
            return Math.min(f, bay) + mouth - 2.25 * join * join;
        }

        /** Land elevation rises from the same waterline for every island profile. */
        double elevation(double f, double x, double z) {
            if (gentle) {
                double rolling = .5 + .5 * fbm(ns + 1, x / 39, z / 39, 3);
                double upland = smooth((rolling - .28) / .62);
                double rise = 1 + (hill * 3.6 + 2) * upland;
                return Math.min(f, 60) * slope + rise * smooth((f - 5) / 35);
            }
            if (zone == CRYSTAL || kind == Kind.ROCKS) {
                double ridge = 1 - Math.abs(fbm(ns + 2, x / 24, z / 24, 3));
                double aspect = .35 + .65 * smooth(.5 + .65 * value(ns + 11, x / 38, z / 38));
                return cap * smooth(f / (r0 * .7)) * aspect * (.4 + .78 * ridge)
                    + slope * Math.min(f, 17) * smooth(f / 12);
            }
            return Math.min(f * .11, cap) + 3 * smooth((f - 4) / 16) * (.5 + .5 * value(ns + 3, x / 14, z / 14));
        }

        double coastalDepth(double distance, double open, double x, double z) {
            double slopeVariation = value(ns + 17, x / 33, z / 33);
            // Deep sectors need more horizontal room to reach the sea floor at a similar grade.
            double width = Math.max(shelfWidth() * (1 + .19 * slopeVariation), depthScaledWidth(open));
            double t = Math.min(1, distance / width);
            // A sandy ramp transitions to the sea floor without a lip at either end.
            double ramp = t * (.48 + t * (2.04 - 1.52 * t));
            double relief = reef ? 1.8 * value(ns + 41, x / 17, z / 17) : 0;
            return open * ramp + 4 * t * (1 - t) * relief;
        }

        double shelfWidth() {
            return hasBay() ? 24 : Math.max(22, shelf);
        }

        double shelfReach(double open) {
            return Math.max(shelfWidth() * 1.19, depthScaledWidth(open));
        }

        private double depthScaledWidth(double open) {
            return Math.min(48, open * (hasBay() ? .94 : 1.06));
        }
    }

    private static final class Cell {
        final Island[] islands;
        final double tx, tz, tr, tex; // trench, tr == 0 when absent
        Cell(List<Island> list, double tx, double tz, double tr, double tex) {
            this.islands = list.toArray(new Island[0]); this.tx = tx; this.tz = tz; this.tr = tr; this.tex = tex;
        }
    }

    // -------------------------------------------------------------------------------------
    // Layout instances
    // -------------------------------------------------------------------------------------
    private static final Map<Long, OceanLayout> INSTANCES = new ConcurrentHashMap<>();
    static OceanLayout forSeed(long seed) {
        if (INSTANCES.size() > 8) INSTANCES.clear();
        return INSTANCES.computeIfAbsent(seed, OceanLayout::new);
    }

    final long seed;
    private final Map<Long, Cell> cells = new ConcurrentHashMap<>();
    private OceanLayout(long seed) { this.seed = seed; }

    static int cellIndex(double v) { return (int) Math.floor((v + HALF) / CELL); }

    private int columnOffset(int column) {
        // Moving a whole column along its length breaks the rows without narrowing its sea lanes.
        if (column == 0) return 0;
        return Math.floorMod(hash(seed ^ 0x84D25L, column, 0), 145) - 72;
    }


    Cell cell(int i, int j) {
        long key = ((long) i << 32) ^ (j & 0xffffffffL);
        Cell c = cells.get(key);
        if (c == null) {
            if (cells.size() > 4096) cells.clear();
            c = build(i, j);
            cells.put(key, c);
        }
        return c;
    }

    Kind kindOf(int i, int j) {
        if (i == 0 && j == 0) return Kind.START;
        double u = (hash(seed, i, j) >>> 11) * 0x1.0p-53;
        if ((u -= .44) < 0) return Kind.FOREST;
        if ((u -= .16) < 0) return Kind.BAY;
        if ((u -= .17) < 0) return Kind.ARCHIPELAGO;
        if ((u -= .09) < 0) return Kind.ROCKY;
        if ((u -= .03) < 0) return Kind.LONE;
        if ((u -= .03) < 0) return Kind.ROCKS;
        if ((u -= .05) < 0) return Kind.TRENCH;
        return Kind.OPEN;
    }

    private Island place(SplittableRandom r, Kind kind, double ox, double oz, double r0, double ar, double slope,
                         double cap, double hill, double shelf, boolean reef, boolean gentle, int zone, boolean bay) {
        double ext = r0 * (1 + COAST_NOISE) * ar;
        double room = Math.max(0, HALF - MARGIN - ext);
        double cx = ox + (r.nextDouble() * 2 - 1) * room, cz = oz + (r.nextDouble() * 2 - 1) * room;
        double rot = r.nextDouble() * Math.PI * 2;
        double bx = 0, bz = 0, rb = 0;
        if (bay) {
            double a = r.nextDouble() * Math.PI * 2;
            rb = 50 + r.nextDouble() * 6;
            bx = cx + Math.cos(a) * r0 * .78; bz = cz + Math.sin(a) * r0 * .78;
        }
        return new Island(kind, cx, cz, r0, ar, rot, slope, cap, hill, shelf, reef, gentle, r.nextLong(), bx, bz, rb, zone);
    }

    private Cell build(int i, int j) {
        double ox = i * CELL, oz = j * CELL + columnOffset(i);
        List<Island> list = new ArrayList<>();
        double tx = 0, tz = 0, tr = 0, tex = 0;
        if (i == 0 && j == 0) {
            // The start island is identical in every world: forest, beach and a sheltered bay to the south.
            list.add(new Island(Kind.START, 0, 0, 96, 1, 0, .05, 0, 9, 32, false, true, 0x5EEDC0DEL,
                0, 75, 52, LIGHTHOUSE));
            return new Cell(list, 0, 0, 0, 0);
        }
        SplittableRandom r = new SplittableRandom(hash(seed, i, j) ^ 0x51ED270BL);
        switch (kindOf(i, j)) {
            case FOREST -> list.add(place(r, Kind.FOREST, ox, oz, 58 + r.nextDouble() * 30, 1 + r.nextDouble() * .25,
                .04 + r.nextDouble() * .03, 0, 7 + r.nextDouble() * 9, 28 + r.nextDouble() * 14, true, true, LIGHTHOUSE, false));
            case BAY -> list.add(place(r, Kind.BAY, ox, oz, 92 + r.nextDouble() * 18, 1,
                .04 + r.nextDouble() * .02, 0, 3 + r.nextDouble() * 3, 30 + r.nextDouble() * 10, false, true, LIGHTHOUSE, true));
            case ROCKY -> list.add(place(r, Kind.ROCKY, ox, oz, 38 + r.nextDouble() * 32, 1 + r.nextDouble() * .35,
                .45 + r.nextDouble() * .25, 24 + r.nextDouble() * 18, 0, 8 + r.nextDouble() * 6, true, false, CRYSTAL, false));
            case LONE -> list.add(place(r, Kind.LONE, ox, oz, 10 + r.nextDouble() * 18, 1,
                0, 3 + r.nextDouble() * 6, 0, 18 + r.nextDouble() * 8, false, false, OPEN, false));
            case ARCHIPELAGO -> {
                double rc = 105 + r.nextDouble() * 20;
                double room = HALF - MARGIN - rc;
                double cx = ox + (r.nextDouble() * 2 - 1) * room, cz = oz + (r.nextDouble() * 2 - 1) * room;
                int wanted = 5 + r.nextInt(5);
                List<double[]> placed = new ArrayList<>();
                for (int t = 0; t < 80 && placed.size() < wanted; t++) {
                    double r0 = 10 + r.nextDouble() * 20, e = r0 * (1 + COAST_NOISE);
                    double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * Math.max(0, rc - e);
                    double px = cx + Math.cos(a) * d, pz = cz + Math.sin(a) * d;
                    boolean fits = true;
                    for (double[] o : placed) if (Math.hypot(px - o[0], pz - o[1]) < e + o[2] + 56) { fits = false; break; }
                    if (fits) placed.add(new double[] {px, pz, e, r0});
                }
                for (double[] o : placed) {
                    boolean tall = o[3] > 22;
                    list.add(new Island(Kind.ARCHIPELAGO, o[0], o[1], o[3], 1, 0, .1 + r.nextDouble() * .06,
                        4 + r.nextDouble() * 6, tall ? 3 : 0, 16 + r.nextDouble() * 8, true, tall, r.nextLong(),
                        0, 0, 0, CRYSTAL));
                }
            }
            case ROCKS -> {
                int wanted = 2 + r.nextInt(3);
                List<double[]> placed = new ArrayList<>();
                for (int t = 0; t < 40 && placed.size() < wanted; t++) {
                    double r0 = 4 + r.nextDouble() * 5, e = r0 * (1 + COAST_NOISE);
                    double room = HALF - MARGIN - e;
                    double px = ox + (r.nextDouble() * 2 - 1) * room, pz = oz + (r.nextDouble() * 2 - 1) * room;
                    boolean fits = true;
                    for (double[] o : placed) if (Math.hypot(px - o[0], pz - o[1]) < 80) { fits = false; break; }
                    if (fits) placed.add(new double[] {px, pz, r0});
                }
                for (double[] o : placed) list.add(new Island(Kind.ROCKS, o[0], o[1], o[2], 1, 0, 0,
                    2 + r.nextDouble() * 2, 0, 10, false, false, r.nextLong(), 0, 0, 0, OPEN));
            }
            case TRENCH -> {
                tr = 85 + r.nextDouble() * 30;
                double room = HALF - MARGIN - tr;
                tx = ox + (r.nextDouble() * 2 - 1) * room; tz = oz + (r.nextDouble() * 2 - 1) * room;
                tex = 12 + r.nextDouble() * 10;
            }
            default -> { }
        }
        return new Cell(list, tx, tz, tr, tex);
    }

    // -------------------------------------------------------------------------------------
    // Queries
    // -------------------------------------------------------------------------------------
    /** Depth of the open ocean (blocks of water above the seabed), 20-50 outside trenches. */
    double openDepth(double x, double z) {
        double q = Math.max(0, Math.min(1, .5 + .9 * fbm(seed ^ 0xD3E97L, x / 640, z / 640, 2)));
        double depth = 23 + 23 * q + 3 * fbm(seed ^ 0x7E11EFL, x / 68, z / 68, 3);
        return depth + trenchExtra(x, z);
    }

    double trenchExtra(double x, double z) {
        // Trench centres and radii are chosen so their floor fits inside one cell.
        int column = cellIndex(x);
        Cell c = cell(column, cellIndex(z - columnOffset(column)));
        if (c.tr <= 0) return 0;
        double t = 1 - Math.hypot(x - c.tx, z - c.tz) / c.tr;
        return t <= 0 ? 0 : c.tex * smooth(t) * (1 + .25 * value(seed ^ 0xABCDL, x / 30, z / 30));
    }

    /** Top solid block of a column. */
    int surfaceY(int x, int z) {
        double open = openDepth(x, z);
        double best = -open;
        int ci = cellIndex(x), cj = cellIndex(z);
        for (int i = ci - 1; i <= ci + 1; i++) for (int j = cj - 1; j <= cj + 1; j++) {
            for (Island is : cell(i, j).islands) {
                double reach = is.ext + is.shelfReach(open) + 2;
                double dx = x - is.cx, dz = z - is.cz;
                if (dx * dx + dz * dz > reach * reach) continue;
                double f = is.field(x, z);
                double candidate = f > 0 ? 1 + is.elevation(f, x, z) : -is.coastalDepth(-f, open, x, z);
                best = Math.max(best, candidate);
            }
        }
        return WATER_TOP + (int) Math.round(best);
    }

    /** Biome zone of a column. */
    int zone(int x, int z) {
        int ci = cellIndex(x), cj = cellIndex(z);
        double best = -ZONE_RIM;
        int zone = -1;
        for (int i = ci - 1; i <= ci + 1; i++) for (int j = cj - 1; j <= cj + 1; j++) {
            for (Island is : cell(i, j).islands) {
                double dx = x - is.cx, dz = z - is.cz, reach = is.ext + ZONE_RIM + 4;
                if (dx * dx + dz * dz > reach * reach) continue;
                double f = is.field(x, z);
                if (f > best) { best = f; zone = is.zone; }
            }
        }
        if (zone >= 0) return zone;
        return trenchExtra(x, z) > 8 ? ABYSS : OPEN;
    }

    /** All islands of the cells around a block, for the generation tests. */
    List<Island> islandsInCells(int minI, int maxI, int minJ, int maxJ) {
        List<Island> out = new ArrayList<>();
        for (int i = minI; i <= maxI; i++) for (int j = minJ; j <= maxJ; j++) out.addAll(List.of(cell(i, j).islands));
        return out;
    }

    // -------------------------------------------------------------------------------------
    // Start island
    // -------------------------------------------------------------------------------------
    /** Beach column where the portal brings the first visit; north shore of the start bay. */
    static final int[] START_LANDING = findLanding();
    private static int[] findLanding() {
        OceanLayout layout = forSeed(0);
        int z = 75;
        while (z > 0 && layout.surfaceY(0, z) < WATER_TOP + 1) z--;
        return new int[] {0, Math.max(0, z - 7)};
    }
}

