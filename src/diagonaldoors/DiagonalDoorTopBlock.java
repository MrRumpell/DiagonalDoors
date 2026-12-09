package diagonaldoors;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The invisible upper half of a diagonal door.
 *
 * A two block tall model in one block position can only be clicked in the lower block: the game
 * only tests a block's shape while the aim ray is inside that block's own cell, so aiming at the
 * top of the door found nothing. That is why the crosshair kept slipping off while moving. This
 * block exists so the upper half has something to aim at and right click.
 *
 * It deliberately stores nothing of its own. Its shape is asked of the door below every time,
 * so opening, closing, flipping and painting a door never has to touch this block at all.
 */
public class DiagonalDoorTopBlock extends Block {

    public DiagonalDoorTopBlock() {
        super(BlockBehaviour.Properties.of().strength(2.0F).noOcclusion().sound(SoundType.WOOD));
    }

    /** the door under this block, or null when there is not one */
    private static DiagonalDoorBlock doorBelow(BlockGetter level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());

        return below.getBlock() instanceof DiagonalDoorBlock door ? door : null;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        DiagonalDoorBlock door = doorBelow(level, pos);

        return door == null ? Shapes.empty() : door.upperShape(level.getBlockState(pos.below()));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
            CollisionContext context) {
        DiagonalDoorBlock door = doorBelow(level, pos);

        return door == null ? Shapes.empty() : door.upperCollision(level.getBlockState(pos.below()));
    }

    @Override
    public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        DiagonalDoorBlock door = doorBelow(level, pos);
        if (door == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        BlockPos below = pos.below();
        BlockHitResult moved = new BlockHitResult(hit.getLocation(), hit.getDirection(), below, hit.isInside());

        return door.useItemOn(stack, level.getBlockState(below), level, below, player, hand, moved);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        DiagonalDoorBlock door = doorBelow(level, pos);
        if (door == null) {
            return InteractionResult.PASS;
        }

        BlockPos below = pos.below();
        BlockHitResult moved = new BlockHitResult(hit.getLocation(), hit.getDirection(), below, hit.isInside());

        return door.useWithoutItem(level.getBlockState(below), level, below, player, moved);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos below = pos.below();
        BlockState door = level.getBlockState(below);

        if (!level.isClientSide && door.getBlock() instanceof DiagonalDoorBlock) {
            // breaking the top takes the door with it, and that is the half that gives it back
            level.destroyBlock(below, !player.isCreative());

            // destroying a block from code does not spawn the particles of a player break, so
            // ask for the lower half's burst ourselves - the upper half gets its own from
            // spawnDestroyParticles below
            level.levelEvent(DiagonalDoorBlock.BREAK_PARTICLES, below, Block.getId(door));
        }

        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos,
            boolean movedByPiston) {
        if (level.isClientSide) {
            return;
        }

        DiagonalDoorBlock door = doorBelow(level, pos);
        if (door == null) {
            level.removeBlock(pos, false); // a stray upper half is worth nothing
            return;
        }

        // only forward a signal that is actually there. Forwarding every update would make the
        // door slam shut the instant it opened: opening updates its neighbours, including this.
        if (level.hasNeighborSignal(pos)) {
            door.redstoneFromAbove(level, pos.below());
        }
    }

    /**
     * Break particles are spawned from the state of the block that broke, and this block has no
     * model at all, so the game's own burst is missing-texture squares. Answer with the door's
     * state instead: right texture, and this position is the upper half of it anyway.
     */
    @Override
    protected void spawnDestroyParticles(Level level, Player player, BlockPos pos, BlockState state) {
        BlockState below = level.getBlockState(pos.below());
        if (!(below.getBlock() instanceof DiagonalDoorBlock)) {
            super.spawnDestroyParticles(level, player, pos, state);

            return;
        }

        level.levelEvent(DiagonalDoorBlock.BREAK_PARTICLES, pos, Block.getId(below));
    }

    /** this is only part of a door, so it never gives you an item back */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of();
    }
}
