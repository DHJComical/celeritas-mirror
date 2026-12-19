package org.taumc.celeritas.mixin.features.model;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.model.ItemLayerModel;
import net.minecraftforge.common.model.TRSRTransformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * Closes the gaps between the faces of generated item models (MC-73186).
 */
@Mixin(value = ItemLayerModel.class, remap = false)
public class ItemLayerModelMixin {
    // Keeps each side face's UVs inside its own texel, so sampling can never pick up a neighbouring texel.
    @Unique
    private static final float UV_INSET = 0.1f;

    // How far side faces reach past the front and back planes, in texels. The front and back faces get their
    // outline from the alpha test, which doesn't land exactly on the side faces' geometric edges, so without
    // this overlap single pixels of the background show through along those edges.
    @Unique
    private static final float DEPTH_OVERLAP = 1f / 16f;

    @Unique
    private static final EnumFacing[] SIDES = { EnumFacing.UP, EnumFacing.DOWN, EnumFacing.WEST, EnumFacing.EAST };

    @Shadow
    private static BakedQuad buildQuad(VertexFormat format, Optional<TRSRTransformation> transform, EnumFacing side, TextureAtlasSprite sprite, int tint,
                                       float x0, float y0, float z0, float u0, float v0,
                                       float x1, float y1, float z1, float u1, float v1,
                                       float x2, float y2, float z2, float u2, float v2,
                                       float x3, float y3, float z3, float u3, float v3) {
        throw new AssertionError();
    }

    /**
     * Forge merges side faces into spans whose ends may be decided by the alpha test, and stops them flush with
     * the front and back faces. Emit one side face per exposed pixel edge instead, overlapping the front and back.
     */
    @Inject(method = "getQuadsForSprite", at = @At("HEAD"), cancellable = true)
    private static void celeritas$buildGaplessQuads(int tint, TextureAtlasSprite sprite, VertexFormat format, Optional<TRSRTransformation> transform,
                                                     CallbackInfoReturnable<ImmutableList<BakedQuad>> cir) {
        ImmutableList.Builder<BakedQuad> builder = ImmutableList.builder();

        int width = sprite.getIconWidth();
        int height = sprite.getIconHeight();
        int[][] frames = new int[sprite.getFrameCount()][];
        for (int f = 0; f < frames.length; f++) {
            frames[f] = sprite.getFrameTextureData(f)[0];
        }

        float overlap = DEPTH_OVERLAP / Math.max(width, height);
        float frontZ = 7.5f / 16f - overlap;
        float backZ = 8.5f / 16f + overlap;

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                // The texture's top row is at the top of the model.
                float left = (float) x / width;
                float right = (float) (x + 1) / width;
                float top = 1f - (float) y / height;
                float bottom = 1f - (float) (y + 1) / height;
                float u0 = sprite.getInterpolatedU(16f * (x + UV_INSET) / width);
                float u1 = sprite.getInterpolatedU(16f * (x + 1 - UV_INSET) / width);
                float v0 = sprite.getInterpolatedV(16f * (y + UV_INSET) / height);
                float v1 = sprite.getInterpolatedV(16f * (y + 1 - UV_INSET) / height);

                for (EnumFacing side : SIDES) {
                    // Texture rows grow downwards, so UP looks at the row above.
                    if (!celeritas$isEdgeExposed(frames, x, y, x + side.getXOffset(), y - side.getYOffset(), width, height)) {
                        continue;
                    }

                    // The edge runs from (ax, ay) to (bx, by); z0 and z1 are ordered so the quad faces outwards.
                    float ax, ay, bx, by, z0, z1;
                    if (side == EnumFacing.UP) {
                        ax = left; bx = right; ay = by = top; z0 = backZ; z1 = frontZ;
                    } else if (side == EnumFacing.DOWN) {
                        ax = left; bx = right; ay = by = bottom; z0 = frontZ; z1 = backZ;
                    } else if (side == EnumFacing.WEST) {
                        ax = bx = left; ay = bottom; by = top; z0 = backZ; z1 = frontZ;
                    } else {
                        ax = bx = right; ay = bottom; by = top; z0 = frontZ; z1 = backZ;
                    }

                    builder.add(buildQuad(format, transform, side, sprite, tint,
                            ax, ay, z0, u0, v1,
                            bx, by, z0, u1, v1,
                            bx, by, z1, u1, v0,
                            ax, ay, z1, u0, v0));
                }
            }
        }

        // front
        builder.add(buildQuad(format, transform, EnumFacing.NORTH, sprite, tint,
                0, 0, 7.5f / 16f, sprite.getMinU(), sprite.getMaxV(),
                0, 1, 7.5f / 16f, sprite.getMinU(), sprite.getMinV(),
                1, 1, 7.5f / 16f, sprite.getMaxU(), sprite.getMinV(),
                1, 0, 7.5f / 16f, sprite.getMaxU(), sprite.getMaxV()
        ));
        // back
        builder.add(buildQuad(format, transform, EnumFacing.SOUTH, sprite, tint,
                0, 0, 8.5f / 16f, sprite.getMinU(), sprite.getMaxV(),
                1, 0, 8.5f / 16f, sprite.getMaxU(), sprite.getMaxV(),
                1, 1, 8.5f / 16f, sprite.getMaxU(), sprite.getMinV(),
                0, 1, 8.5f / 16f, sprite.getMinU(), sprite.getMinV()
        ));

        cir.setReturnValue(builder.build());
    }

    @Unique
    private static boolean celeritas$isEdgeExposed(int[][] frames, int x, int y, int nx, int ny, int width, int height) {
        for (int[] pixels : frames) {
            if (!celeritas$isTransparent(pixels, x, y, width, height) && celeritas$isTransparent(pixels, nx, ny, width, height)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private static boolean celeritas$isTransparent(int[] pixels, int x, int y, int width, int height) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            return true;
        }
        // Same threshold as Forge's own side face detection.
        return (pixels[x + y * width] >>> 24) / 255f <= 0.1f;
    }
}
