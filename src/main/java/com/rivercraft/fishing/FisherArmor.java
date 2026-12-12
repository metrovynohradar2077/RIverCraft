package com.rivercraft.fishing;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class FisherArmor extends ArmorItem {
    private final boolean socket;
    public FisherArmor(Type type) { super(FisherMaterial.INSTANCE,type,new Properties()); socket=type==Type.CHESTPLATE; }
    @Override public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new FisherHatModel.Extension());
    }
    @Override public String getArmorTexture(ItemStack stack,net.minecraft.world.entity.Entity entity,EquipmentSlot slot,String type) {
        return "rivercraft:textures/models/armor/"+(slot==EquipmentSlot.HEAD?"fisher_hat.png":slot==EquipmentSlot.LEGS?"fisher_layer_2.png":slot==EquipmentSlot.FEET?"fisher_boots.png":"fisher_layer_1.png");
    }
    public static int relic(ItemStack stack) {
        if(stack.is(RiverCraft.TROPHY_WATER.get())) return 1;
        if(stack.is(RiverCraft.TROPHY_LAVA.get())) return 2;
        if(stack.is(RiverCraft.TROPHY_VOID.get())) return 3;
        return 0;
    }
    private static ItemStack installed(ItemStack chest) {
        if(!chest.is(RiverCraft.FISHER_CHEST.get())||chest.getTag()==null||!chest.getTag().contains("rc_amulet",10)) return ItemStack.EMPTY;
        ItemStack stack=ItemStack.of(chest.getTag().getCompound("rc_amulet"));
        if(relic(stack)==0) return ItemStack.EMPTY; stack.setCount(1); return stack;
    }
    public static int equipped(Player player) { return relic(installed(player.getItemBySlot(EquipmentSlot.CHEST))); }
    public static boolean full(Player p) {
        return p.getItemBySlot(EquipmentSlot.HEAD).is(RiverCraft.FISHER_HOOD.get())&&p.getItemBySlot(EquipmentSlot.CHEST).is(RiverCraft.FISHER_CHEST.get())&&p.getItemBySlot(EquipmentSlot.LEGS).is(RiverCraft.FISHER_LEGS.get())&&p.getItemBySlot(EquipmentSlot.FEET).is(RiverCraft.FISHER_BOOTS.get());
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        if(!socket||hand!=InteractionHand.MAIN_HAND||!player.isShiftKeyDown()) return super.use(level,player,hand);
        ItemStack chest=player.getItemInHand(hand), off=player.getOffhandItem(), old=installed(chest);
        if(player.fishing!=null||(!off.isEmpty()&&relic(off)==0)||(off.isEmpty()&&old.isEmpty())) return InteractionResultHolder.fail(chest);
        if(!level.isClientSide) {
            if(off.isEmpty()) chest.getOrCreateTag().remove("rc_amulet");
            else { ItemStack one=off.copy(); one.setCount(1); chest.getOrCreateTag().put("rc_amulet",one.save(new CompoundTag())); off.shrink(1); }
            if(!old.isEmpty()&&!player.getInventory().add(old)) player.drop(old,false);
            player.getInventory().setChanged();
        }
        return InteractionResultHolder.sidedSuccess(chest,level.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,level,lines,flag);
        lines.add(Component.translatable("rivercraft.armor.set").withStyle(ChatFormatting.GOLD));
        if(socket) {
            ItemStack amulet=installed(stack);
            lines.add(Component.translatable("rivercraft.armor.socket",amulet.isEmpty()?Component.translatable("rivercraft.empty"):amulet.getHoverName()).withStyle(ChatFormatting.AQUA));
            if(!amulet.isEmpty()) lines.add(Component.translatable("rivercraft.relic.effect."+relic(amulet)).withStyle(ChatFormatting.LIGHT_PURPLE));
            lines.add(Component.translatable("rivercraft.armor.install").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("rivercraft.armor.remove").withStyle(ChatFormatting.GRAY));
            if(!amulet.isEmpty()) lines.add(Component.translatable("rivercraft.armor.break").withStyle(ChatFormatting.YELLOW));
        }
    }
}
