package diax.apsgraves;

import diax.apsgraves.command.GraveCommand;
import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.registry.ModContent;
import diax.apsgraves.registry.ModStats;
import diax.apsgraves.util.GraveInteraction;
import diax.apsgraves.util.GraveSnapshots;
import diax.apsgraves.util.GraveManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

public class APS_Graves implements ModInitializer {
    public static final String MOD_ID = "apsgraves";

    @Override
    public void onInitialize() {
        GraveConfig.load();
        ModContent.init();
        ModStats.init();
        diax.apsgraves.network.ModNetwork.init();
        GraveInteraction.init();

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (!alive && GraveConfig.get().giveCompassOnRespawn && GraveManager.compassTarget(newPlayer) != null) {
                newPlayer.getInventory().offerOrDrop(new ItemStack(ModContent.GRAVE_COMPASS));
            }
        });

        ServerLifecycleEvents.SERVER_STARTED.register(server -> GraveSnapshots.prune(server));

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayerEntity player) {
                GraveManager.onPlayerDeath(player, source);
            }
            return true;
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> GraveCommand.register(dispatcher));
    }
}
