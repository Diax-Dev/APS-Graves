package diax.apsgraves.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.state.StateManager;

public class GraveShellBlock extends Block {
    public static final MapCodec<GraveShellBlock> CODEC = createCodec(GraveShellBlock::new);

    public GraveShellBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(GraveBlock.COLOR, GraveColor.RED));
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(GraveBlock.COLOR);
    }
}
