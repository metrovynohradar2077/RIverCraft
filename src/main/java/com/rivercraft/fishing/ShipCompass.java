package com.rivercraft.fishing;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

final class ShipCompass extends Item {
    private static final String TARGET = "OceanDestination";
    ShipCompass() { super(new Properties().stacksTo(1)); }

    static void bind(ItemStack compass, BlockPos pos) {
        compass.getOrCreateTag().putLong(TARGET,pos.asLong());
    }

    static GlobalPos target(ItemStack compass) {
        return compass.getTag() != null && compass.getTag().contains(TARGET,4)
            ? GlobalPos.of(ForgottenOcean.LEVEL,BlockPos.of(compass.getTag().getLong(TARGET))) : null;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!OceanMaterials.ocean(level)) {
            Ships.oceanRequired(player);
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            if (player.isShiftKeyDown()) bind(stack,player.blockPosition());
            var point = target(stack);
            player.displayClientMessage(point == null ? Ships.msg("compass_help")
                : Ships.msg("compass_target",point.pos().getX(),point.pos().getZ()),true);
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack,Level level,java.util.List<Component> lines,TooltipFlag flag) {
        lines.add(Ships.msg("compass_help"));
        var point = target(stack);
        if (point != null) lines.add(Ships.msg("compass_target",point.pos().getX(),point.pos().getZ()));
    }
}
