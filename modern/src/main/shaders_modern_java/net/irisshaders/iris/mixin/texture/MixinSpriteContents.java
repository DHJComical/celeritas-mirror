package net.irisshaders.iris.mixin.texture;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import net.irisshaders.iris.texture.SpriteContentsExtension;
import net.irisshaders.iris.texture.mipmap.CustomMipmapGenerator;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteTicker;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.taumc.celeritas.shaders.CeleritasShaders;

// Applied after Celeritas's SpriteContentsMixin so this wrapper is outermost and normal/specular sprites never reach
// its foliage mipmaps.
@Mixin(value = SpriteContents.class, priority = 1100)
public class MixinSpriteContents implements SpriteContentsExtension {
	@Unique
	@Nullable
	private SpriteContents.Ticker createdTicker;

	@WrapOperation(method = "increaseMipLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/MipmapGenerator;generateMipLevels([Lcom/mojang/blaze3d/platform/NativeImage;I)[Lcom/mojang/blaze3d/platform/NativeImage;"))
	private NativeImage[] iris$redirectMipmapGeneration(NativeImage[] nativeImages, int mipLevel, Operation<NativeImage[]> original) {
		if (this instanceof CustomMipmapGenerator.Provider provider) {
			CustomMipmapGenerator generator = provider.getMipmapGenerator();
			if (generator != null) {
				try {
					return generator.generateMipLevels(nativeImages, mipLevel);
				} catch (Exception e) {
					CeleritasShaders.logger().error("ERROR MIPMAPPING", e);
				}
			}
		}
		return original.call(nativeImages, mipLevel);
	}

	@Inject(method = "createTicker()Lnet/minecraft/client/renderer/texture/SpriteTicker;", at = @At("RETURN"))
	private void onReturnCreateTicker(CallbackInfoReturnable<SpriteTicker> cir) {
		SpriteTicker ticker = cir.getReturnValue();
		if (ticker instanceof SpriteContents.Ticker innerTicker) {
			createdTicker = innerTicker;
		}
	}

	@Override
	@Nullable
	public SpriteContents.Ticker getCreatedTicker() {
		return createdTicker;
	}
}
