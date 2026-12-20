package org.embeddedt.embeddium.impl.mixin.features.model.item;

//? if !forgelike && >=1.20 {
/*import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.embeddedt.embeddium.impl.model.item.GeneratedBlockModelExtension;
import org.embeddedt.embeddium.impl.model.item.GeneratedItemMeshes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

// Bakes the models made by ItemModelGenerator as a watertight mesh, with the same model properties vanilla would give
// them.
@Mixin(BlockModel.class)
public abstract class BlockModelMixin implements GeneratedBlockModelExtension {
    @Unique
    private List<String> celeritas$generatedLayers;

    @Shadow
    public abstract Material getMaterial(String name);

    @Shadow
    protected abstract ItemOverrides getItemOverrides(ModelBaker baker, BlockModel owner);

    @Shadow
    private static BakedQuad bakeFace(BlockElement element, BlockElementFace face, TextureAtlasSprite sprite, Direction side, ModelState state
            /^? if <1.21 {^/, ResourceLocation location/^?}^/) {
        throw new AssertionError();
    }

    @Override
    public void celeritas$setGeneratedLayers(List<String> layers) {
        this.celeritas$generatedLayers = layers;
    }

    //? if <1.21 {
    @Inject(method = "bake(Lnet/minecraft/client/resources/model/ModelBaker;Lnet/minecraft/client/renderer/block/model/BlockModel;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;Lnet/minecraft/resources/ResourceLocation;Z)Lnet/minecraft/client/resources/model/BakedModel;",
            at = @At("HEAD"), cancellable = true)
    private void celeritas$bakeWatertightMesh(ModelBaker baker, BlockModel owner, Function<Material, TextureAtlasSprite> spriteGetter, ModelState state,
                                              ResourceLocation location, boolean guiLight3d, CallbackInfoReturnable<BakedModel> cir) {
    //?} else {
    /^@Inject(method = "bake(Lnet/minecraft/client/resources/model/ModelBaker;Lnet/minecraft/client/renderer/block/model/BlockModel;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;Z)Lnet/minecraft/client/resources/model/BakedModel;",
            at = @At("HEAD"), cancellable = true)
    private void celeritas$bakeWatertightMesh(ModelBaker baker, BlockModel owner, Function<Material, TextureAtlasSprite> spriteGetter, ModelState state,
                                              boolean guiLight3d, CallbackInfoReturnable<BakedModel> cir) {
    ^///?}
        List<String> layers = this.celeritas$generatedLayers;
        if (layers == null) {
            return;
        }

        SimpleBakedModel.Builder builder = new SimpleBakedModel.Builder((BlockModel) (Object) this, this.getItemOverrides(baker, owner), guiLight3d)
                .particle(spriteGetter.apply(this.getMaterial("particle")));
        List<GeneratedItemMeshes.LayerQuads> layerQuads = new ArrayList<>();
        for (int i = 0; i < layers.size(); i++) {
            String texture = layers.get(i);
            TextureAtlasSprite sprite = spriteGetter.apply(this.getMaterial(texture));
            BlockElement element = GeneratedItemMeshes.createLayerElement(i, texture);
            BakedQuad back = bakeFace(element, element.faces.get(Direction.SOUTH), sprite, Direction.SOUTH, state/^? if <1.21 {^/, location/^?}^/);
            BakedQuad front = bakeFace(element, element.faces.get(Direction.NORTH), sprite, Direction.NORTH, state/^? if <1.21 {^/, location/^?}^/);
            layerQuads.add(new GeneratedItemMeshes.LayerQuads(back, front, sprite.contents()));
        }
        for (List<BakedQuad> mesh : GeneratedItemMeshes.buildMeshes(layerQuads)) {
            for (BakedQuad quad : mesh) {
                builder.addUnculledFace(quad);
            }
        }
        cir.setReturnValue(builder.build());
    }
}
*///?}
