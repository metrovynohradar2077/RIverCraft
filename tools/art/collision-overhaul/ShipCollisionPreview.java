package com.rivercraft.fishing;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Section drawings from the exact yaw-zero voxel shapes used by the movement hook. */
public final class ShipCollisionPreview {
    private static final Color BG=new Color(0x131c26), INK=new Color(0xf6ebd5), SUB=new Color(0x9fb7c1);
    private static final Color RED=new Color(0xdd645e),GREEN=new Color(0x559f76),BLUE=new Color(0x6cc8ed),YELLOW=new Color(0xe6c275);
    private static final int WIDTH=1320,HEIGHT=905;
    private static final String[] NAMES={"Рыбацкая шлюпка","Рыбацкий катер","Странник бездны","Полуночный корсар"};
    private final Graphics2D g;
    private final ShipDeck.Plan plan;
    private final ArrayList<VoxelShape> obstacles=new ArrayList<>(),decks=new ArrayList<>();
    private final double scale,length;

    private ShipCollisionPreview(Graphics2D g,int tier){
        this.g=g;
        plan=ShipDeck.plan(tier);
        length=plan.halfLength();
        scale=Math.min(101,1160/(length*2));
        ShipCollision.collect(plan,new ShipDeck.Pose(Vec3.ZERO,0),
            new AABB(-24,-5,-24,24,20,24),tier>1,tier>1,obstacles,decks);
    }

    public static void main(String[] args)throws Exception{
        var directory=Path.of(args[0]);
        Files.createDirectories(directory);
        for(int tier=1;tier<=4;tier++){
            var image=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB);
            var graphics=image.createGraphics();
            try{new ShipCollisionPreview(graphics,tier).draw();}
            finally{graphics.dispose();}
            ImageIO.write(image,"PNG",directory.resolve("ship-"+tier+".png").toFile());
        }
    }

    private void label(String text,int x,int y,int size,Color color,boolean bold){
        g.setFont(new Font(Font.DIALOG,bold?Font.BOLD:Font.PLAIN,size));
        g.setColor(color);
        g.drawString(text,x,y);
    }

    private int z(double z){return (int)Math.round(WIDTH*.5+z*scale);}
    private int x(double x,int center){return (int)Math.round(center+x*Math.min(scale,96/plan.halfWidth()));}
    private static int y(double elevation,int bottom){return (int)Math.round(bottom-elevation*13);}

    private void fill(int x0,int y0,int x1,int y1,Color color){
        g.setColor(color);
        g.fillRect(x0,y0,Math.max(1,x1-x0),Math.max(1,y1-y0));
    }

    private void frame(int x0,int y0,int x1,int y1,Color color){
        g.setColor(color);
        g.drawRect(x0,y0,Math.max(1,x1-x0),Math.max(1,y1-y0));
    }

    private void draw(){
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        fill(0,0,WIDTH,HEIGHT,BG);
        label(NAMES[plan.tier()-1],65,65,38,INK,true);
        label("Физические коллизии  ·  RiverCraft 7.2.7.1",67,101,20,SUB,false);
        int deckCenter=plan.tier()>=3?261:297;
        label("Вид сверху   /   Главная палуба",66,148,20,INK,true);
        top(deckCenter,ShipDeck.floor(plan.tier()));
        if(plan.tier()>=3){
            label("Вид сверху   /   Нижняя палуба",66,394,20,INK,true);
            top(507,ShipDeck.HOLD_FLOOR);
        }else{
            label("Корма",z(-length),deckCenter+143,16,SUB,false);
            label("Нос",z(length)-26,deckCenter+143,16,SUB,false);
        }
        label("Продольный разрез   /   Через центр корпуса",66,657,20,INK,true);
        section(817);
        legend();
    }

    private void top(int center,double floor){
        for(var shape:decks){
            var b=shape.bounds();
            if(b.maxY>=floor-.001 && b.maxY<=floor+.001)
                fill(z(b.minZ),x(b.minX,center),z(b.maxZ),x(b.maxX,center),GREEN.darker().darker());
        }
        for(var shape:obstacles){
            var b=shape.bounds();
            if(b.maxY>floor+.03 && b.minY<floor+1.8)
                fill(z(b.minZ),x(b.minX,center),z(b.maxZ),x(b.maxX,center),RED);
        }
        for(var station:ShipDeck.Station.values()){
            if(!station.available(plan,plan.tier()))continue;
            var zone=plan.stations().get(station.ordinal());
            if(zone.maxY>floor+.10 && zone.minY<floor+1.6)
                frame(z(zone.minZ),x(zone.minX,center),z(zone.maxZ),x(zone.maxX,center),BLUE);
        }
        g.setStroke(new BasicStroke(1,BasicStroke.CAP_BUTT,BasicStroke.JOIN_MITER,10,new float[]{7,6},0));
        frame(z(-length),x(-plan.halfWidth(),center),z(length),x(plan.halfWidth(),center),YELLOW);
        g.setStroke(new BasicStroke(1));
    }

    private void section(int bottom){
        for(var shapes:java.util.List.of(obstacles,decks)){
            Color color=shapes==decks?GREEN:RED;
            for(var shape:shapes){
                var b=shape.bounds();
                if(b.minX<=.001 && b.maxX>=-.001)
                    fill(z(b.minZ),y(b.maxY,bottom),z(b.maxZ),y(b.minY,bottom),color);
            }
        }
        for(var station:ShipDeck.Station.values()){
            if(!station.available(plan,plan.tier()))continue;
            var zone=plan.stations().get(station.ordinal());
            if(zone.minX<.001 && zone.maxX>-.001)
                frame(z(zone.minZ),y(zone.maxY,bottom),z(zone.maxZ),y(zone.minY,bottom),BLUE);
        }
        frame(z(-length),y(ShipGeometry.PHYSICS_HEIGHT,bottom),z(length),y(0,bottom),YELLOW);
    }

    private void legend(){
        int x=66,y=865;
        fill(x,y-13,x+15,y+2,RED);label("Препятствия",x+23,y,16,INK,false);
        fill(x+202,y-13,x+217,y+2,GREEN);label("Настил и ступени",x+225,y,16,INK,false);
        frame(x+439,y-13,x+454,y+2,BLUE);label("Зоны взаимодействия",x+462,y,16,INK,false);
        frame(x+745,y-13,x+760,y+2,YELLOW);label("Общие габариты сущности",x+768,y,16,INK,false);
    }
}
