package com.rivercraft.fishing;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid=RiverCraft.ID,value=Dist.CLIENT)
public final class ShipCollisionDebug {
    static final KeyMapping KEY=new KeyMapping("key.rivercraft.ship_collision",GLFW.GLFW_KEY_F8,"key.categories.misc");
    private static final MultiBufferSource.BufferSource BUFFER=MultiBufferSource.immediate(new BufferBuilder(4096));
    private static final int MAX_LOG_TICKS=4000;
    private static final String LOG_FILE="rivercraft-ship-physics.log";

    private enum Mode { OFF, OUTLINE, DETAIL }
    private static Mode mode=Mode.OFF;
    private static BufferedWriter logWriter;
    private static int loggedTicks;
    private static long lastLoggedGameTime=-1;

    private record View(int tier,boolean sonar,boolean well){}
    private record Edge(Vec3 start,Vec3 end){}
    private record Contours(java.util.List<Edge> obstacles,java.util.List<Edge> decks){}
    private static final java.util.Map<View,Contours> CONTOURS=new HashMap<>();

    private ShipCollisionDebug(){}

    static Path logPath(){
        return FMLPaths.GAMEDIR.get().resolve("logs").resolve(LOG_FILE);
    }

    @SubscribeEvent public static void key(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        var client=Minecraft.getInstance();
        if(client.level==null || client.player==null){
            if(mode!=Mode.OFF){mode=Mode.OFF;ShipMotion.watch(false);}
            if(logWriter!=null)stopLog(null,false);
            return;
        }
        while(KEY.consumeClick()){
            if(client.screen!=null)continue;
            if(Screen.hasShiftDown()){
                if(logWriter==null)startLog(client.player);
                else stopLog(client.player,false);
                continue;
            }
            mode=switch(mode){case OFF->Mode.OUTLINE;case OUTLINE->Mode.DETAIL;case DETAIL->Mode.OFF;};
            ShipMotion.watch(mode!=Mode.OFF);
            client.player.displayClientMessage(Ships.msg(switch(mode){
                case OFF->"collision_debug_off";case OUTLINE->"collision_debug_on";case DETAIL->"collision_debug_detail";
            }),true);
        }
        if(logWriter!=null && !client.isPaused()){
            writeLogTick(client.player);
        }
    }

    private static void startLog(net.minecraft.world.entity.player.Player player){
        try{
            var path=logPath();
            Files.createDirectories(path.getParent());
            logWriter=Files.newBufferedWriter(path,StandardCharsets.UTF_8);
            logWriter.write("tick\tship_tier\tship_yaw\tanchored\tlocal_x\tlocal_y\tlocal_z\t"
                +"req_x\treq_y\treq_z\tact_x\tact_y\tact_z\tcarry_x\tcarry_y\tcarry_z\t"
                +"server_corr\tsource\tvy\ton_ground\tsupport\tsurface_type\tpart_name\tresolutions\tpasses\n");
            logWriter.flush();
            loggedTicks=0;
            lastLoggedGameTime=-1;
            ShipMotion.setLogging(true);
            player.displayClientMessage(Ships.msg("collision_log_on","logs/"+LOG_FILE),true);
        }catch(IOException ignored){
            stopLog(player,false);
        }
    }

    private static void stopLog(net.minecraft.world.entity.player.Player player,boolean limitReached){
        var writer=logWriter;
        logWriter=null;
        ShipMotion.setLogging(false);
        if(writer!=null){
            try{writer.flush();writer.close();}catch(IOException ignored){}
        }
        if(player!=null){
            player.displayClientMessage(Ships.msg(limitReached?"collision_log_full":"collision_log_off",
                loggedTicks,"logs/"+LOG_FILE),true);
        }
    }

    private static void writeLogTick(net.minecraft.world.entity.player.Player player){
        var snap=ShipMotion.snapshot(player);
        if(snap==null || snap.gameTime()==lastLoggedGameTime)return;
        lastLoggedGameTime=snap.gameTime();
        try{
            logWriter.write(String.format(Locale.ROOT,
                "%d\t%d\t%.4f\t%s\t%.4f\t%.4f\t%.4f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t"
                    +"%.5f\t%s\t%.5f\t%s\t%s\t%s\t%s\t%d\t%d\n",
                snap.gameTime(),snap.shipTier(),snap.shipYaw(),snap.shipAnchored(),
                snap.localPos().x,snap.localPos().y,snap.localPos().z,
                snap.wanted().x,snap.wanted().y,snap.wanted().z,
                snap.moved().x,snap.moved().y,snap.moved().z,
                snap.carryDelta().x,snap.carryDelta().y,snap.carryDelta().z,
                snap.serverCorrection(),snap.source().name(),snap.vy(),snap.onGround(),
                snap.support(),snap.surfaceType(),snap.partName(),snap.resolutions(),snap.passes()));
            loggedTicks++;
            if(loggedTicks%40==0)logWriter.flush();
            if(loggedTicks>=MAX_LOG_TICKS)stopLog(player,true);
        }catch(IOException ignored){
            stopLog(player,false);
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event){
        if(mode==Mode.OFF || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var client=Minecraft.getInstance();
        var level=client.level;
        if(level==null || !OceanMaterials.ocean(level))return;
        var camera=event.getCamera().getPosition();
        var area=new AABB(camera,camera).inflate(64);
        var pose=event.getPoseStack();
        var lines=BUFFER.getBuffer(Lines.LAYER);
        pose.pushPose();
        pose.translate(-camera.x,-camera.y,-camera.z);
        try{
            for(var ship:level.getEntitiesOfClass(FishingShip.class,area,FishingShip::isAlive)){
                var plan=ShipDeck.plan(ship.tier());
                var shipPose=ship.deckPose();
                boolean sonar=ship.has(Ships.Rig.SONAR),well=ship.has(Ships.Rig.WELL);
                LevelRenderer.renderLineBox(pose,lines,ship.getBoundingBox(),1,.83f,.15f,.95f);
                pose.pushPose();
                var origin=shipPose.origin();
                pose.translate(origin.x,origin.y,origin.z);
                pose.mulPose(Axis.YP.rotationDegrees(-shipPose.yaw()));
                if(mode==Mode.DETAIL){
                    for(var part:plan.collisionParts())renderTypedBox(pose,lines,part);
                    if(sonar)for(var part:plan.sonarParts())renderTypedBox(pose,lines,part);
                    if(well)for(var part:plan.wellParts())renderTypedBox(pose,lines,part);
                }else{
                    var contour=CONTOURS.computeIfAbsent(new View(ship.tier(),sonar,well),ShipCollisionDebug::contours);
                    for(var edge:contour.obstacles())line(pose,lines,edge.start(),edge.end(),1,.23f,.22f,.76f);
                    for(var edge:contour.decks())line(pose,lines,edge.start(),edge.end(),.20f,1,.33f,.84f);
                }
                for(var station:ShipDeck.Station.values())
                    if(station.available(plan,ship.tier()) && ShipStations.visible(ship,station))
                        LevelRenderer.renderLineBox(pose,lines,plan.stations().get(station.ordinal()),.18f,.76f,1,.81f);
                pose.popPose();
            }
            var trace=ShipMotion.observed(client.player);
            if(trace!=null && trace.contact()!=null)drawContact(pose,lines,trace);
        }finally{
            pose.popPose();
            BUFFER.endBatch(Lines.LAYER);
        }
    }

    private static void renderTypedBox(PoseStack pose,VertexConsumer lines,ShipDeck.CollisionPart part){
        switch(part.type()){
            case FLOOR -> LevelRenderer.renderLineBox(pose,lines,part.bounds(),.20f,1,.33f,.84f);
            case STAIRS -> LevelRenderer.renderLineBox(pose,lines,part.bounds(),.22f,.95f,.85f,.90f);
            case BULWARK -> LevelRenderer.renderLineBox(pose,lines,part.bounds(),1,.52f,.15f,.86f);
            case FURNITURE -> LevelRenderer.renderLineBox(pose,lines,part.bounds(),.95f,.32f,.85f,.78f);
            case WALL -> LevelRenderer.renderLineBox(pose,lines,part.bounds(),1,.23f,.22f,.76f);
        }
    }

    private static Contours contours(View view){
        var plan=ShipDeck.plan(view.tier());
        var obstacles=Shapes.empty();
        var decks=Shapes.empty();
        for(var part:plan.collisionParts()){
            if(part.walkable())decks=Shapes.joinUnoptimized(decks,Shapes.create(part.bounds()),net.minecraft.world.phys.shapes.BooleanOp.OR);
            else obstacles=Shapes.joinUnoptimized(obstacles,Shapes.create(part.bounds()),net.minecraft.world.phys.shapes.BooleanOp.OR);
        }
        if(view.sonar())for(var part:plan.sonarParts())
            obstacles=Shapes.joinUnoptimized(obstacles,Shapes.create(part.bounds()),net.minecraft.world.phys.shapes.BooleanOp.OR);
        if(view.well())for(var part:plan.wellParts())
            obstacles=Shapes.joinUnoptimized(obstacles,Shapes.create(part.bounds()),net.minecraft.world.phys.shapes.BooleanOp.OR);
        return new Contours(edges(obstacles),edges(decks));
    }

    private static java.util.List<Edge> edges(net.minecraft.world.phys.shapes.VoxelShape shape){
        var result=new java.util.ArrayList<Edge>();
        shape.forAllEdges((a,b,c,x,y,z)->result.add(new Edge(new Vec3(a,b,c),new Vec3(x,y,z))));
        return result;
    }

    private static void drawContact(PoseStack pose,VertexConsumer lines,ShipMotion.Trace trace){
        var part=trace.contact().part();
        pose.pushPose();
        var origin=part.pose().origin();
        pose.translate(origin.x,origin.y,origin.z);
        pose.mulPose(Axis.YP.rotationDegrees(-part.pose().yaw()));
        LevelRenderer.renderLineBox(pose,lines,part.bounds(),1,.63f,.12f,1);
        pose.popPose();
        var start=trace.origin().add(trace.wanted()).add(0,.33,0);
        var end=trace.origin().add(trace.moved()).add(0,.33,0);
        if(end.distanceToSqr(start)<1e-8)return;
        line(pose,lines,start,end,1,.68f,.12f,1);
        var back=start.subtract(end).normalize().scale(Math.min(.10,end.distanceTo(start)*.35));
        var wing=back.cross(new Vec3(0,Math.abs(back.y)<.08?1:0,Math.abs(back.y)<.08?0:1)).scale(.56);
        line(pose,lines,end,end.add(back).add(wing),1,.68f,.12f,1);
        line(pose,lines,end,end.add(back).subtract(wing),1,.68f,.12f,1);
    }

    private static void line(PoseStack pose,VertexConsumer lines,Vec3 start,Vec3 end,float r,float g,float b,float a){
        var normal=end.subtract(start).normalize();
        var matrix=pose.last();
        for(var point:new Vec3[]{start,end})
            lines.vertex(matrix.pose(),(float)point.x,(float)point.y,(float)point.z).color(r,g,b,a)
                .normal(matrix.normal(),(float)normal.x,(float)normal.y,(float)normal.z).endVertex();
    }

    /** Returns the bottom screen Y of the active F8 diagnostic box, or 0 when hidden. */
    static int hudBottomY(Minecraft client){
        if((mode==Mode.OFF && logWriter==null) || client==null || client.player==null || client.options.hideGui)return 0;
        if(ShipMotion.snapshot(client.player)==null)return 0;
        return 5 + 5*10 + 6;
    }

    static void hud(net.minecraftforge.client.gui.overlay.ForgeGui gui,net.minecraft.client.gui.GuiGraphics graphics,
                    float partial,int width,int height){
        var client=Minecraft.getInstance();
        if((mode==Mode.OFF && logWriter==null) || client.player==null || client.options.hideGui)return;
        var snap=ShipMotion.snapshot(client.player);
        if(snap==null)return;
        var diff=snap.moved().subtract(snap.wanted());
        String logState=logWriter!=null
            ?String.format(Locale.ROOT,"REC %d/%d",loggedTicks,MAX_LOG_TICKS)
            :"OFF (Shift+F8)";
        String[] lines={
            String.format(Locale.ROOT,"[F8:%s] Ship T%d yaw=%.2f° %s | Log: %s",
                mode.name(),snap.shipTier(),snap.shipYaw(),snap.shipAnchored()?"ANCHORED":"FREE",logState),
            String.format(Locale.ROOT,"Contact: %s [%s] | Src: %s | Res: %d (%d pass)",
                snap.partName(),snap.surfaceType(),snap.source().name(),snap.resolutions(),snap.passes()),
            String.format(Locale.ROOT,"Local: (%+.3f, %+.3f, %+.3f) | Support: %s | onGround=%s vy=%+.4f",
                snap.localPos().x,snap.localPos().y,snap.localPos().z,snap.support(),snap.onGround(),snap.vy()),
            String.format(Locale.ROOT,"Req: (%+.4f, %+.4f, %+.4f) -> Act: (%+.4f, %+.4f, %+.4f) Δ=%.4f",
                snap.wanted().x,snap.wanted().y,snap.wanted().z,
                snap.moved().x,snap.moved().y,snap.moved().z,diff.length()),
            String.format(Locale.ROOT,"Carry: (%+.4f, %+.4f, %+.4f) | ServerCorr: %.4f (2s max %.4f)",
                snap.carryDelta().x,snap.carryDelta().y,snap.carryDelta().z,
                snap.serverCorrection(),snap.recentMaxCorrection())
        };
        int maxW=0;
        for(var line:lines)maxW=Math.max(maxW,client.font.width(line));
        int boxH=lines.length*10+6;
        graphics.fill(5,5,13+maxW,5+boxH,0x9010141c);
        for(int i=0;i<lines.length;i++){
            int color=i==0?0xffe094:i==4 && snap.recentMaxCorrection()>1e-4?0xff7a7a:0xe8eef5;
            graphics.drawString(client.font,lines[i],9,8+i*10,color);
        }
    }

    private static final class Lines extends RenderType {
        private Lines(){
            super("rivercraft_collision_debug",DefaultVertexFormat.POSITION_COLOR_NORMAL,VertexFormat.Mode.LINES,
                4096,false,false,()->{},()->{});
        }
        static final RenderType LAYER=create("rivercraft_collision_debug",DefaultVertexFormat.POSITION_COLOR_NORMAL,
            VertexFormat.Mode.LINES,4096,false,false,CompositeState.builder()
                .setShaderState(RENDERTYPE_LINES_SHADER).setDepthTestState(NO_DEPTH_TEST)
                .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE)
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY).createCompositeState(false));
    }
}
