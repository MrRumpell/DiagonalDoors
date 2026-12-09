package diagonaldoors;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The diagonal door.
 *
 * There are two blocks: the closed one and the open one. Clicking a door replaces
 * it with the other one, keeping facing and flip. Redstone does the same, but only
 * when the signal actually changes (a trigger, not a latch).
 */
public class DiagonalDoorBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** which post the leaf hinges from: false = the first post, true = the other one */
    public static final BooleanProperty FLIP = BooleanProperty.create("flip");

    /** which side of the posts the open leaf hangs on: false = the side it was modelled on */
    public static final BooleanProperty SIDE = BooleanProperty.create("side");

    /** true once the posts carry a painted texture; swaps to the post-less model */
    public static final BooleanProperty CAMO = BooleanProperty.create("camo");

    // the leaf in the model: x/z corners in 1/16 block, plus the y rotation used there
    private static final double[] CLOSED_PANEL = { 1.25, 3.5, 4.25, 19.5 };
    private static final double[] OPEN_PANEL = { -14.75, 3.5, 1.25, 6.5 };
    private static final double CLOSED_ANGLE = 45.0;
    private static final double OPEN_ANGLE = 22.5;
    private static final double PIVOT_X = 1.25;
    private static final double PIVOT_Z = 3.5;

    // the two corner posts either side of the leaf: they do not move when it opens.
    // 0.02 blocks (0.32 of a pixel) further out along the diagonal, so they sit flush against
    // the blocks beside the door instead of leaving a hairline gap
    private static final double[][] POSTS = {
            { -0.32, -0.32, 3.03, 3.18 },
            { 12.945, 12.82, 16.32, 16.32 }
    };

    private static final int STRIPS = 16;      // collision is a staircase of 16 strips
    private static final double INSET = 0.8;   // thinner than the leaf
    private static final double HEIGHT = 2.0;  // the door is two blocks tall

    /**
     * How thick the open leaf's CLICK box is, as a fraction of the leaf. It is the short side
     * only - the box still runs the leaf's full length. Narrower keeps the drawn box (and the
     * place a click counts) out of the space you walk through; it never affects walking itself.
     */
    private static final double OPEN_CLICK = 0.55;

    /** level event 2001: "this block broke", spawns break particles from the state it is given */
    static final int BREAK_PARTICLES = 2001;

    /** how thick the open leaf's WALKING box is. Lower = more doorway to walk through */
    private static final double OPEN_WALK = 0.45;

    /**
     * How far the open leaf's CLICK boxes are grown, in 1/16 blocks.
     *
     * The leaf hangs over the neighbouring block when open, and the game only tests a block's
     * shape while the aim ray is inside that block's own cell - so only the hinge end of the
     * open leaf could ever be clicked. Growing the boxes and trimming them to the cell fills
     * that end of the doorway with clicks instead of a thin sliver.
     */
    private static final double OPEN_REACH = 3.0;

    private final String id;
    private final boolean open;
    private final DoorMaterial material;

    /** 4 facings x 2 flips x 2 sides, built once at startup */
    private final VoxelShape[] shapes = new VoxelShape[16];       // lower half outline: clickable
    private final VoxelShape[] collisions = new VoxelShape[16];   // lower half walking
    private final VoxelShape[] shapesTop = new VoxelShape[16];    // upper half outline
    private final VoxelShape[] collisionsTop = new VoxelShape[16]; // upper half walking

    public DiagonalDoorBlock(String id, boolean open, DoorMaterial material, BlockBehaviour.Properties properties) {
        super(properties);
        this.id = id;
        this.open = open;
        this.material = material;

        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(FLIP, false)
                .setValue(SIDE, false)
                .setValue(CAMO, false));

        for (int i = 0; i < 16; i++) {
            // outline (what you click, and what the game draws): the leaf's strips plus the
            // two posts. The posts are the handles you paint with a block, so they need a box;
            // it is inset so the drawn edges hide inside the post model instead of z-fighting.
            VoxelShape outline = buildShape(open, i, true, open ? OPEN_CLICK : 0.85, 0.25,
                    open ? OPEN_REACH : 0);

            // walking: the leaf only, much thinner when open so the doorway stays clear
            VoxelShape walking = buildShape(open, i, false, open ? OPEN_WALK : 1.0, 0, 0);

            // each half answers only for its own block, so both halves are real click targets
            shapes[i] = inCell(outline);
            collisions[i] = inCell(walking);
            shapesTop[i] = inCell(outline.move(0, -1, 0));
            collisionsTop[i] = inCell(walking.move(0, -1, 0));
        }
    }

    /** only the part of the two-block-tall door that falls inside this block's own cell */
    private static VoxelShape inCell(VoxelShape shape) {
        return Shapes.join(shape, Shapes.block(), BooleanOp.AND);
    }

    // ------------------------------------------------------------------ state

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FLIP, SIDE, CAMO);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // the door is two blocks tall, so it needs somewhere to put the upper half
        if (!context.getLevel().getBlockState(context.getClickedPos().above()).canBeReplaced(context)) {
            return null;
        }

        boolean powered = context.getLevel().hasNeighborSignal(context.getClickedPos());

        // start as the half the redstone asks for, so no neighbour change is needed
        return DiagonalDoors.blockFor(id, powered).defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection())
                .setValue(FLIP, false) // hinge post: change it later with a sneak right click
                .setValue(SIDE, placeSide(context));
    }

    /**
     * Which side of the posts the open leaf should hang on at placement.
     *
     * The posts sit on one diagonal and the closed leaf runs along it, so that diagonal splits
     * the block in two halves. The open leaf always comes to rest in one of them: this puts it
     * on your half, so the door opens towards you. Sneaking puts it on the other half, so it
     * opens away. Which post it hinges from is left alone here - that is the flip you change
     * afterwards with a sneak right click.
     */
    private static boolean placeSide(BlockPlaceContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return false; // dispenser: keep the modelled side
        }

        int turns = facingIndex(context.getHorizontalDirection());
        Vec3 offset = player.position().subtract(Vec3.atCenterOf(context.getClickedPos()));

        // where you stand, worked back into the model's own space so the test ignores facing
        double[] local = rotate(offset.x * 16 + 8, offset.z * 16 + 8, (4 - turns) % 4);
        boolean playerSide = local[1] - local[0] >= 0; // the modelled open leaf hangs in z > x

        boolean side = !playerSide;                    // side = true puts it on the other half
        return player.isShiftKeyDown() != side;
    }
    /** the door is two blocks tall, so the upper half gets its own invisible block */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level.isClientSide) {
            return;
        }

        level.setBlock(pos.above(), DiagonalDoors.DOOR_TOP.get().defaultBlockState(), Block.UPDATE_ALL);
    }

    // ------------------------------------------------------------------ camo

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DiagonalDoorBlockEntity(pos, state);
    }

    /** the block painted on this half's posts, or null when they match the door */
    public static BlockState camoAt(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof DiagonalDoorBlockEntity door ? door.getCamo() : null;
    }

    /**
     * Paint the posts with camo, or pass null to put the door's own texture back.
     *
     * The camo blockstate is what swaps in the model without posts; the renderer then
     * draws the posts using the painted block's texture.
     */
    public static void setCamo(Level level, BlockPos pos, BlockState camo) {
        if (level.isClientSide) {
            return;
        }

        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof DiagonalDoorBlock)) {
            return;
        }

        BlockState next = state.setValue(CAMO, camo != null);
        if (next != state) {
            level.setBlock(pos, next, Block.UPDATE_ALL);
        }

        // swapping the state can hand back a fresh block entity, so look it up again
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof DiagonalDoorBlockEntity door) {
            door.setCamo(camo);
        } else {
            DiagonalDoorBlockEntity fresh = new DiagonalDoorBlockEntity(pos, next);
            level.setBlockEntity(fresh);
            fresh.setCamo(camo);
        }

        level.sendBlockUpdated(pos, next, next, Block.UPDATE_ALL);
    }

    /** was this click on one of the two posts rather than on the leaf? */
    private static boolean isPostHit(BlockState state, BlockHitResult hit) {
        Vec3 where = hit.getLocation();
        double x = where.x - hit.getBlockPos().getX();
        double y = where.y - hit.getBlockPos().getY();
        double z = where.z - hit.getBlockPos().getZ();

        if (y < 0 || y > HEIGHT) { // the door's model is two blocks tall from one position
            return false;
        }

        for (AABB post : postBoxes(state)) {
            if (x >= post.minX && x <= post.maxX && z >= post.minZ && z <= post.maxZ) {
                return true;
            }
        }

        return false;
    }

    /**
     * The two posts' footprints for this facing and flip, in block space.
     * The renderer draws the painted posts here, so the two always agree.
     */
    public static List<AABB> postBoxes(BlockState state) {
        int index = shapeIndex(state);
        int quarterTurns = index / 4; // the posts never move: same for both flips and sides

        List<AABB> boxes = new ArrayList<>(POSTS.length);
        for (double[] post : POSTS) {
            boxes.add(rotatedBounds(post, quarterTurns));
        }

        return boxes;
    }

    /** the same corner rotation rotatedBox does, kept as a plain box */
    private static AABB rotatedBounds(double[] box, int quarterTurns) {
        double[][] corners = {
                { box[0], box[1] }, { box[2], box[1] },
                { box[2], box[3] }, { box[0], box[3] }
        };

        double x0 = 16, z0 = 16, x1 = 0, z1 = 0;

        for (double[] corner : corners) {
            double[] p = rotate(corner[0], corner[1], quarterTurns);
            x0 = Math.min(x0, p[0]);
            z0 = Math.min(z0, p[1]);
            x1 = Math.max(x1, p[0]);
            z1 = Math.max(z1, p[1]);
        }

        return new AABB(x0 / 16.0, 0, z0 / 16.0, x1 / 16.0, HEIGHT, z1 / 16.0);
    }

    // ------------------------------------------------------------------ shape

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes[shapeIndex(state)];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // posts are left out on purpose: they click, but you walk straight through them
        return collisions[shapeIndex(state)];
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    /** north = 0, east = 1, south = 2, west = 3 (the same order the blockstate rotates by) */
    private static int facingIndex(Direction facing) {
        switch (facing) {
            case NORTH: return 0;
            case EAST: return 1;
            case SOUTH: return 2;
            default: return 3; // west
        }
    }

    /** 0..15: four facings, each with and without flip and side */
    private static int shapeIndex(BlockState state) {
        return facingIndex(state.getValue(FACING)) * 4
                + (state.getValue(FLIP) ? 2 : 0)
                + (state.getValue(SIDE) ? 1 : 0);
    }

    /**
     * The leaf as a staircase of strips, plus the two posts when includePosts.
     *
     * thickness scales the leaf's box thickness, shrink pulls the height in by that many pixels.
     */
    private static VoxelShape buildShape(boolean open, int index, boolean includePosts,
            double thickness, double shrink, double reach) {
        int quarterTurns = index / 4;              // facing only: flip and side never turn it
        boolean flip = (index / 2) % 2 == 1;       // which post the leaf hinges from
        boolean side = index % 2 == 1;             // which half of the block it opens into

        VoxelShape shape = Shapes.empty();

        // the posts never move, so they are never mirrored
        if (includePosts) {
            for (double[] post : POSTS) {
                shape = Shapes.or(shape, rotatedBox(post, quarterTurns, shrink, 0));
            }
        }

        for (double[] strip : strips(open ? OPEN_PANEL : CLOSED_PANEL, open ? OPEN_ANGLE : CLOSED_ANGLE, thickness)) {
            // only the open leaf moves, so the closed door keeps the shape of its single model
            double[] footprint = strip;
            if (open && side) {
                footprint = acrossPosts(footprint);
            }
            if (open && flip) {
                footprint = acrossHinge(footprint);
            }

            shape = Shapes.or(shape, rotatedBox(footprint, quarterTurns, shrink, reach));
        }

        return shape;
    }

    /**
     * The same leaf, hinged from the other post.
     *
     * A mirror across the plane x + z = 16, which is the one line that swaps the two posts but
     * leaves the leaf on the same side of the post line. Mirrored boxes are still boxes, so
     * this is exact.
     */
    private static double[] acrossHinge(double[] box) {
        return new double[] { 16 - box[3], 16 - box[2], 16 - box[1], 16 - box[0] };
    }

    /**
     * The same leaf, hinged from the same post but opening into the other half of the block.
     *
     * A mirror across the post line itself, (x, z) -> (z, x): the posts are on that line so
     * they stay put, and only the half the leaf comes to rest in changes.
     */
    private static double[] acrossPosts(double[] box) {
        return new double[] { box[1], box[0], box[3], box[2] };
    }

    /** rotate a footprint's four corners and turn it into a full height box, pulled in by shrink */
    private static VoxelShape rotatedBox(double[] box, int quarterTurns, double shrink, double reach) {
        double[][] corners = {
                { box[0], box[1] }, { box[2], box[1] },
                { box[2], box[3] }, { box[0], box[3] }
        };

        double x0 = 16, z0 = 16, x1 = 0, z1 = 0;

        for (double[] corner : corners) {
            double[] p = rotate(corner[0], corner[1], quarterTurns);
            x0 = Math.min(x0, p[0]);
            z0 = Math.min(z0, p[1]);
            x1 = Math.max(x1, p[0]);
            z1 = Math.max(z1, p[1]);
        }

        // reach grows the box outwards; the cell trim in the constructor keeps it clickable
        x0 -= reach;
        z0 -= reach;
        x1 += reach;
        z1 += reach;

        // a rotated strip's bounding box can be thin on one axis, so never pull it inside out
        double shrinkX = Math.max(0, Math.min(shrink, (x1 - x0) / 2 - 0.01));
        double shrinkZ = Math.max(0, Math.min(shrink, (z1 - z0) / 2 - 0.01));

        return Shapes.box(
                (x0 + shrinkX) / 16.0, shrink, (z0 + shrinkZ) / 16.0,
                (x1 - shrinkX) / 16.0, HEIGHT - shrink, (z1 - shrinkZ) / 16.0);
    }

    /** turn a point around the block centre by 90 degree steps */
    private static double[] rotate(double x, double z, int quarterTurns) {
        double dx = x - 8;
        double dz = z - 8;

        for (int i = 0; i < quarterTurns; i++) {
            double nextX = -dz;
            double nextZ = dx;
            dx = nextX;
            dz = nextZ;
        }

        return new double[] { dx + 8, dz + 8 };
    }

    /**
     * Cut the rotated leaf into strips along its long side.
     *
     * Each strip is the box around the part of the leaf that falls inside that slice, so the
     * staircase follows the leaf's own outline. The old version gave every strip a constant
     * thickness around the centre line, which left boxes sticking out past the tapered ends
     * of the leaf - that was the part reaching into the doorway.
     *
     * Each strip is {x0, z0, x1, z1} in 1/16 blocks.
     */
    private static double[][] strips(double[] panel, double angleDeg, double thicknessFactor) {
        double fromX = panel[0], fromZ = panel[1], toX = panel[2], toZ = panel[3];
        double rad = Math.toRadians(angleDeg);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);

        double[] xs = { fromX, toX, toX, fromX };
        double[] zs = { fromZ, fromZ, toZ, toZ };
        double[][] corners = new double[4][2];

        for (int i = 0; i < 4; i++) {
            double dx = xs[i] - PIVOT_X;
            double dz = zs[i] - PIVOT_Z;
            corners[i][0] = PIVOT_X + dx * cos + dz * sin;
            corners[i][1] = PIVOT_Z - dx * sin + dz * cos;
        }

        boolean longInZ = (toZ - fromZ) >= (toX - fromX);
        int axis = longInZ ? 1 : 0;
        int perp = longInZ ? 0 : 1;

        double lo = corners[0][axis];
        double hi = lo;
        for (double[] corner : corners) {
            lo = Math.min(lo, corner[axis]);
            hi = Math.max(hi, corner[axis]);
        }

        double step = (hi - lo) / STRIPS;
        double[][] boxes = new double[STRIPS][4];

        for (int i = 0; i < STRIPS; i++) {
            double t0 = lo + i * step;
            double t1 = t0 + step;

            // the leaf's own outline where it crosses this slice
            List<double[]> slice = clipToSlab(corners, axis, t0, t1);

            double min = 0;
            double max = 0;

            if (!slice.isEmpty()) {
                min = Double.MAX_VALUE;
                max = -Double.MAX_VALUE;

                for (double[] point : slice) {
                    min = Math.min(min, point[perp]);
                    max = Math.max(max, point[perp]);
                }
            }

            // narrower than the leaf, but centred on it and never past its outline
            double centre = (min + max) / 2;
            double half = (max - min) / 2 * INSET * thicknessFactor;

            boxes[i] = longInZ ? new double[] { centre - half, t0, centre + half, t1 }
                    : new double[] { t0, centre - half, t1, centre + half };
        }

        return boxes;
    }

    /** the part of a polygon between t0 and t1 along one axis */
    private static List<double[]> clipToSlab(double[][] polygon, int axis, double t0, double t1) {
        List<double[]> points = new ArrayList<>(polygon.length);
        for (double[] point : polygon) {
            points.add(point);
        }

        return clipHalf(clipHalf(points, axis, t0, true), axis, t1, false);
    }

    /** Sutherland-Hodgman: keep the half of the polygon on one side of a straight cut */
    private static List<double[]> clipHalf(List<double[]> polygon, int axis, double bound, boolean keepGreater) {
        List<double[]> kept = new ArrayList<>(polygon.size() + 2);

        for (int i = 0; i < polygon.size(); i++) {
            double[] a = polygon.get(i);
            double[] b = polygon.get((i + 1) % polygon.size());
            boolean aIn = keepGreater ? a[axis] >= bound : a[axis] <= bound;
            boolean bIn = keepGreater ? b[axis] >= bound : b[axis] <= bound;

            if (aIn) {
                kept.add(a);
            }

            if (aIn != bIn) {
                double f = (bound - a[axis]) / (b[axis] - a[axis]);
                kept.add(new double[] { a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f });
            }
        }

        return kept;
    }

    // ------------------------------------------------------------------ open / close

    @Override
    public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        // sneak + click the leaf: turn the door round onto the other post
        if (wantsFlip(player, stack, state, hit)) {
            if (!level.isClientSide) {
                flipHinge(state, level, pos);
                player.swing(hand, true);
            }

            return ItemInteractionResult.SUCCESS;
        }

        if (DiagonalDoors.CAMO_ENABLED && isPostHit(state, hit)) {
            // a block in hand paints the posts with that block's texture; the door does not open
            if (!player.isShiftKeyDown() && stack.getItem() instanceof BlockItem blockItem) {
                if (!level.isClientSide) {
                    setCamo(level, pos, blockItem.getBlock().defaultBlockState());
                    player.swing(hand, true);
                }

                return ItemInteractionResult.SUCCESS;
            }

            // sneak with an empty hand puts the door's own texture back
            if (player.isShiftKeyDown() && stack.isEmpty()) {
                if (!level.isClientSide) {
                    setCamo(level, pos, null);
                    player.swing(hand, true);
                }

                return ItemInteractionResult.SUCCESS;
            }
        }

        if (!material.handOperable) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION; // iron door: redstone only
        }

        if (player.isShiftKeyDown()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION; // sneak to build against it
        }

        if (!level.isClientSide) {
            toggle(state, level, pos);
            player.swing(hand, true);
        }

        // SUCCESS on both sides: the held item is never used, so no placement flash
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        // the same flip, for the empty-hand path
        if (wantsFlip(player, ItemStack.EMPTY, state, hit)) {
            if (!level.isClientSide) {
                flipHinge(state, level, pos);
                player.swing(InteractionHand.MAIN_HAND, true);
            }

            return InteractionResult.SUCCESS;
        }

        if (!material.handOperable) {
            return InteractionResult.PASS; // iron door: redstone only
        }

        if (!level.isClientSide) {
            toggle(state, level, pos);
            player.swing(InteractionHand.MAIN_HAND, true);
        }

        return InteractionResult.SUCCESS;
    }

    /**
     * Does this click mean "flip the door onto its other post"?
     *
     * Sneaking, on the leaf, with an empty hand or a diagonal door in either hand. The posts are
     * left out on purpose: they are the camo handles, so sneak-clicking a post still puts the
     * door's own texture back. An empty hand needs no item at all, which is the version that
     * cannot be swallowed by Minecraft's item placement.
     */
    private static boolean wantsFlip(Player player, ItemStack stack, BlockState state, BlockHitResult hit) {
        if (!player.isShiftKeyDown() || isPostHit(state, hit)) {
            return false;
        }

        return stack.isEmpty() || holdingDoor(player);
    }

    /** the click box of the upper half, in the space of the block above this one */
    public VoxelShape upperShape(BlockState state) {
        return shapesTop[shapeIndex(state)];
    }

    /** the walking box of the upper half, in the space of the block above this one */
    public VoxelShape upperCollision(BlockState state) {
        return collisionsTop[shapeIndex(state)];
    }

    /** a signal that reaches the upper half opens the door just like one on this half */
    public void redstoneFromAbove(Level level, BlockPos pos) {
        applyRedstone(level.getBlockState(pos), level, pos);
    }

    /**
     * Is a diagonal door held in either hand?
     *
     * Both hands on purpose: with an empty main hand Minecraft asks the block with the off hand
     * stack, so checking only "the other hand" missed it and the door got placed instead.
     */
    private static boolean holdingDoor(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof BlockItem blockItem
                    && blockItem.getBlock() instanceof DiagonalDoorBlock) {
                return true;
            }
        }

        return false;
    }

    /**
     * Turn the door round so it hinges from the other post.
     *
     * Facing and open/closed are kept, so a closed door stays closed and an open one stays open,
     * just on the other diagonal. The camo comes along because the state swap keeps the same
     * block entity only for as long as the block is the same.
     */
    private void flipHinge(BlockState state, Level level, BlockPos pos) {
        BlockState camo = camoAt(level, pos);

        BlockState next = state.setValue(FLIP, !state.getValue(FLIP));
        level.setBlock(pos, next, Block.UPDATE_ALL);

        if (camo != null) {
            setCamo(level, pos, camo);
        }

        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 0.6F, 1.2F);
    }

    private void toggle(BlockState state, Level level, BlockPos pos) {
        setOpen(state, level, pos, !open);
    }

    /** replace this half with the other one, keeping facing and flip */
    private void setOpen(BlockState state, Level level, BlockPos pos, boolean shouldBeOpen) {
        if (shouldBeOpen == open) {
            return; // already in that state, nothing to do
        }

        BlockState camo = camoAt(level, pos); // the swap makes a fresh block entity, so carry this over

        BlockState next = DiagonalDoors.blockFor(id, shouldBeOpen).defaultBlockState()
                .setValue(FACING, state.getValue(FACING))
                .setValue(FLIP, state.getValue(FLIP))
                .setValue(SIDE, state.getValue(SIDE))
                .setValue(CAMO, camo != null);

        level.setBlock(pos, next, Block.UPDATE_ALL);

        if (camo != null) {
            setCamo(level, pos, camo);
        }

        boolean iron = material == DoorMaterial.IRON;

        // null player = everyone hears it
        level.playSound(null, pos,
                shouldBeOpen
                        ? (iron ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.WOODEN_DOOR_OPEN)
                        : (iron ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.WOODEN_DOOR_CLOSE),
                SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            BlockPos above = pos.above();

            if (level.getBlockState(above).is(DiagonalDoors.DOOR_TOP.get())) {
                // silent removal: the placeholder has no model, so if the game threw its own
                // break particles it would have no texture to throw them with
                level.removeBlock(above, false);
            }

            // the game shatters the half you broke, using this block's shape, and this block's
            // shape is only one block tall. The same burst one block up, with this door's own
            // state, breaks the other half too - whichever half you actually hit.
            level.levelEvent(BREAK_PARTICLES, above, Block.getId(state));
        }

        return super.playerWillDestroy(level, pos, state, player);
    }

    // ------------------------------------------------------------------ redstone

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos,
            boolean movedByPiston) {
        if (level.isClientSide) {
            return;
        }

        // also heals doors that were placed before the upper half existed
        if (level.getBlockState(pos.above()).canBeReplaced()) {
            level.setBlock(pos.above(), DiagonalDoors.DOOR_TOP.get().defaultBlockState(), Block.UPDATE_ALL);
        }

        applyRedstone(state, level, pos);
    }

    /**
     * Powered = open, unpowered = closed, like a vanilla door. A signal arriving while
     * the door is already open does nothing, and so does it going away while closed.
     */
    private void applyRedstone(BlockState state, Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }

        setOpen(state, level, pos, level.hasNeighborSignal(pos));
    }
}
