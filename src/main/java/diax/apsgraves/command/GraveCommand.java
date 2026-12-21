package diax.apsgraves.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import diax.apsgraves.block.GraveBlock;
import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.block.GraveColor;
import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.registry.ModContent;
import diax.apsgraves.network.ModNetwork;
import diax.apsgraves.util.Epitaphs;
import diax.apsgraves.util.GraveExport;
import diax.apsgraves.util.GraveIds;
import diax.apsgraves.util.GraveManager;
import diax.apsgraves.util.GraveSnapshots;
import diax.apsgraves.util.MapLinks;
import diax.apsgraves.util.GraveStats;
import diax.apsgraves.util.GraveState;
import net.minecraft.block.Block;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.command.argument.GameProfileArgumentType;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class GraveCommand {
    @FunctionalInterface
    private interface Indexed {
        int run(CommandContext<ServerCommandSource> context, GameProfile target, int index) throws CommandSyntaxException;
    }

    private GraveCommand() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        int level = GraveConfig.get().adminPermissionLevel;

        ArgumentBuilder<ServerCommandSource, ?> admin = CommandManager.literal("admin")
                .requires(source -> source.hasPermissionLevel(level))
                .then(indexed("list", (c, t, i) -> adminList(c, t)))
                .then(indexed("info", GraveCommand::info))
                .then(indexed("teleport", GraveCommand::teleport))
                .then(indexed("open", GraveCommand::open))
                .then(indexed("claim", GraveCommand::adminClaim))
                .then(indexed("remove", (c, t, i) -> remove(c, t, i, GraveConfig.ExpireAction.DROP)))
                .then(indexed("delete", (c, t, i) -> remove(c, t, i, GraveConfig.ExpireAction.DELETE)))
                .then(CommandManager.literal("color")
                        .then(CommandManager.argument("target", GameProfileArgumentType.gameProfile())
                                .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                        .then(CommandManager.argument("color", StringArgumentType.word())
                                                .suggests((context, builder) -> CommandSource.suggestMatching(
                                                        Arrays.stream(GraveColor.values()).map(GraveColor::asString).toList(), builder))
                                                .executes(context -> color(context, target(context), IntegerArgumentType.getInteger(context, "index") - 1,
                                                        StringArgumentType.getString(context, "color")))))))
                .then(CommandManager.literal("restore")
                        .then(CommandManager.argument("target", EntityArgumentType.player())
                                .executes(context -> restore(context, -1))
                                .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                        .executes(context -> restore(context, IntegerArgumentType.getInteger(context, "index") - 1)))))
                .then(CommandManager.literal("purge")
                        .then(CommandManager.argument("target", GameProfileArgumentType.gameProfile())
                                .then(CommandManager.literal("drop")
                                        .executes(context -> purge(context, target(context), GraveConfig.ExpireAction.DROP)))
                                .then(CommandManager.literal("delete")
                                        .executes(context -> purge(context, target(context), GraveConfig.ExpireAction.DELETE)))))
                .then(CommandManager.literal("snapshot")
                        .then(CommandManager.literal("list")
                                .then(CommandManager.argument("target", GameProfileArgumentType.gameProfile())
                                        .executes(context -> snapshotList(context, target(context)))))
                        .then(CommandManager.literal("info")
                                .then(CommandManager.argument("target", GameProfileArgumentType.gameProfile())
                                        .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                                .executes(context -> snapshotInfo(context, target(context), IntegerArgumentType.getInteger(context, "index") - 1)))))
                        .then(CommandManager.literal("restore")
                                .then(CommandManager.argument("target", GameProfileArgumentType.gameProfile())
                                        .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                                .executes(context -> snapshotApply(context, target(context), IntegerArgumentType.getInteger(context, "index") - 1, false)))))
                        .then(CommandManager.literal("give")
                                .then(CommandManager.argument("target", GameProfileArgumentType.gameProfile())
                                        .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                                .executes(context -> snapshotApply(context, target(context), IntegerArgumentType.getInteger(context, "index") - 1, true)))))
                        .then(CommandManager.literal("prune")
                                .executes(GraveCommand::snapshotPrune)))
                .then(CommandManager.literal("export")
                        .executes(context -> export(context, false))
                        .then(CommandManager.literal("load")
                                .executes(context -> export(context, true))))
                .then(CommandManager.literal("stats")
                        .then(CommandManager.literal("player")
                                .then(CommandManager.argument("target", GameProfileArgumentType.gameProfile())
                                        .executes(context -> statsOf(context, target(context).getId(), nameOf(context.getSource().getServer(), target(context).getId())))))
                        .then(CommandManager.literal("top")
                                .then(CommandManager.argument("metric", StringArgumentType.word())
                                        .suggests((context, builder) -> CommandSource.suggestMatching(
                                                Arrays.stream(GraveStats.Metric.values()).map(GraveStats.Metric::id).toList(), builder))
                                        .executes(context -> top(context, 10))
                                        .then(CommandManager.argument("limit", IntegerArgumentType.integer(1, 50))
                                                .executes(context -> top(context, IntegerArgumentType.getInteger(context, "limit")))))))
                .then(CommandManager.literal("orphans")
                        .then(CommandManager.literal("scan")
                                .executes(context -> orphans(context, false, false))
                                .then(CommandManager.literal("load")
                                        .executes(context -> orphans(context, true, false))))
                        .then(CommandManager.literal("clean")
                                .executes(context -> orphans(context, false, true))
                                .then(CommandManager.literal("load")
                                        .executes(context -> orphans(context, true, true)))))
                .then(CommandManager.literal("nearby")
                        .executes(context -> nearby(context, 64))
                        .then(CommandManager.argument("radius", IntegerArgumentType.integer(1, 4096))
                                .executes(context -> nearby(context, IntegerArgumentType.getInteger(context, "radius")))))
                .then(CommandManager.literal("all")
                        .executes(GraveCommand::listAll))
                .then(CommandManager.literal("coin")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(context -> coin(context, 1))
                                .then(CommandManager.argument("amount", IntegerArgumentType.integer(1, 64))
                                        .executes(context -> coin(context, IntegerArgumentType.getInteger(context, "amount"))))))
                .then(CommandManager.literal("compass")
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(GraveCommand::compass)))
                .then(CommandManager.literal("reload")
                        .executes(GraveCommand::reload));

        dispatcher.register(CommandManager.literal("apsgraves")
                .then(CommandManager.literal("list").executes(GraveCommand::listOwn))
                .then(CommandManager.literal("stats")
                        .executes(GraveCommand::statsOwn))
                .then(CommandManager.literal("log").executes(GraveCommand::log))
                .then(CommandManager.literal("where")
                        .executes(context -> where(context, -1))
                        .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                .executes(context -> where(context, IntegerArgumentType.getInteger(context, "index") - 1))))
                .then(CommandManager.literal("note")
                        .then(CommandManager.literal("clear").executes(GraveCommand::noteClear))
                        .then(CommandManager.argument("text", StringArgumentType.greedyString()).executes(GraveCommand::noteAdd)))
                .then(CommandManager.literal("epitaph")
                        .then(CommandManager.literal("clear").executes(GraveCommand::epitaphClear))
                        .then(CommandManager.literal("set")
                                .then(CommandManager.argument("text", StringArgumentType.greedyString()).executes(GraveCommand::epitaphSet)))
                        .then(CommandManager.literal("grave")
                                .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                        .then(CommandManager.argument("text", StringArgumentType.greedyString()).executes(GraveCommand::epitaphGrave)))))
                .then(CommandManager.literal("claim")
                        .executes(context -> claim(context, -1))
                        .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                .executes(context -> claim(context, IntegerArgumentType.getInteger(context, "index") - 1))))
                .then(admin));
    }

    private static int log(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        if (!GraveConfig.get().deathLogCommand) {
            context.getSource().sendError(Text.translatable("message.apsgraves.command_disabled"));
            return 0;
        }
        ModNetwork.sendLog(context.getSource().getPlayerOrThrow());
        return 1;
    }

    private static GraveBlockEntity lookedAt(ServerPlayerEntity player) {
        HitResult hit = player.raycast(6.0, 0.0F, false);
        if (hit instanceof BlockHitResult blockHit && player.getServerWorld().getBlockEntity(blockHit.getBlockPos()) instanceof GraveBlockEntity grave) {
            return grave;
        }
        return null;
    }

    private static int noteAdd(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        GraveConfig config = GraveConfig.get();
        if (!config.allowGraveNotes) {
            context.getSource().sendError(Text.translatable("message.apsgraves.command_disabled"));
            return 0;
        }
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        GraveBlockEntity grave = lookedAt(player);
        if (grave == null) {
            context.getSource().sendError(Text.translatable("message.apsgraves.note_no_grave"));
            return 0;
        }
        String text = Epitaphs.sanitize(StringArgumentType.getString(context, "text"), config.maxNoteLength);
        if (text.isEmpty()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.note_empty"));
            return 0;
        }
        grave.addNote(player.getUuid(), player.getGameProfile().getName(), text);
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.note_added"), false);
        return 1;
    }

    private static int noteClear(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        GraveBlockEntity grave = lookedAt(player);
        if (grave == null) {
            context.getSource().sendError(Text.translatable("message.apsgraves.note_no_grave"));
            return 0;
        }
        boolean all = player.getUuid().equals(grave.getOwner()) || player.hasPermissionLevel(GraveConfig.get().adminPermissionLevel);
        boolean changed = grave.clearNotes(all ? null : player.getUuid());
        context.getSource().sendFeedback(() -> Text.translatable(changed ? "message.apsgraves.note_cleared" : "message.apsgraves.note_none"), false);
        return changed ? 1 : 0;
    }

    private static int epitaphSet(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        GraveConfig config = GraveConfig.get();
        if (!config.allowCustomEpitaphs) {
            context.getSource().sendError(Text.translatable("message.apsgraves.command_disabled"));
            return 0;
        }
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        String key = Epitaphs.custom(StringArgumentType.getString(context, "text"));
        if (key.isEmpty()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.note_empty"));
            return 0;
        }
        GraveStats.setPendingEpitaph(context.getSource().getServer(), player.getUuid(), player.getGameProfile().getName(), key);
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.epitaph_set", Epitaphs.toText(key)), false);
        return 1;
    }

    private static int epitaphClear(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        GraveStats.setPendingEpitaph(context.getSource().getServer(), player.getUuid(), player.getGameProfile().getName(), "");
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.epitaph_cleared"), false);
        return 1;
    }

    private static int epitaphGrave(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        GraveConfig config = GraveConfig.get();
        if (!config.allowCustomEpitaphs) {
            context.getSource().sendError(Text.translatable("message.apsgraves.command_disabled"));
            return 0;
        }
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        MinecraftServer server = context.getSource().getServer();
        GraveState state = GraveState.get(server);
        List<GraveState.Entry> graves = state.getGraves(player.getUuid());
        int index = IntegerArgumentType.getInteger(context, "index") - 1;
        if (index >= graves.size()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.bad_index"));
            return 0;
        }
        String key = Epitaphs.custom(StringArgumentType.getString(context, "text"));
        if (key.isEmpty()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.note_empty"));
            return 0;
        }
        GraveState.Entry entry = graves.get(index);
        ServerWorld world = server.getWorld(entry.dimension());
        if (world == null || !world.getChunkManager().isChunkLoaded(entry.pos().getX() >> 4, entry.pos().getZ() >> 4)
                || !(world.getBlockEntity(entry.pos()) instanceof GraveBlockEntity grave)) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.stale"));
            return 0;
        }
        grave.setEpitaphKey(key);
        state.replace(player.getUuid(), entry, new GraveState.Entry(entry.id(), entry.pos(), entry.dimension(), entry.time(), entry.color(), entry.causeType(), key, entry.linkedTo()));
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.epitaph_set", Epitaphs.toText(key)), false);
        return 1;
    }

    private static ArgumentBuilder<ServerCommandSource, ?> indexed(String name, Indexed action) {
        return CommandManager.literal(name)
                .then(CommandManager.argument("target", GameProfileArgumentType.gameProfile())
                        .executes(context -> action.run(context, target(context), -1))
                        .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                .executes(context -> action.run(context, target(context), IntegerArgumentType.getInteger(context, "index") - 1))));
    }

    private static GameProfile target(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        return GameProfileArgumentType.getProfileArgument(context, "target").iterator().next();
    }

    private static GraveState.Entry pick(CommandContext<ServerCommandSource> context, GameProfile target, int index) {
        List<GraveState.Entry> graves = GraveState.get(context.getSource().getServer()).getGraves(target.getId());
        if (graves.isEmpty()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.no_graves"));
            return null;
        }
        int resolved = index < 0 ? graves.size() - 1 : index;
        if (resolved >= graves.size()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.bad_index"));
            return null;
        }
        return graves.get(resolved);
    }

    private static GraveBlockEntity load(CommandContext<ServerCommandSource> context, GraveState.Entry entry) {
        ServerWorld world = context.getSource().getServer().getWorld(entry.dimension());
        if (world != null && world.getBlockEntity(entry.pos()) instanceof GraveBlockEntity grave) {
            return grave;
        }
        context.getSource().sendError(Text.translatable("message.apsgraves.result.stale"));
        return null;
    }

    private static void feedback(CommandContext<ServerCommandSource> context, Text text) {
        context.getSource().sendFeedback(() -> text, GraveConfig.get().adminBroadcast);
    }

    private static String nameOf(MinecraftServer server, UUID id) {
        if (server.getUserCache() != null) {
            return server.getUserCache().getByUuid(id).map(GameProfile::getName).orElse(id.toString());
        }
        return id.toString();
    }

    private static int listOwn(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        GraveConfig config = GraveConfig.get();
        if (!config.playerListCommand) {
            context.getSource().sendError(Text.translatable("message.apsgraves.command_disabled"));
            return 0;
        }
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        return printList(context.getSource(), player.getUuid(), player.getGameProfile().getName(), config.playerListShowsCoordinates, false);
    }

    private static int adminList(CommandContext<ServerCommandSource> context, GameProfile target) {
        return printList(context.getSource(), target.getId(), nameOf(context.getSource().getServer(), target.getId()), true, true);
    }

    private static int printList(ServerCommandSource source, UUID id, String name, boolean coordinates, boolean admin) {
        List<GraveState.Entry> graves = GraveState.get(source.getServer()).getGraves(id);
        if (graves.isEmpty()) {
            source.sendError(Text.translatable("message.apsgraves.result.no_graves"));
            return 0;
        }
        source.sendFeedback(() -> Text.translatable("message.apsgraves.list_header", name, graves.size()), false);
        for (int i = 0; i < graves.size(); i++) {
            GraveState.Entry entry = graves.get(i);
            int number = i + 1;
            Text line = admin
                    ? Text.translatable("message.apsgraves.list_entry_admin", number, entry.color().asString(), GraveIds.shortId(entry.id()), entry.pos().getX(), entry.pos().getY(), entry.pos().getZ(), entry.dimension().getValue().toString())
                    : coordinates
                    ? Text.translatable("message.apsgraves.list_entry", number, entry.color().asString(), entry.pos().getX(), entry.pos().getY(), entry.pos().getZ(), entry.dimension().getValue().toString())
                    : Text.translatable("message.apsgraves.list_entry_hidden", number, entry.color().asString());
            source.sendFeedback(() -> line, false);
        }
        return graves.size();
    }

    private static int claim(CommandContext<ServerCommandSource> context, int index) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        GraveConfig config = GraveConfig.get();
        if (!config.coinRemoteClaim) {
            context.getSource().sendError(Text.translatable("message.apsgraves.coin_disabled"));
            return 0;
        }
        GraveManager.ClaimResult result = GraveManager.remoteClaim(player, index, config.coinRequiredForCommand, true);
        if (result == GraveManager.ClaimResult.SUCCESS) {
            context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.coin_used"), false);
            return 1;
        }
        context.getSource().sendError(GraveManager.resultMessage(result));
        return 0;
    }

    private static int info(CommandContext<ServerCommandSource> context, GameProfile target, int index) {
        GraveState.Entry entry = pick(context, target, index);
        if (entry == null) return 0;
        GraveBlockEntity grave = load(context, entry);
        if (grave == null) return 0;
        int stacks = 0;
        for (int i = 0; i < grave.size(); i++) {
            if (!grave.getStack(i).isEmpty()) stacks++;
        }
        int expiry = grave.secondsUntilExpiry();
        int stackCount = stacks;
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.info",
                nameOf(context.getSource().getServer(), target.getId()),
                entry.pos().getX(), entry.pos().getY(), entry.pos().getZ(),
                entry.dimension().getValue().toString(),
                entry.color().asString(),
                stackCount,
                grave.getExperience(),
                grave.ageSeconds() / 60,
                expiry < 0 ? "-" : String.valueOf(expiry / 60)), false);
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.info_detail",
                GraveIds.shortId(grave.getGraveId()),
                grave.getDeathMessage().isEmpty() ? grave.getCauseType() : grave.getDeathMessage(),
                grave.getEpitaphKey().isEmpty() ? Text.literal("-") : Text.translatable(grave.getEpitaphKey())), false);
        return 1;
    }

    private static int teleport(CommandContext<ServerCommandSource> context, GameProfile target, int index) throws CommandSyntaxException {
        ServerPlayerEntity admin = context.getSource().getPlayerOrThrow();
        GraveState.Entry entry = pick(context, target, index);
        if (entry == null) return 0;
        ServerWorld world = context.getSource().getServer().getWorld(entry.dimension());
        if (world == null) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.wrong_dimension"));
            return 0;
        }
        admin.teleport(world, entry.pos().getX() + 0.5, entry.pos().getY() + 1.0, entry.pos().getZ() + 0.5, admin.getYaw(), admin.getPitch());
        feedback(context, Text.translatable("message.apsgraves.teleported", nameOf(context.getSource().getServer(), target.getId())));
        return 1;
    }

    private static int open(CommandContext<ServerCommandSource> context, GameProfile target, int index) throws CommandSyntaxException {
        ServerPlayerEntity admin = context.getSource().getPlayerOrThrow();
        GraveState.Entry entry = pick(context, target, index);
        if (entry == null) return 0;
        GraveBlockEntity grave = load(context, entry);
        if (grave == null) return 0;
        grave.allowRemote(admin.getUuid());
        GraveManager.openGrave(admin, grave);
        return 1;
    }

    private static int adminClaim(CommandContext<ServerCommandSource> context, GameProfile target, int index) throws CommandSyntaxException {
        ServerPlayerEntity admin = context.getSource().getPlayerOrThrow();
        GraveState.Entry entry = pick(context, target, index);
        if (entry == null) return 0;
        GraveBlockEntity grave = load(context, entry);
        if (grave == null) return 0;
        GraveManager.giveContents(admin, grave);
        GraveManager.finishIfEmpty(admin, grave);
        feedback(context, Text.translatable("message.apsgraves.admin_claimed", nameOf(context.getSource().getServer(), target.getId())));
        return 1;
    }

    private static int remove(CommandContext<ServerCommandSource> context, GameProfile target, int index, GraveConfig.ExpireAction action) {
        GraveState.Entry entry = pick(context, target, index);
        if (entry == null) return 0;
        ServerWorld world = context.getSource().getServer().getWorld(entry.dimension());
        if (world == null) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.wrong_dimension"));
            return 0;
        }
        GraveManager.expire(world, entry.pos(), action);
        GraveState.get(context.getSource().getServer()).remove(target.getId(), entry);
        feedback(context, Text.translatable("message.apsgraves.removed." + action.name().toLowerCase(), nameOf(context.getSource().getServer(), target.getId())));
        return 1;
    }

    private static int color(CommandContext<ServerCommandSource> context, GameProfile target, int index, String name) {
        GraveColor color = GraveColor.byName(name);
        if (color == null) {
            context.getSource().sendError(Text.translatable("message.apsgraves.bad_color"));
            return 0;
        }
        GraveState.Entry entry = pick(context, target, index);
        if (entry == null) return 0;
        ServerWorld world = context.getSource().getServer().getWorld(entry.dimension());
        if (world == null || !world.getBlockState(entry.pos()).isOf(ModContent.GRAVE_BLOCK)) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.stale"));
            return 0;
        }
        world.setBlockState(entry.pos(), world.getBlockState(entry.pos()).with(GraveBlock.COLOR, color), Block.NOTIFY_ALL);
        GraveState.get(context.getSource().getServer()).replace(target.getId(), entry,
                entry.withColor(color));
        feedback(context, Text.translatable("message.apsgraves.recolored", color.asString()));
        return 1;
    }

    private static int restore(CommandContext<ServerCommandSource> context, int index) throws CommandSyntaxException {
        ServerPlayerEntity target = EntityArgumentType.getPlayer(context, "target");
        GraveManager.ClaimResult result = GraveManager.remoteClaim(target, index, false, false);
        if (result == GraveManager.ClaimResult.SUCCESS) {
            feedback(context, Text.translatable("message.apsgraves.restored", target.getName()));
            return 1;
        }
        context.getSource().sendError(GraveManager.resultMessage(result));
        return 0;
    }

    private static int purge(CommandContext<ServerCommandSource> context, GameProfile target, GraveConfig.ExpireAction action) {
        MinecraftServer server = context.getSource().getServer();
        GraveState state = GraveState.get(server);
        List<GraveState.Entry> graves = new ArrayList<>(state.getGraves(target.getId()));
        if (graves.isEmpty()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.no_graves"));
            return 0;
        }
        for (GraveState.Entry entry : graves) {
            ServerWorld world = server.getWorld(entry.dimension());
            if (world != null) GraveManager.expire(world, entry.pos(), action);
            state.remove(target.getId(), entry);
        }
        feedback(context, Text.translatable("message.apsgraves.purged", graves.size(), nameOf(server, target.getId())));
        return graves.size();
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private static GraveSnapshots.Snapshot pickSnapshot(CommandContext<ServerCommandSource> context, GameProfile target, int index) {
        List<GraveSnapshots.Snapshot> snapshots = GraveSnapshots.list(context.getSource().getServer(), target.getId());
        if (snapshots.isEmpty()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.snapshot_none"));
            return null;
        }
        if (index < 0 || index >= snapshots.size()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.snapshot_bad"));
            return null;
        }
        return snapshots.get(index);
    }

    private static int snapshotList(CommandContext<ServerCommandSource> context, GameProfile target) {
        List<GraveSnapshots.Snapshot> snapshots = GraveSnapshots.list(context.getSource().getServer(), target.getId());
        if (snapshots.isEmpty()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.snapshot_none"));
            return 0;
        }
        String name = nameOf(context.getSource().getServer(), target.getId());
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.snapshot_header", name, snapshots.size()), false);
        for (int i = 0; i < snapshots.size() && i < 25; i++) {
            GraveSnapshots.Snapshot snapshot = snapshots.get(i);
            Text line = Text.translatable("message.apsgraves.snapshot_entry", i + 1, TIME.format(Instant.ofEpochMilli(snapshot.millis())), snapshot.graveId().substring(0, Math.min(8, snapshot.graveId().length())));
            context.getSource().sendFeedback(() -> line, false);
        }
        return snapshots.size();
    }

    private static int snapshotInfo(CommandContext<ServerCommandSource> context, GameProfile target, int index) throws CommandSyntaxException {
        GraveSnapshots.Snapshot snapshot = pickSnapshot(context, target, index);
        if (snapshot == null) return 0;
        try {
            NbtCompound nbt = GraveSnapshots.read(snapshot.path());
            GraveBlockEntity temp = GraveSnapshots.materialise(context.getSource().getWorld(), nbt);
            int stacks = 0;
            for (int i = 0; i < temp.size(); i++) {
                if (!temp.getStack(i).isEmpty()) stacks++;
            }
            int stackCount = stacks;
            context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.snapshot_info",
                    TIME.format(Instant.ofEpochMilli(snapshot.millis())),
                    nbt.getInt("PosX"), nbt.getInt("PosY"), nbt.getInt("PosZ"),
                    nbt.getString("Dimension"), nbt.getString("Color"),
                    stackCount, temp.getExperience()), false);
            return 1;
        } catch (IOException | RuntimeException exception) {
            context.getSource().sendError(Text.translatable("message.apsgraves.snapshot_error"));
            return 0;
        }
    }

    private static int snapshotApply(CommandContext<ServerCommandSource> context, GameProfile target, int index, boolean toAdmin) throws CommandSyntaxException {
        GraveSnapshots.Snapshot snapshot = pickSnapshot(context, target, index);
        if (snapshot == null) return 0;
        MinecraftServer server = context.getSource().getServer();
        ServerPlayerEntity recipient = toAdmin ? context.getSource().getPlayerOrThrow() : server.getPlayerManager().getPlayer(target.getId());
        if (recipient == null) {
            context.getSource().sendError(Text.translatable("message.apsgraves.snapshot_offline"));
            return 0;
        }
        try {
            NbtCompound nbt = GraveSnapshots.read(snapshot.path());
            GraveBlockEntity temp = GraveSnapshots.materialise(recipient.getServerWorld(), nbt);
            GraveManager.giveContents(recipient, temp, false);
            GraveManager.giveExperience(recipient, temp, false);
        } catch (IOException | RuntimeException exception) {
            context.getSource().sendError(Text.translatable("message.apsgraves.snapshot_error"));
            return 0;
        }
        String name = nameOf(server, target.getId());
        feedback(context, toAdmin
                ? Text.translatable("message.apsgraves.snapshot_given", index + 1, name)
                : Text.translatable("message.apsgraves.snapshot_restored", index + 1, name));
        return 1;
    }

    private static int snapshotPrune(CommandContext<ServerCommandSource> context) {
        int removed = GraveSnapshots.prune(context.getSource().getServer());
        feedback(context, Text.translatable("message.apsgraves.snapshot_pruned", removed));
        return removed;
    }

    private static int export(CommandContext<ServerCommandSource> context, boolean load) {
        try {
            GraveExport.Result result = GraveExport.write(context.getSource().getServer(), load);
            feedback(context, Text.translatable("message.apsgraves.export_done", result.graves(), result.withItems(), result.path().toString()));
            return result.graves();
        } catch (IOException | RuntimeException exception) {
            context.getSource().sendError(Text.translatable("message.apsgraves.export_failed"));
            return 0;
        }
    }

    private static int statsOwn(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        if (!GraveConfig.get().playerStatsCommand) {
            context.getSource().sendError(Text.translatable("message.apsgraves.command_disabled"));
            return 0;
        }
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        return statsOf(context, player.getUuid(), player.getGameProfile().getName());
    }

    private static int statsOf(CommandContext<ServerCommandSource> context, UUID id, String name) {
        GraveStats.Counters counters = GraveStats.get(context.getSource().getServer()).find(id);
        if (counters == null) {
            context.getSource().sendError(Text.translatable("message.apsgraves.stats_none"));
            return 0;
        }
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.stats_header", name), false);
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.stats_line",
                counters.created, counters.recovered, counters.expired, counters.items, counters.xp), false);
        return 1;
    }

    private static int top(CommandContext<ServerCommandSource> context, int limit) {
        GraveStats.Metric metric = GraveStats.Metric.byName(StringArgumentType.getString(context, "metric"));
        if (metric == null) {
            context.getSource().sendError(Text.translatable("message.apsgraves.bad_metric"));
            return 0;
        }
        List<GraveStats.Ranked> ranked = GraveStats.get(context.getSource().getServer()).top(metric, limit);
        if (ranked.isEmpty()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.stats_none"));
            return 0;
        }
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.stats_top_header", ranked.size(), metric.id()), false);
        for (int i = 0; i < ranked.size(); i++) {
            GraveStats.Ranked entry = ranked.get(i);
            String name = entry.counters().name.isEmpty() ? nameOf(context.getSource().getServer(), entry.id()) : entry.counters().name;
            Text line = Text.translatable("message.apsgraves.stats_top_entry", i + 1, name, entry.counters().value(metric));
            context.getSource().sendFeedback(() -> line, false);
        }
        return ranked.size();
    }

    private static int orphans(CommandContext<ServerCommandSource> context, boolean load, boolean clean) {
        ServerCommandSource source = context.getSource();
        MinecraftServer server = source.getServer();
        GraveManager.OrphanReport report = GraveManager.scanOrphans(server, load);
        source.sendFeedback(() -> Text.translatable("message.apsgraves.orphans_report", report.checked(), report.skipped(), report.orphans().size()), false);
        int shown = 0;
        for (GraveManager.Orphan orphan : report.orphans()) {
            if (shown++ >= 10) break;
            GraveState.Entry entry = orphan.entry();
            Text line = Text.translatable("message.apsgraves.orphans_entry", nameOf(server, orphan.owner()), GraveIds.shortId(entry.id()),
                    entry.pos().getX(), entry.pos().getY(), entry.pos().getZ(), entry.dimension().getValue().toString());
            source.sendFeedback(() -> line, false);
        }
        if (clean) {
            int removed = GraveManager.cleanOrphans(server, report);
            feedback(context, Text.translatable("message.apsgraves.orphans_cleaned", removed));
        }
        return report.orphans().size();
    }

    private static int nearby(CommandContext<ServerCommandSource> context, int radius) {
        ServerCommandSource source = context.getSource();
        MinecraftServer server = source.getServer();
        GraveState state = GraveState.get(server);
        int found = 0;
        for (Map.Entry<UUID, List<GraveState.Entry>> owner : state.all().entrySet()) {
            for (GraveState.Entry entry : owner.getValue()) {
                if (!entry.dimension().equals(source.getWorld().getRegistryKey())) continue;
                double distance = Math.sqrt(entry.pos().getSquaredDistance(source.getPosition()));
                if (distance > radius) continue;
                found++;
                String name = nameOf(server, owner.getKey());
                Text line = Text.translatable("message.apsgraves.nearby_entry", name, entry.color().asString(),
                        entry.pos().getX(), entry.pos().getY(), entry.pos().getZ(), (int) distance);
                source.sendFeedback(() -> line, false);
            }
        }
        if (found == 0) {
            source.sendError(Text.translatable("message.apsgraves.nothing_nearby"));
        }
        return found;
    }

    private static int listAll(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        Map<UUID, List<GraveState.Entry>> all = GraveState.get(source.getServer()).all();
        if (all.isEmpty()) {
            source.sendError(Text.translatable("message.apsgraves.result.no_graves"));
            return 0;
        }
        int total = 0;
        for (Map.Entry<UUID, List<GraveState.Entry>> entry : all.entrySet()) {
            total += entry.getValue().size();
            Text line = Text.translatable("message.apsgraves.all_entry", nameOf(source.getServer(), entry.getKey()), entry.getValue().size());
            source.sendFeedback(() -> line, false);
        }
        return total;
    }

    private static int coin(CommandContext<ServerCommandSource> context, int amount) throws CommandSyntaxException {
        List<ServerPlayerEntity> players = new ArrayList<>(EntityArgumentType.getPlayers(context, "targets"));
        for (ServerPlayerEntity player : players) {
            player.getInventory().offerOrDrop(new ItemStack(ModContent.DEATH_COIN, amount));
        }
        feedback(context, Text.translatable("message.apsgraves.coins_given", amount, players.size()));
        return players.size();
    }

    private static int compass(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        List<ServerPlayerEntity> players = new ArrayList<>(EntityArgumentType.getPlayers(context, "targets"));
        for (ServerPlayerEntity player : players) {
            player.getInventory().offerOrDrop(new ItemStack(ModContent.GRAVE_COMPASS));
        }
        feedback(context, Text.translatable("message.apsgraves.compass_given", players.size()));
        return players.size();
    }

    private static int where(CommandContext<ServerCommandSource> context, int index) throws CommandSyntaxException {
        if (!GraveConfig.get().whereCommand) {
            context.getSource().sendError(Text.translatable("message.apsgraves.command_disabled"));
            return 0;
        }
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        List<GraveState.Entry> graves = GraveState.get(context.getSource().getServer()).getGraves(player.getUuid());
        if (graves.isEmpty()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.no_graves"));
            return 0;
        }
        int resolved = index < 0 ? graves.size() - 1 : index;
        if (resolved >= graves.size()) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.bad_index"));
            return 0;
        }
        GraveState.Entry entry = graves.get(resolved);
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.created_dimension", entry.pos().getX(), entry.pos().getY(), entry.pos().getZ(), entry.dimension().getValue().toString()), false);
        context.getSource().sendFeedback(() -> MapLinks.build(entry.pos(), entry.dimension(), entry.color()), false);
        return 1;
    }

    private static int reload(CommandContext<ServerCommandSource> context) {
        GraveConfig.load();
        feedback(context, Text.translatable("message.apsgraves.reloaded"));
        return 1;
    }
}
