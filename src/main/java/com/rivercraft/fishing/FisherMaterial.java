package com.rivercraft.fishing;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

public enum FisherMaterial implements ArmorMaterial {
    INSTANCE;
    public int getDurabilityForType(ArmorItem.Type type) { return 15*switch(type) {case HELMET->11;case CHESTPLATE->16;case LEGGINGS->15;case BOOTS->13;}; }
    public int getDefenseForType(ArmorItem.Type type) { return switch(type) {case HELMET,BOOTS->2;case CHESTPLATE->5;case LEGGINGS->4;}; }
    public int getEnchantmentValue() { return 16; }
    public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_LEATHER; }
    public Ingredient getRepairIngredient() { return Ingredient.of(Items.LEATHER); }
    public String getName() { return "rivercraft:fisher"; }
    public float getToughness() { return 0; }
    public float getKnockbackResistance() { return 0; }
}
