package diax.apsgraves.util;

import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class GraveIds {
    private GraveIds() {
    }

    public static UUID legacy(RegistryKey<World> dimension, BlockPos pos, long time) {
        String seed = dimension.getValue() + "|" + pos.getX() + "|" + pos.getY() + "|" + pos.getZ() + "|" + time;
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
    }

    public static String shortId(UUID id) {
        return id == null ? "-" : id.toString().substring(0, 8);
    }
}
