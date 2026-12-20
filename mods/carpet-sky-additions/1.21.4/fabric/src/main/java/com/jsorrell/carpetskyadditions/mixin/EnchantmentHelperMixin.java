package com.jsorrell.carpetskyadditions.mixin;


import com.jsorrell.carpetskyadditions.SkyAdditionsExtension;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Holder;
import com.jsorrell.carpetskyadditions.SkyAdditionsDataComponents;
import com.jsorrell.carpetskyadditions.helpers.SkyAdditionsEnchantmentHelper;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.stream.Stream;

@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {


    @Inject(
        method = "getAvailableEnchantmentResults",
        at =
        @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z")
    )
    private static void forceAllowSwiftSneak(
        int i, ItemStack stack, Stream<Holder<Enchantment>> stream,
        CallbackInfoReturnable<List<EnchantmentInstance>> cir, @Local List<EnchantmentInstance> enchantmentList) {
        if (!Boolean.TRUE.equals(stack.get(SkyAdditionsDataComponents.SWIFT_SNEAK_ENCHANTABLE_COMPONENT))) return;
        var server = SkyAdditionsExtension.minecraftServer;
        if (server == null) return;
        var swiftSneak = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .get(Enchantments.SWIFT_SNEAK).orElse(null);
        if (swiftSneak == null || !(swiftSneak.value().canEnchant(stack) || stack.is(Items.BOOK))) return;
        // Preserve the original modified-level thresholds and offer only the highest eligible rank.
        for (int level = 3; level >= 1; --level) {
            if (SkyAdditionsEnchantmentHelper.getSwiftSneakMinCost(level) <= i
                    && i <= SkyAdditionsEnchantmentHelper.getSwiftSneakMaxCost(level)) {
                enchantmentList.add(new EnchantmentInstance(swiftSneak, level));
                break;
            }
        }
    }
}
