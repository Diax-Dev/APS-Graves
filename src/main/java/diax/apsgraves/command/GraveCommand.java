package diax.apsgraves.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.util.GraveManager;
import diax.apsgraves.util.GraveState;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;

import java.util.List;

public final class GraveCommand {
    private GraveCommand() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("apsgraves")
                .then(CommandManager.literal("list")
                        .executes(GraveCommand::listOwn))
                .then(CommandManager.literal("claim")
                        .executes(context -> claim(context, -1))
                        .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                .executes(context -> claim(context, IntegerArgumentType.getInteger(context, "index") - 1))))
                .then(CommandManager.literal("reload")
                        .requires(source -> source.hasPermissionLevel(2))
                        .executes(GraveCommand::reload))
                .then(CommandManager.literal("admin")
                        .requires(source -> source.hasPermissionLevel(2))
                        .then(CommandManager.literal("list")
                                .then(CommandManager.argument("target", EntityArgumentType.player())
                                        .executes(GraveCommand::adminList)))
                        .then(CommandManager.literal("teleport")
                                .then(CommandManager.argument("target", EntityArgumentType.player())
                                        .executes(context -> adminTeleport(context, -1))
                                        .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                                .executes(context -> adminTeleport(context, IntegerArgumentType.getInteger(context, "index") - 1)))))
                        .then(CommandManager.literal("restore")
                                .then(CommandManager.argument("target", EntityArgumentType.player())
                                        .executes(context -> adminRestore(context, -1))
                                        .then(CommandManager.argument("index", IntegerArgumentType.integer(1))
                                                .executes(context -> adminRestore(context, IntegerArgumentType.getInteger(context, "index") - 1))))))
        );
    }

    private static int listOwn(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        GraveConfig config = GraveConfig.get();
        if (!config.playerListCommand) {
            context.getSource().sendError(Text.translatable("message.apsgraves.command_disabled"));
            return 0;
        }
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        return printList(context.getSource(), player, config.playerListShowsCoordinates);
    }

    private static int adminList(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity target = EntityArgumentType.getPlayer(context, "target");
        return printList(context.getSource(), target, true);
    }

    private static int printList(ServerCommandSource source, ServerPlayerEntity target, boolean coordinates) {
        List<GraveState.Entry> graves = GraveState.get(source.getServer()).getGraves(target.getUuid());
        if (graves.isEmpty()) {
            source.sendError(Text.translatable("message.apsgraves.result.no_graves"));
            return 0;
        }
        source.sendFeedback(() -> Text.translatable("message.apsgraves.list_header", target.getName(), graves.size()), false);
        for (int i = 0; i < graves.size(); i++) {
            GraveState.Entry entry = graves.get(i);
            int number = i + 1;
            Text line = coordinates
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

    private static int adminTeleport(CommandContext<ServerCommandSource> context, int index) throws CommandSyntaxException {
        ServerPlayerEntity admin = context.getSource().getPlayerOrThrow();
        ServerPlayerEntity target = EntityArgumentType.getPlayer(context, "target");
        List<GraveState.Entry> graves = GraveState.get(context.getSource().getServer()).getGraves(target.getUuid());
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
        ServerWorld world = context.getSource().getServer().getWorld(entry.dimension());
        if (world == null) {
            context.getSource().sendError(Text.translatable("message.apsgraves.result.wrong_dimension"));
            return 0;
        }
        admin.teleport(world, entry.pos().getX() + 0.5, entry.pos().getY() + 1.0, entry.pos().getZ() + 0.5, admin.getYaw(), admin.getPitch());
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.teleported", target.getName()), true);
        return 1;
    }

    private static int adminRestore(CommandContext<ServerCommandSource> context, int index) throws CommandSyntaxException {
        ServerPlayerEntity target = EntityArgumentType.getPlayer(context, "target");
        GraveManager.ClaimResult result = GraveManager.remoteClaim(target, index, false, false);
        if (result == GraveManager.ClaimResult.SUCCESS) {
            context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.restored", target.getName()), true);
            return 1;
        }
        context.getSource().sendError(GraveManager.resultMessage(result));
        return 0;
    }

    private static int reload(CommandContext<ServerCommandSource> context) {
        GraveConfig.load();
        context.getSource().sendFeedback(() -> Text.translatable("message.apsgraves.reloaded"), true);
        return 1;
    }
}
