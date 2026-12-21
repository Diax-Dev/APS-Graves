package diax.apsgraves.util;

import diax.apsgraves.block.GraveColor;
import diax.apsgraves.config.GraveConfig;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class GraveEffects {
    private GraveEffects() {
    }

    private static SimpleParticleType particle(GraveColor color) {
        String id = GraveConfig.get().colorParticles.get(color.asString());
        Identifier identifier = id == null ? null : Identifier.tryParse(id);
        if (identifier != null && Registries.PARTICLE_TYPE.get(identifier) instanceof SimpleParticleType simple) return simple;
        return ParticleTypes.SOUL_FIRE_FLAME;
    }

    private static SoundEvent sound(GraveColor color) {
        String id = GraveConfig.get().colorSounds.get(color.asString());
        Identifier identifier = id == null || id.isEmpty() ? null : Identifier.tryParse(id);
        if (identifier != null) {
            SoundEvent event = Registries.SOUND_EVENT.get(identifier);
            if (event != null) return event;
        }
        return SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE;
    }

    private static float pitch(GraveColor color) {
        Float value = GraveConfig.get().colorPitch.get(color.asString());
        return value == null ? 1.0F : Math.max(0.5F, Math.min(2.0F, value));
    }

    public static void play(ServerWorld world, BlockPos pos, GraveColor color, float pitchFactor) {
        if (!GraveConfig.get().playSounds) return;
        world.playSound(null, pos, sound(color), SoundCategory.BLOCKS, 1.0F, pitch(color) * pitchFactor);
    }

    public static void impact(ServerWorld world, BlockPos pos, GraveColor color) {
        GraveConfig config = GraveConfig.get();
        play(world, pos, color, 0.8F);
        if (!config.impactEffects) return;
        world.spawnParticles(particle(color), pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, config.impactParticleCount, 0.5, 0.3, 0.5, 0.08);
        world.spawnParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, Math.max(4, config.impactParticleCount / 3), 0.6, 0.1, 0.6, 0.02);
        if (color == GraveColor.SHINY) {
            world.spawnParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, config.impactParticleCount, 0.6, 0.5, 0.6, 0.12);
        }
    }

    public static void ambient(ServerWorld world, BlockPos pos, GraveColor color) {
        int count = color == GraveColor.SHINY ? 3 : 1;
        world.spawnParticles(particle(color), pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, count, 0.25, 0.1, 0.25, 0.01);
    }

    public static void shinyChime(ServerWorld world, BlockPos pos) {
        GraveConfig config = GraveConfig.get();
        if (config.shinyChimeChancePercent <= 0 || world.getRandom().nextInt(100) >= config.shinyChimeChancePercent) return;
        if (config.playSounds) {
            world.playSound(null, pos, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.BLOCKS, 0.8F, 1.6F);
        }
        world.spawnParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 12, 0.4, 0.5, 0.4, 0.05);
    }
}
