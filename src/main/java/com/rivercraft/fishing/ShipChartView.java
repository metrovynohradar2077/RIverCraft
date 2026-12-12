package com.rivercraft.fishing;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

final class ShipChartView {
    static final int X=11,Y=48,W=192,H=111;
    private static final double[] SCALES={.17,.27,.43,.67,1.0,1.6,2.4};
    private static final int[] COLOURS={0xff172839,0xff214457,0xff3c747a,0xffbc9e69,0xff7e8865,0xffaba18d};
    private int zoom=2;
    private double centerX,centerZ;
    private boolean initial=true;

    void center(FishingShip ship) {
        if (ship == null) return;
        centerX=ship.getX();centerZ=ship.getZ();initial=false;
    }
    private double scale() { return SCALES[zoom]; }
    private int screenX(double world) { return X+W/2+(int)Math.round((world-centerX)*scale()); }
    private int screenZ(double world) { return Y+H/2+(int)Math.round((world-centerZ)*scale()); }
    boolean contains(double x,double y) { return x>=X && x<X+W && y>=Y && y<Y+H; }
    private static double worldLimit(double value){ return Math.max(-30_000_000,Math.min(30_000_000,value)); }
    void pan(double x,double y) { centerX=worldLimit(centerX-x/scale());centerZ=worldLimit(centerZ-y/scale()); }
    void zoom(double x,double y,double wheel) {
        int next=Math.max(0,Math.min(SCALES.length-1,zoom+(int)Math.signum(wheel)));
        if (next == zoom) return;
        double old=scale();
        zoom=next;
        centerX=worldLimit(centerX+(x-X-W/2)*(1/old-1/scale()));
        centerZ=worldLimit(centerZ+(y-Y-H/2)*(1/old-1/scale()));
    }
    int pointAt(ShipCabinMenu menu,double x,double y) {
        for (int i=0;i<menu.stat(ShipCabinMenu.POINT_COUNT);i++) {
            var p=menu.point(i);
            if (Math.abs(screenX(p.getX()+.5)-x)<=6 && Math.abs(screenZ(p.getZ()+.5)-y)<=6) return i;
        }
        return -1;
    }

    void render(GuiGraphics g,int left,int top,ShipCabinMenu menu) {
        if (initial) center(menu.ship);
        var font=net.minecraft.client.Minecraft.getInstance().font;
        g.enableScissor(left+X,top+Y,left+X+W,top+Y+H);
        g.drawManaged(()->{
            g.fill(left+X,top+Y,left+X+W,top+Y+H,COLOURS[0]);
            for(int j=4;j<H;j+=8) for(int i=4+j%7;i<W;i+=8)
                g.fill(left+X+i,top+Y+j,left+X+i+1,top+Y+j+1,0xff263a49);
            for(var tile:menu.chart.tiles().entrySet()) {
                var p=new ChunkPos(tile.getKey());
                int bx=p.getMinBlockX(),bz=p.getMinBlockZ();
                if (screenX(bx+16)<X || screenX(bx)>X+W || screenZ(bz+16)<Y || screenZ(bz)>Y+H) continue;
                var cell=tile.getValue();
                for(int j=0;j<4;j++) for(int i=0;i<4;) {
                    int start=i, id=Math.min(COLOURS.length-1,Byte.toUnsignedInt(cell[j*4+i++]));
                    while(i<4 && Byte.toUnsignedInt(cell[j*4+i])==id) i++;
                    g.fill(left+screenX(bx+start*4),top+screenZ(bz+j*4),
                        left+screenX(bx+i*4),top+screenZ(bz+(j+1)*4),COLOURS[id]);
                }
            }
            int grid=scale()<.5?64:32;
            int sx=(int)Math.floor((centerX-W*.5/scale())/grid)*grid;
            int sz=(int)Math.floor((centerZ-H*.5/scale())/grid)*grid;
            for(int x=sx;screenX(x)<X+W;x+=grid)
                g.vLine(left+screenX(x),top+Y,top+Y+H,0x3043a6a4);
            for(int z=sz;screenZ(z)<Y+H;z+=grid)
                g.hLine(left+X,left+X+W,top+screenZ(z),0x3043a6a4);
            if (menu.landing != null) {
                int x=left+screenX(menu.landing.getX()+.5),y=top+screenZ(menu.landing.getZ()+.5);
                g.renderOutline(x-3,y-3,7,7,ShipTheme.GOLD);
                g.drawString(font,Ships.msg("map_landing"),x+5,y-9,ShipTheme.GOLD,true);
            }
            int selected=menu.stat(ShipCabinMenu.SELECTED);
            for(int i=0;i<menu.stat(ShipCabinMenu.POINT_COUNT);i++) {
                BlockPos pos=menu.point(i);
                int x=left+screenX(pos.getX()+.5),y=top+screenZ(pos.getZ()+.5);
                int color=i==selected?ShipTheme.TEAL:ShipTheme.INK;
                g.fill(x-2,y-3,x+3,y+2,color);
                if (i==selected || scale()>1) {
                    String label=menu.label(i);
                    g.drawString(font,label.isEmpty()?Integer.toString(i+1):label,x+5,y-8,color,true);
                }
            }
            if (menu.ship != null) {
                var ship=menu.ship;
                int x=left+screenX(ship.getX()),y=top+screenZ(ship.getZ());
                double yaw=Math.toRadians(ship.getYRot()),fx=-Math.sin(yaw),fz=Math.cos(yaw);
                for(int i=0;i<=10;i++){
                    int px=x+(int)Math.round(i*fx),py=y+(int)Math.round(i*fz);
                    g.fill(px-1,py-1,px+2,py+2,ShipTheme.TEAL);
                }
                for(int i=1;i<=4;i++)for(int side:new int[]{-1,1}){
                    int px=x+(int)Math.round((10-i)*fx+side*i*fz),py=y+(int)Math.round((10-i)*fz-side*i*fx);
                    g.fill(px-1,py-1,px+2,py+2,ShipTheme.TEAL);
                }
                g.renderOutline(x-3,y-3,7,7,0xffffffff);
            }
        });
        g.disableScissor();
        g.renderOutline(left+X,top+Y,W,H,0xffb38b59);
        g.drawString(font,Ships.msg("map_north"),left+X+4,top+Y+4,ShipTheme.INK,true);
        int units=scale()<.4?64:scale()>1?16:32;
        int bar=(int)Math.round(units*scale()),end=left+X+W-8,base=top+Y+H-7;
        g.hLine(end-bar,end,base,ShipTheme.INK);
        g.vLine(end-bar,base-3,base,ShipTheme.INK);
        g.vLine(end,base-3,base,ShipTheme.INK);
        g.drawString(font,Ships.msg("map_scale",units),end-font.width(Ships.msg("map_scale",units)),base-13,ShipTheme.INK,true);
    }
}
