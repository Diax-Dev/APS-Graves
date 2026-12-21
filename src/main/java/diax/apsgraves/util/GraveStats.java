package diax.apsgraves.util;

import diax.apsgraves.config.GraveConfig;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class GraveStats extends PersistentState {
    public enum Metric {
        CREATED, RECOVERED, EXPIRED, ITEMS, XP;

        public static Metric byName(String name) {
            if (name == null) return null;
            for (Metric metric : values()) {
                if (metric.name().equalsIgnoreCase(name.trim())) return metric;
            }
            return null;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static class Counters {
        public String name = "";
        public int created;
        public int recovered;
        public int expired;
        public long items;
        public long xp;
        public int colors;
        public String epitaph = "";

        public long value(Metric metric) {
            return switch (metric) {
                case CREATED -> created;
                case RECOVERED -> recovered;
                case EXPIRED -> expired;
                case ITEMS -> items;
                case XP -> xp;
            };
        }
    }

    public record Ranked(UUID id, Counters counters) {
    }

    public static final Type<GraveStats> TYPE = new Type<>(GraveStats::new, GraveStats::fromNbt, null);

    private final Map<UUID, Counters> data = new HashMap<>();

    public static GraveStats get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "apsgraves_stats");
    }

    public Counters find(UUID id) {
        return data.get(id);
    }

    private Counters touch(UUID id, String name) {
        Counters counters = data.computeIfAbsent(id, key -> new Counters());
        if (name != null && !name.isEmpty()) counters.name = name;
        markDirty();
        return counters;
    }

    public List<Ranked> top(Metric metric, int limit) {
        List<Ranked> ranked = new ArrayList<>();
        for (Map.Entry<UUID, Counters> entry : data.entrySet()) {
            if (entry.getValue().value(metric) > 0) ranked.add(new Ranked(entry.getKey(), entry.getValue()));
        }
        ranked.sort((a, b) -> Long.compare(b.counters().value(metric), a.counters().value(metric)));
        return ranked.size() > limit ? new ArrayList<>(ranked.subList(0, limit)) : ranked;
    }

    public static void unlock(MinecraftServer server, UUID id, String name, diax.apsgraves.block.GraveColor color) {
        if (!GraveConfig.get().collectionTracker || id == null || color == null) return;
        get(server).touch(id, name).colors |= 1 << color.ordinal();
    }

    public static int colorMask(MinecraftServer server, UUID id) {
        Counters counters = get(server).find(id);
        return counters == null ? 0 : counters.colors;
    }

    public static String pendingEpitaph(MinecraftServer server, UUID id) {
        Counters counters = get(server).find(id);
        return counters == null ? "" : counters.epitaph;
    }

    public static void setPendingEpitaph(MinecraftServer server, UUID id, String name, String epitaph) {
        get(server).touch(id, name).epitaph = epitaph == null ? "" : epitaph;
    }

    public static void created(MinecraftServer server, UUID id, String name) {
        if (!GraveConfig.get().trackStats || id == null) return;
        get(server).touch(id, name).created++;
    }

    public static void recovered(MinecraftServer server, UUID id, String name) {
        if (!GraveConfig.get().trackStats || id == null) return;
        get(server).touch(id, name).recovered++;
    }

    public static void expired(MinecraftServer server, UUID id, String name) {
        if (!GraveConfig.get().trackStats || id == null) return;
        get(server).touch(id, name).expired++;
    }

    public static void items(MinecraftServer server, UUID id, String name, long amount) {
        if (!GraveConfig.get().trackStats || id == null || amount <= 0) return;
        get(server).touch(id, name).items += amount;
    }

    public static void experience(MinecraftServer server, UUID id, String name, long amount) {
        if (!GraveConfig.get().trackStats || id == null || amount <= 0) return;
        get(server).touch(id, name).xp += amount;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        NbtList list = new NbtList();
        for (Map.Entry<UUID, Counters> entry : data.entrySet()) {
            NbtCompound tag = new NbtCompound();
            Counters counters = entry.getValue();
            tag.putUuid("Id", entry.getKey());
            tag.putString("Name", counters.name);
            tag.putInt("Created", counters.created);
            tag.putInt("Recovered", counters.recovered);
            tag.putInt("Expired", counters.expired);
            tag.putLong("Items", counters.items);
            tag.putLong("Xp", counters.xp);
            tag.putInt("Colors", counters.colors);
            tag.putString("Epitaph", counters.epitaph);
            list.add(tag);
        }
        nbt.put("Players", list);
        return nbt;
    }

    private static GraveStats fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        GraveStats stats = new GraveStats();
        NbtList list = nbt.getList("Players", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound tag = list.getCompound(i);
            if (!tag.containsUuid("Id")) continue;
            Counters counters = new Counters();
            counters.name = tag.getString("Name");
            counters.created = tag.getInt("Created");
            counters.recovered = tag.getInt("Recovered");
            counters.expired = tag.getInt("Expired");
            counters.items = tag.getLong("Items");
            counters.xp = tag.getLong("Xp");
            counters.colors = tag.getInt("Colors");
            counters.epitaph = tag.getString("Epitaph");
            stats.data.put(tag.getUuid("Id"), counters);
        }
        return stats;
    }
}
