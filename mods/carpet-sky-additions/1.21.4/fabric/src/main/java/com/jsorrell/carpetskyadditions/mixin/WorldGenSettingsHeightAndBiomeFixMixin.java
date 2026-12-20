package com.jsorrell.carpetskyadditions.mixin;

import net.minecraft.util.datafix.fixes.WorldGenSettingsHeightAndBiomeFix;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(WorldGenSettingsHeightAndBiomeFix.class)
public class WorldGenSettingsHeightAndBiomeFixMixin {
    // Only expand the noise-generator test, never the following flat-world test.
    @Redirect(
            method = "method_54971(ZZLcom/mojang/serialization/Dynamic;)Lcom/mojang/serialization/Dynamic;",
            at = @At(value = "INVOKE", target = "Ljava/lang/String;equals(Ljava/lang/Object;)Z", ordinal = 0))
    private static boolean datafixSkyBlock(String expected, Object generator) {
        return expected.equals(generator) || "minecraft:skyblock".equals(generator);
    }
}
