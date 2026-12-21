package diax.apsgraves.item;

import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.network.ModNetwork;
import diax.apsgraves.util.GraveManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class DeathCoinItem extends Item {
    public DeathCoinItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient || !(user instanceof ServerPlayerEntity player)) {
            return TypedActionResult.success(stack);
        }
        if (GraveConfig.get().coinOpensLog) {
            ModNetwork.sendLog(player);
            return TypedActionResult.success(stack);
        }
        if (!GraveConfig.get().coinRemoteClaim) {
            player.sendMessage(Text.translatable("message.apsgraves.coin_disabled"), true);
            return TypedActionResult.fail(stack);
        }
        GraveManager.ClaimResult result = GraveManager.remoteClaim(player, -1, true, true);
        player.sendMessage(result == GraveManager.ClaimResult.SUCCESS
                ? Text.translatable("message.apsgraves.coin_used")
                : GraveManager.resultMessage(result), true);
        return result == GraveManager.ClaimResult.SUCCESS ? TypedActionResult.success(stack) : TypedActionResult.fail(stack);
    }
}
