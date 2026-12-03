package diax.apsgraves;

import diax.apsgraves.command.GraveCommand;
import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.registry.ModContent;
import diax.apsgraves.util.GraveManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.network.ServerPlayerEntity;

public class APS_Graves implements ModInitializer {
    public static final String MOD_ID = "apsgraves";

    @Override
    public void onInitialize() {
        GraveConfig.load();
        ModContent.init();

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayerEntity player) {
                GraveManager.onPlayerDeath(player);
            }
            return true;
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> GraveCommand.register(dispatcher));
    }
}
