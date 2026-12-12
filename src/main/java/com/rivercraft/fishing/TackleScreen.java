package com.rivercraft.fishing;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class TackleScreen extends AbstractContainerScreen<TackleMenu> {
    private static final ResourceLocation ART=new ResourceLocation(RiverCraft.ID,"textures/gui/tackle.png");
    public TackleScreen(TackleMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176; imageHeight = 216; inventoryLabelY = 122;
    }
    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.blit(ART,x,y,0,0,imageWidth,imageHeight,imageWidth,imageHeight);
        for (int i = 0; i < menu.slots.size(); i++) {
            var s = menu.slots.get(i); int sx = x + s.x, sy = y + s.y;
            g.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xff8b6943);
            g.fill(sx, sy, sx + 16, sy + 16, 0xff100e16);
            g.fill(sx, sy + 16, sx + 17, sy + 17, 0xff49382e);
            g.fill(sx + 16, sy, sx + 17, sy + 17, 0xff49382e);
        }
    }
    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font,title,16,7,0xfff1d39b,false);
        g.drawString(font,playerInventoryTitle,8,inventoryLabelY,0xffb4a69a,false);
        for (Gear.Kind kind : Gear.Kind.values()) g.drawString(font, Component.translatable("rivercraft.slot." + kind.name().toLowerCase(java.util.Locale.ROOT)), 25, 27 + kind.ordinal() * 19, 0xfff1e6d2, false);
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g); super.render(g, mouseX, mouseY, partial); renderTooltip(g, mouseX, mouseY);
    }
}
