package com.rivercraft.fishing;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Send transitions immediately on the client tick, plus a short heartbeat. */
@Mod.EventBusSubscriber(modid = RiverCraft.ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class FishingInput {
    private static boolean active, previousReel, previousDrag, attackWasDown;
    private static int ticks, pressedSkill;
    @SubscribeEvent public static void attack(net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
        if(!event.isAttack()) return;
        Minecraft mc=Minecraft.getInstance();
        if(mc.player==null || mc.screen!=null || !mc.isWindowActive() || mc.isPaused()
            || !(mc.player.getMainHandItem().getItem() instanceof TackleRod)) return;
        int id=FishingHud.skillId();
        if(id==0) return;
        event.setCanceled(true); event.setSwingHand(false);
        if(!attackWasDown && pressedSkill!=id && mc.getConnection()!=null) { pressedSkill=id; FishingNetwork.sendSkill(id); }
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        FishingHud.checkWorld(mc);
        if(FishingHud.skillId()==0) pressedSkill=0;
        attackWasDown=mc.options.keyAttack.isDown();
        if (mc.level != null) for (var entity : mc.level.entitiesForRendering()) {
            if (entity instanceof net.minecraft.world.entity.projectile.FishingHook hook && hook.getPlayerOwner() != null) {
                if (hook.getPlayerOwner().getMainHandItem().is(RiverCraft.ROD_INFERNAL.get())) LavaFishingHook.clientPin(hook);
                if (hook.getPlayerOwner().getMainHandItem().is(RiverCraft.ROD_VOID.get())) VoidFishingHook.clientPin(hook);
            }
        }
        if (mc.player == null || mc.level == null || mc.getConnection() == null ||
            !(mc.player.getMainHandItem().getItem() instanceof TackleRod) || !FishingHud.isFighting()) {
            active = false; ticks = 0; return;
        }
        boolean held = mc.screen == null && mc.isWindowActive() && !mc.isPaused() && mc.options.keyUse.isDown();
        boolean drag = held && mc.options.keyShift.isDown();
        boolean reel = held && !drag;
        if (!active || reel != previousReel || drag != previousDrag || ++ticks >= 4) {
            FishingNetwork.sendInput(reel, drag);
            active = true; previousReel = reel; previousDrag = drag; ticks = 0;
        }
    }
}
