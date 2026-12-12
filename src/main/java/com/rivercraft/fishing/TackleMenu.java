package com.rivercraft.fishing;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class TackleMenu extends AbstractContainerMenu {
    public static final int PARTS = 5;
    private final SimpleContainer gear = new SimpleContainer(PARTS);
    private final ItemStack rod;
    private final Inventory inventory;
    private final int locked;
    private final boolean server;
    public TackleMenu(int id, Inventory inv) { this(id, inv, ItemStack.EMPTY); }
    public TackleMenu(int id, Inventory inv, ItemStack rod) {
        super(RiverCraft.TACKLE_MENU.get(), id);
        this.rod = rod; inventory = inv; locked = inv.selected; server = !rod.isEmpty();
        if (server) {
            for (Gear.Kind kind : Gear.Kind.values()) gear.setItem(kind.ordinal(), Gear.get(rod, kind));
            gear.addListener(c -> save());
        }
        for (Gear.Kind kind : Gear.Kind.values()) {
            addSlot(new Slot(gear, kind.ordinal(), 151, 23 + kind.ordinal() * 19) {
                @Override public boolean mayPlace(ItemStack stack) { return Gear.accepts(kind, stack); }
                @Override public int getMaxStackSize() { return kind.ordinal() < 3 ? 1 : 64; }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, 134 + row * 18));
        for (int col = 0; col < 9; col++) {
            final int index = col;
            addSlot(new Slot(inv, col, 8 + col * 18, 192) {
                @Override public boolean mayPickup(Player player) { return index != locked; }
                @Override public boolean mayPlace(ItemStack stack) { return index != locked; }
            });
        }
    }
    private void save() {
        if (!server) return;
        for (Gear.Kind kind : Gear.Kind.values()) Gear.set(rod, kind, gear.getItem(kind.ordinal()));
        inventory.setChanged();
    }
    @Override public boolean stillValid(Player player) {
        return !server || (player.isAlive() && inventory.selected == locked && player.getMainHandItem() == rod && player.fishing == null);
    }
    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (!stillValid(player)) return;
        if (type == ClickType.SWAP && button == locked) return;
        if (slot == PARTS + 27 + locked) return;
        super.clicked(slot, button, type, player);
        save();
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index < PARTS) {
            if (!moveItemStackTo(stack, PARTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (!(stack.getItem() instanceof GearItem item)) return ItemStack.EMPTY;
            int target = item.kind.ordinal();
            if (!moveItemStackTo(stack, target, target + 1, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack); save(); return original;
    }
    @Override public void removed(Player player) { super.removed(player); save(); }
}
