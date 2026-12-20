package org.embeddedt.embeddium.impl.mixin.features.model.item;

//? if >=1.20 {
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
//? if forgelike {
import org.embeddedt.embeddium.impl.model.item.GeneratedItemGeometry;
//?} else {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import org.embeddedt.embeddium.impl.model.item.GeneratedBlockModelExtension;
*///?}

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Emits one side face per exposed pixel edge, so that every side face ends on a pixel boundary. Generated item models
 * are baked as a watertight mesh instead (see {@code GeneratedItemMeshes}); these elements are only for code that reads
 * or bakes them itself.
 */
@Mixin(ItemModelGenerator.class)
public class ItemModelGeneratorMixin {
    // Keeps each side face's UVs inside its own texel, so sampling can never pick up a neighbouring texel.
    @Unique
    private static final float UV_INSET = 0.1F;

    @Unique
    private static final Direction[] SIDES = { Direction.UP, Direction.DOWN, Direction.WEST, Direction.EAST };

    @Shadow
    private boolean isTransparent(SpriteContents contents, int frame, int x, int y, int width, int height) {
        throw new AssertionError();
    }

    /**
     * @author embeddedt
     * @reason Emit one side face per exposed pixel edge so that every face ends on a pixel boundary
     */
    @Overwrite
    private List<BlockElement> createSideElements(SpriteContents contents, String texture, int tintIndex) {
        int width = contents.width();
        int height = contents.height();
        float texelW = 16.0F / width;
        float texelH = 16.0F / height;
        int[] frames = contents.getUniqueFrames().toArray();
        List<BlockElement> elements = new ArrayList<>();

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                // The texture's top row is at the top of the model.
                float left = x * texelW;
                float right = (x + 1) * texelW;
                float top = 16.0F - y * texelH;
                float bottom = 16.0F - (y + 1) * texelH;
                BlockFaceUV uv = new BlockFaceUV(new float[] {
                        (x + UV_INSET) * texelW, (y + UV_INSET) * texelH,
                        (x + 1 - UV_INSET) * texelW, (y + 1 - UV_INSET) * texelH
                }, 0);

                for (Direction side : SIDES) {
                    // Texture rows grow downwards, so UP looks at the row above.
                    int nx = x + side.getStepX();
                    int ny = y - side.getStepY();
                    if (!celeritas$isEdgeExposed(contents, frames, x, y, nx, ny, width, height)) {
                        continue;
                    }

                    Vector3f from, to;
                    if (side == Direction.UP) {
                        from = new Vector3f(left, top, 7.5F); to = new Vector3f(right, top, 8.5F);
                    } else if (side == Direction.DOWN) {
                        from = new Vector3f(left, bottom, 7.5F); to = new Vector3f(right, bottom, 8.5F);
                    } else if (side == Direction.WEST) {
                        from = new Vector3f(left, bottom, 7.5F); to = new Vector3f(left, top, 8.5F);
                    } else {
                        from = new Vector3f(right, bottom, 7.5F); to = new Vector3f(right, top, 8.5F);
                    }

                    elements.add(new BlockElement(from, to, Map.of(side, new BlockElementFace(null, tintIndex, texture, uv)), null, true));
                }
            }
        }

        return elements;
    }

    @Unique
    private boolean celeritas$isEdgeExposed(SpriteContents contents, int[] frames, int x, int y, int nx, int ny, int width, int height) {
        for (int frame : frames) {
            if (!this.isTransparent(contents, frame, x, y, width, height) && this.isTransparent(contents, frame, nx, ny, width, height)) {
                return true;
            }
        }

        return false;
    }

    @ModifyReturnValue(method = "generateBlockModel", at = @At("RETURN"))
    private BlockModel celeritas$useWatertightMesh(BlockModel model) {
        // The same layers that generateBlockModel made elements for.
        List<String> layers = new ArrayList<>();
        for (String layer : ItemModelGenerator.LAYERS) {
            if (!model.hasTexture(layer)) {
                break;
            }
            layers.add(layer);
        }
        //? if forgelike {
        // A custom loader on the item model was copied over and takes precedence.
        if (!model.customData.hasCustomGeometry()) {
            model.customData.setCustomGeometry(new GeneratedItemGeometry(layers));
        }
        //?} else {
        /*((GeneratedBlockModelExtension) model).celeritas$setGeneratedLayers(layers);
        *///?}
        return model;
    }

    //? if !forgelike {
    /*@ModifyReceiver(method = "generateBlockModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;contents()Lnet/minecraft/client/renderer/texture/SpriteContents;"))
    private TextureAtlasSprite celeritas$captureSprite(TextureAtlasSprite sprite, @Share("sprite") LocalRef<TextureAtlasSprite> spriteRef) {
        spriteRef.set(sprite);
        return sprite;
    }

    @ModifyExpressionValue(method = "generateBlockModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/model/ItemModelGenerator;processFrames(ILjava/lang/String;Lnet/minecraft/client/renderer/texture/SpriteContents;)Ljava/util/List;"))
    private List<BlockElement> celeritas$alignSideFaces(List<BlockElement> elements, @Share("sprite") LocalRef<TextureAtlasSprite> spriteRef) {
        float shrink = spriteRef.get().uvShrinkRatio();

        // FaceBakery pulls every face's UVs towards the face centre by the shrink ratio, which moves the texel
        // boundaries of the front and back faces off the pixel grid. Move the side faces to where they ended up.
        for (BlockElement element : elements) {
            if (element.faces.size() != 1 || element.faces.keySet().iterator().next().getAxis() == Direction.Axis.Z) {
                continue;
            }

            element.from.set(celeritas$alignToShrunkTexels(element.from.x, shrink), celeritas$alignToShrunkTexels(element.from.y, shrink), element.from.z);
            element.to.set(celeritas$alignToShrunkTexels(element.to.x, shrink), celeritas$alignToShrunkTexels(element.to.y, shrink), element.to.z);
        }

        return elements;
    }

    @Unique
    private static float celeritas$alignToShrunkTexels(float coord, float shrink) {
        return Mth.clamp(8.0F + (coord - 8.0F) / (1.0F - shrink), 0.0F, 16.0F);
    }
    *///?}
}
//?}
