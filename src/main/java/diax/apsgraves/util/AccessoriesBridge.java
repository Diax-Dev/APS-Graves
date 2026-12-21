package diax.apsgraves.util;

import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.config.GraveConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;

public final class AccessoriesBridge {
    public static final String SOURCE_ACCESSORIES = "accessories";
    public static final String SOURCE_TRINKETS = "trinkets";

    public record Captured(String source, String type, int index, boolean cosmetic, ItemStack stack) {
        public GraveBlockEntity.AccessoryRef ref() {
            return new GraveBlockEntity.AccessoryRef(source, type, index, cosmetic);
        }
    }

    public record Restore(boolean placed, ItemStack displaced) {
        public static final Restore NONE = new Restore(false, ItemStack.EMPTY);
    }

    private static final boolean ACCESSORIES = FabricLoader.getInstance().isModLoaded("accessories");
    private static final boolean TRINKETS = FabricLoader.getInstance().isModLoaded("trinkets");

    private AccessoriesBridge() {
    }

    private static boolean accessoriesOn() {
        return ACCESSORIES && GraveConfig.get().storeAccessories;
    }

    private static boolean trinketsOn() {
        return TRINKETS && GraveConfig.get().storeTrinkets && TrinketsBridge.available();
    }

    public static boolean isActive() {
        return accessoriesOn() || trinketsOn();
    }

    public static int count(ServerPlayerEntity player) {
        int total = 0;
        if (accessoriesOn()) {
            try {
                total += AccessoriesImpl.count(player);
            } catch (Throwable ignored) {
            }
        }
        if (trinketsOn()) {
            total += TrinketsBridge.count(player);
        }
        return total;
    }

    public static boolean hasAny(ServerPlayerEntity player) {
        return count(player) > 0;
    }

    public static List<Captured> capture(ServerPlayerEntity player, int capacity) {
        List<Captured> result = new ArrayList<>();
        if (accessoriesOn()) {
            try {
                result.addAll(AccessoriesImpl.capture(player, capacity));
            } catch (Throwable ignored) {
            }
        }
        if (trinketsOn() && result.size() < capacity) {
            result.addAll(TrinketsBridge.capture(player, capacity - result.size()));
        }
        return result;
    }

    public static Restore restore(ServerPlayerEntity player, GraveBlockEntity.AccessoryRef ref, ItemStack stack, boolean swap) {
        try {
            if (SOURCE_TRINKETS.equals(ref.source())) {
                return TRINKETS && TrinketsBridge.available() ? TrinketsBridge.restore(player, ref, stack, swap) : Restore.NONE;
            }
            return ACCESSORIES ? AccessoriesImpl.restore(player, ref, stack, swap) : Restore.NONE;
        } catch (Throwable ignored) {
            return Restore.NONE;
        }
    }
}
