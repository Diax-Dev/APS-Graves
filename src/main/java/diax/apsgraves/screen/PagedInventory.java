package diax.apsgraves.screen;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

import java.util.function.IntSupplier;

public class PagedInventory implements Inventory {
    private final Inventory source;
    private final IntSupplier page;
    private final int pageSize;

    public PagedInventory(Inventory source, IntSupplier page, int pageSize) {
        this.source = source;
        this.page = page;
        this.pageSize = pageSize;
    }

    private int map(int slot) {
        return page.getAsInt() * pageSize + slot;
    }

    @Override
    public int size() {
        return pageSize;
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < pageSize; i++) {
            if (!getStack(i).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getStack(int slot) {
        int mapped = map(slot);
        return mapped < source.size() ? source.getStack(mapped) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeStack(int slot, int amount) {
        int mapped = map(slot);
        return mapped < source.size() ? source.removeStack(mapped, amount) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeStack(int slot) {
        int mapped = map(slot);
        return mapped < source.size() ? source.removeStack(mapped) : ItemStack.EMPTY;
    }

    @Override
    public void setStack(int slot, ItemStack stack) {
        int mapped = map(slot);
        if (mapped < source.size()) source.setStack(mapped, stack);
    }

    @Override
    public void markDirty() {
        source.markDirty();
    }

    @Override
    public boolean canPlayerUse(PlayerEntity player) {
        return source.canPlayerUse(player);
    }

    @Override
    public void clear() {
        for (int i = 0; i < pageSize; i++) {
            setStack(i, ItemStack.EMPTY);
        }
    }
}
