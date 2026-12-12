package com.rivercraft.fishing;

import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = RiverCraft.ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FishingEvents {
    private FishingEvents() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onCatch(ItemFishedEvent event) {
        FishingHook hook = event.getHookEntity();
        if (FishingSessions.owns(hook)) { event.setCanceled(true); return; }
        Level level = hook.level();
        if (level.isClientSide || event.isCanceled()) return;
        RandomSource random = level.getRandom();
        var pos = hook.blockPosition();
        var biome = level.getBiome(pos);
        boolean ocean = biome.is(BiomeTags.IS_OCEAN);
        boolean rain = level.isRainingAt(pos.above());
        boolean night = level.isNight();
        for (int i = 0; i < event.getDrops().size(); i++) {
            ItemStack original = event.getDrops().get(i);
            if (!(original.is(Items.COD) || original.is(Items.SALMON)
                || original.is(Items.PUFFERFISH) || original.is(Items.TROPICAL_FISH))) continue;
            // Preserve vanilla treasure, junk and catches added by other mods.
            if (hook.isOpenWaterFishing() && random.nextFloat() < 0.03F) {
                event.getDrops().set(i, new ItemStack(RiverCraft.PEARL.get(), original.getCount()));
                continue;
            }
            // Most new fish are caught in rain; vanilla catches remain possible.
            if (random.nextFloat() >= (rain ? 0.75F : 0.55F)) continue;
            Item fish;
            if (pos.getY() < 30 && !level.canSeeSky(pos.above())) {
                fish = RiverCraft.CAVE_FISH.get();
            } else if (night && random.nextFloat() < 0.45F) {
                fish = RiverCraft.EEL.get();
            } else if (ocean) {
                fish = RiverCraft.TUNA.get();
            } else if (biome.is(BiomeTags.IS_RIVER)) {
                fish = random.nextBoolean() ? RiverCraft.TROUT.get() : RiverCraft.PIKE.get();
            } else {
                fish = random.nextFloat() < 0.70F ? RiverCraft.PERCH.get() : RiverCraft.PIKE.get();
            }
            event.getDrops().set(i, new ItemStack(fish, original.getCount()));
        }
    }
}
