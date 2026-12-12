package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class ShipCabinScreen extends AbstractContainerScreen<ShipCabinMenu> {
    private final ArrayList<ShipTheme.BrassButton> points=new ArrayList<>();
    private final ShipChartView chart=new ShipChartView();
    private ShipTheme.BrassButton auto;
    private EditBox pointName;
    private int editing=-1,fishScroll,journalScroll,journalOverflow;
    private boolean draggingChart,chartMoved;
    private List<Item> fish=List.of();
    private net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> lastBiome;
    private boolean astral;

    ShipCabinScreen(ShipCabinMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=switch(menu.page){case CHART,JOURNAL->304;case SONAR->286;default->236;};
        imageHeight=switch(menu.page){case CHART->232;case JOURNAL->222;case SONAR->184;case REPAIR->147;default->214;};
    }

    @Override protected void init() {
        super.init();
        points.clear();
        switch(menu.page){
            case CHART -> {
                for(int i=0;i<ShipLog.MAX_POINTS;i++)
                    points.add(button(207,53+i*13,85,12,Component.literal(Integer.toString(i+1)),ShipCabinMenu.POINT+i));
                button(11,189,60,"chart_mark",ShipCabinMenu.MARK);
                button(74,189,59,"chart_start",ShipCabinMenu.START);
                button(136,189,59,"chart_forget",ShipCabinMenu.FORGET);
                button(11,207,83,"chart_bind",ShipCabinMenu.BIND);
                addRenderableWidget(new ShipTheme.BrassButton(leftPos+98,topPos+207,97,16,Ships.msg("map_center"),b->chart.center(menu.ship)));
                button(207,207,85,"chart_flag",ShipCabinMenu.FLAG);
                pointName=new EditBox(font,leftPos+207,topPos+160,65,15,Ships.msg("map_name"));
                pointName.setMaxLength(32);
                pointName.setHint(Ships.msg("map_name"));
                addRenderableWidget(pointName);
                var save=new ShipTheme.BrassButton(leftPos+274,topPos+160,18,15,Component.literal("✓"),b->saveName());
                save.setTooltip(Tooltip.create(Ships.msg("map_save_name")));
                addRenderableWidget(save);
            }
            case REPAIR -> button(18,112,110,"cabin_repair_action",ShipCabinMenu.REPAIR);
            case WELL -> {
                button(26,92,56,"well_species",ShipCabinMenu.SORT);
                button(90,92,56,"well_weight",ShipCabinMenu.SORT+1);
                button(154,92,56,"well_rarity",ShipCabinMenu.SORT+2);
                auto=button(26,43,184,"well_auto_off",ShipCabinMenu.AUTO);
                auto.setTooltip(Tooltip.create(Ships.msg("well_auto_hint")));
            }
            default -> {}
        }
        refreshWidgets();
    }

    static void acceptLabels(FishingNetwork.ChartLabels msg) {
        var player=Minecraft.getInstance().player;
        if (player!=null && player.containerMenu instanceof ShipCabinMenu menu && menu.containerId==msg.menu())
            menu.labels=msg.labels();
    }

    private ShipTheme.BrassButton button(int x,int y,int w,String key,int id) {
        return button(x,y,w,16,Ships.msg(key),id);
    }
    private ShipTheme.BrassButton button(int x,int y,int w,int h,Component label,int id) {
        return addRenderableWidget(new ShipTheme.BrassButton(leftPos+x,topPos+y,w,h,label,b->send(id)));
    }
    private void send(int id) {
        if(minecraft!=null && minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
    }
    private void saveName() {
        int index=menu.stat(ShipCabinMenu.SELECTED);
        if(index>=0 && index<menu.stat(ShipCabinMenu.POINT_COUNT)){
            FishingNetwork.renamePoint(menu.containerId,index,pointName.getValue());
            pointName.setFocused(false);
            setFocused(null);
        }
    }

    @Override protected void containerTick(){
        super.containerTick();
        refreshWidgets();
    }

    private void refreshWidgets() {
        if(auto!=null){
            auto.selected=menu.stat(ShipCabinMenu.AUTO_WELL)!=0;
            auto.setMessage(Ships.msg(auto.selected?"well_auto_on":"well_auto_off"));
        }
        if(menu.page == ShipCabinMenu.Page.SONAR) refreshFish();
        if(menu.page != ShipCabinMenu.Page.CHART) return;
        int selected=menu.stat(ShipCabinMenu.SELECTED);
        int count=menu.stat(ShipCabinMenu.POINT_COUNT);
        for(int i=0;i<points.size();i++){
            var button=points.get(i);
            button.selected=i==selected && i<count;
            button.active=i<count;
            var label=menu.label(i);
            button.setMessage(Component.literal((i+1)+(label.isEmpty()?"":"  "+label)));
            if(i<count){
                var pos=menu.point(i);
                button.setTooltip(Tooltip.create(Component.literal(label).append(label.isEmpty()?"":"\n")
                    .append(Ships.msg("compass_target",pos.getX(),pos.getZ()))));
            }else button.setTooltip(null);
        }
        if(pointName!=null){
            pointName.setEditable(selected>=0 && selected<count);
            if(editing!=selected || !pointName.isFocused()){
                editing=selected;
                var next=menu.label(editing);
                if(!next.equals(pointName.getValue()))pointName.setValue(next);
            }
        }
    }

    private void refreshFish() {
        var ship=menu.ship;
        if(ship==null)return;
        var level=ship.level();
        var p=ship.blockPosition();
        boolean nowAstral=level.getFluidState(p).getFluidType()==ForgottenOcean.TYPE.get()
            || level.getFluidState(p.below()).getFluidType()==ForgottenOcean.TYPE.get();
        var biome=level.getBiome(p);
        if(biome.equals(lastBiome) && astral==nowAstral)return;
        lastBiome=biome;astral=nowAstral;
        if(!astral){fish=List.of();return;}
        var catalogue=new ArrayList<>(FishingSessions.oceanSpecies(biome,true));
        for(var item:FishingSessions.oceanSpecies(biome,false)) if(!catalogue.contains(item))catalogue.add(item);
        fish=catalogue;
        fishScroll=0;
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        ShipTheme.panel(g,leftPos,topPos,imageWidth,imageHeight,menu.page==ShipCabinMenu.Page.GALLEY);
        if(menu.page == ShipCabinMenu.Page.CHART)chart.render(g,leftPos,topPos,menu);
        for(var slot:menu.slots)ShipTheme.slot(g,leftPos+slot.x,topPos+slot.y);
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        line(g,title,12,9,imageWidth-24,ShipTheme.GOLD);
        if(menu.ship==null)return;
        switch(menu.page){
            case CHART -> chartLabels(g);
            case JOURNAL -> journal(g);
            case SONAR -> sonar(g);
            case REPAIR -> {
                int hull=menu.ship.getEntityData().get(FishingShip.HULL);
                g.renderFakeItem(new ItemStack(OceanMaterials.RESIN.get()),20,36);
                line(g,Ships.msg("cabin_repair_price"),43,40,180,ShipTheme.INK);
                line(g,Ships.msg("cabin_hull",hull,menu.ship.maxHull()),18,69,200,ShipTheme.TEAL);
                ShipTheme.meter(g,18,84,199,12,hull/(double)menu.ship.maxHull(),ShipTheme.TEAL);
            }
            case WELL -> {
                var well=ShipMenu.wellStats(menu.slots,0);
                line(g,Ships.msg("well_space",well.slots(),well.fish()),26,24,184,ShipTheme.TEAL);
                line(g,Ships.msg("well_mass",ShipSurvey.number(well.weight())),26,34,184,ShipTheme.MUTED);
                line(g,playerInventoryTitle,36,115,186,ShipTheme.MUTED);
            }
            case CABINET -> {
                int used=0;
                for(int i=0;i<FishingShip.CABINET_SIZE && i<menu.slots.size();i++)if(menu.slots.get(i).hasItem())used++;
                line(g,Ships.msg("cabinet_space",used,FishingShip.CABINET_SIZE),36,28,164,ShipTheme.TEAL);
                line(g,Ships.msg("cabinet_hint"),36,42,164,ShipTheme.MUTED);
                line(g,playerInventoryTitle,36,115,186,ShipTheme.MUTED);
            }
            case GALLEY -> galley(g);
        }
    }

    private void galley(GuiGraphics g) {
        var meal=menu.meal();
        line(g,meal.isEmpty()?Ships.msg("galley_idle"):meal.getHoverName(),14,33,208,ShipTheme.TEAL);
        line(g,Ships.msg("cabin_ingredients"),20,53,116,ShipTheme.INK);
        line(g,Ships.msg("cabin_result"),175,53,53,ShipTheme.INK);
        line(g,Ships.msg("cabin_fuel"),43,98,75,ShipTheme.INK);
        int progress=menu.stat(ShipCabinMenu.PROGRESS);
        boolean lit=menu.stat(ShipCabinMenu.FIRE)!=0;
        ShipTheme.meter(g,138,75,53,8,progress/100.0,lit?0xffefaa64:ShipTheme.TEAL);
        if(lit)g.renderFakeItem(new ItemStack(Items.FIRE_CHARGE),125,92);
        line(g,Component.literal(progress+"%"),145,95,40,lit?ShipTheme.GOLD:ShipTheme.MUTED);
        line(g,playerInventoryTitle,36,115,186,ShipTheme.MUTED);
    }

    private void chartLabels(GuiGraphics g) {
        var ship=menu.ship;
        double dx=ship.getX()-ship.xo,dz=ship.getZ()-ship.zo;
        int heading=dx*dx+dz*dz<.0001?Math.floorMod(Math.round(ship.getYRot())+180,360):bearing(dx,dz);
        line(g,Ships.msg("chart_position",ship.getBlockX(),ship.getBlockZ(),heading,ShipSurvey.number(20*Math.hypot(dx,dz))),11,25,282,ShipTheme.TEAL);
        line(g,Ships.msg("cabin_depth",Math.max(0,menu.stat(ShipCabinMenu.DEPTH)),ShipSurvey.biome(ship)),11,36,190,ShipTheme.MUTED);
        line(g,Ships.msg("map_points"),207,36,85,ShipTheme.GOLD);
        line(g,Ships.msg("map_hint"),11,163,192,ShipTheme.MUTED);
        int chosen=menu.stat(ShipCabinMenu.SELECTED);
        if(chosen>=0 && chosen<menu.stat(ShipCabinMenu.POINT_COUNT)){
            var point=menu.point(chosen);
            double x=point.getX()+.5-ship.getX(),z=point.getZ()+.5-ship.getZ();
            line(g,Ships.msg("chart_destination",point.getX(),point.getZ(),bearing(x,z),Math.round(Math.hypot(x,z))),
                11,176,192,ShipTheme.INK);
        }
        int emblem=ShipFlags.valid(ship.getEntityData().get(FishingShip.FLAG));
        g.blit(ShipFlags.texture(emblem),207,180,32,20,0,0,32,20,32,20);
        line(g,Ships.msg("chart_emblem_"+emblem),242,186,50,ShipTheme.GOLD);
    }

    private void journal(GuiGraphics g) {
        ShipTheme.paper(g,9,26,286,187);
        g.fillGradient(148,28,156,210,0x49654534,0x77654534);
        var report=menu.report;
        if(report.size()<6)return;
        g.enableScissor(leftPos+12,topPos+30,leftPos+292,topPos+207);
        int left=33-journalScroll,right=left;
        left=section(g,17,left,Items.WRITABLE_BOOK,"journal_vessel",report.get(0));
        left=section(g,17,left,Items.COMPASS,"journal_voyage",report.get(1));
        left=section(g,17,left,Items.IRON_PICKAXE,"journal_repairs",report.get(5));
        right=section(g,160,right,Items.FISHING_ROD,"journal_fishing",report.get(2));
        right=section(g,160,right,Items.GOLD_NUGGET,"journal_records",report.get(3),report.get(4));
        g.disableScissor();
        journalOverflow=Math.max(0,Math.max(left,right)+journalScroll-211);
        if(journalOverflow>0)g.fill(288,34+150*journalScroll/journalOverflow,290,46+150*journalScroll/journalOverflow,0xff80674c);
    }

    private int section(GuiGraphics g,int x,int y,Item icon,String key,Component... contents) {
        g.renderFakeItem(new ItemStack(icon),x,y);
        line(g,Ships.msg(key),x+20,y+4,104,ShipTheme.PAPER_INK);
        g.hLine(x+20,x+109,y+14,0xff9a7053);
        y+=19;
        for(var content:contents){
            for(var wrapped:font.split(content,120)){
                g.drawString(font,wrapped,x+3,y,ShipTheme.PAPER_INK,false);
                y+=10;
            }
            y+=4;
        }
        return y+8;
    }

    private void sonar(GuiGraphics g) {
        int depth=menu.stat(ShipCabinMenu.DEPTH);
        var ship=menu.ship;
        line(g,Ships.msg("cabin_depth",Math.max(0,depth),ShipSurvey.biome(ship)),12,28,259,ShipTheme.TEAL);
        g.fillGradient(14,48,104,153,0xff1e5a67,0xff121c34);
        for(int i=0;i<=4;i++){
            int y=50+i*24;
            g.hLine(18,102,y,0x504eafa6);
            line(g,Component.literal(Integer.toString(i*16)),18,y+2,27,ShipTheme.MUTED);
        }
        int floor=51+(int)Math.round(Math.min(64,Math.max(0,depth))*1.49);
        g.fill(48,floor,99,150,0xff91816a);
        g.hLine(47,100,floor,ShipTheme.GOLD);
        g.vLine(72,50,floor,ShipTheme.TEAL);
        if(depth>=0 && depth<5)line(g,Ships.msg("cabin_shallow"),14,164,258,ShipTheme.GOLD);
        if(!astral){
            g.drawWordWrap(font,Ships.msg("sonar_no_water"),116,56,146,ShipTheme.INK);
            return;
        }
        line(g,Ships.msg("sonar_all"),116,50,152,ShipTheme.GOLD);
        for(int i=0;i<28 && i+fishScroll*7<fish.size();i++){
            int x=116+i%7*21,y=67+i/7*21;
            ShipTheme.slot(g,x,y);
            g.renderFakeItem(new ItemStack(fish.get(i+fishScroll*7)),x,y);
        }
        double rare=(ship.rareWeightFactor()-1)*100;
        line(g,Ships.msg("sonar_bonus",ship.fishingBonus(),Math.round(rare)),116,154,155,ShipTheme.MUTED);
    }

    private static int bearing(double east,double south) {
        return Math.floorMod((int)Math.round(Math.toDegrees(Math.atan2(east,-south))),360);
    }

    private void line(GuiGraphics g,Component text,int x,int y,int width,int color) {
        ShipTheme.fit(g,font,text,x,y,width,color,false);
    }

    @Override public boolean mouseClicked(double x,double y,int key) {
        if(menu.page==ShipCabinMenu.Page.CHART && key==0 && chart.contains(x-leftPos,y-topPos)){
            draggingChart=true;chartMoved=false;return true;
        }
        return super.mouseClicked(x,y,key);
    }
    @Override public boolean mouseDragged(double x,double y,int key,double dx,double dy) {
        if(draggingChart && key==0){
            chartMoved|=dx!=0 || dy!=0;
            chart.pan(dx,dy);return true;
        }
        return super.mouseDragged(x,y,key,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int key) {
        if(draggingChart && key==0){
            draggingChart=false;
            if(!chartMoved && chart.contains(x-leftPos,y-topPos)){
                int selected=chart.pointAt(menu,x-leftPos,y-topPos);
                if(selected>=0)send(ShipCabinMenu.POINT+selected);
            }
            return true;
        }
        return super.mouseReleased(x,y,key);
    }
    @Override public boolean mouseScrolled(double x,double y,double delta) {
        if(menu.page==ShipCabinMenu.Page.CHART && chart.contains(x-leftPos,y-topPos)){
            chart.zoom(x-leftPos,y-topPos,delta);return true;
        }
        if(menu.page==ShipCabinMenu.Page.SONAR){
            fishScroll=Math.max(0,Math.min(Math.max(0,(fish.size()+6)/7-4),fishScroll-(int)Math.signum(delta)));
            return true;
        }
        if(menu.page==ShipCabinMenu.Page.JOURNAL){
            journalScroll=Math.max(0,Math.min(journalOverflow,journalScroll-20*(int)Math.signum(delta)));
            return true;
        }
        return super.mouseScrolled(x,y,delta);
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if(pointName!=null && pointName.isFocused() && key!=256 && key!=258) {
            if(key==257 || key==335)saveName();
            else pointName.keyPressed(key,scan,modifiers);
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        renderBackground(g);
        super.render(g,x,y,partial);
        renderTooltip(g,x,y);
        if(menu.page==ShipCabinMenu.Page.CHART && menu.ship!=null
            && x>=leftPos+207 && x<leftPos+293 && y>=topPos+180 && y<topPos+201)
            g.renderTooltip(font,Ships.msg("chart_emblem_"+ShipFlags.valid(menu.ship.getEntityData().get(FishingShip.FLAG))),x,y);
        if(menu.page==ShipCabinMenu.Page.SONAR){
            for(int i=0;i<28 && i+fishScroll*7<fish.size();i++){
                int ix=leftPos+116+i%7*21,iy=topPos+67+i/7*21;
                if(x>=ix && x<ix+16 && y>=iy && y<iy+16)
                    g.renderTooltip(font,new ItemStack(fish.get(i+fishScroll*7)),x,y);
            }
        }
        if(menu.page==ShipCabinMenu.Page.GALLEY){
            var slot=getSlotUnderMouse();
            if(slot!=null && !slot.hasItem()){
                int index=slot.index;
                if(index<=ShipGalley.RESULT)g.renderTooltip(font,Ships.msg(index==ShipGalley.FUEL?"galley_hint_fuel":
                    index==ShipGalley.RESULT?"galley_hint_result":"galley_hint_ingredient"),x,y);
            }
        }
    }
}
