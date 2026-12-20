package ru.purpir.component;

import com.mojang.serialization.Codec;
import net.minecraft.entity.player.PlayerEntity;
import ru.purpir.event.SolarArmor;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record CooldownComponent(long lastUsedTime) {
    
    public static final Codec<CooldownComponent> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(
            Codec.LONG.fieldOf("last_used_time").forGetter(CooldownComponent::lastUsedTime)
        ).apply(instance, CooldownComponent::new)
    );
    
    // Tick zero is a valid use time. A missing component means the ability is ready.
    public static final CooldownComponent DEFAULT = new CooldownComponent(-1L);
    
    public long remaining(PlayerEntity player, long duration) {
        return lastUsedTime < 0 ? 0 : SolarArmor.remaining(player, lastUsedTime + duration, duration);
    }

    public boolean isOnCooldown(long currentTime, long cooldownTicks) {
        return getRemainingCooldown(currentTime, cooldownTicks) > 0;
    }
    
    public long getRemainingCooldown(long currentTime, long cooldownTicks) {
        if (lastUsedTime < 0) return 0;
        long remaining = cooldownTicks - (currentTime - lastUsedTime);
        return Math.max(0, remaining);
    }
}
