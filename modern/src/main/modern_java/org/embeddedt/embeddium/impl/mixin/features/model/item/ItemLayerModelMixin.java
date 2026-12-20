package org.embeddedt.embeddium.impl.mixin.features.model.item;

//? if forgelike && >=1.20 {
//? if forge {
import net.minecraftforge.client.ForgeRenderTypes;
import net.minecraftforge.client.RenderTypeGroup;
import net.minecraftforge.client.model.CompositeModel;
import net.minecraftforge.client.model.ForgeFaceData;
import net.minecraftforge.client.model.ItemLayerModel;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.UnbakedGeometryHelper;
//?} else {
/*import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.model.CompositeModel;
import net.neoforged.neoforge.client.model.ExtraFaceData;
import net.neoforged.neoforge.client.model.ItemLayerModel;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
*///?}
import com.google.common.collect.ImmutableList;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.embeddedt.embeddium.impl.model.item.GeneratedItemGeometry;
import org.embeddedt.embeddium.impl.model.item.GeneratedItemMeshes;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

@Mixin(value = ItemLayerModel.class, remap = false)
public class ItemLayerModelMixin {
    @Shadow
    @Nullable
    private ImmutableList<Material> textures;

    @Shadow
    @Final
    private Int2ObjectMap</*? if forge {*/ForgeFaceData/*?} else {*//*ExtraFaceData*//*?}*/> layerData;

    @Shadow
    @Final
    private Int2ObjectMap<ResourceLocation> renderTypeNames;

    /**
     * @author embeddedt
     * @reason Bake the layers as the same watertight mesh as generated item models (see {@link GeneratedItemMeshes}),
     * with a flat model for GUIs. The layers lie on the same planes, so their meshes are built together.
     */
    @Overwrite
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState,
                           ItemOverrides overrides/*? if forge {*/, ResourceLocation modelLocation/*?}*/) {
        if (this.textures == null) {
            ImmutableList.Builder<Material> builder = ImmutableList.builder();
            for (int i = 0; context.hasMaterial("layer" + i); i++) {
                builder.add(context.getMaterial("layer" + i));
            }
            this.textures = builder.build();
        }

        TextureAtlasSprite particle = spriteGetter.apply(context.hasMaterial("particle") ? context.getMaterial("particle") : this.textures.get(0));
        var rootTransform = context.getRootTransform();
        if (!rootTransform.isIdentity()) {
            modelState = UnbakedGeometryHelper.composeRootTransformIntoModelState(modelState, rootTransform);
        }

        var normalRenderTypes = new RenderTypeGroup(RenderType.translucent(),
                /*? if forge {*/ForgeRenderTypes/*?} else {*//*NeoForgeRenderTypes*//*?}*/.ITEM_UNSORTED_TRANSLUCENT.get());
        CompositeModel.Baked.Builder builder = CompositeModel.Baked.builder(context, particle, overrides, context.getTransforms());
        CompositeModel.Baked.Builder guiBuilder = CompositeModel.Baked.builder(context, particle, overrides, context.getTransforms());

        List<GeneratedItemMeshes.LayerQuads> layers = new ArrayList<>();
        List<RenderTypeGroup> layerRenderTypes = new ArrayList<>();
        for (int i = 0; i < this.textures.size(); i++) {
            TextureAtlasSprite sprite = spriteGetter.apply(this.textures.get(i));
            BlockElement element = GeneratedItemMeshes.createLayerElement(i, "layer" + i);
            var faceData = this.layerData.get(i);
            if (faceData != null) {
                element.setFaceData(faceData);
            }
            BakedQuad back = UnbakedGeometryHelper.bakeElementFace(element, element.faces.get(Direction.SOUTH), sprite, Direction.SOUTH, modelState/*? if forge {*/, modelLocation/*?}*/);
            BakedQuad front = UnbakedGeometryHelper.bakeElementFace(element, element.faces.get(Direction.NORTH), sprite, Direction.NORTH, modelState/*? if forge {*/, modelLocation/*?}*/);
            layers.add(new GeneratedItemMeshes.LayerQuads(back, front, sprite.contents()));

            var renderTypeName = this.renderTypeNames.get(i);
            var renderTypes = renderTypeName != null ? context.getRenderType(renderTypeName) : null;
            layerRenderTypes.add(renderTypes != null ? renderTypes : normalRenderTypes);
            guiBuilder.addQuads(layerRenderTypes.get(i), back);
        }

        List<List<BakedQuad>> meshes = GeneratedItemMeshes.buildMeshes(layers);
        for (int i = 0; i < meshes.size(); i++) {
            builder.addQuads(layerRenderTypes.get(i), meshes.get(i));
        }

        BakedModel model = builder.build();
        // The root transform is part of the model state by now.
        if (GeneratedItemGeometry.isFlatInGui(context.getTransforms(), modelState)) {
            return new GeneratedItemGeometry.GeneratedItemModel(model, guiBuilder.build());
        }
        return model;
    }
}
//?}
