package diax.apsgraves.util;

import net.minecraft.component.EnchantmentEffectComponentTypes;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import diax.apsgraves.config.GraveConfig;

final class TrinketsBridge {
    private static final Logger LOGGER = LoggerFactory.getLogger("apsgraves");
    private static final String[] PACKAGES = {"dev.emi.trinkets.api", "eu.pb4.trinkets.api"};

    private static boolean resolved;
    private static Method getComponent;
    private static Method getInventory;

    private TrinketsBridge() {
    }

    static synchronized boolean available() {
        if (!resolved) {
            resolved = true;
            for (String pkg : PACKAGES) {
                try {
                    Class<?> api = Class.forName(pkg + ".TrinketsApi");
                    Class<?> component = Class.forName(pkg + ".TrinketComponent");
                    getComponent = api.getMethod("getTrinketComponent", LivingEntity.class);
                    getInventory = component.getMethod("getInventory");
                    break;
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    getComponent = null;
                    getInventory = null;
                }
            }
            if (getComponent == null) {
                LOGGER.warn("Trinkets is installed but its API was not found, trinket slots will not be stored in graves");
            }
        }
        return getComponent != null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, Object>> inventories(ServerPlayerEntity player) {
        try {
            Object result = getComponent.invoke(null, player);
            if (!(result instanceof Optional<?> optional) || optional.isEmpty()) return Collections.emptyMap();
            Object map = getInventory.invoke(optional.get());
            if (map instanceof Map<?, ?> groups) return (Map<String, Map<String, Object>>) groups;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            LOGGER.warn("Could not read trinket slots", exception);
        }
        return Collections.emptyMap();
    }

    static int count(ServerPlayerEntity player) {
        int total = 0;
        for (Map<String, Object> slots : inventories(player).values()) {
            for (Object value : slots.values()) {
                if (value instanceof Inventory inventory) {
                    for (int i = 0; i < inventory.size(); i++) {
                        if (!inventory.getStack(i).isEmpty()) total++;
                    }
                }
            }
        }
        return total;
    }

    static List<AccessoriesBridge.Captured> capture(ServerPlayerEntity player, int capacity) {
        List<AccessoriesBridge.Captured> result = new ArrayList<>();
        boolean vanishing = GraveConfig.get().respectVanishingCurse;
        for (Map.Entry<String, Map<String, Object>> group : inventories(player).entrySet()) {
            for (Map.Entry<String, Object> slot : group.getValue().entrySet()) {
                if (!(slot.getValue() instanceof Inventory inventory)) continue;
                for (int i = 0; i < inventory.size(); i++) {
                    ItemStack stack = inventory.getStack(i);
                    if (stack.isEmpty()) continue;
                    if (vanishing && EnchantmentHelper.hasAnyEnchantmentsWith(stack, EnchantmentEffectComponentTypes.PREVENT_EQUIPMENT_DROP)) {
                        inventory.setStack(i, ItemStack.EMPTY);
                        continue;
                    }
                    if (result.size() >= capacity) continue;
                    result.add(new AccessoriesBridge.Captured(AccessoriesBridge.SOURCE_TRINKETS, group.getKey() + "/" + slot.getKey(), i, false, stack.copy()));
                    inventory.setStack(i, ItemStack.EMPTY);
                }
            }
        }
        return result;
    }

    static AccessoriesBridge.Restore restore(ServerPlayerEntity player, diax.apsgraves.block.GraveBlockEntity.AccessoryRef ref, ItemStack stack, boolean swap) {
        int split = ref.type().indexOf('/');
        if (split <= 0) return AccessoriesBridge.Restore.NONE;
        Map<String, Object> slots = inventories(player).get(ref.type().substring(0, split));
        if (slots == null) return AccessoriesBridge.Restore.NONE;
        if (!(slots.get(ref.type().substring(split + 1)) instanceof Inventory inventory)) return AccessoriesBridge.Restore.NONE;
        if (ref.index() < 0 || ref.index() >= inventory.size()) return AccessoriesBridge.Restore.NONE;
        ItemStack current = inventory.getStack(ref.index());
        if (current.isEmpty()) {
            inventory.setStack(ref.index(), stack);
            return new AccessoriesBridge.Restore(true, ItemStack.EMPTY);
        }
        if (!swap) return AccessoriesBridge.Restore.NONE;
        inventory.setStack(ref.index(), stack);
        return new AccessoriesBridge.Restore(true, current);
    }
}
