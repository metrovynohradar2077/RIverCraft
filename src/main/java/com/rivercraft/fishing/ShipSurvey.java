package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;

/** Read-only reports from the tracked vessel and the currently loaded water column. */
final class ShipSurvey {
    private ShipSurvey() {}

    static int depth(FishingShip ship) {
        var level = ship.level();
        var pos = BlockPos.containing(ship.getX(),ship.getY()+1,ship.getZ()).mutable();
        if (!level.hasChunkAt(pos)) return -1;
        if (!level.getFluidState(pos).is(FluidTags.WATER)) pos.move(0,-1,0);
        if (!level.getFluidState(pos).is(FluidTags.WATER)) return 0;
        int surface = pos.getY();
        while (surface+1 < level.getMaxBuildHeight() && level.getFluidState(pos.move(0,1,0)).is(FluidTags.WATER))
            surface++;
        pos.setY(surface);
        int depth = 0;
        while (pos.getY() >= level.getMinBuildHeight() && level.getFluidState(pos).is(FluidTags.WATER)) {
            depth++;
            pos.move(0,-1,0);
        }
        return depth;
    }

    static Component biome(FishingShip ship) {
        return ship.level().getBiome(ship.blockPosition()).unwrapKey()
            .<Component>map(key->Component.translatable("biome."+key.location().getNamespace()+"."+key.location().getPath()))
            .orElseGet(()->Ships.msg("cabin_unknown"));
    }

    static List<Component> lines(ServerPlayer player,FishingShip ship,ShipCabinMenu.Page page) {
        var lines = new ArrayList<Component>();
        if (page == ShipCabinMenu.Page.JOURNAL) {
            var log = ship.log;
            var cache = player.server.getProfileCache();
            var owner = ship.owner == null ? null : ship.owner.equals(player.getUUID()) ? player.getGameProfile()
                : cache == null ? null : cache.get(ship.owner).orElse(null);
            lines.add(Ships.msg("journal_name",ship.getName(),owner != null ? owner.getName()
                : ship.owner == null ? Ships.msg("cabin_unknown") : ship.owner.toString()));
            lines.add(Ships.msg("journal_travel",number(log.distance),log.sailingTicks/20));
            lines.add(Ships.msg("journal_catch",log.fish,number(log.totalKg)));
            lines.add(Ships.msg("journal_best",fish(log.largest)));
            lines.add(Ships.msg("journal_rare",fish(log.rarest)));
            lines.add(Ships.msg("journal_repair",log.repairs));
        }
        return lines;
    }

    static String number(double value) { return String.format(Locale.ROOT,"%.2f",value); }
    static Component fish(ItemStack stack) {
        return stack.isEmpty() ? Ships.msg("cabin_unknown") : Ships.msg("journal_fish",stack.getHoverName(),number(ShipLog.weight(stack)));
    }
}
