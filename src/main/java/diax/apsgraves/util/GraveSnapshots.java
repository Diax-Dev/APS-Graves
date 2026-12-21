package diax.apsgraves.util;

import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.block.GraveColor;
import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.registry.ModContent;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

public final class GraveSnapshots {
    private static final Logger LOGGER = LoggerFactory.getLogger("apsgraves");

    public record Snapshot(Path path, long millis, String graveId) {
    }

    private GraveSnapshots() {
    }

    public static Path root(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve("apsgraves");
    }

    private static Path directory(MinecraftServer server, UUID owner) {
        return root(server).resolve("snapshots").resolve(owner.toString());
    }

    public static void save(ServerWorld world, GraveBlockEntity grave, GraveColor color) {
        if (!GraveConfig.get().snapshotsEnabled || grave.getOwner() == null) return;
        try {
            NbtCompound nbt = grave.createNbt(world.getRegistryManager());
            nbt.putString("Dimension", world.getRegistryKey().getValue().toString());
            nbt.putString("Color", color.asString());
            nbt.putInt("PosX", grave.getPos().getX());
            nbt.putInt("PosY", grave.getPos().getY());
            nbt.putInt("PosZ", grave.getPos().getZ());
            long now = System.currentTimeMillis();
            nbt.putLong("Taken", now);
            Path directory = directory(world.getServer(), grave.getOwner());
            Files.createDirectories(directory);
            NbtIo.writeCompressed(nbt, directory.resolve(now + "_" + grave.getGraveId() + ".nbt"));
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not write grave snapshot", exception);
        }
    }

    public static List<Snapshot> list(MinecraftServer server, UUID owner) {
        List<Snapshot> result = new ArrayList<>();
        Path directory = directory(server, owner);
        if (!Files.isDirectory(directory)) return result;
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(path -> path.getFileName().toString().endsWith(".nbt")).forEach(path -> {
                String name = path.getFileName().toString();
                name = name.substring(0, name.length() - 4);
                int split = name.indexOf('_');
                if (split <= 0) return;
                try {
                    result.add(new Snapshot(path, Long.parseLong(name.substring(0, split)), name.substring(split + 1)));
                } catch (NumberFormatException ignored) {
                }
            });
        } catch (IOException exception) {
            LOGGER.warn("Could not list grave snapshots", exception);
        }
        result.sort(Comparator.comparingLong(Snapshot::millis).reversed());
        return result;
    }

    public static NbtCompound read(Path path) throws IOException {
        return NbtIo.readCompressed(path, NbtSizeTracker.ofUnlimitedBytes());
    }

    public static GraveBlockEntity materialise(ServerWorld world, NbtCompound nbt) {
        GraveBlockEntity temp = new GraveBlockEntity(BlockPos.ORIGIN, ModContent.GRAVE_BLOCK.getDefaultState());
        temp.read(nbt, world.getRegistryManager());
        return temp;
    }

    public static int prune(MinecraftServer server) {
        int days = GraveConfig.get().snapshotRetentionDays;
        if (days <= 0) return 0;
        long cutoff = System.currentTimeMillis() - days * 86_400_000L;
        Path base = root(server).resolve("snapshots");
        if (!Files.isDirectory(base)) return 0;
        int removed = 0;
        try (Stream<Path> owners = Files.list(base)) {
            for (Path owner : owners.toList()) {
                if (!Files.isDirectory(owner)) continue;
                try (Stream<Path> files = Files.list(owner)) {
                    for (Path file : files.toList()) {
                        String name = file.getFileName().toString();
                        int split = name.indexOf('_');
                        if (split <= 0) continue;
                        try {
                            if (Long.parseLong(name.substring(0, split)) < cutoff) {
                                Files.deleteIfExists(file);
                                removed++;
                            }
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        } catch (IOException exception) {
            LOGGER.warn("Could not prune grave snapshots", exception);
        }
        return removed;
    }
}
