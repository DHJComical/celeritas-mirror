package org.embeddedt.embeddium.impl.mixin.features.model.item;

//? if forgelike && >=1.20 {
//? if forge {
import net.minecraftforge.client.model.DynamicFluidContainerModel;
import net.minecraftforge.client.model.geometry.UnbakedGeometryHelper;
//?} else {
/*import net.neoforged.neoforge.client.model.DynamicFluidContainerModel;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
*///?}
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.embeddedt.embeddium.impl.model.item.GeneratedItemMeshes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Function;

/**
 * Bakes the layers of fluid container models as the same watertight mesh as generated item models (see
 * {@link GeneratedItemMeshes}). The fluid and cover layers take their outline from a mask texture. Each layer lies
 * on its own planes, so each is meshed on its own.
 */
@Mixin(value = DynamicFluidContainerModel.class, remap = false)
public class DynamicFluidContainerModelMixin {
    //? if forge {
    @WrapOperation(method = "bake", at = {
            @At(value = "INVOKE", target = "Lnet/minecraftforge/client/model/geometry/UnbakedGeometryHelper;createUnbakedItemElements(ILnet/minecraft/client/renderer/texture/SpriteContents;)Ljava/util/List;"),
            @At(value = "INVOKE", target = "Lnet/minecraftforge/client/model/geometry/UnbakedGeometryHelper;createUnbakedItemMaskElements(ILnet/minecraft/client/renderer/texture/SpriteContents;)Ljava/util/List;")
    })
    private List<BlockElement> celeritas$createLayerElement(int layerIndex, SpriteContents mask, Operation<List<BlockElement>> original,
                                                            @Share("element") LocalRef<BlockElement> layerElement,
                                                            @Share("mask") LocalRef<SpriteContents> layerMask) {
    //?} else {
    /*@WrapOperation(method = "bake", at = {
            @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/model/geometry/UnbakedGeometryHelper;createUnbakedItemElements(ILnet/minecraft/client/renderer/texture/TextureAtlasSprite;)Ljava/util/List;"),
            @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/model/geometry/UnbakedGeometryHelper;createUnbakedItemMaskElements(ILnet/minecraft/client/renderer/texture/TextureAtlasSprite;)Ljava/util/List;")
    })
    private List<BlockElement> celeritas$createLayerElement(int layerIndex, TextureAtlasSprite maskSprite, Operation<List<BlockElement>> original,
                                                            @Share("element") LocalRef<BlockElement> layerElement,
                                                            @Share("mask") LocalRef<SpriteContents> layerMask) {
        SpriteContents mask = maskSprite.contents();
    *///?}
        BlockElement element = GeneratedItemMeshes.createLayerElement(layerIndex, "layer" + layerIndex);
        layerElement.set(element);
        layerMask.set(mask);
        return List.of(element);
    }

    //? if forge {
    @WrapOperation(method = "bake", at = @At(value = "INVOKE", target = "Lnet/minecraftforge/client/model/geometry/UnbakedGeometryHelper;bakeElements(Ljava/util/List;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/List;"))
    private List<BakedQuad> celeritas$bakeLayerMesh(List<BlockElement> elements, Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState,
                                                    ResourceLocation modelLocation, Operation<List<BakedQuad>> original,
                                                    @Share("element") LocalRef<BlockElement> layerElement,
                                                    @Share("mask") LocalRef<SpriteContents> layerMask) {
    //?} else {
    /*@WrapOperation(method = "bake", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/model/geometry/UnbakedGeometryHelper;bakeElements(Ljava/util/List;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;)Ljava/util/List;"))
    private List<BakedQuad> celeritas$bakeLayerMesh(List<BlockElement> elements, Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState,
                                                    Operation<List<BakedQuad>> original,
                                                    @Share("element") LocalRef<BlockElement> layerElement,
                                                    @Share("mask") LocalRef<SpriteContents> layerMask) {
    *///?}
        BlockElement element = layerElement.get();
        if (elements.size() != 1 || elements.get(0) != element) {
            return original.call(elements, spriteGetter, modelState/*? if forge {*/, modelLocation/*?}*/);
        }

        BlockElementFace backFace = element.faces.get(Direction.SOUTH);
        BlockElementFace frontFace = element.faces.get(Direction.NORTH);
        // Looked up the same way as in bakeElements; both faces use the layer's texture.
        TextureAtlasSprite sprite = spriteGetter.apply(new Material(TextureAtlas.LOCATION_BLOCKS,
                /*? if forge {*/new ResourceLocation(backFace.texture)/*?} else {*//*ResourceLocation.parse(backFace.texture())*//*?}*/));
        BakedQuad back = UnbakedGeometryHelper.bakeElementFace(element, backFace, sprite, Direction.SOUTH, modelState/*? if forge {*/, modelLocation/*?}*/);
        BakedQuad front = UnbakedGeometryHelper.bakeElementFace(element, frontFace, sprite, Direction.NORTH, modelState/*? if forge {*/, modelLocation/*?}*/);
        return GeneratedItemMeshes.buildMeshes(List.of(new GeneratedItemMeshes.LayerQuads(back, front, layerMask.get()))).get(0);
    }
}
//?}
