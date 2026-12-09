package diagonaldoors;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Builds the one block entity type the doors share.
 *
 * Normally this is BlockEntityType.Builder.of(...), but the jars the game ships here
 * declare BlockEntityType.BlockEntitySupplier private, so that call cannot even be
 * compiled. This does the same job through reflection, once, at startup, and hands
 * back an ordinary BlockEntityType.
 */
final class DoorEntityTypes {

    private DoorEntityTypes() {
    }

    static BlockEntityType<DiagonalDoorBlockEntity> create(Block... blocks) {
        try {
            Class<?> supplierType = Class.forName(
                    "net.minecraft.world.level.block.entity.BlockEntityType$BlockEntitySupplier");

            // the constructor Minecraft wants: (position, blockstate) -> new block entity
            Object supplier = Proxy.newProxyInstance(
                    DoorEntityTypes.class.getClassLoader(),
                    new Class<?>[] { supplierType },
                    (proxy, method, args) -> new DiagonalDoorBlockEntity((BlockPos) args[0], (BlockState) args[1]));

            // 1.21.4 dropped the datafixer Type argument: it is (supplier, blocks) now
            Constructor<BlockEntityType> constructor = BlockEntityType.class.getDeclaredConstructor(
                    supplierType, Set.class);
            constructor.setAccessible(true);

            return constructor.newInstance(supplier, Set.of(blocks));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("could not build the diagonal door block entity type", e);
        }
    }
}
