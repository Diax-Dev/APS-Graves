package diax.apsgraves.screen;

import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.registry.ModContent;
import diax.apsgraves.util.GraveManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ArrayPropertyDelegate;
import net.minecraft.screen.Property;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;

public class GraveScreenHandler extends ScreenHandler {
    public static final int TAKE_ALL = 0;
    public static final int CLAIM_XP = 1;
    public static final int NEXT_PAGE = 2;
    public static final int PREVIOUS_PAGE = 3;
    public static final int PAGE_SIZE = 54;

    private final Inventory grave;
    private final PropertyDelegate data;
    private final Property page = Property.create();

    public GraveScreenHandler(int syncId, PlayerInventory playerInventory) {
        this(syncId, playerInventory, null, new ArrayPropertyDelegate(4));
    }

    public GraveScreenHandler(int syncId, PlayerInventory playerInventory, GraveBlockEntity block, PropertyDelegate data) {
        super(ModContent.GRAVE_SCREEN_HANDLER, syncId);
        checkDataCount(data, 4);
        this.data = data;
        this.grave = block;
        Inventory view = block == null ? new SimpleInventory(PAGE_SIZE) : new PagedInventory(block, page::get, PAGE_SIZE);
        if (block != null) block.onOpen(playerInventory.player);

        for (int row = 0; row < 6; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(view, col + row * 9, 8 + col * 18, 18 + row * 18) {
                    @Override
                    public boolean canInsert(ItemStack stack) {
                        return false;
                    }
                });
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 160 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 218));
        }

        addProperties(data);
        addProperty(page);
    }

    public int getExperience() {
        return data.get(0);
    }

    public int getExpiryMinutes() {
        return data.get(1);
    }

    public int getPublicMinutes() {
        return data.get(2);
    }

    public int getPages() {
        return Math.max(1, data.get(3));
    }

    public int getPage() {
        return page.get();
    }

    @Override
    public boolean onButtonClick(PlayerEntity player, int id) {
        if (!(player instanceof ServerPlayerEntity serverPlayer) || !(grave instanceof GraveBlockEntity block)) return false;
        switch (id) {
            case TAKE_ALL -> {
                GraveManager.giveContents(serverPlayer, block);
                serverPlayer.closeHandledScreen();
                return true;
            }
            case CLAIM_XP -> {
                GraveManager.giveExperience(serverPlayer, block);
                return true;
            }
            case NEXT_PAGE -> {
                page.set(Math.min(getPages() - 1, page.get() + 1));
                return true;
            }
            case PREVIOUS_PAGE -> {
                page.set(Math.max(0, page.get() - 1));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int index) {
        Slot slot = slots.get(index);
        if (index >= PAGE_SIZE || !slot.hasStack()) return ItemStack.EMPTY;
        ItemStack original = slot.getStack();
        ItemStack copy = original.copy();
        if (!insertItem(original, PAGE_SIZE, slots.size(), true)) return ItemStack.EMPTY;
        if (original.isEmpty()) {
            slot.setStack(ItemStack.EMPTY);
        } else {
            slot.markDirty();
        }
        return copy;
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return grave == null || grave.canPlayerUse(player);
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        if (grave != null) grave.onClose(player);
        if (player instanceof ServerPlayerEntity serverPlayer && grave instanceof GraveBlockEntity block) {
            GraveManager.finishIfEmpty(serverPlayer, block);
        }
    }
}
