package diax.apsgraves.util;

import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.config.GraveConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Collections;
import java.util.List;

public final class AccessoriesBridge {
    public record Captured(String type, int index, boolean cosmetic, ItemStack stack) {
    }

    private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("accessories");

    private AccessoriesBridge() {
    }

    public static boolean isActive() {
        return LOADED && GraveConfig.get().storeAccessories;
    }

    public static boolean hasAny(ServerPlayerEntity player) {
        if (!LOADED) return false;
        try {
            return AccessoriesImpl.hasAny(player);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static List<Captured> capture(ServerPlayerEntity player, int capacity) {
        if (!LOADED) return Collections.emptyList();
        try {
            return AccessoriesImpl.capture(player, capacity);
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    public static boolean restore(ServerPlayerEntity player, GraveBlockEntity.AccessoryRef ref, ItemStack stack) {
        if (!LOADED) return false;
        try {
            return AccessoriesImpl.restore(player, ref, stack);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
