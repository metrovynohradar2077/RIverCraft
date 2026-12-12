package com.rivercraft.fishing;

import net.minecraft.world.entity.monster.Drowned;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=RiverCraft.ID,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class WardenRegistration {
    @SubscribeEvent public static void attributes(EntityAttributeCreationEvent event) {
        event.put(RiverCraft.DROWNED_WARDEN.get(),Drowned.createAttributes().build());
        event.put(RiverCraft.ASH_WARDEN.get(),net.minecraft.world.entity.monster.WitherSkeleton.createAttributes().build());
        event.put(RiverCraft.VOID_WARDEN.get(),net.minecraft.world.entity.monster.EnderMan.createAttributes().build());
    }
}
