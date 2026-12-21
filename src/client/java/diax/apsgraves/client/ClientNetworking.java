package diax.apsgraves.client;

import diax.apsgraves.client.screen.DeathLogScreen;
import diax.apsgraves.client.screen.GraveScreen;
import diax.apsgraves.network.GraveInfoPayload;
import diax.apsgraves.network.OpenLogPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;

@Environment(EnvType.CLIENT)
public final class ClientNetworking {
    private ClientNetworking() {
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(OpenLogPayload.ID, (payload, context) -> {
            MinecraftClient client = context.client();
            client.execute(() -> {
                if (client.currentScreen instanceof DeathLogScreen screen) {
                    screen.update(payload);
                } else {
                    client.setScreen(new DeathLogScreen(payload));
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(GraveInfoPayload.ID, (payload, context) -> {
            MinecraftClient client = context.client();
            client.execute(() -> {
                if (client.currentScreen instanceof GraveScreen screen && screen.getScreenHandler().syncId == payload.syncId()) {
                    screen.setInfo(payload);
                }
            });
        });
    }
}
