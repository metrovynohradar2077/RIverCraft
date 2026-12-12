package com.rivercraft.fishing;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.level.Level;

/** Own entity ID and skin; retains the vanilla drowned's navigation and trident AI. */
public final class DrownedWarden extends Drowned {
    public DrownedWarden(EntityType<? extends Drowned> type, Level level) { super(type,level); }
    @Override protected boolean isSunSensitive() { return false; }
}
