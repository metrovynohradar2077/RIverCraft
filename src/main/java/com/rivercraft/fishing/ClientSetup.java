package com.rivercraft.fishing;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = RiverCraft.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent public static void keys(net.minecraftforge.client.event.RegisterKeyMappingsEvent event){
        event.register(ShipCollisionDebug.KEY);
        event.register(CampaignClient.JOURNAL);event.register(CampaignClient.CANNON);event.register(CampaignClient.LAMP);
        event.register(CampaignClient.BELL);event.register(CampaignClient.REPAIR);event.register(CampaignClient.BOWL);
    }
    @SubscribeEvent public static void shipShader(net.minecraftforge.client.event.RegisterShadersEvent event) throws java.io.IOException {
        ShipCabinRenderType.register(event);
    }
    @SubscribeEvent public static void dimensionEffects(net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
        event.register(OceanSky.EFFECTS_ID, new OceanSky.Effects());
    }
    @SubscribeEvent public static void renderers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Ships.TYPE.get(),ShipRenderer::new);
        event.registerEntityRenderer(RiverCraft.DROWNED_WARDEN.get(), WardenRenderer::new);
        event.registerEntityRenderer(RiverCraft.ASH_WARDEN.get(), net.minecraft.client.renderer.entity.WitherSkeletonRenderer::new);
        event.registerEntityRenderer(RiverCraft.VOID_WARDEN.get(), net.minecraft.client.renderer.entity.EndermanRenderer::new);
        event.registerEntityRenderer(CampaignRegistration.OBJECT.get(),CampaignObjectRenderer::new);
        event.registerEntityRenderer(CampaignRegistration.NPC.get(),CampaignNpcRenderer::new);
        event.registerEntityRenderer(CampaignRegistration.KRAKEN.get(),KrakenRenderer::new);
        event.registerEntityRenderer(CampaignRegistration.RAIDER.get(),CampaignRaiderRenderer::new);
        event.registerEntityRenderer(CampaignRegistration.CANNONBALL.get(),c->new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(c,1.4F,true));
    }
    @SubscribeEvent public static void particles(net.minecraftforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ForgottenOcean.MOTE.get(),net.minecraft.client.particle.EndRodParticle.Provider::new);
    }
    @SubscribeEvent public static void overlays(net.minecraftforge.client.event.RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("fishing_minigame", FishingHud::render);
        event.registerAboveAll("ship_stations", ShipStationInput::hint);
        event.registerAboveAll("ship_collision_debug", ShipCollisionDebug::hud);
        event.registerAboveAll("campaign_journal",CampaignClient::hud);
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(ForgottenOcean.WATER.get(),net.minecraft.client.renderer.RenderType.translucent());
            net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(ForgottenOcean.FLOW.get(),net.minecraft.client.renderer.RenderType.translucent());
            MenuScreens.register(Ships.MENU.get(),ShipScreen::new);
            MenuScreens.register(Ships.CABIN.get(),ShipCabinScreen::new);
            MenuScreens.register(RiverCraft.TACKLE_MENU.get(), TackleScreen::new);
            ItemProperties.register(Ships.COMPASS.get(),new ResourceLocation("angle"),
                new net.minecraft.client.renderer.item.CompassItemPropertyFunction((level,stack,entity)->ShipCompass.target(stack)));
            RiverCraft.ITEMS.getEntries().forEach(entry -> {
                if (entry.get() instanceof TackleRod rod) {
                    ItemProperties.register(rod, new ResourceLocation("cast"), (stack, level, entity, seed) ->
                        entity instanceof Player player && player.getMainHandItem() == stack && player.fishing != null ? 1.0F : 0.0F);
                    ItemProperties.register(rod, new ResourceLocation(RiverCraft.ID,"load"), (stack, level, entity, seed) ->
                        entity != null && entity == net.minecraft.client.Minecraft.getInstance().player &&
                        entity.getMainHandItem() == stack ? FishingHud.rodLoad() : 0F);
                }
            });
        });
    }
}
