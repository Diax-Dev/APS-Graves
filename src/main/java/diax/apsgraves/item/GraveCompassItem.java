package diax.apsgraves.item;

import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.util.GraveManager;
import diax.apsgraves.util.GraveState;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class GraveCompassItem extends Item {
    private static final String[] ARROWS = {"\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"};

    public GraveCompassItem(Settings settings) {
        super(settings);
    }

    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (!(world instanceof ServerWorld serverWorld) || !(entity instanceof ServerPlayerEntity player)) return;
        if (!selected && slot != 40) return;
        GraveConfig config = GraveConfig.get();
        if (serverWorld.getTime() % config.compassIntervalTicks != 0) return;
        GraveState.Entry target = GraveManager.compassTarget(player);
        if (target == null) {
            player.sendMessage(Text.translatable("message.apsgraves.compass_none"), true);
            return;
        }
        if (!target.dimension().equals(serverWorld.getRegistryKey())) {
            if (config.compassCrossDimension) {
                player.sendMessage(Text.translatable("message.apsgraves.compass_other_dimension", target.dimension().getValue().toString()), true);
            } else {
                player.sendMessage(Text.translatable("message.apsgraves.compass_none"), true);
            }
            return;
        }
        double dx = target.pos().getX() + 0.5 - player.getX();
        double dz = target.pos().getZ() + 0.5 - player.getZ();
        double bearing = Math.toDegrees(Math.atan2(-dx, dz));
        double relative = MathHelper.wrapDegrees(bearing - player.getYaw());
        int index = Math.floorMod((int) Math.round(relative / 45.0), 8);
        int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        player.sendMessage(config.compassShowDistance
                ? Text.translatable("message.apsgraves.compass_distance", ARROWS[index], distance)
                : Text.literal(ARROWS[index]), true);
    }
}
