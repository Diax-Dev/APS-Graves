package diax.apsgraves.util;

import diax.apsgraves.block.GraveColor;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class GraveState extends PersistentState {
    public static final int DATA_VERSION = 2;

    public record Entry(UUID id, BlockPos pos, RegistryKey<World> dimension, long time, GraveColor color, String causeType, String epitaphKey, UUID linkedTo) {
        public boolean matches(RegistryKey<World> key, BlockPos other) {
            return dimension.equals(key) && pos.equals(other);
        }

        public Entry withColor(GraveColor newColor) {
            return new Entry(id, pos, dimension, time, newColor, causeType, epitaphKey, linkedTo);
        }
    }

    public static final Type<GraveState> TYPE = new Type<>(GraveState::new, GraveState::fromNbt, null);

    private final Map<UUID, List<Entry>> graves = new HashMap<>();
    private final Map<UUID, GraveColor> lastColors = new HashMap<>();
    private int sequence;

    public static GraveState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "apsgraves_state");
    }

    public List<Entry> getGraves(UUID player) {
        return Collections.unmodifiableList(graves.getOrDefault(player, new ArrayList<>()));
    }

    public void add(UUID player, Entry entry) {
        graves.computeIfAbsent(player, key -> new ArrayList<>()).add(entry);
        lastColors.put(player, entry.color());
        markDirty();
    }

    public boolean remove(UUID player, Entry entry) {
        List<Entry> list = graves.get(player);
        if (list == null) return false;
        boolean removed = list.remove(entry);
        if (list.isEmpty()) graves.remove(player);
        if (removed) markDirty();
        return removed;
    }

    public void forget(RegistryKey<World> dimension, BlockPos pos) {
        boolean changed = false;
        for (List<Entry> list : new ArrayList<>(graves.values())) {
            changed |= list.removeIf(entry -> entry.matches(dimension, pos));
        }
        graves.values().removeIf(List::isEmpty);
        if (changed) markDirty();
    }

    public Map<UUID, List<Entry>> all() {
        Map<UUID, List<Entry>> copy = new HashMap<>();
        for (Map.Entry<UUID, List<Entry>> entry : graves.entrySet()) {
            copy.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return copy;
    }

    public void replace(UUID player, Entry old, Entry replacement) {
        List<Entry> list = graves.get(player);
        if (list == null) return;
        int index = list.indexOf(old);
        if (index >= 0) {
            list.set(index, replacement);
            markDirty();
        }
    }

    public record Located(UUID owner, Entry entry) {
    }

    public Located findById(UUID id) {
        for (Map.Entry<UUID, List<Entry>> owner : graves.entrySet()) {
            for (Entry entry : owner.getValue()) {
                if (entry.id().equals(id)) return new Located(owner.getKey(), entry);
            }
        }
        return null;
    }

    public List<Entry> children(UUID owner, UUID parent) {
        List<Entry> result = new ArrayList<>();
        for (Entry entry : graves.getOrDefault(owner, new ArrayList<>())) {
            if (parent.equals(entry.linkedTo())) result.add(entry);
        }
        return result;
    }

    public GraveColor getLastColor(UUID player) {
        return lastColors.get(player);
    }

    public int nextSequence() {
        int value = sequence++;
        markDirty();
        return value;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        NbtList players = new NbtList();
        for (Map.Entry<UUID, List<Entry>> playerEntry : graves.entrySet()) {
            NbtCompound playerTag = new NbtCompound();
            playerTag.putUuid("Id", playerEntry.getKey());
            NbtList list = new NbtList();
            for (Entry entry : playerEntry.getValue()) {
                NbtCompound tag = new NbtCompound();
                tag.putInt("X", entry.pos().getX());
                tag.putInt("Y", entry.pos().getY());
                tag.putInt("Z", entry.pos().getZ());
                tag.putString("Dimension", entry.dimension().getValue().toString());
                tag.putLong("Time", entry.time());
                tag.putString("Color", entry.color().asString());
                tag.putUuid("Id", entry.id());
                tag.putString("Cause", entry.causeType() == null ? "other" : entry.causeType());
                tag.putString("Epitaph", entry.epitaphKey() == null ? "" : entry.epitaphKey());
                if (entry.linkedTo() != null) tag.putUuid("Link", entry.linkedTo());
                list.add(tag);
            }
            playerTag.put("Graves", list);
            GraveColor last = lastColors.get(playerEntry.getKey());
            if (last != null) playerTag.putString("Last", last.asString());
            players.add(playerTag);
        }
        nbt.put("Players", players);
        nbt.putInt("Sequence", sequence);
        nbt.putInt("DataVersion", DATA_VERSION);
        return nbt;
    }

    private static GraveState fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        GraveState state = new GraveState();
        state.sequence = nbt.getInt("Sequence");
        NbtList players = nbt.getList("Players", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < players.size(); i++) {
            NbtCompound playerTag = players.getCompound(i);
            if (!playerTag.containsUuid("Id")) continue;
            UUID id = playerTag.getUuid("Id");
            NbtList list = playerTag.getList("Graves", NbtElement.COMPOUND_TYPE);
            List<Entry> entries = new ArrayList<>();
            for (int j = 0; j < list.size(); j++) {
                NbtCompound tag = list.getCompound(j);
                Identifier dimension = Identifier.tryParse(tag.getString("Dimension"));
                if (dimension == null) continue;
                GraveColor color = GraveColor.byName(tag.getString("Color"));
                BlockPos pos = new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z"));
                RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, dimension);
                long time = tag.getLong("Time");
                UUID graveId = tag.containsUuid("Id") ? tag.getUuid("Id") : GraveIds.legacy(key, pos, time);
                String cause = tag.contains("Cause") ? tag.getString("Cause") : "other";
                String epitaph = tag.getString("Epitaph");
                UUID link = tag.containsUuid("Link") ? tag.getUuid("Link") : null;
                entries.add(new Entry(graveId, pos, key, time, color == null ? GraveColor.RED : color, cause, epitaph, link));
            }
            if (!entries.isEmpty()) state.graves.put(id, entries);
            GraveColor last = GraveColor.byName(playerTag.getString("Last"));
            if (last != null) state.lastColors.put(id, last);
        }
        return state;
    }
}
