package org.embeddedt.embeddium.impl.mixin.features.textures.mipmaps;

import net.minecraft.client.renderer.texture.MipmapGenerator;
import org.embeddedt.embeddium.impl.texture.MipmapStrategy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(MipmapGenerator.class)
public class MipmapHelperMixin {
    /**
     * @author coderbot
     * @reason replace the vanilla blending function with our improved function
     */
    @Overwrite
    private static int alphaBlend(int one, int two, int three, int four, boolean checkAlpha) {
        return MipmapStrategy.blend(one, two, three, four);
    }
}
