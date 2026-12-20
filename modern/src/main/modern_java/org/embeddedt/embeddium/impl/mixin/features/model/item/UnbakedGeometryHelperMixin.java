package org.embeddedt.embeddium.impl.mixin.features.model.item;

//? if neoforge && >=1.20 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
import org.embeddedt.embeddium.impl.model.item.GeneratedItemGeometry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Function;

// NeoForge bakes generated item models that don't go through the model baker with bakeVanilla, which skips their
// geometry and finds no elements.
@Mixin(UnbakedGeometryHelper.class)
public class UnbakedGeometryHelperMixin {
    @WrapOperation(method = "bake", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/model/BlockModel;bakeVanilla(Lnet/minecraft/client/resources/model/ModelBaker;Lnet/minecraft/client/renderer/block/model/BlockModel;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;Z)Lnet/minecraft/client/resources/model/BakedModel;"))
    private static BakedModel celeritas$bakeGeneratedGeometry(BlockModel model, ModelBaker baker, BlockModel owner, Function<Material, TextureAtlasSprite> spriteGetter,
                                                             ModelState modelState, boolean guiLight3d, Operation<BakedModel> original) {
        if (model.customData.getCustomGeometry() instanceof GeneratedItemGeometry) {
            return model.bake(baker, owner, spriteGetter, modelState, guiLight3d);
        }
        return original.call(model, baker, owner, spriteGetter, modelState, guiLight3d);
    }
}
*///?}
