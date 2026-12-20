package org.embeddedt.embeddium.impl.model.item;

//? if >=1.20 {
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import org.embeddedt.embeddium.api.util.NormI8;
import org.embeddedt.embeddium.impl.model.quad.BakedQuadView;
import org.embeddedt.embeddium.impl.model.quad.properties.ModelQuadFlags;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.embeddedt.embeddium.impl.util.ModelQuadUtil.*;

/**
 * Bakes generated item models as a watertight mesh, so there are no gaps between their faces (MC-73186); see
 * {@link ItemLayerMesher}. The mesh is laid out over the full front and back quads of each layer as vanilla would bake
 * them, so it keeps their transforms, tint and face data.
 */
public final class GeneratedItemMeshes {
    private GeneratedItemMeshes() {
    }

    /**
     * The layer's front/back element, as {@code ItemModelGenerator} makes it.
     */
    public static BlockElement createLayerElement(int tintIndex, String texture) {
        Map<Direction, BlockElementFace> faces = new EnumMap<>(Direction.class);
        faces.put(Direction.SOUTH, new BlockElementFace(null, tintIndex, texture, new BlockFaceUV(new float[] { 0.0F, 0.0F, 16.0F, 16.0F }, 0)));
        faces.put(Direction.NORTH, new BlockElementFace(null, tintIndex, texture, new BlockFaceUV(new float[] { 16.0F, 0.0F, 0.0F, 16.0F }, 0)));
        return new BlockElement(new Vector3f(0.0F, 0.0F, 7.5F), new Vector3f(16.0F, 16.0F, 8.5F), faces, null, true);
    }

    /**
     * A layer's full back and front quads, baked from {@link #createLayerElement}, and the texture whose opaque texels
     * the layer covers. That is usually the quads' own sprite, but can be a separate mask.
     */
    public record LayerQuads(BakedQuad back, BakedQuad front, SpriteContents mask) {
    }

    /**
     * Builds the watertight mesh of each layer, in the order given (see {@link ItemLayerMesher}). Layers whose quads
     * lie on the same planes must be built together, so that they share a triangulation.
     */
    public static List<List<BakedQuad>> buildMeshes(List<LayerQuads> layers) {
        List<ItemLayerMesher.LayerTexels> texels = new ArrayList<>();
        for (LayerQuads layer : layers) {
            texels.add(new MaskTexels(layer.mask(), layer.back().getSprite()));
        }
        List<ItemLayerMesher.LayerMesh> meshes = ItemLayerMesher.build(texels);

        List<List<BakedQuad>> quads = new ArrayList<>();
        for (int i = 0; i < layers.size(); i++) {
            LayerQuads layer = layers.get(i);
            ItemLayerMesher.LayerMesh mesh = meshes.get(i);
            int width = mesh.width(), height = mesh.height();
            Face back = Face.of(layer.back(), width, height);
            Face front = Face.of(layer.front(), width, height);
            TextureAtlasSprite sprite = layer.back().getSprite();
            List<BakedQuad> layerQuads = new ArrayList<>();

            for (ItemLayerMesher.SideFace side : mesh.sideFaces()) {
                Vector3f[] positions = {
                        back.point(side.x0(), side.y0()), back.point(side.x1(), side.y1()),
                        front.point(side.x1(), side.y1()), front.point(side.x0(), side.y0())
                };
                Vector2f[] uvs = new Vector2f[4];
                for (int c = 0; c < 4; c++) {
                    uvs[c] = new Vector2f(u(sprite, side.u(c) / width), v(sprite, side.v(c) / height));
                }
                // The corners face outwards in texture space; check that against the baked quads, which may be mirrored.
                float midX = (side.x0() + side.x1()) / 2F, midY = (side.y0() + side.y1()) / 2F;
                Vector3f outwards = back.point(midX + side.dx() / 2F, midY + side.dy() / 2F).sub(back.point(midX, midY));
                Vector3f normal = normal(positions);
                boolean reversed = normal.dot(outwards) < 0;
                if (reversed) {
                    normal.negate();
                }
                layerQuads.add(makeQuad(layer.back(), positions, uvs, reversed, Direction.getNearest(normal.x, normal.y, normal.z), normal));
            }

            for (Face face : new Face[] { back, front }) {
                BakedQuad template = face == back ? layer.back() : layer.front();
                for (ItemLayerMesher.Piece piece : mesh.pieces()) {
                    Vector3f[] positions = new Vector3f[4];
                    Vector2f[] uvs = new Vector2f[4];
                    for (int c = 0; c < 4; c++) {
                        positions[c] = face.point(piece.x(c), piece.y(c));
                        uvs[c] = new Vector2f(u(sprite, piece.u(c) / width), v(sprite, piece.v(c) / height));
                    }
                    layerQuads.add(makeQuad(template, positions, uvs, face.reversed, template.getDirection(), null));
                }
            }
            quads.add(layerQuads);
        }
        return quads;
    }

    /**
     * The texels of a mask texture that are opaque in each of its distinct frames.
     */
    private record MaskTexels(SpriteContents contents, int[] frames, float outlineInset) implements ItemLayerMesher.LayerTexels {
        // The mask is drawn over the whole of the sprite.
        MaskTexels(SpriteContents contents, TextureAtlasSprite sprite) {
            this(contents, contents.getUniqueFrames().toArray(), ItemLayerMesher.outlineInset(contents.width(), contents.height(),
                    sprite.getU1() - sprite.getU0(), sprite.getV1() - sprite.getV0()));
        }

        @Override
        public int width() {
            return this.contents.width();
        }

        @Override
        public int height() {
            return this.contents.height();
        }

        @Override
        public int frameCount() {
            return this.frames.length;
        }

        @Override
        public boolean isOpaque(int frame, int x, int y) {
            return !this.contents.isTransparent(this.frames[frame], x, y);
        }
    }

    /**
     * Copies the template's vertex data (color, light, normal) and replaces the positions and UVs. A side face gets
     * its own normal if the template has one.
     */
    private static BakedQuad makeQuad(BakedQuad template, Vector3f[] positions, Vector2f[] uvs, boolean reversed, Direction direction, Vector3f normal) {
        int[] source = template.getVertices();
        int packedNormal = source[NORMAL_INDEX];
        if (normal != null && packedNormal != 0) {
            packedNormal = NormI8.pack(new Vector3f(normal).normalize());
        }

        int[] vertices = new int[4 * VERTEX_SIZE];
        for (int i = 0; i < 4; i++) {
            int k = reversed ? 3 - i : i;
            int offset = vertexOffset(i);
            System.arraycopy(source, 0, vertices, offset, VERTEX_SIZE);
            vertices[offset + POSITION_INDEX] = Float.floatToRawIntBits(positions[k].x);
            vertices[offset + POSITION_INDEX + 1] = Float.floatToRawIntBits(positions[k].y);
            vertices[offset + POSITION_INDEX + 2] = Float.floatToRawIntBits(positions[k].z);
            vertices[offset + TEXTURE_INDEX] = Float.floatToRawIntBits(uvs[k].x);
            vertices[offset + TEXTURE_INDEX + 1] = Float.floatToRawIntBits(uvs[k].y);
            vertices[offset + NORMAL_INDEX] = packedNormal;
        }

        BakedQuad quad = new BakedQuad(vertices, template.getTintIndex(), direction, template.getSprite(), template.isShade()/*? if forgelike {*/, template.hasAmbientOcclusion()/*?}*/);
        BakedQuadView.of(quad).addFlags(BakedQuadView.of(template).getFlags() & ModelQuadFlags.IS_TRUSTED_SPRITE);
        return quad;
    }

    private static float u(TextureAtlasSprite sprite, float fraction) {
        return sprite.getU0() + (sprite.getU1() - sprite.getU0()) * fraction;
    }

    private static float v(TextureAtlasSprite sprite, float fraction) {
        return sprite.getV0() + (sprite.getV1() - sprite.getV0()) * fraction;
    }

    // Facing of a quad with these corners; counter-clockwise corners face the viewer, as in vanilla's quads.
    private static Vector3f normal(Vector3f[] corners) {
        Vector3f diagonal = new Vector3f(corners[2]).sub(corners[0]);
        return diagonal.cross(new Vector3f(corners[3]).sub(corners[1]));
    }

    /**
     * One full face of a layer, mapping texel corners to positions on its baked quad.
     */
    private static final class Face {
        final int width;
        final int height;
        // Positions of the texture's top left, top right, bottom left and bottom right corners.
        final Vector3f[] corners;
        // Whether corners wound like ItemLayerMesher's pieces must be reversed to face the same way as the quad.
        final boolean reversed;

        private Face(int width, int height, Vector3f[] corners, Vector3f quadNormal) {
            this.width = width;
            this.height = height;
            this.corners = corners;
            Vector3f[] textureOrder = { this.point(0, height), this.point(0, 0), this.point(width, 0), this.point(width, height) };
            this.reversed = normal(textureOrder).dot(quadNormal) < 0;
        }

        static Face of(BakedQuad quad, int width, int height) {
            BakedQuadView view = BakedQuadView.of(quad);
            float uMid = 0, vMid = 0;
            for (int i = 0; i < 4; i++) {
                uMid += view.getTexU(i) / 4;
                vMid += view.getTexV(i) / 4;
            }

            Vector3f[] corners = new Vector3f[4];
            Vector3f[] positions = new Vector3f[4];
            for (int i = 0; i < 4; i++) {
                positions[i] = new Vector3f(view.getX(i), view.getY(i), view.getZ(i));
                corners[(view.getTexU(i) > uMid ? 1 : 0) + (view.getTexV(i) > vMid ? 2 : 0)] = positions[i];
            }
            return new Face(width, height, corners, normal(positions));
        }

        Vector3f point(float x, float y) {
            float s = x / this.width;
            float t = y / this.height;
            Vector3f p = new Vector3f(this.corners[0]).mul((1 - s) * (1 - t));
            p.add(this.corners[1].x * s * (1 - t), this.corners[1].y * s * (1 - t), this.corners[1].z * s * (1 - t));
            p.add(this.corners[2].x * (1 - s) * t, this.corners[2].y * (1 - s) * t, this.corners[2].z * (1 - s) * t);
            p.add(this.corners[3].x * s * t, this.corners[3].y * s * t, this.corners[3].z * s * t);
            return p;
        }
    }
}
//?}
