package diagonaldoors;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Draws the two posts when the player painted them with a block.
 *
 * With no camo set the posts are part of the model and this draws nothing at all,
 * so the default look is unchanged. With a camo the model is the post-less version
 * and this puts two boxes where the posts used to be, textured with the painted
 * block's texture using the posts' own UV window.
 */
public class DiagonalDoorRenderer implements BlockEntityRenderer<DiagonalDoorBlockEntity> {

    // the window into the texture the post faces use, copied from the model's post elements
    private static final float U0 = 0.15F;
    private static final float U1 = 3.5F;
    private static final float V0 = 0.05F;
    private static final float V1 = 16.0F;
    private static final float T0 = 5.0F;
    private static final float T1 = 11.0F;

    /**
     * What each door was last painted with.
     *
     * Opening a door swaps the block, which builds a brand new block entity on the
     * client. The block update that says "camo" can land a frame before the block
     * entity packet carrying the actual block, and for that frame there would be
     * nothing to draw - which is the flicker. This remembers the answer instead.
     */
    private final Map<BlockPos, BlockState> lastCamo = new HashMap<>();

    public DiagonalDoorRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(DiagonalDoorBlockEntity door, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int packedLight, int packedOverlay) {
        BlockPos pos = door.getBlockPos();
        BlockState camo = door.getCamo();

        if (!door.getBlockState().getValue(DiagonalDoorBlock.CAMO)) {
            if (camo == null) {
                lastCamo.remove(pos);
            }

            return; // posts are in the model, nothing to draw
        }

        if (camo == null) {
            camo = lastCamo.get(pos); // the block entity packet has not landed yet
        } else {
            if (lastCamo.size() > 1024) {
                lastCamo.clear(); // doors broken while painted would otherwise linger
            }

            lastCamo.put(pos, camo);
        }

        if (camo == null) {
            return;
        }

        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(camo);
        TextureAtlasSprite sprite = model.getParticleIcon();
        VertexConsumer vertices = buffers.getBuffer(RenderType.cutout());

        // the door is one block position with a two block tall model, so the tops of the
        // posts sit in the block above and should be lit by it
        Level level = Minecraft.getInstance().level;
        int lightTop = level == null ? packedLight : LevelRenderer.getLightColor(level, pos.above());

        for (AABB post : DiagonalDoorBlock.postBoxes(door.getBlockState())) {
            box(pose, vertices, sprite, packedLight, packedOverlay, 0.0F, 1.0F,
                    (float) post.minX, (float) post.minZ, (float) post.maxX, (float) post.maxZ);
            box(pose, vertices, sprite, lightTop, packedOverlay, 1.0F, 2.0F,
                    (float) post.minX, (float) post.minZ, (float) post.maxX, (float) post.maxZ);
        }
    }

    /** one block tall slice of a post, as six faces */
    private static void box(PoseStack pose, VertexConsumer vertices, TextureAtlasSprite sprite,
            int light, int overlay, float y0, float y1, float x0, float z0, float x1, float z1) {

        float[] us = { U0, U1, U1, U0 };
        float[] vs = { V1, V1, V0, V0 };

        face(pose, vertices, sprite, light, overlay, 1, 0, 0,
                new float[] { x1, x1, x1, x1 }, new float[] { y0, y0, y1, y1 }, new float[] { z1, z0, z0, z1 }, us, vs);
        face(pose, vertices, sprite, light, overlay, -1, 0, 0,
                new float[] { x0, x0, x0, x0 }, new float[] { y0, y0, y1, y1 }, new float[] { z0, z1, z1, z0 }, us, vs);
        face(pose, vertices, sprite, light, overlay, 0, 0, 1,
                new float[] { x0, x1, x1, x0 }, new float[] { y0, y0, y1, y1 }, new float[] { z1, z1, z1, z1 }, us, vs);
        face(pose, vertices, sprite, light, overlay, 0, 0, -1,
                new float[] { x1, x0, x0, x1 }, new float[] { y0, y0, y1, y1 }, new float[] { z0, z0, z0, z0 }, us, vs);

        float[] tus = { T0, T0, T1, T1 };
        float[] tvs = { T1, T0, T0, T1 };

        face(pose, vertices, sprite, light, overlay, 0, 1, 0,
                new float[] { x0, x1, x1, x0 }, new float[] { y1, y1, y1, y1 }, new float[] { z1, z1, z0, z0 }, tus, tvs);
        face(pose, vertices, sprite, light, overlay, 0, -1, 0,
                new float[] { x0, x1, x1, x0 }, new float[] { y0, y0, y0, y0 }, new float[] { z0, z0, z1, z1 }, tus, tvs);
    }

    /** four corners wound anticlockwise seen from outside, with their uv in 0..16 units */
    private static void face(PoseStack pose, VertexConsumer vertices, TextureAtlasSprite sprite, int light, int overlay,
            float nx, float ny, float nz, float[] xs, float[] ys, float[] zs, float[] us, float[] vs) {
        PoseStack.Pose last = pose.last();

        for (int i = 0; i < 4; i++) {
            vertices.addVertex(last, xs[i], ys[i], zs[i])
                    .setColor(255, 255, 255, 255)
                    .setUv(sprite.getU(us[i] / 16.0F), sprite.getV(vs[i] / 16.0F))
                    .setLight(light)
                    .setOverlay(overlay)
                    .setNormal(last, nx, ny, nz);
        }
    }
}
