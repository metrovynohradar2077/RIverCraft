package com.rivercraft.fishing;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.*;
import net.minecraft.world.item.crafting.*;
import net.minecraftforge.registries.*;
import net.minecraftforge.fluids.*;
import net.minecraftforge.eventbus.api.IEventBus;

final class ForgottenOcean {
    static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, id("forgotten_ocean"));
    static ResourceLocation id(String path) { return new ResourceLocation(RiverCraft.ID, path); }
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, RiverCraft.ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(ForgeRegistries.FLUIDS, RiverCraft.ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, RiverCraft.ID);
    private static final DeferredRegister<net.minecraft.core.particles.ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES,RiverCraft.ID);
    static final RegistryObject<net.minecraft.core.particles.SimpleParticleType> MOTE = PARTICLES.register("tide_mote", () -> new net.minecraft.core.particles.SimpleParticleType(false));
    static final RegistryObject<FluidType> TYPE = TYPES.register("astral_water", () -> new FluidType(FluidType.Properties.create().canSwim(true).canDrown(true).supportsBoating(true).canExtinguish(true)) {
        @Override public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions> consumer) {
            consumer.accept(new net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions() {
                public ResourceLocation getStillTexture() { return new ResourceLocation("block/water_still"); }
                public ResourceLocation getFlowingTexture() { return new ResourceLocation("block/water_flow"); }
                public int getTintColor(FluidState state, net.minecraft.world.level.BlockAndTintGetter level, net.minecraft.core.BlockPos pos) {
                    return 0xc0000000 | net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level,pos);
                }
                public org.joml.Vector3f modifyFogColor(net.minecraft.client.Camera camera,float tick,net.minecraft.client.multiplayer.ClientLevel level,int distance,float darken,org.joml.Vector3f original) {
                    // Gradual depth tint: luminous astral sea-teal near the surface, smoothly deepening toward abyssal teal-blue.
                    float depth = Math.max(0f, (float) (OceanLayout.WATER_TOP + 1.0 - camera.getPosition().y));
                    float t = net.minecraft.util.Mth.clamp(depth / 38f, 0f, 1f);
                    float r = net.minecraft.util.Mth.lerp(t, 0.11f, 0.04f);
                    float g = net.minecraft.util.Mth.lerp(t, 0.34f, 0.15f);
                    float b = net.minecraft.util.Mth.lerp(t, 0.42f, 0.23f);
                    return new org.joml.Vector3f(r, g, b);
                }
                public void modifyFogRender(net.minecraft.client.Camera camera,net.minecraft.client.renderer.FogRenderer.FogMode mode,
                                            float renderDistance,float partialTick,float nearDistance,float farDistance,
                                            com.mojang.blaze3d.shaders.FogShape shape) {
                    // Clear near-field visibility in Forgotten Ocean astral water with smooth depth attenuation (other dimensions untouched).
                    float depth = Math.max(0f, (float) (OceanLayout.WATER_TOP + 1.0 - camera.getPosition().y));
                    float t = net.minecraft.util.Mth.clamp(depth / 40f, 0f, 1f);
                    float vision = camera.getEntity() instanceof net.minecraft.client.player.LocalPlayer lp ? lp.getWaterVision() : 0.6f;
                    float start = net.minecraft.util.Mth.lerp(t, 4.0f, 1.0f);
                    float baseFar = net.minecraft.util.Mth.lerp(t, 64.0f, 28.0f) + vision * net.minecraft.util.Mth.lerp(t, 24.0f, 12.0f);
                    float end = Math.min(Math.max(24.0f, renderDistance), baseFar);
                    com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(start);
                    com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(end);
                    com.mojang.blaze3d.systems.RenderSystem.setShaderFogShape(com.mojang.blaze3d.shaders.FogShape.SPHERE);
                }
                public int getTintColor() { return 0xc055acb7; }
            });
        }
    });
    static final RegistryObject<ForgeFlowingFluid.Source> WATER = FLUIDS.register("astral_water", () -> new ForgeFlowingFluid.Source(properties()));
    static final RegistryObject<ForgeFlowingFluid.Flowing> FLOW = FLUIDS.register("flowing_astral_water", () -> new ForgeFlowingFluid.Flowing(properties()));
    static final RegistryObject<LiquidBlock> SEA = RiverCraft.BLOCKS.register("astral_water", () -> new LiquidBlock(WATER, BlockBehaviour.Properties.copy(Blocks.WATER).lightLevel(s -> 4)));
    static final RegistryObject<Item> BUCKET = RiverCraft.ITEMS.register("astral_water_bucket", () -> new BucketItem(WATER, new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    private static ForgeFlowingFluid.Properties properties() { return new ForgeFlowingFluid.Properties(TYPE,WATER,FLOW).block(SEA).bucket(BUCKET); }
    static final RegistryObject<OceanGate> GATE = RiverCraft.BLOCKS.register("ocean_gate", OceanGate::new);
    static final RegistryObject<Item> HEART = RiverCraft.ITEMS.register("ocean_heart", () -> new OceanGate.Heart());
    static final RegistryObject<SimpleCraftingRecipeSerializer<OceanHeartRecipe>> RECIPE = RECIPES.register("ocean_heart", () -> new SimpleCraftingRecipeSerializer<>(OceanHeartRecipe::new));
    static final RegistryObject<Item> SPECTRAL_HERRING = fish("spectral_herring", Rarity.COMMON);
    static final RegistryObject<Item> LUNAR_CARP = fish("lunar_carp", Rarity.UNCOMMON);
    static final RegistryObject<Item> CORAL_PERCH = fish("coral_perch", Rarity.COMMON);
    static final RegistryObject<Item> SILVER_MORAY = fish("silver_moray", Rarity.UNCOMMON);
    static final RegistryObject<Item> RUNIC_STURGEON = fish("runic_sturgeon", Rarity.RARE);
    static final RegistryObject<Item> DEAD_LANTERN = fish("dead_lantern", Rarity.RARE);
    static final RegistryObject<Item> CRYSTAL_RAY = fish("crystal_ray", Rarity.RARE);
    static final RegistryObject<Item> ROYAL_EEL = fish("royal_eel", Rarity.RARE);
    static final RegistryObject<Item> WHALEFISH = fish("whalefish", Rarity.EPIC);
    static final RegistryObject<Item> ANCIENT_LEVIATHAN = fish("ancient_leviathan", Rarity.EPIC);
    private static RegistryObject<Item> fish(String name, Rarity rarity) {
        return RiverCraft.ITEMS.register(name, () -> new Item(new Item.Properties().rarity(rarity).food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(3).saturationMod(.35f).build())));
    }
    static boolean isOceanHabitat(String name) {
        return switch (name) {
            case "forgotten_lighthouse", "sunken_kingdom", "crystal_archipelago", "great_abyss" -> true;
            default -> false;
        };
    }
    static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, RiverCraft.ID);
    static final RegistryObject<net.minecraft.sounds.SoundEvent> TIDE = sound("astral_tide");
    static final RegistryObject<net.minecraft.sounds.SoundEvent> OPEN = sound("gate_waking");
    static RegistryObject<net.minecraft.sounds.SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id(name)));
    }
    static void register(IEventBus bus) {
        for (String name : java.util.List.of("tideworn_slate","astral_quartz","royal_marble","abyssal_glass")) {
            var block=RiverCraft.BLOCKS.register(name, () -> new Block(BlockBehaviour.Properties.copy(Blocks.DEEPSLATE)));
            RiverCraft.ITEMS.register(name, () -> new BlockItem(block.get(),new Item.Properties()));
        }
        PARTICLES.register(bus);
        SOUNDS.register(bus);
        TYPES.register(bus);
        FLUIDS.register(bus);
        RECIPES.register(bus);
    }
}
