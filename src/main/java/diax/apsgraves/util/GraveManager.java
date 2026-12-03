package diax.apsgraves.util;

import diax.apsgraves.block.GraveBlock;
import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.block.GraveColor;
import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.registry.ModContent;
import net.minecraft.block.BlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.component.EnchantmentEffectComponentTypes;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class GraveManager {
    private GraveManager() {
    }

    public static void onPlayerDeath(ServerPlayerEntity player) {
        GraveConfig config = GraveConfig.get();
        if (!config.enabled) return;
        ServerWorld world = player.getServerWorld();
        if (config.respectKeepInventory && world.getGameRules().getBoolean(GameRules.KEEP_INVENTORY)) return;
        if (player.isCreative() && !config.createGraveInCreative) return;
        if (player.isSpectator() && !config.createGraveInSpectator) return;

        PlayerInventory inventory = player.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < inventory.size() && i < GraveBlockEntity.SIZE; i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isEmpty()) continue;
            if (config.respectVanishingCurse && EnchantmentHelper.hasAnyEnchantmentsWith(stack, EnchantmentEffectComponentTypes.PREVENT_EQUIPMENT_DROP)) {
                inventory.setStack(i, ItemStack.EMPTY);
                continue;
            }
            slots.add(i);
        }

        List<AccessoriesBridge.Captured> accessories = new ArrayList<>();
        int experience = config.storeExperience ? totalExperience(player) * config.experiencePercent / 100 : 0;
        if (slots.isEmpty() && experience <= 0 && !config.createEmptyGraves && !(AccessoriesBridge.isActive() && AccessoriesBridge.hasAny(player))) return;

        BlockPos spot = findSpot(world, player.getBlockPos(), config);
        if (spot == null) return;

        GraveState state = GraveState.get(world.getServer());
        GraveColor color = pickColor(player, state, config);
        BlockState graveState = ModContent.GRAVE_BLOCK.getDefaultState()
                .with(GraveBlock.COLOR, color)
                .with(GraveBlock.FACING, player.getHorizontalFacing().getOpposite())
                .with(GraveBlock.WATERLOGGED, world.getFluidState(spot).isEqualAndStill(Fluids.WATER));

        world.setBlockState(spot, graveState, 3);
        if (!(world.getBlockEntity(spot) instanceof GraveBlockEntity grave)) return;

        grave.setOwner(player.getGameProfile());
        grave.setCreatedAt(world.getTime());
        for (int slot : slots) {
            grave.setStack(slot, inventory.getStack(slot).copy());
        }
        inventory.clear();

        if (AccessoriesBridge.isActive()) {
            int offset = inventory.size();
            accessories = AccessoriesBridge.capture(player, GraveBlockEntity.SIZE - offset);
            for (int i = 0; i < accessories.size(); i++) {
                AccessoriesBridge.Captured captured = accessories.get(i);
                grave.setStack(offset + i, captured.stack());
                grave.setRef(offset + i, new GraveBlockEntity.AccessoryRef(captured.type(), captured.index(), captured.cosmetic()));
            }
        }

        if (config.storeExperience) {
            grave.setExperience(experience);
            player.experienceLevel = 0;
            player.experienceProgress = 0.0F;
            player.totalExperience = 0;
        }

        state.add(player.getUuid(), new GraveState.Entry(spot.toImmutable(), world.getRegistryKey(), world.getTime(), color));
        enforceLimit(world.getServer(), state, player.getUuid(), config);

        if (config.playSounds) {
            world.playSound(null, spot, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.BLOCKS, 1.0F, 0.8F);
        }

        if (config.announceCoordinates) {
            Text message = config.announceDimension
                    ? Text.translatable("message.apsgraves.created_dimension", spot.getX(), spot.getY(), spot.getZ(), world.getRegistryKey().getValue().toString())
                    : Text.translatable("message.apsgraves.created", spot.getX(), spot.getY(), spot.getZ());
            player.sendMessage(message, false);
        }
    }

    private static void enforceLimit(MinecraftServer server, GraveState state, UUID owner, GraveConfig config) {
        if (config.maxGravesPerPlayer <= 0) return;
        List<GraveState.Entry> graves = new ArrayList<>(state.getGraves(owner));
        while (graves.size() > config.maxGravesPerPlayer) {
            GraveState.Entry oldest = graves.remove(0);
            ServerWorld world = server.getWorld(oldest.dimension());
            state.remove(owner, oldest);
            if (world != null) {
                expire(world, oldest.pos(), config.overflowAction);
            }
        }
    }

    public static void expire(ServerWorld world, BlockPos pos, GraveConfig.ExpireAction action) {
        if (action == GraveConfig.ExpireAction.DELETE && world.getBlockEntity(pos) instanceof GraveBlockEntity grave) {
            grave.clear();
            grave.setExperience(0);
        }
        if (world.getBlockState(pos).isOf(ModContent.GRAVE_BLOCK)) {
            world.removeBlock(pos, false);
        }
    }

    public static void forget(ServerWorld world, BlockPos pos) {
        GraveState.get(world.getServer()).forget(world.getRegistryKey(), pos);
    }

    public static GraveColor pickColor(ServerPlayerEntity player, GraveState state, GraveConfig config) {
        List<GraveColor> pool = config.colorPool();
        GraveColor last = state.getLastColor(player.getUuid());
        switch (config.colorMode) {
            case FIXED:
                return config.fixedColorValue();
            case PER_PLAYER:
                return pool.get(Math.floorMod(player.getUuid().hashCode(), pool.size()));
            case SEQUENTIAL:
                return pool.get(Math.floorMod(state.nextSequence(), pool.size()));
            default:
                break;
        }
        boolean shinyAllowed = pool.contains(GraveColor.SHINY);
        List<GraveColor> normal = new ArrayList<>(pool);
        normal.remove(GraveColor.SHINY);
        if (shinyAllowed && (normal.isEmpty() || player.getRandom().nextInt(100) < config.shinyChancePercent)) {
            return GraveColor.SHINY;
        }
        if (config.avoidRepeatingColor && normal.size() > 1 && last != null) {
            normal.remove(last);
        }
        return normal.get(player.getRandom().nextInt(normal.size()));
    }

    public static BlockPos findSpot(ServerWorld world, BlockPos origin, GraveConfig config) {
        int minY = world.getBottomY() + 1;
        int maxY = world.getTopY() - 2;
        int y = origin.getY();
        if (y < minY && !config.voidRescue) return null;
        BlockPos base = new BlockPos(origin.getX(), MathHelper.clamp(y, minY, maxY), origin.getZ());
        int radius = config.placementSearchRadius;
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos candidate = base.add(dx, dy, dz);
                    if (candidate.getY() < minY || candidate.getY() > maxY) continue;
                    if (!world.getWorldBorder().contains(candidate)) continue;
                    BlockState candidateState = world.getBlockState(candidate);
                    if (!candidateState.isReplaceable()) continue;
                    if (world.getFluidState(candidate).isIn(FluidTags.LAVA)) continue;
                    double distance = dx * dx + dy * dy * 1.5 + dz * dz;
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    public static int totalExperience(ServerPlayerEntity player) {
        int level = player.experienceLevel;
        int base;
        if (level <= 16) {
            base = level * level + 6 * level;
        } else if (level <= 31) {
            base = (int) (2.5 * level * level - 40.5 * level + 360);
        } else {
            base = (int) (4.5 * level * level - 162.5 * level + 2220);
        }
        return base + Math.round(player.experienceProgress * player.getNextLevelExperience());
    }

    public static void giveContents(ServerPlayerEntity player, GraveBlockEntity grave) {
        PlayerInventory inventory = player.getInventory();
        boolean original = GraveConfig.get().restoreToOriginalSlots;
        for (int i = 0; i < grave.size(); i++) {
            ItemStack stack = grave.getStack(i);
            if (stack.isEmpty()) continue;
            grave.setStack(i, ItemStack.EMPTY);
            GraveBlockEntity.AccessoryRef ref = grave.getRef(i);
            if (ref != null && AccessoriesBridge.restore(player, ref, stack)) continue;
            if (original && i < inventory.size() && inventory.getStack(i).isEmpty()) {
                inventory.setStack(i, stack);
            } else {
                inventory.offerOrDrop(stack);
            }
        }
        giveExperience(player, grave);
    }

    public static void giveExperience(ServerPlayerEntity player, GraveBlockEntity grave) {
        int xp = grave.getExperience();
        if (xp > 0) {
            player.addExperience(xp);
            grave.setExperience(0);
        }
    }

    public static void finishIfEmpty(ServerPlayerEntity player, GraveBlockEntity grave) {
        if (!grave.isEmpty()) return;
        if (grave.getExperience() > 0 && GraveConfig.get().autoClaimExperienceOnClose) {
            giveExperience(player, grave);
        }
        if (grave.getExperience() > 0) return;
        if (grave.getWorld() instanceof ServerWorld world && world.getBlockState(grave.getPos()).isOf(ModContent.GRAVE_BLOCK)) {
            world.removeBlock(grave.getPos(), false);
        }
    }

    public static void spillExperience(ServerWorld world, BlockPos pos, int amount) {
        if (amount > 0) {
            ExperienceOrbEntity.spawn(world, Vec3d.ofCenter(pos), amount);
        }
    }

    public enum ClaimResult { SUCCESS, NO_GRAVES, NO_COIN, TOO_FAR, WRONG_DIMENSION, STALE, BAD_INDEX }

    public static ClaimResult remoteClaim(ServerPlayerEntity player, int index, boolean requireCoin, boolean consumeCoin) {
        GraveConfig config = GraveConfig.get();
        MinecraftServer server = player.getServer();
        GraveState state = GraveState.get(server);
        List<GraveState.Entry> graves = state.getGraves(player.getUuid());
        if (graves.isEmpty()) return ClaimResult.NO_GRAVES;

        GraveState.Entry chosen;
        if (index >= 0) {
            if (index >= graves.size()) return ClaimResult.BAD_INDEX;
            chosen = graves.get(index);
        } else {
            chosen = switch (config.coinOrder) {
                case OLDEST -> graves.get(0);
                case NEAREST -> nearest(player, graves);
                default -> graves.get(graves.size() - 1);
            };
        }

        int coinSlot = -1;
        if (requireCoin) {
            PlayerInventory inventory = player.getInventory();
            for (int i = 0; i < inventory.size(); i++) {
                if (inventory.getStack(i).isOf(ModContent.DEATH_COIN)) {
                    coinSlot = i;
                    break;
                }
            }
            if (coinSlot < 0) return ClaimResult.NO_COIN;
        }

        boolean sameDimension = chosen.dimension().equals(player.getServerWorld().getRegistryKey());
        if (!sameDimension && !config.coinCrossDimension) return ClaimResult.WRONG_DIMENSION;
        if (sameDimension && config.coinMaxDistance > 0 && Math.sqrt(player.getBlockPos().getSquaredDistance(chosen.pos())) > config.coinMaxDistance) {
            return ClaimResult.TOO_FAR;
        }

        ServerWorld world = server.getWorld(chosen.dimension());
        if (world == null || !(world.getBlockEntity(chosen.pos()) instanceof GraveBlockEntity grave)) {
            state.remove(player.getUuid(), chosen);
            return ClaimResult.STALE;
        }

        giveContents(player, grave);
        world.removeBlock(chosen.pos(), false);
        state.remove(player.getUuid(), chosen);

        if (coinSlot >= 0 && consumeCoin && config.coinConsumed && !player.isCreative()) {
            player.getInventory().getStack(coinSlot).decrement(1);
        }
        return ClaimResult.SUCCESS;
    }

    private static GraveState.Entry nearest(ServerPlayerEntity player, List<GraveState.Entry> graves) {
        GraveState.Entry best = graves.get(graves.size() - 1);
        double bestDistance = Double.MAX_VALUE;
        for (GraveState.Entry entry : graves) {
            if (!entry.dimension().equals(player.getServerWorld().getRegistryKey())) continue;
            double distance = player.getBlockPos().getSquaredDistance(entry.pos());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = entry;
            }
        }
        return best;
    }

    public static Text resultMessage(ClaimResult result) {
        return Text.translatable("message.apsgraves.result." + result.name().toLowerCase());
    }
}
