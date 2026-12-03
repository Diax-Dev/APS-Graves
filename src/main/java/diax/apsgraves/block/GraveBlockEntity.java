package diax.apsgraves.block;

import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.registry.ModContent;
import diax.apsgraves.screen.GraveScreenHandler;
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
import net.minecraft.particle.ParticleTypes;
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

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class GraveBlockEntity extends BlockEntity implements Inventory, NamedScreenHandlerFactory {
    public static final int SIZE = 162;

    public record AccessoryRef(String type, int index, boolean cosmetic) {
    }

    private final DefaultedList<ItemStack> items = DefaultedList.ofSize(SIZE, ItemStack.EMPTY);
    private UUID owner;
    private String ownerName = "";
    private long createdAt;
    private int experience;
    private ProfileComponent profile;
    private final Map<Integer, AccessoryRef> refs = new HashMap<>();

    public GraveBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.GRAVE_BLOCK_ENTITY, pos, state);
    }

    public static void tick(World world, BlockPos pos, BlockState state, GraveBlockEntity grave) {
        if (!(world instanceof ServerWorld serverWorld)) return;
        GraveConfig config = GraveConfig.get();
        long time = world.getTime();

        if (config.ambientParticles && time % config.particleIntervalTicks == 0) {
            serverWorld.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 1, 0.25, 0.1, 0.25, 0.01);
        }

        if (time % 20 == 0 && config.expireAfterSeconds > 0 && grave.secondsUntilExpiry() == 0) {
            GraveManager.expire(serverWorld, pos, config.expireAction);
        }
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
        int limit = GraveConfig.get().expireAfterSeconds;
        if (limit <= 0) return -1;
        return (int) Math.max(0, limit - ageSeconds());
    }

    public int secondsUntilPublic() {
        int limit = GraveConfig.get().publicAfterSeconds;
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
        return Inventory.canPlayerUse(this, player);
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
        NbtList refList = new NbtList();
        for (Map.Entry<Integer, AccessoryRef> entry : refs.entrySet()) {
            NbtCompound tag = new NbtCompound();
            tag.putInt("Slot", entry.getKey());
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
        profile = null;
        if (nbt.contains("Profile")) {
            ProfileComponent.CODEC.parse(lookup.getOps(NbtOps.INSTANCE), nbt.get("Profile")).result().ifPresent(value -> profile = value);
        }
        createdAt = nbt.getLong("CreatedAt");
        experience = nbt.getInt("Experience");
        refs.clear();
        NbtList refList = nbt.getList("Refs", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < refList.size(); i++) {
            NbtCompound tag = refList.getCompound(i);
            refs.put(tag.getInt("Slot"), new AccessoryRef(tag.getString("Type"), tag.getInt("Index"), tag.getBoolean("Cosmetic")));
        }
    }
}
