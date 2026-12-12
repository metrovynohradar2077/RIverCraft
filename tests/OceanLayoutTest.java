package com.rivercraft.fishing;

import java.util.*;
import java.util.stream.IntStream;

/**
 * Automatic checks of the Forgotten Ocean layout on six seeds.
 * Ship dimensions come from ShipDeck, so the test must be compiled together with the project
 * sources and the Minecraft jar (see tests/README.md).
 */
public final class OceanLayoutTest {
    static final int STEP = 4, REGION = 2700;        // sampling grid and half-size of the examined square
    static final int N = 2 * REGION / STEP;
    static final int NAV_DEPTH = 5;                  // blocks of water required on routes (draft is below 2)
    static int failures = 0;

    static void check(boolean ok, String message) {
        if (!ok) { failures++; System.out.println("  FAIL: " + message); }
    }

    public static void main(String[] args) {
        var ship = ShipDeck.plan(4);   // Midnight Corsair, the largest ship
        double halfLength = ship.halfLength(), halfWidth = ship.halfWidth();
        double turnRadius = Math.hypot(halfLength, halfWidth);    // swept circle of the hull
        double clearance = Math.ceil(turnRadius + 3);             // + 3 block safety margin
        System.out.printf("Largest ship: %.0fx%.0f blocks, turning circle radius %.1f, route clearance %.0f%n",
            halfWidth * 2, halfLength * 2, turnRadius, clearance);

        long[] seeds = {1L, 42L, 20260808L, -7777777L, 0xCAFEBABEL, 987654321012345L};
        double landSum = 0;
        for (long seed : seeds) landSum += run(seed, clearance);
        double meanLand = landSum / seeds.length;
        System.out.printf("%nAverage land share over %d seeds: %.2f%%%n", seeds.length, meanLand * 100);
        check(meanLand >= .127 && meanLand <= .15, "mean land share outside 12.7-15%");
        determinism();
        System.out.println(failures == 0 ? "\nOceanLayoutTest OK" : "\nOceanLayoutTest FAILED: " + failures);
        if (failures > 0) System.exit(1);
    }

    static double run(long seed, double clearance) {
        var layout = OceanLayout.forSeed(seed);
        System.out.println("\n=== seed " + seed + " ===");
        long t0 = System.nanoTime();
        short[] sy = new short[N * N];
        byte[] zone = new byte[N * N];
        IntStream.range(0, N).parallel().forEach(j -> {
            for (int i = 0; i < N; i++) {
                int x = i * STEP - REGION, z = j * STEP - REGION;
                sy[j * N + i] = (short) layout.surfaceY(x, z);
                zone[j * N + i] = (byte) layout.zone(x, z);
            }
        });
        long sampling = (System.nanoTime() - t0) / 1_000_000;

        boolean[] land = new boolean[N * N], navigable = new boolean[N * N];
        long landCount = 0;
        for (int k = 0; k < N * N; k++) {
            land[k] = sy[k] > OceanLayout.WATER_TOP;
            if (land[k]) landCount++;
            navigable[k] = !land[k] && OceanLayout.WATER_TOP - sy[k] >= NAV_DEPTH;
        }
        double share = landCount / (double) (N * N);
        System.out.printf("land share %.1f%% (sampled %d columns in %d ms)%n", share * 100, N * N, sampling);
        check(share > .11 && share < .19, "land share outside 11-19%: " + share);

        // --- depth distribution of open water -------------------------------------------------
        float[] distLand = distanceToShore(layout, land);
        List<Integer> open = new ArrayList<>();
        int shallowOnRoutes = 0, trench = 0;
        for (int k = 0; k < N * N; k++) {
            int depth = OceanLayout.WATER_TOP - sy[k];
            if (land[k]) continue;
            if (distLand[k] * STEP > OceanLayout.ZONE_RIM + 10) {
                if (layout.trenchExtra(k % N * STEP - REGION, k / N * STEP - REGION) > 0) trench++; else open.add(depth);
                if (depth < NAV_DEPTH + 4) {
                    shallowOnRoutes++;
                    if (shallowOnRoutes <= 3) System.out.println("  shallow column x=" + (k % N * STEP - REGION) + " z=" + (k / N * STEP - REGION) + " depth " + depth);
                }
            }
        }
        Collections.sort(open);
        int[] hist = new int[7];
        for (int d : open) hist[Math.min(6, d / 10)]++;
        System.out.printf("open water depth: min %d  p5 %d  median %d  p95 %d  max %d; abyss columns %d%n",
            open.get(0), open.get((int) (open.size() * .05)), open.get(open.size() / 2),
            open.get((int) (open.size() * .95)), open.get(open.size() - 1), trench);
        System.out.println("  histogram (10-block bins from 0): " + Arrays.toString(hist));
        long outside = open.stream().filter(d -> d < 20 || d > 50).count();
        System.out.printf("open water outside the 20-50 block range: %d of %d columns (%.3f%%, bay mouths next to shore)%n", outside, open.size(), outside * 100.0 / open.size());
        check(outside * 2000L < open.size() && open.get(0) >= 6, "open ocean depth outside 20-50 on more than 0.05% of columns");
        check(shallowOnRoutes == 0, "shallows farther than 55 blocks from any shore: " + shallowOnRoutes);

        // --- islands: connected land components ----------------------------------------------
        int[] label = new int[N * N];
        List<int[]> islands = new ArrayList<>();   // area, minI, maxI, minJ, maxJ
        for (int k = 0; k < N * N; k++) if (land[k] && label[k] == 0) islands.add(flood(land, label, k, islands.size() + 1));
        int bigCount = 0, smallCount = 0, edge = 0;
        double maxDiameter = 0, minBig = 1e9;
        for (int[] island : islands) {
            double dI = (island[2] - island[1] + 1) * STEP, dJ = (island[4] - island[3] + 1) * STEP;
            double diameter = Math.max(dI, dJ), area = island[0] * STEP * STEP;
            boolean touches = island[1] == 0 || island[3] == 0 || island[2] == N - 1 || island[4] == N - 1;
            if (touches) { edge++; continue; }
            if (area > 6000) { bigCount++; maxDiameter = Math.max(maxDiameter, diameter); minBig = Math.min(minBig, diameter); }
            else smallCount++;
        }
        System.out.printf("islands: %d large (diameter %.0f-%.0f), %d small, %d cut by the examined border%n",
            bigCount, minBig, maxDiameter, smallCount, edge);
        check(bigCount >= 20, "too few large islands");
        check(minBig >= 70 && maxDiameter <= 290, "large island diameter outside 70-290");

        // --- navigation -----------------------------------------------------------------------
        int[] clear = {(int) Math.ceil(12.0 / STEP), (int) Math.ceil(clearance / STEP)};
        float[] distBlocked = distance(invert(navigable));
        double[] mainShare = new double[2];
        int[][] components = new int[2][];
        for (int r = 0; r < 2; r++) {
            boolean[] ok = new boolean[N * N];
            long count = 0;
            for (int k = 0; k < N * N; k++) { ok[k] = navigable[k] && distBlocked[k] >= clear[r]; if (ok[k]) count++; }
            int[] comp = new int[N * N];
            int best = 0, bestSize = 0, id = 0;
            for (int k = 0; k < N * N; k++) if (ok[k] && comp[k] == 0) {
                int size = flood(ok, comp, k, ++id)[0];
                if (size > bestSize) { bestSize = size; best = id; }
            }
            for (int k = 0; k < N * N; k++) if (comp[k] != best) comp[k] = 0; else comp[k] = 1;
            mainShare[r] = bestSize / (double) count;
            components[r] = comp;
            System.out.printf("navigable water with clearance %.0f blocks: %d%% of it forms one connected sea%n",
                clear[r] * (double) STEP, Math.round(mainShare[r] * 100));
            check(mainShare[r] > .985, "navigable water fragmented at clearance " + clear[r] * STEP);
        }

        // islands must be approachable by the biggest ship
        int unreachable = 0;
        int[] comp = components[1];
        for (int idx = 0; idx < islands.size(); idx++) {
            int[] is = islands.get(idx);
            if (is[0] * STEP * STEP < 6000 || is[1] == 0 || is[3] == 0 || is[2] == N - 1 || is[4] == N - 1) continue;
            int pad = 60 / STEP + 6;
            boolean found = false;
            for (int j = Math.max(0, is[3] - pad); j <= Math.min(N - 1, is[4] + pad) && !found; j++)
                for (int i = Math.max(0, is[1] - pad); i <= Math.min(N - 1, is[2] + pad) && !found; i++) {
                    int k = j * N + i;
                    if (comp[k] == 1 && distLand[k] * STEP <= 60 && label[nearestLand(label, i, j, 20)] == idx + 1) found = true;
                }
            if (!found) unreachable++;
        }
        System.out.println("large islands the biggest ship cannot approach within 60 blocks: " + unreachable);
        check(unreachable == 0, "unreachable islands: " + unreachable);

        // --- strait width between neighbouring large islands ----------------------------------
        double[] gap = straitWidths(layout);
        System.out.printf("coast-to-coast gap between neighbouring large islands: min %.0f, mean %.0f, max %.0f blocks%n",
            gap[0], gap[1], gap[2]);
        check(gap[0] >= 2 * OceanLayout.MARGIN - 3, "strait narrower than " + (2 * OceanLayout.MARGIN));

        // --- bays for future ports ------------------------------------------------------------
        int bays = 0, goodBays = 0;
        for (var is : layout.islandsInCells(-7, 7, -7, 7)) {
            if (!is.hasBay()) continue;
            bays++;
            boolean good = freeDisk(sy, is.bx, is.bz, 34, NAV_DEPTH) && inMain(components[0], is.bx, is.bz)
                && freeSquare(layout, is.bx, is.bz, NAV_DEPTH);
            if (is.kind == OceanLayout.Kind.START) check(good, "start bay lacks a 48x48 free harbour");
            if (good) goodBays++;
        }
        System.out.printf("bays: %d, with a free 68-block disc (48x48 square) of depth>=%d connected to the sea: %d%n",
            bays, NAV_DEPTH, goodBays);
        check(bays > 0 && goodBays == bays, "bay without port-sized harbour");

        // --- start island ---------------------------------------------------------------------
        int lx = OceanLayout.START_LANDING[0], lz = OceanLayout.START_LANDING[1];
        int landing = layout.surfaceY(lx, lz);
        System.out.printf("start landing (%d, %d): surface y=%d zone=%d%n", lx, lz, landing, layout.zone(lx, lz));
        check(landing >= 63 && landing <= 66, "landing is not a beach");
        check(layout.zone(lx, lz) == OceanLayout.LIGHTHOUSE, "start zone is not the forest zone");
        int startLand = 0;
        for (int x = -140; x <= 140; x += 2) for (int z = -140; z <= 140; z += 2)
            if (layout.surfaceY(x, z) > OceanLayout.WATER_TOP + 1 && layout.zone(x, z) == OceanLayout.LIGHTHOUSE) startLand += 4;
        System.out.println("start island dry land (forest zone): " + startLand + " blocks");
        check(startLand > 12000, "start island too small");
        // a first ship needs wide deep water close to the landing
        boolean harbour = false;
        for (int x = lx - 90; x <= lx + 90 && !harbour; x += 3) for (int z = lz - 40; z <= lz + 120 && !harbour; z += 3)
            if (Math.hypot(x - lx, z - lz) < 90 && freeDisk(sy, x, z, clearance, NAV_DEPTH, layout)) harbour = true;
        check(harbour, "no room for the biggest ship within 90 blocks of the landing");
        double walk = 1e9;
        for (int x = lx - 80; x <= lx + 80; x += 2) for (int z = lz - 10; z <= lz + 110; z += 2)
            if (layout.surfaceY(x, z) < OceanLayout.WATER_TOP - 5 && layout.surfaceY(x, z) > OceanLayout.WATER_TOP - 30)
                walk = Math.min(walk, Math.hypot(x - lx, z - lz));
        System.out.printf("deep (>=5) water from the landing: %.0f blocks%n", walk);
        check(walk < 70, "deep water too far from landing");

        // --- coast steepness and approach -----------------------------------------------------
        int steep = 0, wet = 0;
        for (int j = 1; j < N - 1; j++) for (int i = 1; i < N - 1; i++) {
            int k = j * N + i;
            if (land[k] || distLand[k] * STEP < 22) continue;
            if (spike(sy, k, k + 1) || spike(sy, k, k + N)) { steep++; if (steep <= 3) System.out.println("  spike at x=" + (i * STEP - REGION) + " z=" + (j * STEP - REGION)); }
            wet++;
        }
        System.out.println("underwater spikes (step >6 blocks reaching within 9 of the surface) away from shores: " + steep + " of " + wet);
        check(steep * 5000L < wet, "underwater spikes away from shores: " + steep);

        var relief = OceanTerrainDiagnostics.measure(layout, sy, distLand);
        System.out.println(relief);
        check(relief.coastError() >= 4.05, "coastlines too close to regular ellipses");
        check(relief.peakRange() >= 45 && relief.highestY() >= 105, "too little variety in island elevations");
        check(relief.steepShore() <= .08, "too many steep nearshore steps");
        return share;
    }

    static boolean spike(short[] sy, int a, int b) {
        int da = OceanLayout.WATER_TOP - sy[a], db = OceanLayout.WATER_TOP - sy[b];
        return Math.abs(da - db) > 6 && Math.min(da, db) < 9;
    }
    static boolean freeDisk(short[] sy, double cx, double cz, double radius, int depth) {
        for (double a = 0; a < Math.PI * 2; a += .2) for (double r = 0; r <= radius; r += 4) {
            int x = (int) Math.round(cx + Math.cos(a) * r), z = (int) Math.round(cz + Math.sin(a) * r);
            int i = (x + REGION) / STEP, j = (z + REGION) / STEP;
            if (i < 0 || j < 0 || i >= N || j >= N) return false;
            if (OceanLayout.WATER_TOP - sy[j * N + i] < depth) return false;
        }
        return true;
    }
    static boolean freeSquare(OceanLayout layout, double cx, double cz, int depth) {
        int x = (int) Math.round(cx) - 24, z = (int) Math.round(cz) - 24;
        for (int dx = 0; dx < 48; dx++) for (int dz = 0; dz < 48; dz++) {
            if (OceanLayout.WATER_TOP - layout.surfaceY(x + dx, z + dz) < depth) return false;
        }
        return true;
    }
    static boolean freeDisk(short[] sy, double cx, double cz, double radius, int depth, OceanLayout layout) {
        for (double a = 0; a < Math.PI * 2; a += .25) for (double r = 0; r <= radius; r += 3) {
            if (OceanLayout.WATER_TOP - layout.surfaceY((int) Math.round(cx + Math.cos(a) * r),
                (int) Math.round(cz + Math.sin(a) * r)) < depth) return false;
        }
        return true;
    }
    static boolean inMain(int[] comp, double x, double z) {
        int i = (int) ((x + REGION) / STEP), j = (int) ((z + REGION) / STEP);
        for (int dj = -3; dj <= 3; dj++) for (int di = -3; di <= 3; di++) {
            int a = i + di, b = j + dj;
            if (a >= 0 && b >= 0 && a < N && b < N && comp[b * N + a] == 1) return true;
        }
        return false;
    }
    static int nearestLand(int[] label, int i, int j, int radius) {
        int best = 0; double bestD = 1e9;
        for (int dj = -radius; dj <= radius; dj++) for (int di = -radius; di <= radius; di++) {
            int a = i + di, b = j + dj;
            if (a < 0 || b < 0 || a >= N || b >= N || label[b * N + a] == 0) continue;
            double d = di * di + dj * dj;
            if (d < bestD) { bestD = d; best = b * N + a; }
        }
        return best;
    }

    /** Smallest, mean and largest coast distance between large islands of neighbouring cells. */
    static double[] straitWidths(OceanLayout layout) {
        var all = layout.islandsInCells(-6, 6, -6, 6);
        List<OceanLayout.Island> big = new ArrayList<>();
        for (var is : all) if (is.r0 >= 34 && is.kind != OceanLayout.Kind.ARCHIPELAGO) big.add(is);
        double min = 1e9, max = 0, sum = 0; int pairs = 0;
        var coastlines = big.stream().map(OceanLayoutTest::coast).toList();
        for (int a = 0; a < big.size(); a++) for (int b = a + 1; b < big.size(); b++) {
            var p = big.get(a); var q = big.get(b);
            if (Math.hypot(p.cx - q.cx, p.cz - q.cz) > 640) continue;
            double gap = 1e9;
            for (var pt : coastlines.get(a)) for (var qt : coastlines.get(b))
                gap = Math.min(gap, Math.hypot(pt[0] - qt[0], pt[1] - qt[1]));
            min = Math.min(min, gap); max = Math.max(max, gap); sum += gap; pairs++;
        }
        return new double[] {min, sum / pairs, max};
    }
    static List<double[]> coast(OceanLayout.Island is) {
        List<double[]> pts = new ArrayList<>();
        for (int k = 0; k < 90; k++) {
            double a = k * Math.PI * 2 / 90;
            // walk outward until the coast field becomes negative
            double dx = Math.cos(a), dz = Math.sin(a);
            double r = is.ext + 4;
            while (r > 0 && is.field(is.cx + dx * r, is.cz + dz * r) <= 0) r -= 2;
            pts.add(new double[] {is.cx + dx * (r + 1), is.cz + dz * (r + 1)});
        }
        return pts;
    }

    static void determinism() {
        System.out.println("\n=== determinism ===");
        var a = OceanLayout.forSeed(777);
        int[] first = new int[400];
        for (int k = 0; k < 400; k++) first[k] = a.surfaceY(k * 37 - 7000, k * 53 - 9000) * 10 + a.zone(k * 37 - 7000, k * 53 - 9000);
        for (int k = 0; k < 20; k++) OceanLayout.forSeed(1000 + k);   // evicts the cached instance
        var b = OceanLayout.forSeed(777);
        boolean same = true, differsFromOther = false;
        var other = OceanLayout.forSeed(778);
        for (int k = 0; k < 400; k++) {
            int x = k * 37 - 7000, z = k * 53 - 9000;
            if (first[k] != b.surfaceY(x, z) * 10 + b.zone(x, z)) same = false;
            if (other.surfaceY(x, z) != b.surfaceY(x, z)) differsFromOther = true;
        }
        System.out.println("same seed reproduces terrain: " + same + "; other seed differs: " + differsFromOther);
        check(same, "same seed produced different terrain");
        check(differsFromOther, "different seeds produced identical terrain");
        var start1 = OceanLayout.forSeed(5).surfaceY(0, 20) + "," + OceanLayout.forSeed(6).surfaceY(0, 20);
        check(OceanLayout.forSeed(5).surfaceY(0, 20) == OceanLayout.forSeed(6).surfaceY(0, 20), "start island depends on seed " + start1);
        // generation cost of a cold chunk
        long t = System.nanoTime();
        var cold = OceanLayout.forSeed(31337);
        int sink = 0;
        for (int c = 0; c < 64; c++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
            sink += cold.surfaceY(c * 16 + x + 30000, z + 25000);
        double cost = (System.nanoTime() - t) / 64e6;
        System.out.printf("cost: %.2f ms per chunk column set (%d)%n", cost, sink & 1);
        check(cost < 2, "terrain sampling exceeded 2 ms per set of 256 columns");

        long coastStart = System.nanoTime();
        for (int x = -64; x < 64; x++) for (int z = -8; z < 120; z++) {
            sink += cold.surfaceY(x, z) + cold.zone(x, z);
        }
        double coastCost = (System.nanoTime() - coastStart) / 64e6;
        System.out.printf("coastal terrain and biomes: %.2f ms per chunk column set (%d)%n", coastCost, sink & 1);
        check(coastCost < 4, "coastal terrain and biome sampling exceeded 4 ms per set of 256 columns");
    }

    // --- grid helpers -------------------------------------------------------------------------
    static boolean[] invert(boolean[] a) { boolean[] r = new boolean[a.length]; for (int i = 0; i < a.length; i++) r[i] = !a[i]; return r; }

    private static float[] distanceToShore(OceanLayout layout, boolean[] land) {
        // Include shores outside the sampled square when classifying water close to its edge.
        int padding = (OceanLayout.ZONE_RIM + 10) / STEP + 2;
        int width = N + 2 * padding;
        boolean[] extended = new boolean[width * width];
        for (int j = 0; j < width; j++) for (int i = 0; i < width; i++) {
            int x = i - padding, z = j - padding;
            extended[j * width + i] = x >= 0 && x < N && z >= 0 && z < N ? land[z * N + x]
                : layout.surfaceY(x * STEP - REGION, z * STEP - REGION) > OceanLayout.WATER_TOP;
        }
        float[] distances = distance(extended, width), result = new float[N * N];
        for (int j = 0; j < N; j++) System.arraycopy(distances, (j + padding) * width + padding, result, j * N, N);
        return result;
    }

    /** Euclidean-like distance (in cells) from every cell to the nearest true cell. */
    static float[] distance(boolean[] source) { return distance(source, N); }

    private static float[] distance(boolean[] source, int width) {
        float[] d = new float[source.length];
        float big = 1e9f;
        for (int k = 0; k < d.length; k++) d[k] = source[k] ? 0 : big;
        float a = 1f, b = 1.4142f;
        for (int j = 0; j < width; j++) for (int i = 0; i < width; i++) {
            int k = j * width + i; float v = d[k];
            if (i > 0) v = Math.min(v, d[k - 1] + a);
            if (j > 0) { v = Math.min(v, d[k - width] + a);
                if (i > 0) v = Math.min(v, d[k - width - 1] + b);
                if (i < width - 1) v = Math.min(v, d[k - width + 1] + b); }
            d[k] = v;
        }
        for (int j = width - 1; j >= 0; j--) for (int i = width - 1; i >= 0; i--) {
            int k = j * width + i; float v = d[k];
            if (i < width - 1) v = Math.min(v, d[k + 1] + a);
            if (j < width - 1) { v = Math.min(v, d[k + width] + a);
                if (i < width - 1) v = Math.min(v, d[k + width + 1] + b);
                if (i > 0) v = Math.min(v, d[k + width - 1] + b); }
            d[k] = v;
        }
        return d;
    }

    /** Flood fill; returns {size, minI, maxI, minJ, maxJ}. */
    static int[] flood(boolean[] mask, int[] label, int start, int id) {
        int[] info = {0, N, 0, N, 0};
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(start); label[start] = id;
        while (!queue.isEmpty()) {
            int k = queue.poll(), i = k % N, j = k / N;
            info[0]++;
            info[1] = Math.min(info[1], i); info[2] = Math.max(info[2], i);
            info[3] = Math.min(info[3], j); info[4] = Math.max(info[4], j);
            if (i > 0 && mask[k - 1] && label[k - 1] == 0) { label[k - 1] = id; queue.add(k - 1); }
            if (i < N - 1 && mask[k + 1] && label[k + 1] == 0) { label[k + 1] = id; queue.add(k + 1); }
            if (j > 0 && mask[k - N] && label[k - N] == 0) { label[k - N] = id; queue.add(k - N); }
            if (j < N - 1 && mask[k + N] && label[k + N] == 0) { label[k + N] = id; queue.add(k + N); }
        }
        return info;
    }
}

