package diax.apsgraves.client;

import diax.apsgraves.block.GraveBlock;
import diax.apsgraves.block.GraveBlockEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import diax.apsgraves.registry.ModContent;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.texture.PlayerSkinProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;


@Environment(EnvType.CLIENT)
public class GraveBlockEntityRenderer implements BlockEntityRenderer<GraveBlockEntity> {
    private final PlayerEntityModel<AbstractClientPlayerEntity> wide;
    private final PlayerEntityModel<AbstractClientPlayerEntity> slim;

    public GraveBlockEntityRenderer(BlockEntityRendererFactory.Context context) {
        this.wide = new PlayerEntityModel<>(context.getLayerModelPart(EntityModelLayers.PLAYER), false);
        this.slim = new PlayerEntityModel<>(context.getLayerModelPart(EntityModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public void render(GraveBlockEntity entity, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, int overlay) {
        ClientConfig config = ClientConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        BlockState graveState = entity.getCachedState();
        float facing = graveState.get(GraveBlock.FACING).asRotation();

        float fall = fallFactor(entity, tickDelta, config, client);
        if (fall > 0.0F) {
            float dx = config.meteorSlide * fall;
            float dy = config.meteorHeight * fall;
            float dz = config.meteorSlide * fall * 0.5F;
            matrices.push();
            matrices.translate(dx, dy, dz);
            renderShell(graveState, facing, config, client, matrices, vertexConsumers, LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay);
            matrices.pop();
            Random random = client.world.getRandom();
            if (random.nextFloat() < 0.6F) {
                double px = entity.getPos().getX() + 0.5 + dx;
                double py = entity.getPos().getY() + 0.5 + dy;
                double pz = entity.getPos().getZ() + 0.5 + dz;
                client.world.addParticle(ParticleTypes.FLAME, px, py, pz, (random.nextDouble() - 0.5) * 0.05, 0.02, (random.nextDouble() - 0.5) * 0.05);
                client.world.addParticle(ParticleTypes.LARGE_SMOKE, px, py + 0.3, pz, 0.0, 0.03, 0.0);
            }
            return;
        }

        renderShell(graveState, facing, config, client, matrices, vertexConsumers, light, overlay);

        if (!config.renderCrushedPlayer || entity.getProfile() == null) return;
        double limit = config.maxRenderDistance;
        if (client.gameRenderer.getCamera().getPos().squaredDistanceTo(Vec3d.ofCenter(entity.getPos())) > limit * limit) return;

        PlayerSkinProvider skins = client.getSkinProvider();
        var textures = skins.getSkinTextures(entity.getProfile().gameProfile());
        PlayerEntityModel<AbstractClientPlayerEntity> model = "SLIM".equals(textures.model().name()) ? slim : wide;

        Random random = Random.create(entity.getPos().asLong());
        float variation = config.poseVariation;
        pose(model, random, variation);

        float yaw = 180.0F - facing + (random.nextFloat() - 0.5F) * 50.0F * variation;

        matrices.push();
        matrices.translate(0.5, config.bodyHeight, 0.5);
        matrices.scale(config.playerScale, config.thickness * config.playerScale, config.playerScale);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F));
        matrices.translate(0.0, -0.9, 0.0);
        matrices.scale(-1.0F, -1.0F, 1.0F);
        matrices.translate(0.0, -1.501, 0.0);

        VertexConsumer consumer = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(textures.texture()));
        model.render(matrices, consumer, light, overlay, 0xFFFFFFFF);
        matrices.pop();
    }

    private float fallFactor(GraveBlockEntity entity, float tickDelta, ClientConfig config, MinecraftClient client) {
        if (!config.meteorAnimation || client.world == null) return 0.0F;
        int delay = entity.getLandDelay();
        long landed = entity.getLandedAt();
        if (delay <= 0 || landed <= 0) return 0.0F;
        float age = client.world.getTime() + tickDelta - landed;
        if (age < 0.0F || age >= delay) return 0.0F;
        float remaining = 1.0F - age / delay;
        return remaining * remaining;
    }

    private void renderShell(BlockState graveState, float facing, ClientConfig config, MinecraftClient client, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, int overlay) {
        BlockState shell = ModContent.SHELL_BLOCK.getDefaultState().with(GraveBlock.COLOR, graveState.get(GraveBlock.COLOR));
        float yaw = -facing + (config.shellDiagonal ? config.shellYawDegrees : 0.0F);
        float tilt = config.shellDiagonal ? config.shellTiltDegrees : 0.0F;
        float pivot = config.shellPivotHeight;
        matrices.push();
        matrices.translate(0.5, config.shellYOffset, 0.5);
        matrices.scale(config.shellScale, config.shellScale, config.shellScale);
        matrices.translate(-0.5, 0.0, -0.5);
        matrices.translate(0.5, pivot, 0.5);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(tilt));
        matrices.translate(-0.5, -pivot, -0.5);
        client.getBlockRenderManager().renderBlockAsEntity(shell, matrices, vertexConsumers, light, overlay);
        matrices.pop();
    }

    private void pose(PlayerEntityModel<AbstractClientPlayerEntity> model, Random random, float variation) {
        model.head.pitch = 0.0F;
        model.head.yaw = (random.nextFloat() - 0.5F) * 1.2F * variation;
        model.head.roll = (random.nextFloat() - 0.5F) * 0.4F * variation;
        model.body.pitch = 0.0F;
        model.body.yaw = 0.0F;
        model.body.roll = 0.0F;
        model.rightArm.pitch = -0.2F + (random.nextFloat() - 0.5F) * 0.8F * variation;
        model.rightArm.roll = 0.5F + random.nextFloat() * 0.8F * variation;
        model.rightArm.yaw = 0.0F;
        model.leftArm.pitch = -0.2F + (random.nextFloat() - 0.5F) * 0.8F * variation;
        model.leftArm.roll = -0.5F - random.nextFloat() * 0.8F * variation;
        model.leftArm.yaw = 0.0F;
        model.rightLeg.pitch = (random.nextFloat() - 0.5F) * 0.4F * variation;
        model.rightLeg.roll = 0.1F + random.nextFloat() * 0.3F * variation;
        model.rightLeg.yaw = 0.0F;
        model.leftLeg.pitch = (random.nextFloat() - 0.5F) * 0.4F * variation;
        model.leftLeg.roll = -0.1F - random.nextFloat() * 0.3F * variation;
        model.leftLeg.yaw = 0.0F;
        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
    }

    @Override
    public boolean rendersOutsideBoundingBox(GraveBlockEntity blockEntity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return Math.max(ClientConfig.get().maxRenderDistance, ClientConfig.get().shellRenderDistance);
    }
}
