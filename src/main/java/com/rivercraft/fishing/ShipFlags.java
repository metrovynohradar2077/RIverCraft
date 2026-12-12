package com.rivercraft.fishing;

final class ShipFlags {
    static final int COUNT = 8;
    private ShipFlags() {}
    static int next(int id) { return (valid(id)+1) % (COUNT+1); }
    static int valid(int id) { return id >= 0 && id <= COUNT ? id : 0; }
    static net.minecraft.resources.ResourceLocation texture(int id) {
        return ForgottenOcean.id("textures/ship/flag_"+valid(id)+".png");
    }
}
