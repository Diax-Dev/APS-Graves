package diax.apsgraves.util;

import diax.apsgraves.block.GraveBlock;
import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.block.GraveColor;
import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.registry.ModContent;
import diax.apsgraves.registry.ModStats;
import net.minecraft.block.BlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.component.EnchantmentEffectComponentTypes;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.math.Direction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ArmorItem;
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
import java.util.Map;
import java.util.UUID;

public final class GraveManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("apsgraves");

    private GraveManager() {
    }

    public enum Integrity { OK, DEFER, ADOPTED, NEUTRALISED }

    public record OrphanReport(int checked, int skipped, List<Orphan> orphans) {
    }

    public record Orphan(UUID owner, GraveState.Entry entry) {
    }

    public static GraveState.Entry compassTarget(ServerPlayerEntity player) {
        List<GraveState.Entry> graves = GraveState.get(player.getServer()).getGraves(player.getUuid());
        if (graves.isEmpty()) return null;
        List<GraveState.Entry> pool = new ArrayList<>();
        for (GraveState.Entry entry : graves) {
            if (entry.linkedTo() == null) pool.add(entry);
        }
        if (pool.isEmpty()) pool.addAll(graves);
        return switch (GraveConfig.get().coinOrder) {
            case OLDEST -> pool.get(0);
            case NEAREST -> nearest(player, pool);
            default -> pool.get(pool.size() - 1);
        };
    }

    public static void openGrave(ServerPlayerEntity player, GraveBlockEntity grave) {
        java.util.OptionalInt syncId = player.openHandledScreen(grave);
        diax.apsgraves.network.ModNetwork.sendInfo(player, grave, syncId);
    }

    public static void onPlayerDeath(ServerPlayerEntity player, DamageSource source) {
        GraveConfig config = GraveConfig.get();
        ServerWorld world = player.getServerWorld();
        GraveConfig.Rules rules = config.rules(world.getRegistryKey());
        if (!rules.enabled()) return;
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

        boolean accessoriesOn = AccessoriesBridge.isActive();
        int accessoryCount = accessoriesOn ? AccessoriesBridge.count(player) : 0;
        int experience = rules.storeExperience() ? totalExperience(player) * rules.experiencePercent() / 100 : 0;
        if (slots.isEmpty() && accessoryCount == 0 && experience <= 0 && !config.createEmptyGraves) return;

        GraveState state = GraveState.get(world.getServer());

        if (config.mergeNearbyGraves && (!slots.isEmpty() || accessoryCount > 0 || experience > 0)) {
            GraveBlockEntity target = findMergeTarget(world, state, player, slots.size() + accessoryCount, config.mergeRadius);
            if (target != null) {
                mergeInto(player, world, target, slots, accessoriesOn, experience, rules, config);
                return;
            }
        }

        BlockPos spot = findSpot(world, player.getBlockPos(), rules.placementSearchRadius(), config.voidRescue);
        if (spot == null) return;

        GraveColor color = pickColor(player, state, config);
        Direction facing = player.getHorizontalFacing().getOpposite();
        UUID graveId = UUID.randomUUID();
        String causeType = Epitaphs.causeType(source);
        String epitaphKey = Epitaphs.keyFor(causeType, player.getRandom());
        if (config.allowCustomEpitaphs) {
            String pending = GraveStats.pendingEpitaph(world.getServer(), player.getUuid());
            if (!pending.isEmpty()) epitaphKey = pending;
        }
        String deathMessage = source == null ? "" : source.getDeathMessage(player).getString();

        GraveBlockEntity grave = placeGrave(world, spot, color, facing, player, graveId, causeType, deathMessage, epitaphKey, null);
        if (grave == null) return;

        for (int slot : slots) {
            grave.setStack(slot, inventory.getStack(slot).copy());
        }
        int offset = inventory.size();
        inventory.clear();

        List<AccessoriesBridge.Captured> overflow = new ArrayList<>();
        if (accessoriesOn) {
            int primaryRoom = GraveBlockEntity.SIZE - offset;
            int capacity = config.overflowToLinkedGraves ? Integer.MAX_VALUE : primaryRoom;
            List<AccessoriesBridge.Captured> accessories = AccessoriesBridge.capture(player, capacity);
            for (int i = 0; i < accessories.size(); i++) {
                AccessoriesBridge.Captured captured = accessories.get(i);
                if (i < primaryRoom) {
                    grave.setStack(offset + i, captured.stack());
                    grave.setRef(offset + i, captured.ref());
                } else {
                    overflow.add(captured);
                }
            }
        }

        if (rules.storeExperience()) {
            grave.setExperience(experience);
            player.experienceLevel = 0;
            player.experienceProgress = 0.0F;
            player.totalExperience = 0;
        }

        state.add(player.getUuid(), new GraveState.Entry(graveId, spot.toImmutable(), world.getRegistryKey(), world.getTime(), color, causeType, epitaphKey, null));
        GraveSnapshots.save(world, grave, color);
        GraveStats.created(world.getServer(), player.getUuid(), player.getGameProfile().getName());
        GraveStats.unlock(world.getServer(), player.getUuid(), player.getGameProfile().getName(), color);
        GraveAdvancements.grant(player, "rest_in_pieces");
        if (color == GraveColor.SHINY) GraveAdvancements.grant(player, "shiny_find");
        if (GraveStats.colorMask(world.getServer(), player.getUuid()) == 0xFF) GraveAdvancements.grant(player, "collector");
        player.incrementStat(ModStats.GRAVES_CREATED);
        int linked = placeOverflow(world, state, player, spot, color, facing, overflow, graveId, causeType, deathMessage, epitaphKey, rules);
        enforceLimit(world.getServer(), state, player.getUuid(), config);

        if (config.announceCoordinates) {
            Text message = config.announceDimension
                    ? Text.translatable("message.apsgraves.created_dimension", spot.getX(), spot.getY(), spot.getZ(), world.getRegistryKey().getValue().toString())
                    : Text.translatable("message.apsgraves.created", spot.getX(), spot.getY(), spot.getZ());
            player.sendMessage(message, false);
        }
        if (MapLinks.enabled()) {
            player.sendMessage(MapLinks.build(spot, world.getRegistryKey(), color), false);
        }
        if (linked > 0) {
            player.sendMessage(Text.translatable("message.apsgraves.overflow", linked), false);
        }
    }

    private static GraveBlockEntity placeGrave(ServerWorld world, BlockPos spot, GraveColor color, Direction facing, ServerPlayerEntity player,
                                               UUID id, String causeType, String deathMessage, String epitaphKey, UUID link) {
        BlockState graveState = ModContent.GRAVE_BLOCK.getDefaultState()
                .with(GraveBlock.COLOR, color)
                .with(GraveBlock.FACING, facing)
                .with(GraveBlock.WATERLOGGED, world.getFluidState(spot).isEqualAndStill(Fluids.WATER));
        world.setBlockState(spot, graveState, 3);
        if (!(world.getBlockEntity(spot) instanceof GraveBlockEntity grave)) return null;
        grave.setOwner(player.getGameProfile());
        grave.setCreatedAt(world.getTime());
        grave.initGrave(id, causeType, deathMessage, epitaphKey);
        grave.setLinkedTo(link);
        grave.setVerified(true);
        return grave;
    }

    private static int placeOverflow(ServerWorld world, GraveState state, ServerPlayerEntity player, BlockPos spot, GraveColor color, Direction facing,
                                     List<AccessoriesBridge.Captured> overflow, UUID primaryId, String causeType, String deathMessage,
                                     String epitaphKey, GraveConfig.Rules rules) {
        int created = 0;
        for (int start = 0; start < overflow.size(); start += GraveBlockEntity.SIZE) {
            List<AccessoriesBridge.Captured> chunk = overflow.subList(start, Math.min(overflow.size(), start + GraveBlockEntity.SIZE));
            BlockPos childSpot = findSpot(world, spot, Math.max(2, rules.placementSearchRadius()), false);
            UUID childId = UUID.randomUUID();
            GraveBlockEntity child = childSpot == null ? null
                    : placeGrave(world, childSpot, color, facing, player, childId, causeType, deathMessage, epitaphKey, primaryId);
            if (child == null) {
                for (AccessoriesBridge.Captured captured : chunk) {
                    ItemScatterer.spawn(world, spot.getX() + 0.5, spot.getY() + 0.5, spot.getZ() + 0.5, captured.stack());
                }
                continue;
            }
            for (int i = 0; i < chunk.size(); i++) {
                AccessoriesBridge.Captured captured = chunk.get(i);
                child.setStack(i, captured.stack());
                child.setRef(i, captured.ref());
            }
            state.add(player.getUuid(), new GraveState.Entry(childId, childSpot.toImmutable(), world.getRegistryKey(), world.getTime(), color, causeType, epitaphKey, primaryId));
            GraveSnapshots.save(world, child, color);
            created++;
        }
        return created;
    }

    private static GraveBlockEntity findMergeTarget(ServerWorld world, GraveState state, ServerPlayerEntity player, int needed, int radius) {
        GraveBlockEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        double limit = (double) radius * radius;
        for (GraveState.Entry entry : state.getGraves(player.getUuid())) {
            if (entry.linkedTo() != null || !entry.dimension().equals(world.getRegistryKey())) continue;
            double distance = entry.pos().getSquaredDistance(player.getBlockPos());
            if (distance > limit || distance >= bestDistance) continue;
            if (!world.getChunkManager().isChunkLoaded(entry.pos().getX() >> 4, entry.pos().getZ() >> 4)) continue;
            if (!(world.getBlockEntity(entry.pos()) instanceof GraveBlockEntity candidate)) continue;
            if (!entry.id().equals(candidate.getGraveId()) || candidate.freeExtraSlots() < needed) continue;
            best = candidate;
            bestDistance = distance;
        }
        return best;
    }

    private static void mergeInto(ServerPlayerEntity player, ServerWorld world, GraveBlockEntity target, List<Integer> slots, boolean accessoriesOn,
                                  int experience, GraveConfig.Rules rules, GraveConfig config) {
        PlayerInventory inventory = player.getInventory();
        BlockPos pos = target.getPos();
        for (int slot : slots) {
            mergeStack(world, target, inventory.getStack(slot).copy(), null);
        }
        inventory.clear();
        if (accessoriesOn) {
            for (AccessoriesBridge.Captured captured : AccessoriesBridge.capture(player, Integer.MAX_VALUE)) {
                mergeStack(world, target, captured.stack(), captured.ref());
            }
        }
        if (rules.storeExperience()) {
            target.setExperience(target.getExperience() + experience);
            player.experienceLevel = 0;
            player.experienceProgress = 0.0F;
            player.totalExperience = 0;
        }
        if (config.mergeRefreshTimer) {
            target.setCreatedAt(world.getTime());
        }
        BlockState targetState = world.getBlockState(pos);
        GraveEffects.play(world, pos, targetState.contains(GraveBlock.COLOR) ? targetState.get(GraveBlock.COLOR) : GraveColor.RED, 1.5F);
        GraveSnapshots.save(world, target, targetState.contains(GraveBlock.COLOR) ? targetState.get(GraveBlock.COLOR) : GraveColor.RED);
        GraveStats.created(world.getServer(), player.getUuid(), player.getGameProfile().getName());
        player.incrementStat(ModStats.GRAVES_CREATED);
        player.sendMessage(Text.translatable("message.apsgraves.merged", pos.getX(), pos.getY(), pos.getZ()), false);
    }

    private static void mergeStack(ServerWorld world, GraveBlockEntity target, ItemStack stack, GraveBlockEntity.AccessoryRef ref) {
        if (!target.addExtra(stack, ref)) {
            BlockPos pos = target.getPos();
            ItemScatterer.spawn(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
        }
    }

    public static Integrity verify(ServerWorld world, BlockPos pos, GraveBlockEntity grave, boolean force) {
        GraveConfig config = GraveConfig.get();
        if (!config.integrityCheck || grave.getOwner() == null) {
            grave.setVerified(true);
            return Integrity.OK;
        }
        MinecraftServer server = world.getServer();
        GraveState state = GraveState.get(server);
        UUID id = grave.getGraveId();
        GraveState.Located located = id == null ? null : state.findById(id);

        if (located == null) {
            if (!config.adoptUnknownGraves) {
                return handleDuplicate(world, pos, grave, config);
            }
            BlockState current = world.getBlockState(pos);
            GraveColor color = current.contains(GraveBlock.COLOR) ? current.get(GraveBlock.COLOR) : GraveColor.RED;
            state.add(grave.getOwner(), new GraveState.Entry(id, pos.toImmutable(), world.getRegistryKey(), grave.getCreatedAt(), color,
                    grave.getCauseType(), grave.getEpitaphKey(), grave.getLinkedTo()));
            grave.setVerified(true);
            return Integrity.ADOPTED;
        }

        GraveState.Entry registered = located.entry();
        if (registered.matches(world.getRegistryKey(), pos)) {
            grave.setVerified(true);
            return Integrity.OK;
        }

        ServerWorld other = server.getWorld(registered.dimension());
        boolean originalExists = false;
        if (other != null) {
            boolean loaded = other.getChunkManager().isChunkLoaded(registered.pos().getX() >> 4, registered.pos().getZ() >> 4);
            if (!loaded && !force) return Integrity.DEFER;
            originalExists = other.getBlockState(registered.pos()).isOf(ModContent.GRAVE_BLOCK)
                    && other.getBlockEntity(registered.pos()) instanceof GraveBlockEntity original
                    && id.equals(original.getGraveId());
        }

        if (!originalExists) {
            BlockState current = world.getBlockState(pos);
            GraveColor color = current.contains(GraveBlock.COLOR) ? current.get(GraveBlock.COLOR) : registered.color();
            state.replace(located.owner(), registered, new GraveState.Entry(id, pos.toImmutable(), world.getRegistryKey(), registered.time(),
                    color, registered.causeType(), registered.epitaphKey(), registered.linkedTo()));
            grave.setVerified(true);
            return Integrity.ADOPTED;
        }

        return handleDuplicate(world, pos, grave, config);
    }

    private static Integrity handleDuplicate(ServerWorld world, BlockPos pos, GraveBlockEntity grave, GraveConfig config) {
        LOGGER.warn("Duplicate or unregistered grave {} at {} in {}", grave.getGraveId(), pos, world.getRegistryKey().getValue());
        if (config.duplicateAction == GraveConfig.DuplicateAction.DELETE) {
            grave.clear();
            grave.setExperience(0);
            world.removeBlock(pos, false);
            return Integrity.NEUTRALISED;
        }
        grave.setVerified(true);
        return Integrity.OK;
    }

    public static OrphanReport scanOrphans(MinecraftServer server, boolean load) {
        GraveConfig config = GraveConfig.get();
        GraveState state = GraveState.get(server);
        List<Orphan> orphans = new ArrayList<>();
        int checked = 0;
        int skipped = 0;
        int forced = 0;
        for (Map.Entry<UUID, List<GraveState.Entry>> owner : state.all().entrySet()) {
            for (GraveState.Entry entry : owner.getValue()) {
                ServerWorld world = server.getWorld(entry.dimension());
                if (world == null) {
                    skipped++;
                    continue;
                }
                boolean loaded = world.getChunkManager().isChunkLoaded(entry.pos().getX() >> 4, entry.pos().getZ() >> 4);
                if (!loaded) {
                    if (!load || forced >= config.orphanScanLimit) {
                        skipped++;
                        continue;
                    }
                    forced++;
                }
                checked++;
                boolean valid = world.getBlockState(entry.pos()).isOf(ModContent.GRAVE_BLOCK)
                        && world.getBlockEntity(entry.pos()) instanceof GraveBlockEntity grave
                        && entry.id().equals(grave.getGraveId());
                if (!valid) orphans.add(new Orphan(owner.getKey(), entry));
            }
        }
        return new OrphanReport(checked, skipped, orphans);
    }

    public static int cleanOrphans(MinecraftServer server, OrphanReport report) {
        GraveState state = GraveState.get(server);
        int removed = 0;
        for (Orphan orphan : report.orphans()) {
            if (state.remove(orphan.owner(), orphan.entry())) removed++;
        }
        return removed;
    }

    private static void enforceLimit(MinecraftServer server, GraveState state, UUID owner, GraveConfig config) {
        if (config.maxGravesPerPlayer <= 0) return;
        List<GraveState.Entry> primaries = new ArrayList<>();
        for (GraveState.Entry entry : state.getGraves(owner)) {
            if (entry.linkedTo() == null) primaries.add(entry);
        }
        while (primaries.size() > config.maxGravesPerPlayer) {
            GraveState.Entry oldest = primaries.remove(0);
            List<GraveState.Entry> tree = new ArrayList<>(state.children(owner, oldest.id()));
            tree.add(oldest);
            for (GraveState.Entry entry : tree) {
                ServerWorld world = server.getWorld(entry.dimension());
                state.remove(owner, entry);
                if (world != null) {
                    expireGrave(world, entry.pos(), config.overflowAction);
                }
            }
        }
    }

    public static void expireGrave(ServerWorld world, BlockPos pos, GraveConfig.ExpireAction action) {
        if (world.getBlockEntity(pos) instanceof GraveBlockEntity grave && grave.getOwner() != null) {
            MinecraftServer server = world.getServer();
            GraveStats.expired(server, grave.getOwner(), grave.getOwnerName());
            ServerPlayerEntity owner = server.getPlayerManager().getPlayer(grave.getOwner());
            if (owner != null) owner.incrementStat(ModStats.GRAVES_EXPIRED);
        }
        expire(world, pos, action);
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

    public static BlockPos findSpot(ServerWorld world, BlockPos origin, int radius, boolean voidRescue) {
        int minY = world.getBottomY() + 1;
        int maxY = world.getTopY() - 2;
        int y = origin.getY();
        if (y < minY && !voidRescue) return null;
        BlockPos base = new BlockPos(origin.getX(), MathHelper.clamp(y, minY, maxY), origin.getZ());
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
        giveContents(player, grave, true);
    }

    public static void giveContents(ServerPlayerEntity player, GraveBlockEntity grave, boolean countStats) {
        PlayerInventory inventory = player.getInventory();
        GraveConfig config = GraveConfig.get();
        boolean original = config.restoreToOriginalSlots;
        long total = 0;
        for (int i = 0; i < grave.size(); i++) {
            ItemStack stack = grave.getStack(i);
            if (stack.isEmpty()) continue;
            total += stack.getCount();
            grave.setStack(i, ItemStack.EMPTY);
            GraveBlockEntity.AccessoryRef ref = grave.getRef(i);
            if (ref != null) {
                AccessoriesBridge.Restore restored = AccessoriesBridge.restore(player, ref, stack, config.autoEquipAccessories);
                if (restored.placed()) {
                    if (!restored.displaced().isEmpty()) inventory.offerOrDrop(restored.displaced());
                    continue;
                }
            }
            if (original && i < inventory.size()) {
                ItemStack current = inventory.getStack(i);
                if (current.isEmpty()) {
                    inventory.setStack(i, stack);
                    continue;
                }
                if (i >= PlayerInventory.MAIN_SIZE && shouldSwap(config.autoEquip, stack, current)) {
                    inventory.setStack(i, stack);
                    inventory.offerOrDrop(current);
                    continue;
                }
            }
            inventory.offerOrDrop(stack);
        }
        giveExperience(player, grave, countStats);
        if (countStats && isOwner(player, grave) && total > 0) {
            GraveStats.items(player.getServer(), player.getUuid(), player.getGameProfile().getName(), total);
            player.increaseStat(ModStats.ITEMS_SAVED, (int) Math.min(Integer.MAX_VALUE, total));
        }
    }

    private static boolean shouldSwap(GraveConfig.AutoEquip mode, ItemStack incoming, ItemStack current) {
        return switch (mode) {
            case ALWAYS -> true;
            case SWAP_IF_BETTER -> incoming.getItem() instanceof ArmorItem recovered && current.getItem() instanceof ArmorItem worn
                    && recovered.getProtection() + recovered.getToughness() > worn.getProtection() + worn.getToughness();
            default -> false;
        };
    }

    public static void giveExperience(ServerPlayerEntity player, GraveBlockEntity grave) {
        giveExperience(player, grave, true);
    }

    public static void giveExperience(ServerPlayerEntity player, GraveBlockEntity grave, boolean countStats) {
        int xp = grave.getExperience();
        if (xp > 0) {
            player.addExperience(xp);
            grave.setExperience(0);
            if (countStats && isOwner(player, grave)) {
                GraveStats.experience(player.getServer(), player.getUuid(), player.getGameProfile().getName(), xp);
            }
        }
    }

    private static boolean isOwner(ServerPlayerEntity player, GraveBlockEntity grave) {
        return grave.getOwner() != null && grave.getOwner().equals(player.getUuid());
    }

    private static void markRecovered(ServerPlayerEntity player, GraveBlockEntity grave) {
        if (isOwner(player, grave)) {
            GraveStats.recovered(player.getServer(), player.getUuid(), player.getGameProfile().getName());
            player.incrementStat(ModStats.GRAVES_RECOVERED);
            int left = grave.secondsUntilExpiry();
            if (left >= 0 && left <= GraveConfig.get().brinkSeconds) GraveAdvancements.grant(player, "back_from_the_brink");
        }
    }

    public static void finishIfEmpty(ServerPlayerEntity player, GraveBlockEntity grave) {
        if (!grave.isEmpty()) return;
        if (grave.getExperience() > 0 && GraveConfig.get().autoClaimExperienceOnClose) {
            giveExperience(player, grave);
        }
        if (grave.getExperience() > 0) return;
        if (grave.getWorld() instanceof ServerWorld world && world.getBlockState(grave.getPos()).isOf(ModContent.GRAVE_BLOCK)) {
            markRecovered(player, grave);
            BlockState recoveredState = world.getBlockState(grave.getPos());
            GraveColor recoveredColor = recoveredState.contains(GraveBlock.COLOR) ? recoveredState.get(GraveBlock.COLOR) : GraveColor.RED;
            world.removeBlock(grave.getPos(), false);
            CobblemonWakeUp.tryWake(player, world, grave.getPos(), recoveredColor, isOwner(player, grave));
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
            List<GraveState.Entry> pool = new ArrayList<>();
            for (GraveState.Entry entry : graves) {
                if (entry.linkedTo() == null) pool.add(entry);
            }
            if (pool.isEmpty()) pool.addAll(graves);
            chosen = switch (config.coinOrder) {
                case OLDEST -> pool.get(0);
                case NEAREST -> nearest(player, pool);
                default -> pool.get(pool.size() - 1);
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

        List<GraveState.Entry> claimSet = new ArrayList<>();
        claimSet.add(chosen);
        if (chosen.linkedTo() == null) {
            claimSet.addAll(state.children(player.getUuid(), chosen.id()));
        }
        int claimed = 0;
        for (GraveState.Entry entry : claimSet) {
            ServerWorld world = server.getWorld(entry.dimension());
            if (world == null || !(world.getBlockEntity(entry.pos()) instanceof GraveBlockEntity grave)) {
                state.remove(player.getUuid(), entry);
                continue;
            }
            if (!grave.isVerified() && verify(world, entry.pos(), grave, true) == Integrity.NEUTRALISED) {
                continue;
            }
            giveContents(player, grave);
            markRecovered(player, grave);
            world.removeBlock(entry.pos(), false);
            state.remove(player.getUuid(), entry);
            claimed++;
        }
        if (claimed == 0) return ClaimResult.STALE;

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
