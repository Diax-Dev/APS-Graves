package diax.apsgraves.network;

import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.util.Epitaphs;
import diax.apsgraves.util.GraveManager;
import diax.apsgraves.util.GraveState;
import diax.apsgraves.util.GraveStats;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

public final class ModNetwork {
    private ModNetwork() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(OpenLogPayload.ID, OpenLogPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(GraveInfoPayload.ID, GraveInfoPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(LogClaimPayload.ID, LogClaimPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(LogClaimPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> claim(player, payload));
        });
    }

    private static void claim(ServerPlayerEntity player, LogClaimPayload payload) {
        GraveConfig config = GraveConfig.get();
        if (!config.coinRemoteClaim) {
            player.sendMessage(Text.translatable("message.apsgraves.coin_disabled"), true);
            return;
        }
        List<GraveState.Entry> graves = GraveState.get(player.getServer()).getGraves(player.getUuid());
        int index = -1;
        for (int i = 0; i < graves.size(); i++) {
            if (graves.get(i).id().equals(payload.id())) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            player.sendMessage(GraveManager.resultMessage(GraveManager.ClaimResult.STALE), true);
        } else {
            GraveManager.ClaimResult result = GraveManager.remoteClaim(player, index, config.coinRequiredForCommand, true);
            player.sendMessage(result == GraveManager.ClaimResult.SUCCESS
                    ? Text.translatable("message.apsgraves.coin_used")
                    : GraveManager.resultMessage(result), true);
        }
        sendLog(player);
    }

    public static void sendLog(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        GraveConfig config = GraveConfig.get();
        List<GraveState.Entry> graves = GraveState.get(server).getGraves(player.getUuid());
        List<LogEntry> entries = new ArrayList<>();
        long now = server.getOverworld().getTime();
        for (int i = graves.size() - 1; i >= 0; i--) {
            GraveState.Entry entry = graves.get(i);
            int limit = config.rules(entry.dimension()).expireAfterSeconds();
            int left = limit > 0 ? (int) Math.max(0, limit - (now - entry.time()) / 20L) : -1;
            int stacks = -1;
            ServerWorld world = server.getWorld(entry.dimension());
            if (world != null && world.getChunkManager().isChunkLoaded(entry.pos().getX() >> 4, entry.pos().getZ() >> 4)
                    && world.getBlockEntity(entry.pos()) instanceof GraveBlockEntity grave) {
                stacks = grave.countStacks();
            }
            entries.add(new LogEntry(entry.id(), entry.color().ordinal(), entry.pos().getX(), entry.pos().getY(), entry.pos().getZ(),
                    entry.dimension().getValue().toString(), left, stacks, entry.linkedTo() != null,
                    Epitaphs.category(entry.causeType()), entry.epitaphKey() == null ? "" : entry.epitaphKey()));
        }
        ServerPlayNetworking.send(player, new OpenLogPayload(entries, GraveStats.colorMask(server, player.getUuid())));
    }

    public static void sendInfo(ServerPlayerEntity player, GraveBlockEntity grave, OptionalInt syncId) {
        if (syncId.isEmpty()) return;
        List<String> names = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        for (GraveBlockEntity.Note note : grave.getNotes()) {
            names.add(note.name());
            texts.add(note.text());
        }
        boolean canNote = GraveConfig.get().allowGraveNotes;
        ServerPlayNetworking.send(player, new GraveInfoPayload(syncId.getAsInt(), grave.getDeathMessage(), Epitaphs.category(grave.getCauseType()),
                grave.getEpitaphKey(), canNote, names, texts));
    }
}
