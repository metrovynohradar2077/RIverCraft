package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;

/**
 * Automated geometry audit for all four RiverCraft ship tiers (7.2.8.1).
 * Verifies zero structural overlaps/z-fighting, zero rear cabin dead space,
 * flush hold arches & shelves, ceiling-grounded lanterns, sealed hull bottoms,
 * detailed decorative cargo inside unchanged physical bounds, and station alignment.
 */
public final class ShipGeometryAuditTest {
    private static final double EPS = 1e-5;

    public static void main(String[] args) {
        int totalCheckedPieces = 0;
        for (int tier = 1; tier <= 4; tier++) {
            totalCheckedPieces += auditTier(tier);
        }
        System.out.println("ShipGeometryAuditTest: all 4 tiers (" + totalCheckedPieces
            + " structural pieces) passed zero-overlap, zero-gap, cabin-aft, hold-flush, and collision-alignment checks");
    }

    private static int auditTier(int tier) {
        var plan = ShipDeck.plan(tier);
        double deck = ShipDeck.floor(tier);
        double l = plan.halfLength();

        // 1. Pairwise overlap check across all structural pieces in plan.structure()
        //    (these are rendered directly in ShipRenderer.build — any volumetric overlap causes z-fighting!).
        List<ShipDeck.Piece> pieces = plan.structure();
        List<String> overlaps = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            var a = pieces.get(i).bounds();
            for (int j = i + 1; j < pieces.size(); j++) {
                var b = pieces.get(j).bounds();
                double ox = Math.min(a.maxX, b.maxX) - Math.max(a.minX, b.minX);
                double oy = Math.min(a.maxY, b.maxY) - Math.max(a.minY, b.minY);
                double oz = Math.min(a.maxZ, b.maxZ) - Math.max(a.minZ, b.minZ);
                if (ox > EPS && oy > EPS && oz > EPS) {
                    overlaps.add("T" + tier + " #" + i + " " + fmt(a) + " <-> #" + j + " " + fmt(b)
                        + " overlap=(" + r3(ox) + "," + r3(oy) + "," + r3(oz) + ")");
                }
            }
        }
        check(overlaps.isEmpty(), "Structural z-fighting overlaps on tier " + tier + ":\n  " + String.join("\n  ", overlaps));

        // 2. Tiers 1-2: hull courses flush with floor and keel (zero overlap & zero gap).
        if (tier < 3) {
            for (var fp : plan.footprint()) {
                var courses = plan.hullCourses(fp);
                check(courses.size() == 2, "T" + tier + " missing hull courses");
                check(Math.abs(courses.get(0).maxY - fp.minY) < EPS,
                    "T" + tier + " mid hull course not flush with floor: " + courses.get(0).maxY + " vs " + fp.minY);
                check(Math.abs(courses.get(1).maxY - courses.get(0).minY) < EPS,
                    "T" + tier + " keel course not flush with mid hull: " + courses.get(1).maxY + " vs " + courses.get(0).minY);
            }
        }

        // 3. Tiers 3-4: cabin aft bulkhead flush against stern transom (no dead space behind cabin),
        //    roof flush to stern (-l), sealed hull bottom, flush arches, flush shelves, grounded lanterns.
        if (tier >= 3) {
            var aftWall = plan.cabinShell().get(0);
            check(Math.abs(aftWall.minZ - (-l + .18)) < EPS,
                "T" + tier + " cabin aft wall leaves gap behind cabin: minZ=" + aftWall.minZ + " expected=" + (-l + .18));
            var roof = plan.cabinShell().get(plan.cabinShell().size() - 1);
            check(Math.abs(roof.minZ - (-l)) < EPS,
                "T" + tier + " cabin roof does not reach stern transom: minZ=" + roof.minZ);
            if (tier == 4) {
                var qd = plan.sternStructure().get(0);
                check(Math.abs(qd.minZ - (-l)) < EPS, "T4 quarterdeck does not reach stern: minZ=" + qd.minZ);
                check(qd.minY > ShipDeck.ROOF && qd.minY <= ShipDeck.ROOF + .01,
                    "T4 quarterdeck floats too far above cabin roof: minY=" + qd.minY);
            }

            // Sealed lower hull: every hull section has bottomHull spanning [-innerHullX, +innerHullX] at HULL_BOTTOM..HOLD_FLOOR-.14.
            double[] sz = ShipDeck.hullStationsZ(tier);
            double[] beams = ShipDeck.hullBeams(tier);
            for (int i = 0; i < beams.length; i++) {
                double zMid = (sz[i] + sz[i + 1]) * .5;
                double expectedIn = beams[i] - .18;
                boolean foundBottom = pieces.stream().map(ShipDeck.Piece::bounds).anyMatch(b ->
                    Math.abs(b.minY - ShipDeck.HULL_BOTTOM) < EPS
                        && Math.abs(b.maxY - (ShipDeck.HOLD_FLOOR - .14)) < EPS
                        && Math.abs(b.maxX - expectedIn) < EPS
                        && Math.abs(b.minX + expectedIn) < EPS
                        && zMid > b.minZ && zMid < b.maxZ);
                check(foundBottom, "T" + tier + " section " + i + " missing flush sealed bottomHull");
            }

            // Hold arches flush against innerHullX on both sides.
            var interior = plan.interior();
            for (var cp : interior.collisionParts()) {
                if ("hold_arch_beam".equals(cp.name())) {
                    double z = cp.bounds().getCenter().z;
                    double expectedIn = ShipDeck.innerHullX(tier, z);
                    check(Math.abs(cp.bounds().maxX - expectedIn) < EPS && Math.abs(cp.bounds().minX + expectedIn) < EPS,
                        "T" + tier + " hold arch at z=" + z + " leaves wall gap: maxX=" + cp.bounds().maxX + " innerHullX=" + expectedIn);
                    check(Math.abs(cp.bounds().maxY - ShipDeck.HOLD_CEILING) < EPS,
                        "T" + tier + " hold arch beam does not meet ceiling");
                }
            }

            // Hold shelves flush against innerHullX.
            for (var shelf : interior.shelves()) {
                double z = shelf.getCenter().z;
                double expectedIn = ShipDeck.innerHullX(tier, z);
                boolean flush = shelf.getCenter().x > 0
                    ? Math.abs(shelf.maxX - expectedIn) < EPS
                    : Math.abs(shelf.minX + expectedIn) < EPS;
                check(flush, "T" + tier + " floating hold shelf " + fmt(shelf) + " expected wall ±" + expectedIn);
            }

            // Hold lanterns grounded to HOLD_CEILING via ceiling hanger rod in interior.trim().
            for (var lamp : interior.lanterns()) {
                var c = lamp.getCenter();
                boolean hasMount = interior.trim().stream().map(ShipDeck.Piece::bounds).anyMatch(b ->
                    Math.abs(b.maxY - ShipDeck.HOLD_CEILING) < EPS
                        && c.x >= b.minX - .05 && c.x <= b.maxX + .05
                        && c.z >= b.minZ - .05 && c.z <= b.maxZ + .05);
                check(hasMount, "T" + tier + " floating hold lantern with no ceiling mount at " + fmt(lamp));
            }
            auditCargo(tier, interior);
        }

        // 4. All interactive furniture stations fit strictly inside inner hull walls and sit flush on their deck.
        for (var station : ShipDeck.Station.values()) {
            if (!station.available(plan, tier) || station.seat() >= 0 || station.boardingSide() != 0
                || station == ShipDeck.Station.HATCH || station == ShipDeck.Station.CROWS_NEST) continue;
            var f = plan.furniture(station);
            double expectedFloor = (tier >= 3 && f.minY < deck - .5) ? ShipDeck.HOLD_FLOOR : deck;
            check(Math.abs(f.minY - expectedFloor) < EPS,
                "T" + tier + " station " + station + " not grounded on floor: minY=" + f.minY + " expected=" + expectedFloor);
            for (double zProbe : new double[]{f.minZ + .02, f.maxZ - .02}) {
                double inX = ShipDeck.innerHullX(tier, zProbe);
                check(f.minX >= -inX - .015 && f.maxX <= inX + .015,
                    "T" + tier + " station " + station + " protrudes through hull wall at z=" + r3(zProbe)
                        + " x=[" + r3(f.minX) + "," + r3(f.maxX) + "] innerHull=±" + r3(inX));
            }
        }

        // 5. Physical collision alignment & Blockbench model/fixture audit (7.3.1).
        check(ShipFurnitureGeometry.Model.values().length == 20, "Expected 20 Blockbench models");
        if (tier >= 3) {
            for (var fix : plan.interior().fixtures()) {
                var b = fix.bounds();
                check(Math.abs(b.minY - ShipDeck.HOLD_FLOOR) < EPS,
                    "T" + tier + " hold fixture " + fix.model() + " not grounded: minY=" + b.minY);
                for (double zProbe : new double[]{b.minZ + .02, b.maxZ - .02}) {
                    double inX = ShipDeck.innerHullX(tier, zProbe);
                    check(b.minX >= -inX - .02 && b.maxX <= inX + .02,
                        "T" + tier + " hold fixture " + fix.model() + " exceeds hull wall at z=" + r3(zProbe));
                }
                check(b.minX > .65 || b.maxX < -.65,
                    "T" + tier + " hold fixture " + fix.model() + " intrudes into central aisle: " + fmt(b));
            }
        }
        check(!plan.collisionParts().isEmpty(), "T" + tier + " has no collisionParts");
        for (var cp : plan.collisionParts()) {
            var b = cp.bounds();
            check(b.getXsize() > 0 && b.getYsize() > 0 && b.getZsize() > 0, "T" + tier + " degenerate collision part " + cp);
        }

        // 6. Strict deck-chair alignment & zero-overlap audit across all 4 tiers (7.4.6).
        auditDeckChairs(tier, plan, deck);

        // 7. Strict coplanar z-fighting audit across hold solid+trim and all 20 furniture Blockbench meshes (7.4.7).
        if (tier >= 3) auditHoldCoplanarZFight(tier, plan);
        if (tier == 1) auditFurnitureModelZFight();

        return pieces.size();
    }

    private static void auditHoldCoplanarZFight(int tier, ShipDeck.Plan plan) {
        var boxes = new ArrayList<AABB>();
        for (var p : plan.structure()) boxes.add(p.bounds());
        for (var p : plan.interior().trim()) boxes.add(p.bounds());
        for (int i = 0; i < boxes.size(); i++) {
            var a = boxes.get(i);
            for (int j = i + 1; j < boxes.size(); j++) {
                var b = boxes.get(j);
                double ox = Math.min(a.maxX, b.maxX) - Math.max(a.minX, b.minX);
                double oy = Math.min(a.maxY, b.maxY) - Math.max(a.minY, b.minY);
                double oz = Math.min(a.maxZ, b.maxZ) - Math.max(a.minZ, b.minZ);
                boolean bad = (oy > 1e-3 && oz > 1e-3 && (Math.abs(a.minX - b.minX) < 2e-4 || Math.abs(a.maxX - b.maxX) < 2e-4))
                    || (ox > 1e-3 && oz > 1e-3 && (Math.abs(a.minY - b.minY) < 2e-4 || Math.abs(a.maxY - b.maxY) < 2e-4))
                    || (ox > 1e-3 && oy > 1e-3 && (Math.abs(a.minZ - b.minZ) < 2e-4 || Math.abs(a.maxZ - b.maxZ) < 2e-4));
                check(!bad, "T" + tier + " coplanar z-fighting between " + fmt(a) + " and " + fmt(b));
            }
        }
    }

    private static void auditFurnitureModelZFight() {
        for (var model : ShipFurnitureGeometry.Model.values()) {
            var cubes = model.mesh.cubes();
            for (int i = 0; i < cubes.size(); i++) {
                var a = cubes.get(i);
                var af = a.from(); var at = a.to();
                for (int j = i + 1; j < cubes.size(); j++) {
                    var b = cubes.get(j);
                    var bf = b.from(); var bt = b.to();
                    double ox = Math.min(at[0], bt[0]) - Math.max(af[0], bf[0]);
                    double oy = Math.min(at[1], bt[1]) - Math.max(af[1], bf[1]);
                    double oz = Math.min(at[2], bt[2]) - Math.max(af[2], bf[2]);
                    for (var fa : a.faces()) {
                        var dir = fa.direction();
                        boolean bHas = b.faces().stream().anyMatch(fb -> fb.direction() == dir);
                        if (!bHas) continue;
                        boolean coplanar = switch (dir) {
                            case WEST -> oy > 0.005 && oz > 0.005 && Math.abs(af[0] - bf[0]) < 0.008;
                            case EAST -> oy > 0.005 && oz > 0.005 && Math.abs(at[0] - bt[0]) < 0.008;
                            case DOWN -> ox > 0.005 && oz > 0.005 && Math.abs(af[1] - bf[1]) < 0.008;
                            case UP -> ox > 0.005 && oz > 0.005 && Math.abs(at[1] - bt[1]) < 0.008;
                            case NORTH -> ox > 0.005 && oy > 0.005 && Math.abs(af[2] - bf[2]) < 0.008;
                            case SOUTH -> ox > 0.005 && oy > 0.005 && Math.abs(at[2] - bt[2]) < 0.008;
                        };
                        check(!coplanar, "Furniture model " + model.file + " z-fighting on " + dir + " between cube#" + i + " and cube#" + j);
                    }
                }
            }
        }
    }

    private static void auditDeckChairs(int tier, ShipDeck.Plan plan, double deck) {
        var seats = plan.seats();
        var obstacles = new ArrayList<java.util.Map.Entry<String, AABB>>();
        for (var station : ShipDeck.Station.values()) {
            if (!station.available(plan, tier) || station.seat() >= 0 || station.boardingSide() != 0
                || station == ShipDeck.Station.HATCH || station == ShipDeck.Station.CROWS_NEST) continue;
            var f = plan.furniture(station);
            if (f.minY >= deck - .1) obstacles.add(java.util.Map.entry(station.name(), f));
        }
        if (tier >= 2) {
            double lz = tier >= 3 ? 3.15 : 3.48;
            double lx = tier == 2 ? 1.42 : (plan.halfWidth() - .4);
            for (int side : new int[]{-1, 1}) {
                obstacles.add(java.util.Map.entry("DECK_LANTERN_" + side,
                    new AABB(side * lx - .14, deck, lz - .14, side * lx + .14, deck + 1.17, lz + .14)));
            }
        }
        if (tier >= 3) {
            for (double cz : ShipDeck.cannonZ(tier)) {
                double ix = ShipDeck.innerHullX(tier, cz);
                for (int side : new int[]{-1, 1}) {
                    double cx = side * (ix - .46);
                    obstacles.add(java.util.Map.entry("CANNON_" + side + "_" + cz,
                        new AABB(cx - .36, deck, cz - .365, cx + .36, deck + .67, cz + .365)));
                }
            }
            for (var wall : plan.cabinShell()) {
                if (wall.minY < deck + 1.0) obstacles.add(java.util.Map.entry("CABIN_WALL", wall));
            }
            if (tier == 4) {
                for (var st : plan.sternStructure()) {
                    if (st.minY < deck + 1.0) obstacles.add(java.util.Map.entry("STERN_STAIRS", st));
                }
            }
        }
        for (int i = 1; i < seats.size(); i++) {
            var s = seats.get(i);
            var visual = new AABB(s.x - .30, deck, s.z - .30, s.x + .30, s.y + .38, s.z + .30);
            double ix0 = ShipDeck.innerHullX(tier, visual.minZ), ix1 = ShipDeck.innerHullX(tier, visual.maxZ);
            check(Math.abs(ix0 - ix1) < EPS,
                "T" + tier + " chair #" + i + " crosses a hull step at z=[" + r3(visual.minZ) + ".." + r3(visual.maxZ) + "]");
            check(visual.maxZ <= -.60 + EPS || visual.minZ >= .60 - EPS,
                "T" + tier + " chair #" + i + " overhangs amidships boarding gap: z=[" + r3(visual.minZ) + ".." + r3(visual.maxZ) + "]");
            double wallGap = Math.min(ix0, ix1) - (Math.abs(s.x) + .30);
            check(wallGap >= .02 && wallGap <= .14,
                "T" + tier + " chair #" + i + " misaligned from bulwark: wallGap=" + r3(wallGap) + " at " + s);
            for (int j = i + 1; j < seats.size(); j++) {
                var o = seats.get(j);
                var other = new AABB(o.x - .30, deck, o.z - .30, o.x + .30, o.y + .38, o.z + .30);
                check(!visual.intersects(other), "T" + tier + " chair #" + i + " overlaps chair #" + j);
            }
            for (var obs : obstacles) {
                check(!visual.intersects(obs.getValue()),
                    "T" + tier + " chair #" + i + " " + fmt(visual) + " overlaps " + obs.getKey() + " " + fmt(obs.getValue()));
            }
        }
    }

    private static void auditCargo(int tier, ShipHold.Layout interior) {
        int crates = 0, casks = 0, sacks = 0;
        for (var cp : interior.collisionParts()) {
            boolean crate = "cargo_crate".equals(cp.name());
            boolean cask = "cargo_cask".equals(cp.name());
            boolean sack = "cargo_sack".equals(cp.name());
            if (!crate && !cask && !sack) continue;
            if (crate) crates++;
            if (cask) casks++;
            if (sack) sacks++;
            var b = cp.bounds();
            double expectedX = crate ? .52 : cask ? .54 : .36;
            double expectedZ = crate ? .56 : cask ? .50 : .51;
            double expectedY = crate ? (b.getYsize() > .60 ? .77 : .46) : cask ? .62 : .31;
            check(close(b.getXsize(), expectedX) && close(b.getZsize(), expectedZ) && close(b.getYsize(), expectedY),
                "T" + tier + " changed physical cargo bounds: " + cp);
            check(b.minX > .75 || b.maxX < -.75, "T" + tier + " cargo blocks the central aisle: " + fmt(b));

            int visuals = 0;
            for (var piece : java.util.stream.Stream.concat(interior.solid().stream(), interior.trim().stream()).toList()) {
                var v = piece.bounds();
                boolean inside = v.minX >= b.minX - .006 && v.maxX <= b.maxX + .006
                    && v.minY >= b.minY - EPS && v.maxY <= b.maxY + EPS
                    && v.minZ >= b.minZ - .006 && v.maxZ <= b.maxZ + .006;
                if (inside) visuals++;
            }
            check(visuals >= (sack ? 5 : 20), "T" + tier + " cargo lost detailed boards/staves: " + cp.name()
                + " visual pieces=" + visuals);
        }
        check(crates == 2 && casks == (tier == 4 ? 3 : 2) && sacks == 1,
            "T" + tier + " decorative cargo count changed: crates=" + crates + " casks=" + casks + " sacks=" + sacks);
    }

    private static boolean close(double a, double b) { return Math.abs(a - b) < EPS; }

    private static String fmt(AABB b) {
        return "[" + r3(b.minX) + ".." + r3(b.maxX) + ", " + r3(b.minY) + ".." + r3(b.maxY)
            + ", " + r3(b.minZ) + ".." + r3(b.maxZ) + "]";
    }
    private static String r3(double v) { return String.format(java.util.Locale.ROOT, "%.3f", v); }
    private static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }
}
