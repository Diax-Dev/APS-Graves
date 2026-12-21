package diax.apsgraves.registry;

import diax.apsgraves.APS_Graves;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.stat.StatFormatter;
import net.minecraft.stat.Stats;
import net.minecraft.util.Identifier;

public final class ModStats {
    public static final Identifier GRAVES_CREATED = register("graves_created");
    public static final Identifier GRAVES_RECOVERED = register("graves_recovered");
    public static final Identifier GRAVES_EXPIRED = register("graves_expired");
    public static final Identifier ITEMS_SAVED = register("items_saved");

    private ModStats() {
    }

    private static Identifier register(String name) {
        Identifier id = Identifier.of(APS_Graves.MOD_ID, name);
        Registry.register(Registries.CUSTOM_STAT, id, id);
        Stats.CUSTOM.getOrCreateStat(id, StatFormatter.DEFAULT);
        return id;
    }

    public static void init() {
    }
}
