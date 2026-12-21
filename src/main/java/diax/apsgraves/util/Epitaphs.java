package diax.apsgraves.util;

import diax.apsgraves.config.GraveConfig;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.text.Text;
import net.minecraft.util.math.random.Random;

import java.util.Set;

public final class Epitaphs {
    public static final int VARIANTS = 3;

    private static final Set<String> FALL = Set.of("fall", "flyIntoWall", "fallingBlock", "fallingAnvil", "fallingStalactite", "stalagmite");
    private static final Set<String> FIRE = Set.of("inFire", "onFire", "lava", "hotFloor", "lightningBolt", "inWall");
    private static final Set<String> DROWN = Set.of("drown", "freeze");
    private static final Set<String> EXPLOSION = Set.of("explosion", "explosion.player", "fireworks", "badRespawnPoint");
    private static final Set<String> MOB = Set.of("mob", "arrow", "trident", "mobProjectile", "fireball", "sting", "witherSkull", "thorns", "cactus", "sweetBerryBush", "cramming");
    private static final Set<String> VOID = Set.of("outOfWorld", "genericKill");
    private static final Set<String> MAGIC = Set.of("magic", "indirectMagic", "wither", "dragonBreath", "sonic_boom", "dryout");
    private static final Set<String> STARVE = Set.of("starve");

    private Epitaphs() {
    }

    public static String causeType(DamageSource source) {
        return source == null ? "other" : source.getType().msgId();
    }

    public static String category(String causeType) {
        if (causeType == null) return "other";
        if (causeType.equals("player") || causeType.equals("playerAttack")) return "player";
        if (FALL.contains(causeType)) return "fall";
        if (FIRE.contains(causeType)) return "fire";
        if (DROWN.contains(causeType)) return "drown";
        if (EXPLOSION.contains(causeType)) return "explosion";
        if (MOB.contains(causeType)) return "mob";
        if (VOID.contains(causeType)) return "void";
        if (MAGIC.contains(causeType)) return "magic";
        if (STARVE.contains(causeType)) return "starve";
        return "other";
    }

    public static final String CUSTOM_PREFIX = "text:";

    public static String sanitize(String raw, int max) {
        if (raw == null) return "";
        StringBuilder builder = new StringBuilder();
        for (char c : raw.toCharArray()) {
            if (c == '\u00a7' || Character.isISOControl(c)) continue;
            builder.append(c);
        }
        String clean = builder.toString().trim().replaceAll("\\s+", " ");
        return clean.length() > max ? clean.substring(0, max).trim() : clean;
    }

    public static String custom(String raw) {
        String clean = sanitize(raw, GraveConfig.get().maxEpitaphLength);
        return clean.isEmpty() ? "" : CUSTOM_PREFIX + clean;
    }

    public static Text toText(String key) {
        if (key == null || key.isEmpty()) return Text.empty();
        if (key.startsWith(CUSTOM_PREFIX)) return Text.literal(key.substring(CUSTOM_PREFIX.length()));
        return Text.translatable(key);
    }

    public static String keyFor(String causeType, Random random) {
        return "epitaph.apsgraves." + category(causeType) + "." + (1 + random.nextInt(VARIANTS));
    }
}
