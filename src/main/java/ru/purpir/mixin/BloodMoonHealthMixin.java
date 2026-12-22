package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.purpir.event.BloodMoon;

@Mixin(EntityAttributeInstance.class)
public class BloodMoonHealthMixin {
    // Apply vanilla's health cap before the moon multiplier, even for the 1,000 HP Miner King.
    @WrapOperation(method = "computeValue", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/attribute/EntityAttribute;clamp(D)D"))
    private double caveborn$bossHealth(EntityAttribute attribute, double value, Operation<Double> clamp) {
        var instance = (EntityAttributeInstance) (Object) this;
        if (instance.getAttribute() == EntityAttributes.MAX_HEALTH && instance.hasModifier(ru.purpir.factory.WarMachine.HULL)) {
            return Math.clamp(value, 1, 1500);
        }
        if (value > 1024 && instance.getAttribute() == EntityAttributes.MAX_HEALTH && instance.hasModifier(BloodMoon.ID)) {
            return clamp.call(attribute, value / BloodMoon.HEALTH_MULTIPLIER) * BloodMoon.HEALTH_MULTIPLIER;
        }
        return clamp.call(attribute, value);
    }
}
