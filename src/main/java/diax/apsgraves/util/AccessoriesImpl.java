package diax.apsgraves.util;

import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.config.GraveConfig;
import io.wispforest.accessories.api.AccessoriesCapability;
import io.wispforest.accessories.api.AccessoriesContainer;
import net.minecraft.component.EnchantmentEffectComponentTypes;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class AccessoriesImpl {
    private AccessoriesImpl() {
    }

    static int count(ServerPlayerEntity player) {
        AccessoriesCapability capability = AccessoriesCapability.get(player);
        if (capability == null) return 0;
        int total = 0;
        for (AccessoriesContainer container : capability.getContainers().values()) {
            Inventory worn = container.getAccessories();
            for (int i = 0; i < worn.size(); i++) {
                if (!worn.getStack(i).isEmpty()) total++;
            }
            Inventory cosmetic = container.getCosmeticAccessories();
            if (cosmetic != null) {
                for (int i = 0; i < cosmetic.size(); i++) {
                    if (!cosmetic.getStack(i).isEmpty()) total++;
                }
            }
        }
        return total;
    }

    static boolean hasAny(ServerPlayerEntity player) {
        AccessoriesCapability capability = AccessoriesCapability.get(player);
        if (capability == null) return false;
        for (AccessoriesContainer container : capability.getContainers().values()) {
            Inventory worn = container.getAccessories();
            for (int i = 0; i < worn.size(); i++) {
                if (!worn.getStack(i).isEmpty()) return true;
            }
            Inventory cosmetic = container.getCosmeticAccessories();
            if (cosmetic != null) {
                for (int i = 0; i < cosmetic.size(); i++) {
                    if (!cosmetic.getStack(i).isEmpty()) return true;
                }
            }
        }
        return false;
    }

    static List<AccessoriesBridge.Captured> capture(ServerPlayerEntity player, int capacity) {
        List<AccessoriesBridge.Captured> result = new ArrayList<>();
        AccessoriesCapability capability = AccessoriesCapability.get(player);
        if (capability == null) return result;
        boolean vanishing = GraveConfig.get().respectVanishingCurse;
        for (Map.Entry<String, AccessoriesContainer> entry : capability.getContainers().entrySet()) {
            AccessoriesContainer container = entry.getValue();
            drain(entry.getKey(), container.getAccessories(), false, vanishing, capacity, result);
            Inventory cosmetic = container.getCosmeticAccessories();
            if (cosmetic != null) {
                drain(entry.getKey(), cosmetic, true, vanishing, capacity, result);
            }
        }
        return result;
    }

    private static void drain(String type, Inventory inventory, boolean cosmetic, boolean vanishing, int capacity, List<AccessoriesBridge.Captured> out) {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isEmpty()) continue;
            if (vanishing && EnchantmentHelper.hasAnyEnchantmentsWith(stack, EnchantmentEffectComponentTypes.PREVENT_EQUIPMENT_DROP)) {
                inventory.setStack(i, ItemStack.EMPTY);
                continue;
            }
            if (out.size() >= capacity) continue;
            out.add(new AccessoriesBridge.Captured(AccessoriesBridge.SOURCE_ACCESSORIES, type, i, cosmetic, stack.copy()));
            inventory.setStack(i, ItemStack.EMPTY);
        }
    }

    static AccessoriesBridge.Restore restore(ServerPlayerEntity player, GraveBlockEntity.AccessoryRef ref, ItemStack stack, boolean swap) {
        AccessoriesCapability capability = AccessoriesCapability.get(player);
        if (capability == null) return AccessoriesBridge.Restore.NONE;
        AccessoriesContainer container = capability.getContainers().get(ref.type());
        if (container == null) return AccessoriesBridge.Restore.NONE;
        Inventory target = ref.cosmetic() ? container.getCosmeticAccessories() : container.getAccessories();
        if (target == null || ref.index() < 0 || ref.index() >= target.size()) return AccessoriesBridge.Restore.NONE;
        ItemStack current = target.getStack(ref.index());
        if (current.isEmpty()) {
            target.setStack(ref.index(), stack);
            return new AccessoriesBridge.Restore(true, ItemStack.EMPTY);
        }
        if (!swap) return AccessoriesBridge.Restore.NONE;
        target.setStack(ref.index(), stack);
        return new AccessoriesBridge.Restore(true, current);
    }
}
