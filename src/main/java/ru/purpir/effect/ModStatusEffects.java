package ru.purpir.effect;

import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;

public class ModStatusEffects {
    public static final RegistryEntry<StatusEffect> BLOOD_MOON_CURSE = Registry.registerReference(
        Registries.STATUS_EFFECT, Identifier.of(Caveborn.MOD_ID, "blood_moon_curse"),
        new StatusEffect(StatusEffectCategory.HARMFUL, 0xb20d28) {}
    );

    private static final Identifier CHILL_ID = Identifier.of(Caveborn.MOD_ID, "chill");
    public static final RegistryEntry<StatusEffect> CHILL = Registry.registerReference(
        Registries.STATUS_EFFECT, CHILL_ID,
        new StatusEffect(StatusEffectCategory.HARMFUL, 0x7adfff) {}
            .addAttributeModifier(EntityAttributes.MOVEMENT_SPEED, CHILL_ID, -0.5,
                EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
    );

    public static final RegistryEntry<StatusEffect> SOLAR_BURN = Registry.registerReference(
        Registries.STATUS_EFFECT,
        Identifier.of(Caveborn.MOD_ID, "solar_burn"),
        new SolarBurnStatusEffect()
    );

    public static void register() {
        Caveborn.LOGGER.info("Registering mod status effects");
    }
}
