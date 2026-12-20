package com.jsorrell.carpetskyadditions.mixin;

import com.jsorrell.carpetskyadditions.helpers.DeepslateConversionHelper;
import com.jsorrell.carpetskyadditions.settings.SkyAdditionsSettings;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AreaEffectCloud.class)
public abstract class AreaEffectCloudMixin extends Entity {

    @Shadow
    private PotionContents potionContents;

    public AreaEffectCloudMixin(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }


    @Inject(method = "serverTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/alchemy/PotionContents;hasEffects()Z"))
    private void convertDeepslateOnTick(net.minecraft.server.level.ServerLevel level, CallbackInfo ci) {
        if (SkyAdditionsSettings.renewableDeepslateFromSplash) {
            if (this.potionContents.is(DeepslateConversionHelper.CONVERSION_POTION))
                DeepslateConversionHelper.convertDeepslateInCloud(level, this.getBoundingBox());
        }
    }
}
