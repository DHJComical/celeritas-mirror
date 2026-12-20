package org.embeddedt.embeddium.impl.model.item;

//? if forgelike && >=1.20 {
//? if forge {
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.RenderTypeGroup;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.IModelBuilder;
import net.minecraftforge.client.model.IQuadTransformer;
import net.minecraftforge.client.model.QuadTransformers;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IUnbakedGeometry;
import net.minecraftforge.client.model.geometry.UnbakedGeometryHelper;
//?} else {
/*import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.IModelBuilder;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
*///?}
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Bakes generated item models as a watertight mesh, so there are no gaps between their faces (MC-73186); see
 * {@link GeneratedItemMeshes}. GUIs draw just the full back quads, which face the screen.
 */
public class GeneratedItemGeometry implements IUnbakedGeometry<GeneratedItemGeometry> {
    // The texture of each layer. A layer's tint index is its position in the list.
    private final List<String> layers;

    public GeneratedItemGeometry(List<String> layers) {
        this.layers = layers;
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState,
                           ItemOverrides overrides/*? if forge {*/, ResourceLocation modelLocation/*?}*/) {
        TextureAtlasSprite particle = spriteGetter.apply(context.getMaterial("particle"));
        var renderTypeHint = context.getRenderTypeHint();
        var renderTypes = renderTypeHint != null ? context.getRenderType(renderTypeHint) : RenderTypeGroup.EMPTY;
        IModelBuilder<?> builder = IModelBuilder.of(context.useAmbientOcclusion(), context.useBlockLight(), context.isGui3d(),
                context.getTransforms(), overrides, particle, renderTypes);
        IModelBuilder<?> guiBuilder = IModelBuilder.of(context.useAmbientOcclusion(), context.useBlockLight(), context.isGui3d(),
                context.getTransforms(), overrides, particle, renderTypes);
        boolean hasGuiModel = isFlatInGui(context.getTransforms(), modelState) && context.getRootTransform().isIdentity();

        // Same handling of the root transform as Forge's ElementsModel.
        //? if forge {
        var postTransform = QuadTransformers.empty();
        if (!context.getRootTransform().isIdentity()) {
            postTransform = UnbakedGeometryHelper.applyRootTransform(modelState, context.getRootTransform());
        }
        //?} else {
        /*if (!context.getRootTransform().isIdentity()) {
            modelState = UnbakedGeometryHelper.composeRootTransformIntoModelState(modelState, context.getRootTransform());
        }
        *///?}

        List<GeneratedItemMeshes.LayerQuads> layerQuads = new ArrayList<>();
        for (int i = 0; i < this.layers.size(); i++) {
            String texture = this.layers.get(i);
            TextureAtlasSprite sprite = spriteGetter.apply(context.getMaterial(texture));
            BlockElement element = GeneratedItemMeshes.createLayerElement(i, texture);
            BakedQuad back = bakeFace(element, Direction.SOUTH, sprite, modelState/*? if forge {*/, modelLocation, postTransform/*?}*/);
            BakedQuad front = bakeFace(element, Direction.NORTH, sprite, modelState/*? if forge {*/, modelLocation, postTransform/*?}*/);
            layerQuads.add(new GeneratedItemMeshes.LayerQuads(back, front, sprite.contents()));
            guiBuilder.addUnculledFace(back);
        }

        for (List<BakedQuad> mesh : GeneratedItemMeshes.buildMeshes(layerQuads)) {
            for (BakedQuad quad : mesh) {
                builder.addUnculledFace(quad);
            }
        }

        BakedModel model = builder.build();
        return hasGuiModel ? new GeneratedItemModel(model, guiBuilder.build()) : model;
    }

    /**
     * Whether a model baked with this model state is drawn flat in GUIs, with its back quads facing the screen. Same
     * condition as Forge's GUI model for item layer models on 1.12.
     */
    public static boolean isFlatInGui(ItemTransforms transforms, ModelState modelState) {
        ItemTransform gui = transforms.getTransform(ItemDisplayContext.GUI);
        // ItemTransform.equals ignores rightRotation.
        return ItemTransform.NO_TRANSFORM.equals(gui) && gui.rightRotation.equals(0.0F, 0.0F, 0.0F) && modelState.getRotation().isIdentity();
    }

    private static BakedQuad bakeFace(BlockElement element, Direction side, TextureAtlasSprite sprite, ModelState modelState
            /*? if forge {*/, ResourceLocation modelLocation, IQuadTransformer postTransform/*?}*/) {
        BakedQuad quad = BlockModel.bakeFace(element, element.faces.get(side), sprite, side, modelState/*? if forge {*/, modelLocation/*?}*/);
        //? if forge
        postTransform.processInPlace(quad);
        return quad;
    }

    /**
     * A generated item model whose GUI model draws just its back quads. That model is used only when the full mesh would
     * cover exactly the same pixels, so a GUI that rotates the item, or draws it in the world, still sees the full mesh.
     */
    public static class GeneratedItemModel extends BakedModelWrapper<BakedModel> {
        // The distance between the back and front faces, in model units.
        private static final float THICKNESS = 1.0F / 16.0F;

        // How wide the side faces may look on screen. Even a thin sliver can cover a pixel centre, so this is far below
        // a pixel.
        private static final float MAX_SIDE_PIXELS = 1.0E-3F;

        // Only touched on the render thread, which RenderSystem.getProjectionMatrix() asserts.
        private static final Matrix4f SCRATCH = new Matrix4f();

        private final BakedModel guiModel;

        public GeneratedItemModel(BakedModel model, BakedModel guiModel) {
            super(model);
            this.guiModel = guiModel;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean applyLeftHandTransform) {
            BakedModel model = super.applyTransform(context, poseStack, applyLeftHandTransform);
            return context == ItemDisplayContext.GUI && looksFlat(poseStack.last().pose()) ? this.guiModel : model;
        }

        /**
         * Whether the full mesh, drawn with this pose, covers exactly the pixels of its back quads: the projection is
         * parallel, the side faces are edge-on, and the back faces the screen both by winding and by depth. Layers drawn
         * without face culling rely on the depth test to hide the front.
         */
        private static boolean looksFlat(Matrix4f pose) {
            Matrix4f m = SCRATCH.set(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(pose);
            if (m.m03() != 0 || m.m13() != 0 || m.m23() != 0 || m.m33() == 0) {
                return false;
            }

            // Normalized device coordinates span two units across the framebuffer.
            Window window = Minecraft.getInstance().getWindow();
            float sideWidth = Math.abs(m.m20() / m.m33()) * THICKNESS * window.getWidth() / 2;
            float sideHeight = Math.abs(m.m21() / m.m33()) * THICKNESS * window.getHeight() / 2;
            if (sideWidth > MAX_SIDE_PIXELS || sideHeight > MAX_SIDE_PIXELS) {
                return false;
            }

            // Model +Z points from the front face to the back face; it must point towards the viewer.
            return m.m00() * m.m11() - m.m01() * m.m10() > 0 && m.m22() < 0;
        }
    }
}
//?}
