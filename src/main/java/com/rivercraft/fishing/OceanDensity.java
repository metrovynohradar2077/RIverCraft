package com.rivercraft.fishing;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;

/**
 * Density functions of the Forgotten Ocean. They evaluate {@link OceanLayout}; the layout seed is
 * derived from the world seed through a vanilla noise holder, which the game wires at world load.
 */
final class OceanDensity {
    private static final DeferredRegister<Codec<? extends DensityFunction>> TYPES =
        DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, RiverCraft.ID);

    static void register(IEventBus bus) {
        TYPES.register("ocean_terrain", () -> Terrain.CODEC.codec());
        TYPES.register("ocean_zone", () -> Zone.CODEC.codec());
        TYPES.register(bus);
    }

    private OceanDensity() {}

    /** Layout of the world, or null while the noise holder is not wired yet. */
    private static OceanLayout layout(DensityFunction.NoiseHolder holder) {
        var noise = holder.noise();
        if (noise == null) return null;
        long a = Double.doubleToLongBits(noise.getValue(113.37, 0.5, -271.91));
        long b = Double.doubleToLongBits(noise.getValue(-5.5, -3.1, 90.7));
        return OceanLayout.forSeed(a * 31 + b);
    }

    // Last evaluated column per thread: the generator asks for every y of one column in a row.
    private static final class Cache { long seed, x = Long.MIN_VALUE, z; int value; }
    private static final ThreadLocal<Cache> TERRAIN = ThreadLocal.withInitial(Cache::new);
    private static final ThreadLocal<Cache> ZONES = ThreadLocal.withInitial(Cache::new);

    record Terrain(DensityFunction.NoiseHolder noise, OceanLayout layout) implements DensityFunction.SimpleFunction {
        static final KeyDispatchDataCodec<Terrain> CODEC = KeyDispatchDataCodec.of(
            DensityFunction.NoiseHolder.CODEC.fieldOf("noise").xmap(Terrain::new, Terrain::noise));

        Terrain(DensityFunction.NoiseHolder noise) { this(noise, OceanDensity.layout(noise)); }

        @Override public double compute(FunctionContext context) {
            if (layout == null) return -1;
            var cache = TERRAIN.get();
            int x = context.blockX(), z = context.blockZ();
            if (cache.x != x || cache.z != z || cache.seed != layout.seed) {
                cache.value = layout.surfaceY(x, z);
                cache.x = x; cache.z = z; cache.seed = layout.seed;
            }
            // Solid up to and including the surface block: y == surface gives +0.5, the block above -0.5.
            return Math.max(-1, Math.min(1, cache.value + .5 - context.blockY()));
        }
        @Override public DensityFunction mapAll(Visitor visitor) { return visitor.apply(new Terrain(visitor.visitNoise(noise))); }
        @Override public double minValue() { return -1; }
        @Override public double maxValue() { return 1; }
        @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
    }

    /** Biome selector: returns the temperature value of the biome that belongs to the column. */
    record Zone(DensityFunction.NoiseHolder noise, OceanLayout layout) implements DensityFunction.SimpleFunction {
        static final KeyDispatchDataCodec<Zone> CODEC = KeyDispatchDataCodec.of(
            DensityFunction.NoiseHolder.CODEC.fieldOf("noise").xmap(Zone::new, Zone::noise));

        Zone(DensityFunction.NoiseHolder noise) { this(noise, OceanDensity.layout(noise)); }

        @Override public double compute(FunctionContext context) {
            if (layout == null) return 0;
            var cache = ZONES.get();
            int x = context.blockX(), z = context.blockZ();
            if (cache.x != x || cache.z != z || cache.seed != layout.seed) {
                cache.value = layout.zone(x, z);
                cache.x = x; cache.z = z; cache.seed = layout.seed;
            }
            return OceanLayout.ZONE_TEMPERATURE[cache.value];
        }
        @Override public DensityFunction mapAll(Visitor visitor) { return visitor.apply(new Zone(visitor.visitNoise(noise))); }
        @Override public double minValue() { return OceanLayout.ZONE_TEMPERATURE[0]; }
        @Override public double maxValue() { return OceanLayout.ZONE_TEMPERATURE[3]; }
        @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
    }
}
