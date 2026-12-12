package com.rivercraft.fishing;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

public final class TackleRod extends FishingRodItem {
    public final double power, cast;
    public final String style;
    public TackleRod(double power, double cast, String style, int durability) {
        super(properties(style, durability));
        this.power = power; this.cast = cast; this.style = style;
    }
    private static Properties properties(String style, int durability) {
        Properties props = new Properties().durability(durability);
        return style.equals("infernal") ? props.fireResistant() : props;
    }
    @Override public int getEnchantmentValue() { return 12; }
    @Override public boolean canPerformAction(ItemStack stack, net.minecraftforge.common.ToolAction action) {
        return action == net.minecraftforge.common.ToolActions.FISHING_ROD_CAST || super.canPerformAction(stack, action);
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack rod = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.fail(rod);
        if (player instanceof ServerPlayer server) {
            if (player.fishing != null) {
                FishingSessions.interact(server, rod);
            } else if (player.isShiftKeyDown()) {
                NetworkHooks.openScreen(server, new SimpleMenuProvider((id, inv, p) -> new TackleMenu(id, inv, rod), Component.translatable("rivercraft.menu")));
            } else {
                FishingSessions.cast(server, rod, this);
            }
        }
        return InteractionResultHolder.sidedSuccess(rod, level.isClientSide());
    }
    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("rivercraft.power", power).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("rivercraft.profile." + style).withStyle(ChatFormatting.GRAY));
        for (Gear.Kind kind : Gear.Kind.values()) {
            ItemStack part = Gear.get(stack, kind);
            lines.add(Component.translatable("rivercraft.slot." + kind.name().toLowerCase(java.util.Locale.ROOT)).append(": ")
                .append(part.isEmpty() ? Component.translatable("rivercraft.empty") : part.getHoverName().copy().append(" x" + part.getCount())).withStyle(ChatFormatting.GRAY));
        }
        if (style.equals("void")) lines.add(Component.translatable("rivercraft.void.requirements").withStyle(ChatFormatting.LIGHT_PURPLE));
        if (style.equals("infernal")) lines.add(Component.translatable("rivercraft.lava.requirements").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("rivercraft.enchant.hint").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("rivercraft.open_hint").withStyle(ChatFormatting.YELLOW));
    }
}
