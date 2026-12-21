package diax.apsgraves.util;

import diax.apsgraves.block.GraveColor;
import diax.apsgraves.config.GraveConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

public final class CobblemonWakeUp {
    private CobblemonWakeUp() {
    }

    public static void tryWake(ServerPlayerEntity player, ServerWorld world, BlockPos pos, GraveColor color, boolean owner) {
        GraveConfig config = GraveConfig.get();
        if (!config.cobblemonWakeUp || !FabricLoader.getInstance().isModLoaded("cobblemon")) return;
        if (config.wakeUpOwnerOnly && !owner) return;
        boolean shiny = color == GraveColor.SHINY;
        int chance = shiny ? config.wakeUpShinyChancePercent : config.wakeUpChancePercent;
        if (chance <= 0 || world.getRandom().nextInt(100) >= chance) return;

        String command = config.wakeUpCommand
                .replace("{x}", String.valueOf(pos.getX()))
                .replace("{y}", String.valueOf(pos.getY() + 1))
                .replace("{z}", String.valueOf(pos.getZ()))
                .replace("{level}", String.valueOf(config.wakeUpLevel))
                .replace("{shiny}", shiny ? "shiny=true" : "")
                .trim();
        ServerCommandSource source = world.getServer().getCommandSource().withWorld(world).withLevel(4).withSilent();
        try {
            world.getServer().getCommandManager().executeWithPrefix(source, command);
        } catch (Exception ignored) {
            return;
        }
        world.spawnParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 20, 0.4, 0.5, 0.4, 0.05);
        if (config.playSounds) {
            world.playSound(null, pos, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.BLOCKS, 1.0F, 1.2F);
        }
        player.sendMessage(Text.translatable("message.apsgraves.minior_wakes"), false);
    }
}
