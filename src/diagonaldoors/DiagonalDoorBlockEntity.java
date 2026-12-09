package diagonaldoors;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Remembers which block the posts were painted with.
 *
 * camo == null is the normal state: the model draws the posts with the door's own
 * texture and the renderer does nothing. Set a camo and the model swaps to the
 * post-less version while the renderer draws the posts with the painted texture.
 */
public class DiagonalDoorBlockEntity extends BlockEntity {

    private static final String CAMO = "camo";

    private BlockState camo;

    public DiagonalDoorBlockEntity(BlockPos pos, BlockState state) {
        super(DiagonalDoors.DOOR_ENTITY.get(), pos, state);
    }

    /** null = the posts match the door */
    public BlockState getCamo() {
        return camo;
    }

    public void setCamo(BlockState camo) {
        this.camo = camo;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);

        if (camo != null) {
            tag.put(CAMO, NbtUtils.writeBlockState(camo));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);

        HolderGetter<Block> blocks = registries.lookupOrThrow(Registries.BLOCK);
        camo = tag.contains(CAMO) ? NbtUtils.readBlockState(blocks, tag.getCompound(CAMO)) : null;
    }

    /** so other players see the painted posts too */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
