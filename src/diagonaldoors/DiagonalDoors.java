package diagonaldoors;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registers every door pair.
 *
 * Adding a door: one line in DOORS, one line in generate_assets.py, then rebuild.
 * "diagonaldoor" is the oak one and keeps the old KubeJS id, so existing worlds
 * still point at it. The open half of a door is always "<id>_open".
 */
@Mod(DiagonalDoors.MODID)
public class DiagonalDoors {

    public static final String MODID = "diagonaldoors";

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MODID);

    /**
     * Half the posts' painting feature, so it can be switched off in one place:
     * false keeps the block entity and the assets but makes clicking do nothing.
     */
    public static final boolean CAMO_ENABLED = true;

    private static final String[] DOORS = {
            "diagonaldoor",             // oak
            "spruce_diagonaldoor",
            "birch_diagonaldoor",
            "jungle_diagonaldoor",
            "acacia_diagonaldoor",
            "dark_oak_diagonaldoor",
            "mangrove_diagonaldoor",
            "cherry_diagonaldoor",
            "bamboo_diagonaldoor",
            "crimson_diagonaldoor",
            "warped_diagonaldoor",
            "iron_diagonaldoor",
    };

    private static final Map<String, RegistryObject<DiagonalDoorBlock>> CLOSED = new HashMap<>();
    private static final Map<String, RegistryObject<DiagonalDoorBlock>> OPEN = new HashMap<>();

    /** one block entity type for every door half: it remembers the painted post texture */
    public static final Supplier<BlockEntityType<DiagonalDoorBlockEntity>> DOOR_ENTITY = BLOCK_ENTITIES.register(
            "diagonaldoor",
            () -> DoorEntityTypes.create(
                    BLOCKS.getEntries().stream().map(holder -> (Block) holder.get()).toArray(Block[]::new)));

    /** the invisible upper half every door uses: no state, no model, just the upper click box */
    public static final RegistryObject<DiagonalDoorTopBlock> DOOR_TOP = BLOCKS.register("door_top",
            () -> new DiagonalDoorTopBlock());

    /** the tab vanilla doors live in */
    private static final ResourceLocation BUILDING_BLOCKS = ResourceLocation.withDefaultNamespace("building_blocks");

    static {
        for (String id : DOORS) {
            DoorMaterial material = id.startsWith("iron") ? DoorMaterial.IRON : DoorMaterial.WOOD;

            CLOSED.put(id, BLOCKS.register(id,
                    () -> new DiagonalDoorBlock(id, false, material, properties(material))));
            OPEN.put(id, BLOCKS.register(id + "_open",
                    () -> new DiagonalDoorBlock(id, true, material, properties(material))));

            // every door has an item, even the iron one - you just can't click it open
            ITEMS.register(id, () -> new BlockItem(blockFor(id, false), new Item.Properties()));
        }
    }

    public DiagonalDoors(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();

        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener(this::addToCreativeTab);

        // the renderer class is client only, so only reach for it in a client
        if (FMLEnvironment.dist.isClient()) {
            modBus.addListener(ClientSetup::registerRenderers);
        }
    }

    /**
     * Puts every closed door in the Building Blocks tab (where vanilla doors live).
     * accept(ItemLike) adds it to the tab *and* the search tab.
     */
    private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (!event.getTabKey().location().equals(BUILDING_BLOCKS)) {
            return;
        }

        for (String id : DOORS) {
            event.accept(blockFor(id, false));
        }
    }

    /** the closed or open half of a door, by its base id */
    public static Block blockFor(String id, boolean open) {
        return (open ? OPEN : CLOSED).get(id).get();
    }

    private static BlockBehaviour.Properties properties(DoorMaterial material) {
        if (material == DoorMaterial.IRON) {
            return BlockBehaviour.Properties.of()
                    .strength(5.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .requiresCorrectToolForDrops();
        }

        return BlockBehaviour.Properties.of()
                .strength(0.9F)
                .sound(SoundType.WOOD)
                .noOcclusion();
    }
}
