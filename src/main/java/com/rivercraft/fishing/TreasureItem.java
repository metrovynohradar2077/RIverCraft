package com.rivercraft.fishing;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class TreasureItem extends Item {
    public TreasureItem() { super(new Properties().stacksTo(64).rarity(Rarity.UNCOMMON)); }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack chest = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.success(chest);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.pass(chest);
        int portrait = TreasureRoll.portrait(p.getRandom().nextInt(TreasureRoll.PORTRAIT_DENOMINATOR));
        ItemStack reward = new ItemStack(RiverCraft.portraitAt(portrait));
        // Chat, not the action bar. This is a joke, not a gameplay restriction.
        p.displayClientMessage(Component.translatable(portrait < 0 ? "rivercraft.treasure.denied" : "rivercraft.treasure.found")
            .withStyle(portrait < 0 ? ChatFormatting.RED : ChatFormatting.GOLD), false);
        // The server decides once. The client receives a copy for display only.
        // Inventory.add may mutate the reward stack, so snapshot it first.
        ItemStack preview = reward.copy();
        if (!p.getAbilities().instabuild && chest.getCount() == 1) {
            FishingNetwork.revealTreasure(p, preview);
            return InteractionResultHolder.consume(reward);
        }
        if (!p.getAbilities().instabuild) chest.shrink(1);
        if (!p.getInventory().add(reward)) p.drop(reward, false);
        FishingNetwork.revealTreasure(p, preview);
        return InteractionResultHolder.consume(chest);
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("rivercraft.treasure.open").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("rivercraft.treasure.odds").withStyle(ChatFormatting.DARK_PURPLE));
    }

    public static void bonus(ServerPlayer p) {
        if (!TreasureRoll.chest(p.getRandom().nextInt(TreasureRoll.CHEST_DENOMINATOR))) return;
        ItemStack chest = new ItemStack(RiverCraft.SUNKEN_CHEST.get());
        if (!p.getInventory().add(chest)) p.drop(chest, false);
        p.displayClientMessage(Component.translatable("rivercraft.treasure.bonus").withStyle(ChatFormatting.GOLD), false);
    }
}
