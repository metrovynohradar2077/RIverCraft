package com.rivercraft.fishing;

import net.minecraft.advancements.Advancement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.projectile.FishingHook;

/** Complete the salvage contract at the float, including catches sent to the ship's livewell. */
final class OceanSalvage {
    private static final ResourceLocation CHART = ForgottenOcean.id("voyage/lighthouse");
    private static final ResourceLocation SALVAGE = ForgottenOcean.id("voyage/salvage");

    static void landed(ServerPlayer player, FishingHook hook) {
        if (!OceanMaterials.ocean(player.level())) return;
        var manager = player.serverLevel().getServer().getAdvancements();
        Advancement chart = manager.getAdvancement(CHART);
        Advancement salvage = manager.getAdvancement(SALVAGE);
        var progress = player.getAdvancements();
        if (chart == null || salvage == null || !progress.getOrStartProgress(chart).isDone()
                || progress.getOrStartProgress(salvage).isDone()) return;
        var area = hook.getBoundingBox().inflate(18, 12, 18);
        if (!player.serverLevel().getEntitiesOfClass(Marker.class, area,
                marker -> marker.getTags().contains("rc72_wreck")).isEmpty()) {
            progress.award(salvage, "landed");
        }
    }
}
