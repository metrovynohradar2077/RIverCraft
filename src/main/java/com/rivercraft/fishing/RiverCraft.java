package com.rivercraft.fishing;

import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;

@Mod(RiverCraft.ID)
public final class RiverCraft {
    public static final String ID = "rivercraft";
    public static final DeferredRegister<net.minecraft.world.level.block.Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    public static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final RegistryObject<net.minecraft.world.entity.EntityType<DrownedWarden>> DROWNED_WARDEN = ENTITIES.register("drowned_warden", () -> net.minecraft.world.entity.EntityType.Builder.<DrownedWarden>of(DrownedWarden::new, net.minecraft.world.entity.MobCategory.MONSTER).sized(.71F,2.30F).clientTrackingRange(8).build("rivercraft:drowned_warden"));
    public static final RegistryObject<net.minecraft.world.entity.EntityType<net.minecraft.world.entity.monster.WitherSkeleton>> ASH_WARDEN = ENTITIES.register("ash_warden", () -> net.minecraft.world.entity.EntityType.Builder.<net.minecraft.world.entity.monster.WitherSkeleton>of(net.minecraft.world.entity.monster.WitherSkeleton::new, net.minecraft.world.entity.MobCategory.MONSTER).sized(.7F,2.4F).fireImmune().clientTrackingRange(8).build("rivercraft:ash_warden"));
    public static final RegistryObject<net.minecraft.world.entity.EntityType<net.minecraft.world.entity.monster.EnderMan>> VOID_WARDEN = ENTITIES.register("void_warden", () -> net.minecraft.world.entity.EntityType.Builder.<net.minecraft.world.entity.monster.EnderMan>of(net.minecraft.world.entity.monster.EnderMan::new, net.minecraft.world.entity.MobCategory.MONSTER).sized(.6F,2.9F).clientTrackingRange(8).build("rivercraft:void_warden"));
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, ID);
    public static final RegistryObject<MenuType<TackleMenu>> TACKLE_MENU = MENUS.register("tackle", () -> IForgeMenuType.create((id, inv, data) -> new TackleMenu(id, inv)));
    public static final RegistryObject<Item> PERCH = fish("perch", 2, 0.3F);
    public static final RegistryObject<Item> PIKE = fish("pike", 3, 0.3F);
    public static final RegistryObject<Item> TROUT = fish("trout", 3, 0.4F);
    public static final RegistryObject<Item> TUNA = fish("tuna", 4, 0.3F);
    public static final RegistryObject<Item> EEL = fish("eel", 2, 0.3F);
    public static final RegistryObject<Item> CAVE_FISH = fish("cave_fish", 2, 0.4F);
    public static final RegistryObject<Item> FILLET = fish("cooked_fillet", 6, 0.6F);
    public static final RegistryObject<Item> RAW_FILLET = fish("raw_fillet", 2, 0.25F);
    public static final RegistryObject<Item> COOKED_SLICE = fish("cooked_slice", 4, 0.5F);
    public static final RegistryObject<Item> FISH_SKEWER = fish("fish_skewer", 7, 0.65F);
    public static final RegistryObject<Item> FISH_SOUP = ITEMS.register("fish_soup", () -> new net.minecraft.world.item.BowlFoodItem(new Item.Properties().stacksTo(1).food(new FoodProperties.Builder().nutrition(8).saturationMod(0.65F).build())));
    public static final RegistryObject<Item> FISH_SANDWICH = ITEMS.register("fish_sandwich", () -> new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(7).saturationMod(0.65F).build())));
    public static final RegistryObject<Item> FISH_CHIPS = ITEMS.register("fish_chips", () -> new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(8).saturationMod(0.65F).build())));
    public static final RegistryObject<Item> FISH_PIE = ITEMS.register("fish_pie", () -> new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(9).saturationMod(0.7F).build())));
    public static final RegistryObject<Item> RIVER_CHOWDER = ITEMS.register("river_chowder", () -> new net.minecraft.world.item.BowlFoodItem(new Item.Properties().stacksTo(1).food(new FoodProperties.Builder().nutrition(9).saturationMod(0.7F).effect(() -> new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WATER_BREATHING, 600), 1.0F).build())));
    public static final RegistryObject<Item> INFERNAL_STEW = ITEMS.register("infernal_stew", () -> new net.minecraft.world.item.BowlFoodItem(new Item.Properties().stacksTo(1).food(new FoodProperties.Builder().nutrition(8).saturationMod(0.65F).effect(() -> new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 400), 1.0F).build())));
    public static final RegistryObject<Item> CHORUS_SALAD = ITEMS.register("chorus_salad", () -> new net.minecraft.world.item.BowlFoodItem(new Item.Properties().stacksTo(1).food(new FoodProperties.Builder().nutrition(7).saturationMod(0.6F).effect(() -> new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 400), 1.0F).build())));
    public static final RegistryObject<Item> HONEY_FILLET = ITEMS.register("honey_fillet", () -> new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(8).saturationMod(0.7F).build())));
    public static final RegistryObject<Item> PEARL = ITEMS.register("river_pearl", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryObject<Item> CARP = fish("carp", 3, 0.3F);
    public static final RegistryObject<Item> CRUSIAN = fish("crusian", 3, 0.3F);
    public static final RegistryObject<Item> BREAM = fish("bream", 3, 0.3F);
    public static final RegistryObject<Item> CATFISH = fish("catfish", 3, 0.3F);
    public static final RegistryObject<Item> ROACH = fish("roach", 3, 0.3F);
    public static final RegistryObject<Item> TENCH = fish("tench", 3, 0.3F);
    public static final RegistryObject<Item> ZANDER = fish("zander", 3, 0.3F);
    public static final RegistryObject<Item> GRASS_CARP = fish("grass_carp", 3, 0.3F);
    public static final RegistryObject<Item> MOONFIN = ITEMS.register("moonfin", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.4F).build())));
    public static final RegistryObject<Item> CRYPT_EEL = ITEMS.register("crypt_eel", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.4F).build())));
    public static final RegistryObject<Item> ABYSS_LANTERN = ITEMS.register("abyss_lantern", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.4F).build())));
    public static final RegistryObject<Item> GRAYLING = ITEMS.register("grayling", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.COMMON).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> STURGEON = ITEMS.register("sturgeon", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> SILVER_BURBOT = ITEMS.register("silver_burbot", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.COMMON).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> MACKEREL = ITEMS.register("mackerel", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.COMMON).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> SWORDFISH = ITEMS.register("swordfish", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> GHOST_KOI = ITEMS.register("ghost_koi", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> CRYSTAL_GOBY = ITEMS.register("crystal_goby", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> EMBER_ROACH = ITEMS.register("ember_roach", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.COMMON).fireResistant().food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> MAGMA_CARP = ITEMS.register("magma_carp", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.COMMON).fireResistant().food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> BASALT_STURGEON = ITEMS.register("basalt_sturgeon", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON).fireResistant().food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> SOUL_EEL = ITEMS.register("soul_eel", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE).fireResistant().food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> CRIMSON_PIKE = ITEMS.register("crimson_pike", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON).fireResistant().food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> OBSIDIAN_ANGLER = ITEMS.register("obsidian_angler", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant().food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> INFERNAL_LEVIATHAN = ITEMS.register("infernal_leviathan", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant().food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> ASH_RAY = ITEMS.register("ash_ray", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON).fireResistant().food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> VOID_MINNOW = ITEMS.register("void_minnow", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.COMMON).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> CHORUS_CARP = ITEMS.register("chorus_carp", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.COMMON).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> STAR_RAY = ITEMS.register("star_ray", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> RIFT_EEL = ITEMS.register("rift_eel", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> ECLIPSE_ANGLER = ITEMS.register("eclipse_angler", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> ASTRAL_LEVIATHAN = ITEMS.register("astral_leviathan", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).food(new FoodProperties.Builder().nutrition(3).saturationMod(0.35F).build())));
    public static final RegistryObject<Item> ROD_VOID = ITEMS.register("rod_void", () -> new TackleRod(32, 1.12, "void", 680));
    public static final RegistryObject<Item> LINE_VOID = ITEMS.register("line_void", () -> new GearItem(Gear.Kind.LINE, 30, 0, "line_void", 110));
    public static final RegistryObject<Item> HOOK_VOID = ITEMS.register("hook_void", () -> new GearItem(Gear.Kind.HOOK, 3, 0, "hook_void", 140));
    public static final RegistryObject<Item> BAIT_VOID = ITEMS.register("bait_void", () -> new GearItem(Gear.Kind.BAIT, 0, 0, "void", 0));
    public static final RegistryObject<Item> FISHER_HOOD = ITEMS.register("fisher_hood", () -> new FisherArmor(net.minecraft.world.item.ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> FISHER_CHEST = ITEMS.register("fisher_chest", () -> new FisherArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> FISHER_LEGS = ITEMS.register("fisher_legs", () -> new FisherArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> FISHER_BOOTS = ITEMS.register("fisher_boots", () -> new FisherArmor(net.minecraft.world.item.ArmorItem.Type.BOOTS));
    public static final RegistryObject<Item> TROPHY_WATER = ITEMS.register("trophy_water", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> TROPHY_LAVA = ITEMS.register("trophy_lava", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> TROPHY_VOID = ITEMS.register("trophy_void", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> ROD_INFERNAL = ITEMS.register("rod_infernal", () -> new TackleRod(26, 1.16, "infernal", 560));
    public static final RegistryObject<Item> LINE_BASALT = ITEMS.register("line_basalt", () -> new GearItem(Gear.Kind.LINE, 24, 0, "line_basalt", 85));
    public static final RegistryObject<Item> HOOK_OBSIDIAN = ITEMS.register("hook_obsidian", () -> new GearItem(Gear.Kind.HOOK, 3, 0, "hook_obsidian", 110));
    public static final RegistryObject<Item> BAIT_EMBER = ITEMS.register("bait_ember", () -> new GearItem(Gear.Kind.BAIT, 0, 0, "ember", 0));
    public static final RegistryObject<Item> REEL_BASIC = ITEMS.register("reel_basic", () -> new GearItem(Gear.Kind.REEL, 5, 1.0, "reel_basic", 120));
    public static final RegistryObject<Item> REEL_POWER = ITEMS.register("reel_power", () -> new GearItem(Gear.Kind.REEL, 13, 0.85, "reel_power", 260));
    public static final RegistryObject<Item> REEL_MULTIPLIER = ITEMS.register("reel_multiplier", () -> new GearItem(Gear.Kind.REEL, 21, 1.35, "reel_multiplier", 420));
    public static final RegistryObject<Item> LINE_MONO = ITEMS.register("line_mono", () -> new GearItem(Gear.Kind.LINE, 4, 0, "line_mono", 24));
    public static final RegistryObject<Item> LINE_FLUORO = ITEMS.register("line_fluoro", () -> new GearItem(Gear.Kind.LINE, 10, 0, "line_fluoro", 42));
    public static final RegistryObject<Item> LINE_BRAID = ITEMS.register("line_braid", () -> new GearItem(Gear.Kind.LINE, 19, 0, "line_braid", 70));
    public static final RegistryObject<Item> HOOK_SMALL = ITEMS.register("hook_small", () -> new GearItem(Gear.Kind.HOOK, 1, 0, "hook_small", 35));
    public static final RegistryObject<Item> HOOK_MEDIUM = ITEMS.register("hook_medium", () -> new GearItem(Gear.Kind.HOOK, 2, 0, "hook_medium", 65));
    public static final RegistryObject<Item> HOOK_LARGE = ITEMS.register("hook_large", () -> new GearItem(Gear.Kind.HOOK, 3, 0, "hook_large", 90));
    public static final RegistryObject<Item> BAIT_WORM = ITEMS.register("bait_worm", () -> new GearItem(Gear.Kind.BAIT, 0, 0, "worm", 0));
    public static final RegistryObject<Item> BAIT_MAGGOT = ITEMS.register("bait_maggot", () -> new GearItem(Gear.Kind.BAIT, 0, 0, "bream", 0));
    public static final RegistryObject<Item> BAIT_CORN = ITEMS.register("bait_corn", () -> new GearItem(Gear.Kind.BAIT, 0, 0, "carp", 0));
    public static final RegistryObject<Item> BAIT_BOILIE = ITEMS.register("bait_boilie", () -> new GearItem(Gear.Kind.BAIT, 0, 0, "carp", 0));
    public static final RegistryObject<Item> BAIT_LURE = ITEMS.register("bait_lure", () -> new GearItem(Gear.Kind.BAIT, 0, 0, "lure", 0));
    public static final RegistryObject<Item> FEED_UNIVERSAL = ITEMS.register("feed_universal", () -> new GearItem(Gear.Kind.FEED, 0, 0, "universal", 0));
    public static final RegistryObject<Item> FEED_CARP = ITEMS.register("feed_carp", () -> new GearItem(Gear.Kind.FEED, 0, 0, "carp", 0));
    public static final RegistryObject<Item> FEED_BREAM = ITEMS.register("feed_bream", () -> new GearItem(Gear.Kind.FEED, 0, 0, "bream", 0));
    public static final RegistryObject<Item> ROD_FLOAT = ITEMS.register("rod_float", () -> new TackleRod(5, 0.82, "float", 160));
    public static final RegistryObject<Item> ROD_FEEDER = ITEMS.register("rod_feeder", () -> new TackleRod(11, 1.05, "feeder", 260));
    public static final RegistryObject<Item> ROD_SPINNING = ITEMS.register("rod_spinning", () -> new TackleRod(15, 1.12, "spinning", 320));
    public static final RegistryObject<Item> ROD_CARP = ITEMS.register("rod_carp", () -> new TackleRod(23, 1.2, "carp", 480));
    public static final RegistryObject<Item> SUNKEN_CHEST = ITEMS.register("sunken_chest", () -> new TreasureItem());
    public static final RegistryObject<Item> ALT_WITCH = portrait("alt_witch");
    public static final RegistryObject<Item> ALT_MOON = portrait("alt_moon");
    public static final RegistryObject<Item> ALT_CRYPT = portrait("alt_crypt");
    public static final RegistryObject<Item> ALT_RAVEN = portrait("alt_raven");
    public static final RegistryObject<Item> ALT_ROSE = portrait("alt_rose");
    public static final RegistryObject<Item> ALT_FROST = portrait("alt_frost");
    public static final RegistryObject<Item> ALT_EMBER = portrait("alt_ember");
    public static final RegistryObject<Item> ALT_MIST = portrait("alt_mist");
    public static final RegistryObject<Item> ALT_THORN = portrait("alt_thorn");
    public static final RegistryObject<Item> ALT_MOTH = portrait("alt_moth");
    public static final RegistryObject<Item> ALT_INK = portrait("alt_ink");
    public static final RegistryObject<Item> ALT_STAR = portrait("alt_star");
    public static final RegistryObject<Item> ALT_IVY = portrait("alt_ivy");
    public static final RegistryObject<Item> ALT_DUSK = portrait("alt_dusk");
    public static final RegistryObject<Item> ALT_PEARL = portrait("alt_pearl");
    public static final RegistryObject<Item> ALT_STORM = portrait("alt_storm");
    public static final RegistryObject<Item> BAN_SCROLL = ITEMS.register("ban_scroll", () -> new Item(new Item.Properties().stacksTo(64).rarity(net.minecraft.world.item.Rarity.COMMON)));
    public static final RegistryObject<Item> ROD_BLANK = ITEMS.register("rod_blank", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.COMMON)));
    public static final RegistryObject<Item> REEL_SPOOL = ITEMS.register("reel_spool", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.COMMON)));
    public static final RegistryObject<Item> GUIDE_RING = ITEMS.register("guide_ring", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.COMMON)));
    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("fishing", () -> CreativeModeTab.builder()
        .title(Component.translatable("itemGroup.rivercraft.fishing"))
        .icon(() -> new ItemStack(MOONFIN.get()))
        .displayItems((params, output) -> {
            output.accept(ForgottenOcean.HEART.get(),CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            ITEMS.getEntries().stream().filter(entry->entry!=ForgottenOcean.HEART).forEach(entry->output.accept(entry.get()));
        })
        .build());

    public RiverCraft() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        Ships.init();
        OceanMaterials.register(bus);
        ForgottenOcean.register(bus);
        OceanDensity.register(bus);
        CampaignRegistration.init();
        ENTITIES.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
        MENUS.register(bus);
        FishingNetwork.init();
    }
    private static RegistryObject<Item> portrait(String id) {
        var block = BLOCKS.register(id, PortraitBlock::new);
        return ITEMS.register(id, () -> new net.minecraft.world.item.BlockItem(block.get(),
            new Item.Properties().stacksTo(64).rarity(net.minecraft.world.item.Rarity.EPIC)));
    }
    public static Item portraitAt(int index) {
        return switch(index) {
            case 0 -> ALT_WITCH.get();
            case 1 -> ALT_MOON.get();
            case 2 -> ALT_CRYPT.get();
            case 3 -> ALT_RAVEN.get();
            case 4 -> ALT_ROSE.get();
            case 5 -> ALT_FROST.get();
            case 6 -> ALT_EMBER.get();
            case 7 -> ALT_MIST.get();
            case 8 -> ALT_THORN.get();
            case 9 -> ALT_MOTH.get();
            case 10 -> ALT_INK.get();
            case 11 -> ALT_STAR.get();
            case 12 -> ALT_IVY.get();
            case 13 -> ALT_DUSK.get();
            case 14 -> ALT_PEARL.get();
            case 15 -> ALT_STORM.get();
            default -> BAN_SCROLL.get();
        };
    }
    private static RegistryObject<Item> fish(String name, int nutrition, float saturation) {
        return ITEMS.register(name, () -> new Item(new Item.Properties().food(
            new FoodProperties.Builder().nutrition(nutrition).saturationMod(saturation).build())));
    }
}
