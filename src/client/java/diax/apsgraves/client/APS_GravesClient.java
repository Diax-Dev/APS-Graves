package diax.apsgraves.client;

import diax.apsgraves.client.screen.GraveScreen;
import diax.apsgraves.registry.ModContent;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;

@Environment(EnvType.CLIENT)
public class APS_GravesClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientConfig.load();
        ClientNetworking.init();
        BlockEntityRendererFactories.register(ModContent.GRAVE_BLOCK_ENTITY, GraveBlockEntityRenderer::new);
        HandledScreens.register(ModContent.GRAVE_SCREEN_HANDLER, GraveScreen::new);
        BlockRenderLayerMap.INSTANCE.putBlock(ModContent.GRAVE_BLOCK, RenderLayer.getCutout());
    }
}
