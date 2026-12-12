package com.rivercraft.fishing;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.grower.AbstractTreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;
import java.util.function.Supplier;

final class OceanMaterials {
    static final RegistryObject<Block> LOG = block("astral_log", () -> new RotatedPillarBlock(copy(Blocks.DARK_OAK_LOG)));
    static final RegistryObject<Block> PLANKS = block("astral_planks", () -> new Block(copy(Blocks.DARK_OAK_PLANKS)));
    static final RegistryObject<Block> ASTRAL_STAIRS = block("astral_stairs", () -> new StairBlock(PLANKS.get().defaultBlockState(),copy(Blocks.DARK_OAK_STAIRS)));
    static final RegistryObject<Block> ASTRAL_SLAB = block("astral_slab", () -> new SlabBlock(copy(Blocks.DARK_OAK_SLAB)));
    static final RegistryObject<Block> SLATE_STAIRS = block("tideworn_slate_stairs", () -> new StairBlock(material("tideworn_slate").defaultBlockState(),copy(Blocks.DEEPSLATE_TILE_STAIRS)));
    static final RegistryObject<Block> SLATE_SLAB = block("tideworn_slate_slab", () -> new SlabBlock(copy(Blocks.DEEPSLATE_TILE_SLAB)));
    static final RegistryObject<Block> MARBLE_STAIRS = block("royal_marble_stairs", () -> new StairBlock(material("royal_marble").defaultBlockState(),copy(Blocks.QUARTZ_STAIRS)));
    static final RegistryObject<Block> MARBLE_SLAB = block("royal_marble_slab", () -> new SlabBlock(copy(Blocks.QUARTZ_SLAB)));
    static final RegistryObject<Block> LEAVES = block("astral_leaves", () -> new LeavesBlock(copy(Blocks.AZALEA_LEAVES).lightLevel(s->3)));
    static final RegistryObject<Block> SAPLING = block("astral_sapling", () -> new SaplingBlock(new AbstractTreeGrower() {
        @Override protected ResourceKey<ConfiguredFeature<?,?>> getConfiguredFeature(RandomSource random,boolean flowers){
            return ResourceKey.create(Registries.CONFIGURED_FEATURE,ForgottenOcean.id("astral_tree"));
        }
    },copy(Blocks.OAK_SAPLING)) {
        @Override protected boolean mayPlaceOn(BlockState ground,net.minecraft.world.level.BlockGetter level,BlockPos pos){
            return IslandGrowth.ground(ground,level,pos);
        }
        @Override public void advanceTree(ServerLevel level,BlockPos pos,BlockState state,RandomSource random){
            if(ocean(level))super.advanceTree(level,pos,state,random);
        }
    });
    static final RegistryObject<Block> REED = block("ghost_reed", () -> new BushBlock(copy(Blocks.FERN).lightLevel(s->7).randomTicks()) {
        @Override protected boolean mayPlaceOn(BlockState ground,net.minecraft.world.level.BlockGetter level,BlockPos pos){
            return IslandGrowth.ground(ground,level,pos);
        }
        @Override public void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random){
            if(!ocean(level) || random.nextInt(5)!=0)return;
            var nearby=pos.offset(random.nextInt(5)-2,0,random.nextInt(5)-2);
            if(!level.hasChunkAt(nearby) || !level.isEmptyBlock(nearby) || !state.canSurvive(level,nearby))return;
            int reeds=0;
            for(var p:BlockPos.betweenClosed(nearby.offset(-2,0,-2),nearby.offset(2,0,2)))
                if(level.hasChunkAt(p) && level.getBlockState(p).is(this) && ++reeds>=4)return;
            level.setBlockAndUpdate(nearby,state);
        }
    });
    static final RegistryObject<Block> ORE = block("abyssal_ore", () -> new Block(copy(Blocks.DEEPSLATE_IRON_ORE)));
    static final RegistryObject<Block> CRYSTAL = block("ocean_crystal_ore", () -> new Block(copy(Blocks.DEEPSLATE_IRON_ORE).lightLevel(s->5)));
    static final RegistryObject<Block> OCEANITE = block("oceanite_ore", () -> new Block(copy(Blocks.DEEPSLATE_DIAMOND_ORE)));

    static final RegistryObject<Item> RAW_METAL = item("raw_abyssal_metal");
    static final RegistryObject<Item> INGOT = item("abyssal_ingot");
    static final RegistryObject<Item> FIBER = item("ghost_fiber");
    static final RegistryObject<Item> RESIN = item("lunar_resin");
    static final RegistryObject<Item> SHARD = item("ocean_crystal");
    static final RegistryObject<Item> SCALE = item("ancient_scale");
    static final RegistryObject<Item> HEART = item("oceanite_heart");
    static final RegistryObject<Item> PEARL = item("astral_pearl");
    static final RegistryObject<Item> DROWNED_GOLD = item("drowned_gold");
    static final RegistryObject<Item> SIREN_SILK = item("siren_silk");
    static final RegistryObject<Item> STORM_SALT = item("storm_salt");
    static final RegistryObject<Item> LEVIATHAN_BONE = item("leviathan_bone");

    private static final DeferredRegister<Feature<?>> FEATURES=DeferredRegister.create(Registries.FEATURE,RiverCraft.ID);
    static void register(IEventBus bus){
        FEATURES.register("astral_tree", () -> new IslandGrowth(IslandGrowth.Kind.TREE));
        FEATURES.register("ghost_reeds", () -> new IslandGrowth(IslandGrowth.Kind.REEDS));
        FEATURES.register("island_stones", () -> new IslandGrowth(IslandGrowth.Kind.STONES));
        FEATURES.register("island_crystals", () -> new IslandGrowth(IslandGrowth.Kind.CRYSTALS));
        FEATURES.register(bus);
    }
    static boolean ocean(Level level){return ForgottenOcean.LEVEL.equals(level.dimension());}
    static Block material(String id){return ForgeRegistries.BLOCKS.getValue(ForgottenOcean.id(id));}
    private static BlockBehaviour.Properties copy(Block b){return BlockBehaviour.Properties.copy(b);}
    private static RegistryObject<Item> item(String id){return RiverCraft.ITEMS.register(id,()->new Item(new Item.Properties()));}
    private static RegistryObject<Block> block(String id,Supplier<Block> create){
        var block=RiverCraft.BLOCKS.register(id,create);
        RiverCraft.ITEMS.register(id,()->new BlockItem(block.get(),new Item.Properties()));
        return block;
    }
}
