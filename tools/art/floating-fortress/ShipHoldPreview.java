package com.rivercraft.fishing;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.AABB;

/** Plans drawn from the same lower-deck bounds as the renderer and collisions. */
public final class ShipHoldPreview {
    private static final Color BACKGROUND=new Color(0x121a23);
    private static final Color IVORY=new Color(0xf2e7d4);
    private static final Color MUTED=new Color(0xa6babf);
    private static final Color BRASS=new Color(0xf5cb7e);
    private static final Map<ShipHold.Room,Color> ROOMS=Map.of(
        ShipHold.Room.CREW,new Color(0x357576),ShipHold.Room.GALLEY,new Color(0x855439),
        ShipHold.Room.MESS,new Color(0x674a70),ShipHold.Room.CARGO,new Color(0x5e673e),
        ShipHold.Room.WORKSHOP,new Color(0x3b6080));
    private static final Map<ShipHold.Room,String> TITLES=Map.of(ShipHold.Room.CREW,"Койки",
        ShipHold.Room.GALLEY,"Камбуз",ShipHold.Room.MESS,"Столовая",
        ShipHold.Room.CARGO,"Грузовой склад",ShipHold.Room.WORKSHOP,"Мастерская");
    private static final int WIDTH=1380,HEIGHT=580, CENTER=315;

    private final Graphics2D g;
    private final ShipDeck.Plan plan;
    private final double scale;

    private ShipHoldPreview(Graphics2D graphics,ShipDeck.Plan plan) {
        this.g=graphics;
        this.plan=plan;
        this.scale=(WIDTH-120)/(plan.halfLength()*2);
    }

    public static void main(String[] args) throws IOException {
        var directory=Path.of(args[0]);
        Files.createDirectories(directory);
        for(int tier:new int[]{3,4}){
            var image=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB);
            var graphics=image.createGraphics();
            try{new ShipHoldPreview(graphics,ShipDeck.plan(tier)).draw();}
            finally{graphics.dispose();}
            ImageIO.write(image,"PNG",directory.resolve("lower-deck-"+tier+".png").toFile());
        }
    }

    private int x(double z){return (int)Math.round(WIDTH*.5+z*scale);}
    private int y(double horizontal){return (int)Math.round(CENTER+horizontal*scale);}

    private void rectangle(double minX,double minZ,double maxX,double maxZ,Color color){
        g.setColor(color);
        g.fillRect(x(minZ),y(minX),Math.max(1,x(maxZ)-x(minZ)),Math.max(1,y(maxX)-y(minX)));
    }

    private void rectangle(AABB b,Color color){rectangle(b.minX,b.minZ,b.maxX,b.maxZ,color);}

    private void word(String text,int x,int y,int size,Color color,boolean bold){
        g.setFont(new Font(Font.DIALOG,bold?Font.BOLD:Font.PLAIN,size));
        g.setColor(color);
        g.drawString(text,x,y);
    }

    private void centered(String text,int x,int y,int size,Color color,boolean bold){
        g.setFont(new Font(Font.DIALOG,bold?Font.BOLD:Font.PLAIN,size));
        word(text,x-g.getFontMetrics().stringWidth(text)/2,y,size,color,bold);
    }

    private void draw(){
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(BACKGROUND);
        g.fillRect(0,0,WIDTH,HEIGHT);
        var layout=plan.interior();
        String ship=plan.tier()==3?"Странник бездны":"Полуночный корсар";
        word(ship,55,67,38,IVORY,true);
        word("Нижняя палуба  ·  RiverCraft 7.2.7",58,103,22,MUTED,false);
        word("КОРМА",58,155,15,BRASS,true);
        word("НОС",WIDTH-95,155,15,BRASS,true);

        for(var section:plan.footprint()){
            rectangle(section,new Color(0x72513b));
            rectangle(section.minX+.18,section.minZ,section.maxX-.18,section.maxZ,new Color(0x2d3b42));
            for(var room:layout.rooms()){
                double aft=Math.max(room.aft(),section.minZ),bow=Math.min(room.bow(),section.maxZ);
                if(bow<=aft)continue;
                double left=room.side()>0?.42:section.minX+.20;
                double right=room.side()<0?-.42:section.maxX-.20;
                rectangle(left,aft,right,bow,ROOMS.get(room.room()).darker());
            }
        }
        g.setColor(new Color(0x849b9e));
        g.setStroke(new BasicStroke(1.1f,BasicStroke.CAP_BUTT,BasicStroke.JOIN_MITER,10,new float[]{7,6},0));
        g.drawLine(x(-plan.halfLength()+.35),CENTER,x(plan.halfLength()-.35),CENTER);
        g.setStroke(new BasicStroke(1));
        for(var piece:layout.solid()){
            var b=piece.bounds();
            if(b.getXsize()>1.35 && b.minY>ShipDeck.HOLD_FLOOR+1.8)continue;
            rectangle(b,new Color(piece.material()==ShipDeck.PLANKS?0xa77854:0x805942));
        }
        for(var shelf:layout.shelves())rectangle(shelf,new Color(0xb98d69));
        int index=1;
        for(var berth:layout.berths()){
            rectangle(berth,new Color(0x6bb6af));
            centered(Integer.toString(index++),x(berth.getCenter().z),y(berth.getCenter().x)+5,13,BACKGROUND,true);
        }
        for(var chest:layout.chests())rectangle(chest,BRASS);
        rectangle(layout.galley(),new Color(0xe39c6c));
        rectangle(layout.workbench(),new Color(0x9ebfe8));
        for(var lamp:layout.lanterns()){
            var p=lamp.getCenter();
            g.setColor(BRASS);
            g.fillOval(x(p.z)-3,y(p.x)-3,6,6);
        }
        rectangle(-ShipDeck.HATCH_HALF_WIDTH,ShipDeck.HATCH_AFT,
            ShipDeck.HATCH_HALF_WIDTH,ShipDeck.HATCH_FORE,new Color(0x77b6d3));
        centered("Люк",x((ShipDeck.HATCH_AFT+ShipDeck.HATCH_FORE)*.5),CENTER-35,15,IVORY,true);
        for(var room:layout.rooms()){
            int labelY=room.side()<0?190:445;
            if(plan.tier()==3 && room.side()==0)labelY=190;
            int labelX=x((room.aft()+room.bow())*.5);
            int edgeY=room.side()<0||labelY==190?233:402;
            g.setColor(ROOMS.get(room.room()).brighter());
            g.drawLine(labelX,labelY==190?201:423,labelX,edgeY);
            centered(TITLES.get(room.room()),labelX,labelY,17,IVORY,true);
        }
        word("1–4   Койки     •     Золотые прямоугольники   Сундуки общего трюма     •     Пунктир   Центральный проход",
            58,508,17,IVORY,false);
        word("План по границам из ShipDeck и ShipHold. Настенные полки показаны поверх мебели.",58,540,15,MUTED,false);
    }
}
