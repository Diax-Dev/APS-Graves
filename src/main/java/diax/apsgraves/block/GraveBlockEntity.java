package diax.apsgraves.block;

import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.util.GraveEffects;
import diax.apsgraves.registry.ModContent;
import diax.apsgraves.screen.GraveScreenHandler;
import diax.apsgraves.util.GraveIds;
import diax.apsgraves.util.GraveManager;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.UUID;

public class GraveBlockEntity extends BlockEntity implements Inventory, NamedScreenHandlerFactory {
    public static final int SIZE = 162;
    public static final int EXTRA_START = 41;

    public record AccessoryRef(String source, String type, int index, boolean cosmetic) {
    }

    public record Note(UUID author, String name, String text) {
    }

    private final DefaultedList<ItemStack> items = DefaultedList.ofSize(SIZE, ItemStack.EMPTY);
    private UUID owner;
    private String ownerName = "";
    private long createdAt;
    private int experience;
    private ProfileComponent profile;
    private UUID graveId;
    private UUID linkedTo;
    private String causeType = "other";
    private String deathMessage = "";
    private String epitaphKey = "";
    private final Map<Integer, AccessoryRef> refs = new HashMap<>();
    private final Set<UUID> remoteViewers = new HashSet<>();
    private boolean verified;
    private long nextVerify;
    private final List<Note> notes = new ArrayList<>();
    private boolean summaryDirty = true;
    private long landedAt;
    private int landDelay;
    private boolean impacted;
    private int summaryStacks;
    private int summaryExperience;
    private long summaryExpireAt = -1;

    public GraveBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.GRAVE_BLOCK_ENTITY, pos, state);
    }

    public static void tick(World world, BlockPos pos, BlockState state, GraveBlockEntity grave) {
        if (!(world instanceof ServerWorld serverWorld)) return;
        GraveConfig config = GraveConfig.get();
        long time = world.getTime();

        if (!grave.verified && time >= grave.nextVerify) {
            GraveManager.Integrity result = GraveManager.verify(serverWorld, pos, grave, false);
            if (result == GraveManager.Integrity.NEUTRALISED) return;
            if (result == GraveManager.Integrity.DEFER) grave.nextVerify = time + 200;
        }

        if (grave.summaryDirty && time % 10 == 0) {
            grave.summaryDirty = false;
            world.updateListeners(pos, state, state, Block.NOTIFY_LISTENERS);
        }

        GraveColor color = state.get(GraveBlock.COLOR);
        if (!grave.impacted && grave.landedAt > 0) {
            long age = time - grave.landedAt;
            if (age >= grave.landDelay) {
                grave.impacted = true;
                if (age <= grave.landDelay + 40L) GraveEffects.impact(serverWorld, pos, color);
            }
        }

        if (config.ambientParticles && grave.impacted && time % config.particleIntervalTicks == 0) {
            GraveEffects.ambient(serverWorld, pos, color);
        }

        if (color == GraveColor.SHINY && grave.impacted && time % 20 == 0) {
            GraveEffects.shinyChime(serverWorld, pos);
        }

        if (time % 20 == 0 && config.rules(world.getRegistryKey()).expireAfterSeconds() > 0 && grave.secondsUntilExpiry() == 0) {
            GraveManager.expireGrave(serverWorld, pos, config.expireAction);
        }
    }

    @Override
    public void markDirty() {
        super.markDirty();
        summaryDirty = true;
    }

    public List<Note> getNotes() {
        return Collections.unmodifiableList(notes);
    }

    public void addNote(UUID author, String name, String text) {
        int max = GraveConfig.get().maxNotesPerGrave;
        notes.removeIf(note -> note.author().equals(author));
        while (notes.size() >= max) notes.remove(0);
        notes.add(new Note(author, name, text));
        markDirty();
    }

    public boolean clearNotes(UUID author) {
        boolean changed = author == null ? !notes.isEmpty() : notes.removeIf(note -> note.author().equals(author));
        if (author == null) notes.clear();
        if (changed) markDirty();
        return changed;
    }

    public void setEpitaphKey(String key) {
        this.epitaphKey = key == null ? "" : key;
        markDirty();
        if (world != null && !world.isClient) {
            world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_ALL);
        }
    }

    public long getLandedAt() {
        return landedAt;
    }

    public int getLandDelay() {
        return landDelay;
    }

    public int countStacks() {
        int count = 0;
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) count++;
        }
        return count;
    }

    public int getSummaryStacks() {
        return summaryStacks;
    }

    public int getSummaryExperience() {
        return summaryExperience;
    }

    public long getSummaryExpireAt() {
        return summaryExpireAt;
    }

    public boolean isVerified() {
        return verified;
    }

    public void setVerified(boolean verified) {
        this.verified = verified;
    }

    public int freeExtraSlots() {
        int free = 0;
        for (int i = EXTRA_START; i < SIZE; i++) {
            if (items.get(i).isEmpty()) free++;
        }
        return free;
    }

    public boolean addExtra(ItemStack stack, AccessoryRef ref) {
        for (int i = EXTRA_START; i < SIZE; i++) {
            if (items.get(i).isEmpty()) {
                items.set(i, stack);
                if (ref != null) refs.put(i, ref);
                markDirty();
                return true;
            }
        }
        return false;
    }

    public UUID getOwner() {
        return owner;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwner(GameProfile gameProfile) {
        this.owner = gameProfile.getId();
        this.ownerName = gameProfile.getName() == null ? "" : gameProfile.getName();
        this.profile = new ProfileComponent(gameProfile);
        markDirty();
        if (world != null && !world.isClient) {
            world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_ALL);
        }
    }

    public void initGrave(UUID id, String causeType, String deathMessage, String epitaphKey) {
        this.graveId = id;
        this.causeType = causeType == null ? "other" : causeType;
        this.deathMessage = deathMessage == null ? "" : deathMessage;
        this.epitaphKey = epitaphKey == null ? "" : epitaphKey;
        if (world != null && !world.isClient) {
            this.landedAt = world.getTime();
            this.landDelay = GraveConfig.get().meteorDelayTicks;
            this.impacted = false;
        }
        markDirty();
        if (world != null && !world.isClient) {
            world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_ALL);
        }
    }

    public UUID getGraveId() {
        if (graveId == null && world != null) {
            graveId = GraveIds.legacy(world.getRegistryKey(), pos, createdAt);
        }
        return graveId;
    }

    public UUID getLinkedTo() {
        return linkedTo;
    }

    public void setLinkedTo(UUID linkedTo) {
        this.linkedTo = linkedTo;
        markDirty();
    }

    public String getCauseType() {
        return causeType;
    }

    public String getDeathMessage() {
        return deathMessage;
    }

    public String getEpitaphKey() {
        return epitaphKey;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public ProfileComponent getProfile() {
        return profile;
    }

    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup lookup) {
        NbtCompound nbt = new NbtCompound();
        writeProfile(nbt, lookup);
        return nbt;
    }

    private void writeProfile(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        nbt.putString("OwnerName", ownerName);
        if (owner != null) nbt.putUuid("Owner", owner);
        UUID id = getGraveId();
        if (id != null) nbt.putUuid("GraveId", id);
        nbt.putString("Cause", causeType);
        nbt.putString("DeathMessage", deathMessage);
        nbt.putString("Epitaph", epitaphKey);
        if (linkedTo != null) nbt.putUuid("Link", linkedTo);
        nbt.putLong("Landed", landedAt);
        nbt.putInt("LandDelay", landDelay);
        GraveConfig config = GraveConfig.get();
        if (config.previewSummary && world != null && !world.isClient) {
            nbt.putInt("SumStacks", config.previewShowsContents ? countStacks() : -1);
            nbt.putInt("SumXp", config.previewShowsContents ? experience : -1);
            int limit = config.rules(world.getRegistryKey()).expireAfterSeconds();
            nbt.putLong("SumExpire", limit > 0 ? createdAt + limit * 20L : -1L);
        }
        if (profile != null) {
            ProfileComponent.CODEC.encodeStart(lookup.getOps(NbtOps.INSTANCE), profile).result().ifPresent(tag -> nbt.put("Profile", tag));
        }
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
        markDirty();
    }

    public void setRef(int slot, AccessoryRef ref) {
        refs.put(slot, ref);
        markDirty();
    }

    public AccessoryRef getRef(int slot) {
        return refs.get(slot);
    }

    public int pagesInUse() {
        int last = 0;
        for (int i = 0; i < SIZE; i++) {
            if (!items.get(i).isEmpty()) last = i;
        }
        return last / 54 + 1;
    }

    public int getExperience() {
        return experience;
    }

    public void setExperience(int experience) {
        this.experience = Math.max(0, experience);
        markDirty();
    }

    public long ageSeconds() {
        if (world == null) return 0;
        return Math.max(0, (world.getTime() - createdAt) / 20L);
    }

    public int secondsUntilExpiry() {
        int limit = GraveConfig.get().rules(world == null ? null : world.getRegistryKey()).expireAfterSeconds();
        if (limit <= 0) return -1;
        return (int) Math.max(0, limit - ageSeconds());
    }

    public int secondsUntilPublic() {
        int limit = GraveConfig.get().rules(world == null ? null : world.getRegistryKey()).publicAfterSeconds();
        if (limit < 0) return -1;
        return (int) Math.max(0, limit - ageSeconds());
    }

    public boolean canOpen(PlayerEntity player) {
        if (owner == null || owner.equals(player.getUuid())) return true;
        GraveConfig config = GraveConfig.get();
        if (config.opsCanOpen && player.hasPermissionLevel(config.opPermissionLevel)) return true;
        return secondsUntilPublic() == 0;
    }

    @Override
    public int size() {
        return SIZE;
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getStack(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeStack(int slot, int amount) {
        ItemStack result = Inventories.splitStack(items, slot, amount);
        if (!result.isEmpty()) markDirty();
        return result;
    }

    @Override
    public ItemStack removeStack(int slot) {
        return Inventories.removeStack(items, slot);
    }

    @Override
    public void setStack(int slot, ItemStack stack) {
        items.set(slot, stack);
        if (stack.getCount() > getMaxCountPerStack()) {
            stack.setCount(getMaxCountPerStack());
        }
        markDirty();
    }

    @Override
    public boolean canPlayerUse(PlayerEntity player) {
        return remoteViewers.contains(player.getUuid()) || Inventory.canPlayerUse(this, player);
    }

    public void allowRemote(UUID viewer) {
        remoteViewers.add(viewer);
    }

    @Override
    public void onClose(PlayerEntity player) {
        remoteViewers.remove(player.getUuid());
    }

    @Override
    public void clear() {
        Collections.fill(items, ItemStack.EMPTY);
        refs.clear();
        markDirty();
    }

    @Override
    public Text getDisplayName() {
        String name = ownerName.isEmpty() ? "?" : ownerName;
        return Text.translatable("container.apsgraves.grave", name);
    }

    @Override
    public ScreenHandler createMenu(int syncId, PlayerInventory playerInventory, PlayerEntity player) {
        PropertyDelegate delegate = new PropertyDelegate() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case 0 -> Math.min(experience, Short.MAX_VALUE);
                    case 1 -> toMinutes(secondsUntilExpiry());
                    case 2 -> toMinutes(secondsUntilPublic());
                    case 3 -> pagesInUse();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int size() {
                return 4;
            }
        };
        return new GraveScreenHandler(syncId, playerInventory, this, delegate);
    }

    private static int toMinutes(int seconds) {
        if (seconds < 0) return -1;
        return Math.min(Short.MAX_VALUE, (seconds + 59) / 60);
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        super.writeNbt(nbt, lookup);
        Inventories.writeNbt(nbt, items, lookup);
        writeProfile(nbt, lookup);
        nbt.putLong("CreatedAt", createdAt);
        nbt.putInt("Experience", experience);
        NbtList noteList = new NbtList();
        for (Note note : notes) {
            NbtCompound tag = new NbtCompound();
            tag.putUuid("Author", note.author());
            tag.putString("Name", note.name());
            tag.putString("Text", note.text());
            noteList.add(tag);
        }
        nbt.put("Notes", noteList);
        NbtList refList = new NbtList();
        for (Map.Entry<Integer, AccessoryRef> entry : refs.entrySet()) {
            NbtCompound tag = new NbtCompound();
            tag.putInt("Slot", entry.getKey());
            tag.putString("Source", entry.getValue().source());
            tag.putString("Type", entry.getValue().type());
            tag.putInt("Index", entry.getValue().index());
            tag.putBoolean("Cosmetic", entry.getValue().cosmetic());
            refList.add(tag);
        }
        nbt.put("Refs", refList);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        super.readNbt(nbt, lookup);
        Collections.fill(items, ItemStack.EMPTY);
        Inventories.readNbt(nbt, items, lookup);
        owner = nbt.containsUuid("Owner") ? nbt.getUuid("Owner") : null;
        ownerName = nbt.getString("OwnerName");
        graveId = nbt.containsUuid("GraveId") ? nbt.getUuid("GraveId") : null;
        linkedTo = nbt.containsUuid("Link") ? nbt.getUuid("Link") : null;
        causeType = nbt.contains("Cause") ? nbt.getString("Cause") : "other";
        deathMessage = nbt.getString("DeathMessage");
        epitaphKey = nbt.getString("Epitaph");
        profile = null;
        if (nbt.contains("Profile")) {
            ProfileComponent.CODEC.parse(lookup.getOps(NbtOps.INSTANCE), nbt.get("Profile")).result().ifPresent(value -> profile = value);
        }
        landedAt = nbt.getLong("Landed");
        landDelay = nbt.getInt("LandDelay");
        summaryStacks = nbt.contains("SumStacks") ? nbt.getInt("SumStacks") : -1;
        summaryExperience = nbt.contains("SumXp") ? nbt.getInt("SumXp") : -1;
        summaryExpireAt = nbt.contains("SumExpire") ? nbt.getLong("SumExpire") : -1L;
        if (nbt.contains("CreatedAt")) createdAt = nbt.getLong("CreatedAt");
        if (nbt.contains("Experience")) experience = nbt.getInt("Experience");
        notes.clear();
        NbtList noteList = nbt.getList("Notes", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < noteList.size(); i++) {
            NbtCompound tag = noteList.getCompound(i);
            if (tag.containsUuid("Author")) notes.add(new Note(tag.getUuid("Author"), tag.getString("Name"), tag.getString("Text")));
        }
        refs.clear();
        NbtList refList = nbt.getList("Refs", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < refList.size(); i++) {
            NbtCompound tag = refList.getCompound(i);
            refs.put(tag.getInt("Slot"), new AccessoryRef(tag.contains("Source") ? tag.getString("Source") : "accessories", tag.getString("Type"), tag.getInt("Index"), tag.getBoolean("Cosmetic")));
        }
    }
}
