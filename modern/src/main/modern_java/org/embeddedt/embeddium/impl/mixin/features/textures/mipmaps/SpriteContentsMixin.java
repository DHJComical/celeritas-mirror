package org.embeddedt.embeddium.impl.mixin.features.textures.mipmaps;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.embeddedt.embeddium.impl.texture.MipmapStrategy;
import org.embeddedt.embeddium.impl.util.NativeImageHelper;
import net.minecraft.client.Minecraft;
//? if >=1.20
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.resources.ResourceLocation;
import org.embeddedt.embeddium.impl.render.chunk.sprite.SpriteTransparencyLevel;
import org.lwjgl.system.MemoryUtil;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.nio.IntBuffer;

/**
 * This Mixin is partially ported from Iris at <a href="https://github.com/IrisShaders/Iris/blob/41095ac23ea0add664afd1b85c414d1f1ed94066/src/main/java/net/coderbot/iris/mixin/bettermipmaps/MixinTextureAtlasSprite.java">MixinTextureAtlasSprite</a>.
 */
//? if >=1.20 {
@Mixin(SpriteContents.class)
//?} else
//@Mixin(TextureAtlasSprite.class)
public class SpriteContentsMixin implements SpriteTransparencyLevel.Holder {
    //? if >=1.20 {
    @Mutable
    @Shadow
    @Final
    private NativeImage originalImage;
    //?}

    //? if >=1.17 {
    @Shadow
    @Mutable
    @Final
    private ResourceLocation name;
    //?} else {
    /*@Shadow
    @Mutable
    @Final
    private TextureAtlasSprite.Info info;
    *///?}

    @Unique
    private SpriteTransparencyLevel embeddium$transparencyLevel;

    @Unique
    private MipmapStrategy celeritas$mipmapStrategy = MipmapStrategy.DEFAULT;


    private static int getMipmapLevels() {
        //? if >=1.19 {
        return Minecraft.getInstance().options.mipmapLevels().get();
        //?} else
        //return Minecraft.getInstance().options.mipmapLevels;
    }

    // While Fabric allows us to @Inject into the constructor here, that's just a specific detail of FabricMC's mixin
    // fork. Upstream Mixin doesn't allow arbitrary @Inject usage in constructor. However, we can use @ModifyVariable
    // just fine, in a way that hopefully doesn't conflict with other mods.
    //
    // By doing this, we can work with upstream Mixin as well, as is used on Forge. While we don't officially
    // support Forge, since this works well on Fabric too, it's fine to ensure that the diff between Fabric and Forge
    // can remain minimal. Being less dependent on specific details of Fabric is good, since it means we can be more
    // cross-platform.
    //? if >=1.20 {
    @Redirect(method = "/<init>/", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/texture/SpriteContents;originalImage:Lcom/mojang/blaze3d/platform/NativeImage;", opcode = Opcodes.PUTFIELD))
    private void sodium$beforeGenerateMipLevels(SpriteContents instance, NativeImage nativeImage, @Local(ordinal = 0, argsOnly = true) ResourceLocation identifier) {
        // We're injecting after the "name" field has been set, so this is safe even though we're in a constructor.
        celeritas$processSprite(nativeImage, this.name, getMipmapLevels() > 0 && this.name.getPath().startsWith("block/"));

        this.originalImage = nativeImage;
    }

    @WrapOperation(method = "increaseMipLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/MipmapGenerator;generateMipLevels([Lcom/mojang/blaze3d/platform/NativeImage;I)[Lcom/mojang/blaze3d/platform/NativeImage;"))
    private NativeImage[] celeritas$generateMipmaps(NativeImage[] images, int levels, Operation<NativeImage[]> original) {
        if (images.length == 1) {
            NativeImage[] mips = celeritas$generateMipmaps(this.celeritas$mipmapStrategy, images[0], levels);

            if (mips != null) {
                return mips;
            }
        }

        return original.call(images, levels);
    }
    //?} else if >=1.17 {
    /*@Redirect(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;name:Lnet/minecraft/resources/ResourceLocation;", opcode = Opcodes.PUTFIELD))
    private void sodium$beforeGenerateMipLevels(TextureAtlasSprite instance, ResourceLocation name, TextureAtlas pAtlas, TextureAtlasSprite.Info pSpriteInfo, int pMipLevel, int pStorageX, int pStorageY, int pX, int pY, NativeImage pImage) {
        celeritas$processSprite(pImage, name, getMipmapLevels() > 0);

        this.name = name;
    }
    *///?} else {
    /*@Redirect(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;info:Lnet/minecraft/client/renderer/texture/TextureAtlasSprite$Info;", opcode = Opcodes.PUTFIELD))
    private void sodium$beforeGenerateMipLevels(TextureAtlasSprite instance, TextureAtlasSprite.Info info, TextureAtlas pAtlas, TextureAtlasSprite.Info pSpriteInfo, int pMipLevel, int pStorageX, int pStorageY, int pX, int pY, NativeImage pImage) {
        celeritas$processSprite(pImage, info.name(), getMipmapLevels() > 0);

        this.info = info;
    }
    *///?}

    //? if <1.20 {
    /*@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/MipmapGenerator;generateMipLevels(Lcom/mojang/blaze3d/platform/NativeImage;I)[Lcom/mojang/blaze3d/platform/NativeImage;"))
    private NativeImage[] celeritas$generateMipmaps(NativeImage image, int levels, Operation<NativeImage[]> original) {
        NativeImage[] mips = celeritas$generateMipmaps(this.celeritas$mipmapStrategy, image, levels);

        return mips != null ? mips : original.call(image, levels);
    }
    *///?}

    /**
     * @return the levels, with {@code image} at index 0, or null if vanilla's generation should be used
     */
    @Unique
    private static NativeImage[] celeritas$generateMipmaps(MipmapStrategy strategy, NativeImage image, int levels) {
        if (strategy == MipmapStrategy.DEFAULT || image.format() != NativeImage.Format.RGBA) {
            return null;
        }

        int width = image.getWidth();
        int height = image.getHeight();
        int[] base = new int[width * height];
        celeritas$pixels(image).get(base);

        int[][] mips = strategy.generate(base, width, height, levels);

        if (mips == null) {
            return null;
        }

        NativeImage[] result = new NativeImage[mips.length];
        result[0] = image;

        for (int level = 1; level < mips.length; level++) {
            result[level] = new NativeImage(width >> level, height >> level, false);
            MemoryUtil.memIntBuffer(NativeImageHelper.getPointerRGBA(result[level]), mips[level].length).put(mips[level]);
        }

        return result;
    }

    /**
     * Classifies the sprite's transparency and, if {@code fillHoles} is set, fills its fully transparent pixels.
     */
    @Unique
    private void celeritas$processSprite(NativeImage image, ResourceLocation name, boolean fillHoles) {
        IntBuffer pixels = celeritas$pixels(image);
        int width = image.getWidth();
        int height = image.getHeight();

        this.embeddium$transparencyLevel = SpriteTransparencyLevel.of(pixels, width * height);
        this.celeritas$mipmapStrategy = getMipmapLevels() > 0 && name.getPath().startsWith("block/")
                ? MipmapStrategy.choose(name.getPath(), this.embeddium$transparencyLevel) : MipmapStrategy.DEFAULT;

        if (fillHoles) {
            this.celeritas$mipmapStrategy.fillHoles(pixels, width, height);
        }
    }

    @Unique
    private static IntBuffer celeritas$pixels(NativeImage image) {
        return MemoryUtil.memIntBuffer(NativeImageHelper.getPointerRGBA(image), image.getWidth() * image.getHeight());
    }

    @Override
    public SpriteTransparencyLevel embeddium$getTransparencyLevel() {
        return this.embeddium$transparencyLevel;
    }
}