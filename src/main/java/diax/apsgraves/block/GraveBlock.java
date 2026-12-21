package diax.apsgraves.block;

import com.mojang.serialization.MapCodec;
import diax.apsgraves.config.GraveConfig;
import diax.apsgraves.registry.ModContent;
import diax.apsgraves.util.GraveManager;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.Waterloggable;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;

public class GraveBlock extends BlockWithEntity implements Waterloggable {
    public static final MapCodec<GraveBlock> CODEC = createCodec(GraveBlock::new);
    public static final EnumProperty<GraveColor> COLOR = EnumProperty.of("color", GraveColor.class);
    public static final DirectionProperty FACING = HorizontalFacingBlock.FACING;
    public static final BooleanProperty WATERLOGGED = Properties.WATERLOGGED;
    private static final VoxelShape SHAPE = VoxelShapes.cuboid(0.0625, 0.0, 0.0625, 0.9375, 0.625, 0.9375);

    public GraveBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState()
                .with(COLOR, GraveColor.RED)
                .with(FACING, Direction.NORTH)
                .with(WATERLOGGED, false));
    }

    public static AbstractBlock.Settings createSettings() {
        GraveConfig config = GraveConfig.get();
        int light = config.lightLevel;
        AbstractBlock.Settings settings = AbstractBlock.Settings.create()
                .mapColor(MapColor.PURPLE)
                .sounds(BlockSoundGroup.AMETHYST_BLOCK)
                .nonOpaque()
                .dropsNothing()
                .pistonBehavior(PistonBehavior.BLOCK)
                .luminance(state -> light);
        if (config.breakable) {
            settings.strength(config.hardness, config.blastResistance);
        } else {
            settings.strength(-1.0F, 3600000.0F);
        }
        return settings;
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(COLOR, FACING, WATERLOGGED);
    }

    @Nullable
    @Override
    public BlockState getPlacementState(ItemPlacementContext context) {
        FluidState fluid = context.getWorld().getFluidState(context.getBlockPos());
        GraveColor color = GraveColor.byIndex(context.getWorld().getRandom().nextInt(GraveColor.values().length));
        return getDefaultState()
                .with(COLOR, color)
                .with(FACING, context.getHorizontalPlayerFacing().getOpposite())
                .with(WATERLOGGED, fluid.getFluid() == Fluids.WATER);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.get(WATERLOGGED) ? Fluids.WATER.getStill(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState, WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        if (state.get(WATERLOGGED)) {
            world.scheduleFluidTick(pos, Fluids.WATER, Fluids.WATER.getTickRate(world));
        }
        return super.getStateForNeighborUpdate(state, direction, neighborState, world, pos, neighborPos);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new GraveBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        if (world.isClient) return null;
        return validateTicker(type, ModContent.GRAVE_BLOCK_ENTITY, GraveBlockEntity::tick);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world.isClient) return ActionResult.SUCCESS;
        if (!(player instanceof ServerPlayerEntity serverPlayer)) return ActionResult.PASS;
        if (!(world.getBlockEntity(pos) instanceof GraveBlockEntity grave)) return ActionResult.PASS;

        if (!grave.isVerified() && world instanceof ServerWorld serverWorld
                && GraveManager.verify(serverWorld, pos, grave, true) == GraveManager.Integrity.NEUTRALISED) {
            return ActionResult.CONSUME;
        }

        if (!grave.canOpen(serverPlayer)) {
            serverPlayer.sendMessage(Text.translatable("message.apsgraves.not_yours"), true);
            return ActionResult.CONSUME;
        }

        if (serverPlayer.isSneaking() && GraveConfig.get().sneakQuickClaim) {
            GraveManager.giveContents(serverPlayer, grave);
            GraveManager.finishIfEmpty(serverPlayer, grave);
            serverPlayer.sendMessage(Text.translatable("message.apsgraves.claimed"), true);
            return ActionResult.CONSUME;
        }

        GraveManager.openGrave(serverPlayer, grave);
        return ActionResult.CONSUME;
    }

    @Override
    protected void onExploded(BlockState state, World world, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> stackMerger) {
        if (GraveConfig.get().explosionProof) return;
        super.onExploded(state, world, pos, explosion, stackMerger);
    }

    @Override
    public boolean shouldDropItemsOnExplosion(Explosion explosion) {
        return false;
    }

    @Override
    protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            if (world instanceof ServerWorld serverWorld && world.getBlockEntity(pos) instanceof GraveBlockEntity grave) {
                net.minecraft.util.ItemScatterer.spawn(world, pos, grave);
                GraveManager.spillExperience(serverWorld, pos, grave.getExperience());
                grave.setExperience(0);
                GraveManager.forget(serverWorld, pos);
            }
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }
}
