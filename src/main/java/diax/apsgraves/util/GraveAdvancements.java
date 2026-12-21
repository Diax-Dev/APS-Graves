package diax.apsgraves.util;

import diax.apsgraves.APS_Graves;
import diax.apsgraves.config.GraveConfig;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class GraveAdvancements {
    private GraveAdvancements() {
    }

    public static void grant(ServerPlayerEntity player, String name) {
        if (!GraveConfig.get().advancements || player.getServer() == null) return;
        AdvancementEntry entry = player.getServer().getAdvancementLoader().get(Identifier.of(APS_Graves.MOD_ID, name));
        if (entry != null) {
            player.getAdvancementTracker().grantCriterion(entry, "done");
        }
    }
}
