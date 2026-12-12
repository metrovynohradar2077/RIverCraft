package com.rivercraft.fishing;

public final class Dbg {
    public static void main(String[] a) {
        var l = OceanLayout.forSeed(Long.parseLong(a[0]));
        int x = Integer.parseInt(a[1]), z = Integer.parseInt(a[2]);
        int ci = OceanLayout.cellIndex(x), cj = OceanLayout.cellIndex(z);
        System.out.println("surfaceY=" + l.surfaceY(x, z) + " open=" + l.openDepth(x, z) + " trench=" + l.trenchExtra(x, z) + " cell " + ci + "," + cj + " kind " + l.kindOf(ci, cj));
        for (var is : l.islandsInCells(ci - 1, ci + 1, cj - 1, cj + 1))
            System.out.printf("%s c=(%.0f,%.0f) r0=%.0f ext=%.0f shelf=%.0f field=%.1f dist=%.0f reef=%b%n", is.kind, is.cx, is.cz, is.r0, is.ext, is.shelf, is.field(x, z), Math.hypot(x - is.cx, z - is.cz), is.reef);
    }
}
