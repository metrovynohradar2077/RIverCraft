package com.rivercraft.fishing;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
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
 * Generates orthographic technical schematics directly from the live ShipDeck/ShipHold geometry
 * for all four ship tiers (RiverCraft 7.2.8.1 — Ship Geometry Overhaul):
 *  - Top view (upper deck), Bottom view (hull underside), Side profile, Front (bow), Back (stern),
 *    and Longitudinal cross-section (ship-1..4.png)
 *  - Dedicated Interior Room views for Tier 3 & Tier 4 (ship-3-interiors.png, ship-4-interiors.png)
 */
public final class ShipGeometrySchematics {
    private static final Color BG = new Color(0x0f1720);
    private static final Color PANEL = new Color(0x162230);
    private static final Color BORDER = new Color(0x2a3e54);
    private static final Color INK = new Color(0xf4ead5);
    private static final Color SUB = new Color(0x96b0be);
    private static final Color WOOD_C = new Color(0x6e4b32);
    private static final Color PLANKS_C = new Color(0x9c7248);
    private static final Color BRONZE_C = new Color(0xcfa152);
    private static final Color FURN_C = new Color(0x4b8f9c);
    private static final Color SEAT_C = new Color(0x52a675);
    private static final Color LAMP_C = new Color(0xf5d469);
    private static final Color WATER_C = new Color(0x3a8eb8);
    private static final Color EDGE = new Color(0x1f140d);

    private static final String[] NAMES = {
        "I — Рыбацкая шлюпка (Skiff)",
        "II — Рыбацкий катер (Cutter)",
        "III — Странник бездны (Abyss Wanderer)",
        "IV — Полуночный корсар (Midnight Corsair)"
    };
    private static final String[] FILES = {"ship-1-skiff", "ship-2-cutter", "ship-3-wanderer", "ship-4-corsair"};

    private record BoxItem(AABB b, Color fill, Color stroke, double depth) {}

    public static void main(String[] args) throws Exception {
        Path outDir = Path.of(args[0]);
        Files.createDirectories(outDir);
        for (int tier = 1; tier <= 4; tier++) {
            drawOverviewSheet(tier, outDir.resolve(FILES[tier - 1] + ".png"));
            if (tier >= 3) {
                drawInteriorsSheet(tier, outDir.resolve(FILES[tier - 1] + "-interiors.png"));
            }
        }
        System.out.println("Generated 6 actual-geometry schematic PNGs in " + outDir);
    }

    private static List<BoxItem> collectGeometry(ShipDeck.Plan plan, boolean includeCourses) {
        var list = new ArrayList<BoxItem>();
        for (var p : plan.structure()) {
            Color c = switch (p.material()) {
                case ShipDeck.PLANKS -> PLANKS_C;
                case ShipDeck.BRONZE -> BRONZE_C;
                default -> WOOD_C;
            };
            list.add(new BoxItem(p.bounds(), c, EDGE, 0));
        }
        if (includeCourses && plan.tier() < 3) {
            for (var fp : plan.footprint()) {
                for (var course : plan.hullCourses(fp)) {
                    list.add(new BoxItem(course, WOOD_C.darker(), EDGE, 0));
                }
            }
        }
        for (var station : ShipDeck.Station.values()) {
            if (!station.available(plan, plan.tier()) || station.boardingSide() != 0 || station == ShipDeck.Station.HATCH) continue;
            var f = plan.furniture(station);
            Color c = station.seat() >= 0 ? SEAT_C : FURN_C;
            list.add(new BoxItem(f, c, EDGE, 0));
        }
        for (var shelf : plan.interior().shelves()) {
            list.add(new BoxItem(shelf, FURN_C.brighter(), EDGE, 0));
        }
        for (var lamp : plan.interior().lanterns()) {
            list.add(new BoxItem(lamp, LAMP_C, EDGE, 0));
        }
        return list;
    }

    private static void drawOverviewSheet(int tier, Path out) throws Exception {
        int W = 1920, H = 1360;
        var img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(BG);
            g.fillRect(0, 0, W, H);

            var plan = ShipDeck.plan(tier);
            double l = plan.halfLength(), w = plan.halfWidth(), deck = ShipDeck.floor(tier);
            double maxY = tier == 1 ? deck + 1.8 : plan.mastTop() + (tier >= 3 ? 2.4 : 1.9);
            double minY = plan.bottom() - .2;

            // Header
            text(g, NAMES[tier - 1] + " — Технические схемы (7.2.8.1)", 44, 52, 30, INK, true);
            text(g, String.format(java.util.Locale.ROOT,
                "Длина: %.1f бл.  ·  Ширина: %.1f бл.  ·  Палуба Y=%.2f  ·  Днище Y=%.2f  ·  Мест: %d  ·  Структурных объёмов: %d",
                l * 2, w * 2, deck, plan.bottom(), plan.seats().size(), plan.structure().size()),
                44, 82, 16, SUB, false);

            var items = collectGeometry(plan, true);
            // Layout: 6 panels
            // Row 1 (Y 106..476): Top View (left 920px) + Bottom View (right 920px)
            // Row 2 (Y 496..900): Side View (left 1260px) + Front View (300px) + Back View (300px)
            // Row 3 (Y 920..1310): Longitudinal Cross-Section (full width 1832px)
            int pTopX = 36, pTopY = 106, pTopW = 910, pTopH = 370;
            int pBotX = 974, pBotY = 106, pBotW = 910, pBotH = 370;
            int pSideX = 36, pSideY = 496, pSideW = 1230, pSideH = 404;
            int pFrX = 1286, pFrY = 496, pFrW = 290, pFrH = 404;
            int pBkX = 1594, pBkY = 496, pBkW = 290, pBkH = 404;
            int pSecX = 36, pSecY = 920, pSecW = 1848, pSecH = 390;

            panel(g, pTopX, pTopY, pTopW, pTopH, "Вид сверху — Главная палуба и надстройки");
            panel(g, pBotX, pBotY, pBotW, pBotH, "Вид снизу — Днище и герметичный корпус");
            panel(g, pSideX, pSideY, pSideW, pSideH, "Вид сбоку — Профиль корпуса, каюты и мачт");
            panel(g, pFrX, pFrY, pFrW, pFrH, "Вид спереди (Нос)");
            panel(g, pBkX, pBkY, pBkW, pBkH, "Вид сзади (Корма)");
            panel(g, pSecX, pSecY, pSecW, pSecH, "Продольный разрез по центру (|X| <= 0.70)");

            // 1. Top view
            g.setClip(pTopX + 2, pTopY + 32, pTopW - 4, pTopH - 34);
            drawPlanView(g, items, pTopX, pTopY + 34, pTopW, pTopH - 44, l, w, true, deck - .2, maxY + 1);
            // 2. Bottom view
            g.setClip(pBotX + 2, pBotY + 32, pBotW - 4, pBotH - 34);
            drawPlanView(g, items, pBotX, pBotY + 34, pBotW, pBotH - 44, l, w, false, minY - 1, deck + .05);
            // 3. Side view
            g.setClip(pSideX + 2, pSideY + 32, pSideW - 4, pSideH - 34);
            drawElevationZ(g, items, pSideX, pSideY + 34, pSideW, pSideH - 44, l, minY, maxY, false);
            // 4. Front view
            g.setClip(pFrX + 2, pFrY + 32, pFrW - 4, pFrH - 34);
            drawEndView(g, items, pFrX, pFrY + 34, pFrW, pFrH - 44, w, minY, maxY, true);
            // 5. Back view
            g.setClip(pBkX + 2, pBkY + 32, pBkW - 4, pBkH - 34);
            drawEndView(g, items, pBkX, pBkY + 34, pBkW, pBkH - 44, w, minY, maxY, false);
            // 6. Longitudinal section
            g.setClip(pSecX + 2, pSecY + 32, pSecW - 4, pSecH - 34);
            drawElevationZ(g, items, pSecX, pSecY + 34, pSecW, pSecH - 44, l, minY, tier >= 3 ? ShipDeck.ROOF + 1.2 : deck + 1.8, true);
            g.setClip(null);

            drawLegend(g, 1105, 82);
        } finally {
            g.dispose();
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void drawInteriorsSheet(int tier, Path out) throws Exception {
        int W = 1920, H = 1220;
        var img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(BG);
            g.fillRect(0, 0, W, H);

            var plan = ShipDeck.plan(tier);
            double l = plan.halfLength(), w = plan.halfWidth(), deck = ShipDeck.floor(tier);
            double shift = ShipDeck.cabinShift(tier);

            text(g, NAMES[tier - 1] + " — Внутренние помещения (7.2.8.1)", 44, 52, 30, INK, true);
            text(g, "План капитанской каюты (продлена вплотную к транцу кормы) и планировка 5 отсеков нижней палубы", 44, 82, 16, SUB, false);

            var items = collectGeometry(plan, false);

            int cPlanX = 36, cPlanY = 108, cPlanW = 910, cPlanH = 440;
            int cSecX = 974, cSecY = 108, cSecW = 910, cSecH = 440;
            int hPlanX = 36, hPlanY = 568, hPlanW = 1848, hPlanH = 616;
            panel(g, cPlanX, cPlanY, cPlanW, cPlanH, "Капитанская каюта — вид сверху (без крыши, стык с кормой)");
            panel(g, cSecX, cSecY, cSecW, cSecH, "Корма и каюта — продольный разрез (стены, крыша, надстройка)");
            panel(g, hPlanX, hPlanY, hPlanW, hPlanH, "Нижняя палуба (трюм) — все отсеки, арки вплотную к обшивке, полки и потолочные фонари");

            g.setClip(cPlanX + 2, cPlanY + 32, cPlanW - 4, cPlanH - 34);
            drawCabinPlan(g, plan, items, cPlanX, cPlanY + 36, cPlanW, cPlanH - 46);
            g.setClip(cSecX + 2, cSecY + 32, cSecW - 4, cSecH - 34);
            drawZoomSection(g, items, cSecX, cSecY + 36, cSecW, cSecH - 46, -l - .3, -2.0 + shift, ShipDeck.HULL_BOTTOM - .1, ShipDeck.ROOF + 1.15);
            g.setClip(hPlanX + 2, hPlanY + 32, hPlanW - 4, hPlanH - 34);
            drawHoldPlan(g, plan, items, hPlanX, hPlanY + 38, hPlanW, hPlanH - 50, l, w);
            g.setClip(null);

            drawLegend(g, 1105, 82);
        } finally {
            g.dispose();
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void drawPlanView(Graphics2D g, List<BoxItem> items, int px, int py, int pw, int ph,
                                     double l, double w, boolean topDown, double minY, double maxY) {
        double scale = Math.min((pw - 70) / (l * 2.0 + 1.2), (ph - 56) / (w * 2.0 + 1.2));
        double cx = px + pw * .5, cy = py + ph * .5;
        var sorted = new ArrayList<BoxItem>();
        for (var it : items) {
            if (it.b.maxY < minY || it.b.minY > maxY) continue;
            sorted.add(new BoxItem(it.b, it.fill, it.stroke, topDown ? it.b.maxY : -it.b.minY));
        }
        sorted.sort(Comparator.comparingDouble(BoxItem::depth));
        for (var it : sorted) {
            int x0 = (int) Math.round(cx + it.b.minZ * scale);
            int x1 = (int) Math.round(cx + it.b.maxZ * scale);
            int y0 = (int) Math.round(cy + it.b.minX * scale);
            int y1 = (int) Math.round(cy + it.b.maxX * scale);
            rect(g, x0, y0, x1, y1, it.fill, it.stroke);
        }
        text(g, "КОРМА (-Z)", px + 14, py + ph - 8, 12, SUB, false);
        text(g, "НОС (+Z)", px + pw - 74, py + ph - 8, 12, SUB, false);
    }

    private static void drawElevationZ(Graphics2D g, List<BoxItem> items, int px, int py, int pw, int ph,
                                       double l, double minY, double maxY, boolean sectionOnly) {
        double scale = Math.min((pw - 76) / (l * 2.0 + 1.4), (ph - 52) / (maxY - minY + .8));
        double cx = px + pw * .5;
        double baseY = py + ph - 26 + minY * scale;

        // Waterline
        int wy = (int) Math.round(baseY - ShipDeck.WATERLINE * scale);
        g.setColor(WATER_C);
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[]{8, 5}, 0));
        g.drawLine(px + 14, wy, px + pw - 14, wy);
        g.setStroke(new BasicStroke(1f));
        text(g, "Ватерлиния", px + 18, wy - 4, 11, WATER_C, false);

        var sorted = new ArrayList<BoxItem>();
        for (var it : items) {
            if (sectionOnly && (it.b.maxX < -0.70 || it.b.minX > 0.70)) continue;
            sorted.add(new BoxItem(it.b, it.fill, it.stroke, sectionOnly ? -Math.abs(it.b.getCenter().x) : it.b.maxX));
        }
        sorted.sort(Comparator.comparingDouble(BoxItem::depth));
        for (var it : sorted) {
            int x0 = (int) Math.round(cx + it.b.minZ * scale);
            int x1 = (int) Math.round(cx + it.b.maxZ * scale);
            int y0 = (int) Math.round(baseY - it.b.maxY * scale);
            int y1 = (int) Math.round(baseY - it.b.minY * scale);
            rect(g, x0, y0, x1, y1, it.fill, it.stroke);
        }
        text(g, "КОРМА", px + 14, py + ph - 8, 12, SUB, false);
        text(g, "НОС", px + pw - 44, py + ph - 8, 12, SUB, false);
    }

    private static void drawEndView(Graphics2D g, List<BoxItem> items, int px, int py, int pw, int ph,
                                    double w, double minY, double maxY, boolean front) {
        double scale = Math.min((pw - 36) / (w * 2.0 + 1.0), (ph - 52) / (maxY - minY + .8));
        double cx = px + pw * .5;
        double baseY = py + ph - 26 + minY * scale;

        int wy = (int) Math.round(baseY - ShipDeck.WATERLINE * scale);
        g.setColor(WATER_C);
        g.drawLine(px + 10, wy, px + pw - 10, wy);

        var sorted = new ArrayList<BoxItem>();
        for (var it : items) {
            sorted.add(new BoxItem(it.b, it.fill, it.stroke, front ? it.b.maxZ : -it.b.minZ));
        }
        sorted.sort(Comparator.comparingDouble(BoxItem::depth));
        for (var it : sorted) {
            double ax0 = front ? -it.b.maxX : it.b.minX;
            double ax1 = front ? -it.b.minX : it.b.maxX;
            int x0 = (int) Math.round(cx + ax0 * scale);
            int x1 = (int) Math.round(cx + ax1 * scale);
            int y0 = (int) Math.round(baseY - it.b.maxY * scale);
            int y1 = (int) Math.round(baseY - it.b.minY * scale);
            rect(g, x0, y0, x1, y1, it.fill, it.stroke);
        }
    }

    private static void drawCabinPlan(Graphics2D g, ShipDeck.Plan plan, List<BoxItem> items,
                                      int px, int py, int pw, int ph) {
        double l = plan.halfLength(), shift = ShipDeck.cabinShift(plan.tier()), deck = ShipDeck.floor(plan.tier());
        double zMin = -l - .2, zMax = -1.6 + shift;
        double xHalf = plan.halfWidth() + .2;
        double scale = Math.min((pw - 60) / (zMax - zMin), (ph - 50) / (xHalf * 2));
        double ox = px + 30 - zMin * scale, cy = py + ph * .5;

        var sorted = new ArrayList<BoxItem>();
        for (var it : items) {
            if (it.b.maxZ < zMin || it.b.minZ > zMax) continue;
            // Exclude cabin roof and quarterdeck so interior walls & furniture are clearly visible.
            if (it.b.minY >= ShipDeck.CABIN_WALL_TOP - .01 || it.b.maxY < deck - .05) continue;
            sorted.add(new BoxItem(it.b, it.fill, it.stroke, it.b.maxY));
        }
        sorted.sort(Comparator.comparingDouble(BoxItem::depth));
        for (var it : sorted) {
            int x0 = (int) Math.round(ox + it.b.minZ * scale);
            int x1 = (int) Math.round(ox + it.b.maxZ * scale);
            int y0 = (int) Math.round(cy + it.b.minX * scale);
            int y1 = (int) Math.round(cy + it.b.maxX * scale);
            rect(g, x0, y0, x1, y1, it.fill, it.stroke);
        }
        // Label key cabin stations
        for (var st : new ShipDeck.Station[]{ShipDeck.Station.CHART, ShipDeck.Station.JOURNAL, ShipDeck.Station.RACK,
            ShipDeck.Station.HELM, ShipDeck.Station.REPAIR}) {
            if (!st.available(plan, plan.tier())) continue;
            var c = plan.furniture(st).getCenter();
            if (c.z < zMin || c.z > zMax) continue;
            int tx = (int) Math.round(ox + c.z * scale) - 18;
            int ty = (int) Math.round(cy + c.x * scale) + 4;
            text(g, st.name(), tx, ty, 11, INK, true);
        }
    }

    private static void drawZoomSection(Graphics2D g, List<BoxItem> items, int px, int py, int pw, int ph,
                                        double zMin, double zMax, double yMin, double yMax) {
        double scale = Math.min((pw - 60) / (zMax - zMin), (ph - 44) / (yMax - yMin));
        double ox = px + 30 - zMin * scale;
        double baseY = py + ph - 22 + yMin * scale;
        var sorted = new ArrayList<BoxItem>();
        for (var it : items) {
            if (it.b.maxZ < zMin || it.b.minZ > zMax) continue;
            if (it.b.maxX < -1.1 || it.b.minX > 1.1) continue;
            sorted.add(new BoxItem(it.b, it.fill, it.stroke, -Math.abs(it.b.getCenter().x)));
        }
        sorted.sort(Comparator.comparingDouble(BoxItem::depth));
        for (var it : sorted) {
            int x0 = (int) Math.round(ox + it.b.minZ * scale);
            int x1 = (int) Math.round(ox + it.b.maxZ * scale);
            int y0 = (int) Math.round(baseY - it.b.maxY * scale);
            int y1 = (int) Math.round(baseY - it.b.minY * scale);
            rect(g, x0, y0, x1, y1, it.fill, it.stroke);
        }
    }

    private static void drawHoldPlan(Graphics2D g, ShipDeck.Plan plan, List<BoxItem> items,
                                     int px, int py, int pw, int ph, double l, double w) {
        double scale = Math.min((pw - 80) / (l * 2.0 + .6), (ph - 76) / (w * 2.0 + .6));
        double cx = px + pw * .5, cy = py + ph * .5;
        var sorted = new ArrayList<BoxItem>();
        for (var it : items) {
            if (it.b.minY >= ShipDeck.HOLD_CEILING - .01 || it.b.maxY <= ShipDeck.HOLD_FLOOR - .15) continue;
            sorted.add(new BoxItem(it.b, it.fill, it.stroke, it.b.maxY));
        }
        sorted.sort(Comparator.comparingDouble(BoxItem::depth));
        for (var it : sorted) {
            int x0 = (int) Math.round(cx + it.b.minZ * scale);
            int x1 = (int) Math.round(cx + it.b.maxZ * scale);
            int y0 = (int) Math.round(cy + it.b.minX * scale);
            int y1 = (int) Math.round(cy + it.b.maxX * scale);
            rect(g, x0, y0, x1, y1, it.fill, it.stroke);
        }
        // Room labels
        for (var area : plan.interior().rooms()) {
            double mz = (area.aft() + area.bow()) * .5;
            double mx = area.side() == 0 ? 0 : area.side() * 1.45;
            int tx = (int) Math.round(cx + mz * scale) - 28;
            int ty = (int) Math.round(cy + mx * scale) + 4;
            text(g, area.room().name(), tx, ty, 13, INK, true);
        }
        // Mark central hatch
        int hx0 = (int) Math.round(cx + ShipDeck.HATCH_AFT * scale);
        int hx1 = (int) Math.round(cx + ShipDeck.HATCH_FORE * scale);
        int hy0 = (int) Math.round(cy - ShipDeck.HATCH_HALF_WIDTH * scale);
        int hy1 = (int) Math.round(cy + ShipDeck.HATCH_HALF_WIDTH * scale);
        g.setColor(LAMP_C);
        g.setStroke(new BasicStroke(2f));
        g.drawRect(hx0, hy0, Math.max(1, hx1 - hx0), Math.max(1, hy1 - hy0));
        g.setStroke(new BasicStroke(1f));
        text(g, "ЛЮК", hx0 + 6, hy0 - 6, 12, LAMP_C, true);
    }

    private static void drawLegend(Graphics2D g, int x, int y) {
        Color[] cols = {WOOD_C, PLANKS_C, BRONZE_C, FURN_C, SEAT_C, LAMP_C};
        String[] labels = {"Корпус/стены", "Палуба/доски", "Бронза", "Мебель/полки", "Сиденья", "Фонари/люк"};
        int cx = x;
        for (int i = 0; i < cols.length; i++) {
            g.setColor(cols[i]);
            g.fillRect(cx, y - 12, 14, 14);
            g.setColor(BORDER);
            g.drawRect(cx, y - 12, 14, 14);
            text(g, labels[i], cx + 19, y, 13, SUB, false);
            cx += 130;
        }
    }

    private static void panel(Graphics2D g, int x, int y, int w, int h, String title) {
        g.setColor(PANEL);
        g.fillRoundRect(x, y, w, h, 10, 10);
        g.setColor(BORDER);
        g.drawRoundRect(x, y, w, h, 10, 10);
        text(g, title, x + 16, y + 24, 15, INK, true);
    }

    private static void rect(Graphics2D g, int x0, int y0, int x1, int y1, Color fill, Color stroke) {
        int rw = Math.max(1, x1 - x0), rh = Math.max(1, y1 - y0);
        g.setColor(fill);
        g.fillRect(x0, y0, rw, rh);
        if (rw >= 3 && rh >= 3) {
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
