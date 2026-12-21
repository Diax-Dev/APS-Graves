package diax.apsgraves.util;

import diax.apsgraves.block.GraveBlock;
import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.config.GraveConfig;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.world.World;

public final class GraveInteraction {
    public static final Identifier EARLY = Identifier.of("apsgraves", "early_use");

    private GraveInteraction() {
    }

    public static void init() {
        UseBlockCallback.EVENT.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(EARLY, GraveInteraction::onUse);
    }

    private static ActionResult onUse(PlayerEntity player, World world, Hand hand, BlockHitResult hit) {
        GraveConfig settings = GraveConfig.get();
        if (!settings.bypassClaimProtection) return ActionResult.PASS;
        if (player.isSpectator()) return ActionResult.PASS;
        BlockState state = world.getBlockState(hit.getBlockPos());
        if (!(state.getBlock() instanceof GraveBlock)) return ActionResult.PASS;
        if (hand != Hand.MAIN_HAND) return ActionResult.CONSUME;
        if (world.isClient) return ActionResult.SUCCESS;
        if (!settings.bypassClaimForNonOwners && world.getBlockEntity(hit.getBlockPos()) instanceof GraveBlockEntity grave && !grave.canOpen(player)) {
            return ActionResult.PASS;
        }
        return state.onUse(world, player, hit);
    }
}
