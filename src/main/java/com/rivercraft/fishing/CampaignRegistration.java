package com.rivercraft.fishing;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;

public final class CampaignRegistration {
    public static final RegistryObject<Item> JOURNAL=RiverCraft.ITEMS.register("campaign_journal",CampaignJournalItem::new);
    public static final RegistryObject<Item> CANNONBALL_ITEM=RiverCraft.ITEMS.register("campaign_cannonball",
        ()->new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<EntityType<CampaignObject>> OBJECT=RiverCraft.ENTITIES.register("campaign_object",
        ()->EntityType.Builder.<CampaignObject>of(CampaignObject::new,MobCategory.MISC).sized(1.0F,1.25F).clientTrackingRange(24).updateInterval(2).build("rivercraft:campaign_object"));
    public static final RegistryObject<EntityType<CampaignNpc>> NPC=RiverCraft.ENTITIES.register("campaign_npc",
        ()->EntityType.Builder.<CampaignNpc>of(CampaignNpc::new,MobCategory.MISC).sized(.65F,1.95F).clientTrackingRange(16).build("rivercraft:campaign_npc"));
    public static final RegistryObject<EntityType<Kraken>> KRAKEN=RiverCraft.ENTITIES.register("kraken",
        ()->EntityType.Builder.<Kraken>of(Kraken::new,MobCategory.MONSTER).sized(60F,60F).clientTrackingRange(48).updateInterval(1).fireImmune().build("rivercraft:kraken"));
    public static final RegistryObject<EntityType<CampaignRaider>> RAIDER=RiverCraft.ENTITIES.register("campaign_raider",
        ()->EntityType.Builder.<CampaignRaider>of(CampaignRaider::new,MobCategory.MONSTER).sized(3.5F,3F).clientTrackingRange(16).build("rivercraft:campaign_raider"));
    public static final RegistryObject<EntityType<CampaignCannonball>> CANNONBALL=RiverCraft.ENTITIES.register("campaign_cannonball",
        ()->EntityType.Builder.<CampaignCannonball>of(CampaignCannonball::new,MobCategory.MISC).sized(.35F,.35F).clientTrackingRange(12).updateInterval(1).build("rivercraft:campaign_cannonball"));
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> CANNON=ForgottenOcean.sound("campaign_cannon");
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> BELL=ForgottenOcean.sound("campaign_bell");
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> WHISPER=ForgottenOcean.sound("campaign_whisper");
    static void init(){}
    private CampaignRegistration(){}

    @Mod.EventBusSubscriber(modid=RiverCraft.ID,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void attributes(EntityAttributeCreationEvent event){
            event.put(NPC.get(),net.minecraft.world.entity.npc.Villager.createAttributes().build());
            event.put(KRAKEN.get(),Kraken.attributes().build());event.put(RAIDER.get(),CampaignRaider.attributes().build());
        }
        @SubscribeEvent public static void layers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions event){
            event.registerLayerDefinition(KrakenModel.LAYER,KrakenModel::createBodyLayer);
        }
    }
}
