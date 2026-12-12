package com.rivercraft.fishing;

import net.minecraft.util.Mth;

/** Boat flotation height and visual sail animation. */
final class ShipGeometry {
    static final float PHYSICS_HEIGHT = .8f;
    private ShipGeometry() {}

    static float wave(int tick, float partial, int id) {
        return Mth.sin((tick+partial)*.065f+id);
    }
}
