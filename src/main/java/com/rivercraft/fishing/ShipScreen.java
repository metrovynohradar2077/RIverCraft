package com.rivercraft.fishing;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class ShipScreen extends AbstractContainerScreen<ShipMenu> {
    private EditBox name;
    private ShipTheme.BrassButton toggle,anchor;
    private int shownTier,shownModules;
    @Override protected void containerTick(){super.containerTick();var s=menu.ship;if(s!=null && (s.tier()!=shownTier || s.getEntityData().get(FishingShip.MODULES)!=shownModules))rebuildWidgets();}
    ShipScreen(ShipMenu menu,Inventory inv,Component title){
        super(menu,inv,title);
        imageWidth=menu.view==ShipMenu.View.HOLD?176:300;
        imageHeight=menu.view==ShipMenu.View.HOLD?menu.inventoryY+80:231;
    }
    private ShipTheme.BrassButton button(int x,int y,int width,String key,int action,Component hint){
        var button=new ShipTheme.BrassButton(leftPos+x,topPos+y,width,17,Ships.msg(key),
            b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action));
        button.setTooltip(Tooltip.create(hint));
        return addRenderableWidget(button);
    }
    @Override protected void init(){
        super.init();toggle=null;anchor=null;name=null;var s=menu.ship;if(s!=null){shownTier=s.tier();shownModules=s.getEntityData().get(FishingShip.MODULES);}
        if(menu.view==ShipMenu.View.HOLD)return;
        boolean inOcean=OceanMaterials.ocean(menu.inventory.player.level());
        if(s!=null && s.tier()>1 && inOcean){
            if(s.has(Ships.Rig.WELL)){
                toggle=button(177,127,117,"well_auto_off",ShipMenu.AUTO_WELL,Ships.msg("well_auto_hint"));
                button(177,146,55,"well_open",ShipMenu.OPEN_WELL,Ships.msg("station_hint_well"));
            }
            button(s.has(Ships.Rig.WELL)?235:177,146,s.has(Ships.Rig.WELL)?59:117,"sonar_open",ShipMenu.OPEN_SONAR,
                Ships.msg(s.has(Ships.Rig.SONAR)?"sonar_help":"sonar_install"));
        }
        if(menu.dock!=null){
            if(s==null||s.tier()<4){
                var price=Component.empty();
                for(var c:menu.cost())price.append(new ItemStack(c.item()).getHoverName()).append(" ×"+c.count()+"\n");
                button(s!=null && s.hasAnchor()?238:177,165,
                    s!=null && s.hasAnchor()?56:117,s==null?"build":"upgrade",0,price);
            }
            if(s!=null){
                button(177,184,57,"repair",2,Ships.msg("repair_hint"));
                if(s.tier()>1)button(237,184,57,"dye",3,Ships.msg("dye_hint"));
                name=new EditBox(font,leftPos+178,topPos+210,87,13,Ships.msg("name"));
                name.setMaxLength(32);name.setValue(s.getName().getString());addRenderableWidget(name);
                addRenderableWidget(new ShipTheme.BrassButton(leftPos+269,topPos+207,24,18,Component.literal("✓"),
                    b->FishingNetwork.rename(menu.containerId,name.getValue())));
            }
        }
        if(s!=null && menu.packAllowed)button(177,207,117,"pack",4,Ships.msg("pack_hint"));
        if(s!=null && inOcean && s.hasAnchor()){
            anchor=button(177,165,menu.dock!=null && s.tier()<4?58:117,"anchor_down",1,Ships.msg("anchor_hint"));
        }
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(name!=null && name.isFocused() && key!=256){if(key==257){FishingNetwork.rename(menu.containerId,name.getValue());setFocused(null);}else name.keyPressed(key,scan,modifiers);return true;}
        return super.keyPressed(key,scan,modifiers);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        int x=leftPos,y=topPos;
        ShipTheme.panel(g,x,y,imageWidth,imageHeight,false);
        if(menu.view!=ShipMenu.View.HOLD)g.fill(x+172,y+26,x+173,y+223,0xff785a40);
        for(var slot:menu.slots)if(slot.isActive()){
            ShipTheme.slot(g,x+slot.x,y+slot.y);
        }
        var ship=menu.ship;
        if(ship!=null && (menu.view==ShipMenu.View.RACK || menu.view==ShipMenu.View.YARD && !ship.has(Ships.Rig.WELL)))
            ShipTheme.meter(g,x+180,y+(menu.view==ShipMenu.View.RACK?61:112),108,8,
            ship.getEntityData().get(FishingShip.HULL)/(double)ship.maxHull(),ShipTheme.TEAL);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        var s=menu.ship;int ivory=0xffeed9a7,muted=0xffb2a69c;
        ShipTheme.fit(g,font,s==null?title:s.getName(),9,9,160,ivory,false);
        ShipTheme.fit(g,font,playerInventoryTitle,9,menu.inventoryY-12,158,muted,false);
        if(s==null){g.drawWordWrap(font,Ships.msg("empty_yard"),9,39,150,ivory);return;}
        if(menu.view==ShipMenu.View.HOLD){
            ShipTheme.fit(g,font,Ships.msg("hold_free",menu.freeCargo(),s.cargo()),9,22,158,muted,false);
            return;
        }
        int hp=s.getEntityData().get(FishingShip.HULL);
        if(menu.view==ShipMenu.View.RACK){
            if(s.rigs()>0)ShipTheme.fit(g,font,Ships.msg("rigs"),13,22,88,muted,false);
            if(s.tier()>=3)ShipTheme.fit(g,font,Ships.msg("portraits"),98,22,68,muted,false);
            if(s.has(Ships.Rig.CHARM))ShipTheme.fit(g,font,Ships.msg("rack_relic"),98,107,68,muted,false);
            ShipTheme.fit(g,font,Ships.msg("rack_title"),180,9,110,ivory,false);
            ShipTheme.fit(g,font,Ships.msg("cabin_hull",hp,s.maxHull()),180,47,110,ivory,false);
            if(s.has(Ships.Rig.WELL)){
                var well=menu.wellStats();
                ShipTheme.fit(g,font,Ships.msg("well"),13,71,84,muted,false);
                ShipTheme.fit(g,font,Ships.msg("well_space",well.slots(),well.fish()),180,101,110,ShipTheme.TEAL,false);
                ShipTheme.fit(g,font,Ships.msg("well_mass",ShipSurvey.number(well.weight())),180,113,110,muted,false);
            }
            return;
        }
        ShipTheme.fit(g,font,Ships.msg("stats",s.tier(),hp,s.maxHull(),Math.round(s.speedScale()*100),s.fishingBonus()),9,22,160,ivory,false);
        if(s.rigs()>0)ShipTheme.fit(g,font,Ships.msg("rigs"),180,9,67,muted,false);
        if(s.has(Ships.Rig.WELL)){
            ShipTheme.fit(g,font,Ships.msg("well"),180,64,108,muted,false);
            var well=menu.wellStats();
            ShipTheme.fit(g,font,Ships.msg("well_space",well.slots(),well.fish()),180,112,110,ShipTheme.TEAL,false);
            ShipTheme.fit(g,font,Ships.msg("well_mass",ShipSurvey.number(well.weight())),180,120,110,muted,false);
        }
        if(s.tier()>=3)ShipTheme.fit(g,font,Ships.msg("portraits"),250,9,41,muted,false);
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        if(toggle!=null){
            toggle.selected=menu.automaticWell();
            toggle.setMessage(Ships.msg(toggle.selected?"well_auto_on":"well_auto_off"));
        }
        if(anchor!=null)anchor.setMessage(Ships.msg(menu.ship.anchored()?"anchor_up":"anchor_down"));
        renderBackground(g);super.render(g,x,y,partial);renderTooltip(g,x,y);
    }
}
