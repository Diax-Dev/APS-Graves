package diax.apsgraves.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.config.GraveConfig;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class GraveExport {
    public record Result(Path path, int graves, int withItems) {
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private GraveExport() {
    }

    public static Result write(MinecraftServer server, boolean load) throws IOException {
        GraveState state = GraveState.get(server);
        JsonArray graves = new JsonArray();
        int forced = 0;
        int withItems = 0;
        int limit = GraveConfig.get().orphanScanLimit;

        for (Map.Entry<UUID, List<GraveState.Entry>> owner : state.all().entrySet()) {
            String ownerName = server.getUserCache() == null ? owner.getKey().toString()
                    : server.getUserCache().getByUuid(owner.getKey()).map(profile -> profile.getName()).orElse(owner.getKey().toString());
            for (GraveState.Entry entry : owner.getValue()) {
                JsonObject object = new JsonObject();
                object.addProperty("id", entry.id().toString());
                object.addProperty("owner", owner.getKey().toString());
                object.addProperty("ownerName", ownerName);
                object.addProperty("linkedTo", entry.linkedTo() == null ? null : entry.linkedTo().toString());
                object.addProperty("dimension", entry.dimension().getValue().toString());
                object.addProperty("x", entry.pos().getX());
                object.addProperty("y", entry.pos().getY());
                object.addProperty("z", entry.pos().getZ());
                object.addProperty("color", entry.color().asString());
                object.addProperty("cause", entry.causeType());
                object.addProperty("epitaph", entry.epitaphKey());
                object.addProperty("createdWorldTime", entry.time());

                ServerWorld world = server.getWorld(entry.dimension());
                GraveBlockEntity grave = null;
                if (world != null) {
                    BlockPos pos = entry.pos();
                    boolean loaded = world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4);
                    if (loaded || (load && forced < limit)) {
                        if (!loaded) forced++;
                        if (world.getBlockEntity(pos) instanceof GraveBlockEntity candidate && entry.id().equals(candidate.getGraveId())) {
                            grave = candidate;
                        }
                    }
                }
                object.addProperty("blockPresent", grave != null);
                if (grave != null) {
                    withItems++;
                    object.addProperty("experience", grave.getExperience());
                    object.addProperty("ageSeconds", grave.ageSeconds());
                    JsonArray items = new JsonArray();
                    for (int slot = 0; slot < grave.size(); slot++) {
                        ItemStack stack = grave.getStack(slot);
                        if (stack.isEmpty()) continue;
                        JsonObject item = new JsonObject();
                        item.addProperty("slot", slot);
                        item.addProperty("item", Registries.ITEM.getId(stack.getItem()).toString());
                        item.addProperty("count", stack.getCount());
                        items.add(item);
                    }
                    object.add("items", items);
                }
                graves.add(object);
            }
        }

        JsonObject root = new JsonObject();
        root.addProperty("generated", LocalDateTime.now().toString());
        root.addProperty("count", graves.size());
        root.add("graves", graves);

        Path directory = GraveSnapshots.root(server).resolve("exports");
        Files.createDirectories(directory);
        Path file = directory.resolve("graves_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".json");
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(root, writer);
        }
        return new Result(file, graves.size(), withItems);
    }
}
