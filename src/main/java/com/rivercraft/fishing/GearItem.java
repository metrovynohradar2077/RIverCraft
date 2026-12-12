package com.rivercraft.fishing;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class GearItem extends Item {
    public final Gear.Kind kind;
    public final double power;
    public final double speed;
    public final String profile;
    public GearItem(Gear.Kind kind, double power, double speed, String profile, int durability) {
        super(properties(profile, durability));
        this.kind = kind; this.power = power; this.speed = speed; this.profile = profile;
    }
    private static Properties properties(String profile, int durability) {
        Properties p = durability > 0 ? new Properties().durability(durability) : new Properties();
        return profile.equals("line_basalt") || profile.equals("hook_obsidian") || profile.equals("ember") ? p.fireResistant() : p;
    }
    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("rivercraft.slot." + kind.name().toLowerCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.GRAY));
        if (kind == Gear.Kind.REEL || kind == Gear.Kind.LINE) lines.add(Component.translatable("rivercraft.power", power).withStyle(ChatFormatting.AQUA));
        if (kind == Gear.Kind.REEL) lines.add(Component.translatable("rivercraft.speed", speed).withStyle(ChatFormatting.GRAY));
        if (kind == Gear.Kind.HOOK) lines.add(Component.translatable("rivercraft.hooksize", (int)power).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("rivercraft.profile." + profile).withStyle(ChatFormatting.GRAY));
    }
}
