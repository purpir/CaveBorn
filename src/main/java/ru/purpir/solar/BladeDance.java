package ru.purpir.solar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.util.Identifier;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.math.Vec3d;
import ru.purpir.Caveborn;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.item.ModItems;

import java.util.ArrayList;
import java.util.List;

/** The combo belongs to the player. Each threshold records the sword that crossed it. */
public record BladeDance(int points, List<Blade> blades) {
    public static final int STEP = 25;
    public static final int MAX = 100;
    public static final int FLIGHT_TICKS = 8;
    public static final int SWING_TICKS = 6;
    public static final BladeDance EMPTY = new BladeDance(0, List.of());

    public enum Blade implements StringIdentifiable {
        WOOD(Items.WOODEN_SWORD, "wooden_sword"),
        STONE(Items.STONE_SWORD, "stone_sword"),
        COPPER(Items.COPPER_SWORD, "copper_sword"),
        GOLD(Items.GOLDEN_SWORD, "golden_sword"),
        IRON(Items.IRON_SWORD, "iron_sword"),
        BRONZE(ModItems.BRONZE_SWORD, "bronze_sword"),
        DIAMOND(Items.DIAMOND_SWORD, "diamond_sword"),
        NETHERITE(Items.NETHERITE_SWORD, "netherite_sword"),
        VACUUMITE(ModItems.VACUUMITE_SWORD, "vacuumite_sword"),
        TITANIUM(ModItems.NETHERITE_TITANIUM_SWORD, "solar_strike");

        public final Item item;
        private final String key;

        Blade(Item item, String key) {
            this.item = item;
            this.key = key;
        }

        @Override public String asString() { return key; }
        public String descriptionKey() { return "guide.caveborn.solar.blade_dance." + key; }
    }

    public static final List<Blade> MATERIALS = List.of(Blade.values());
    private static final Codec<List<Blade>> BLADES = StringIdentifiable.createCodec(Blade::values).listOf(0, 4);
    private static final Codec<BladeDance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.intRange(0, MAX).fieldOf("points").forGetter(BladeDance::points),
        BLADES.fieldOf("blades").forGetter(BladeDance::blades)
    ).apply(instance, BladeDance::new));
    public static final AttachmentType<BladeDance> COMBO = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "blade_dance"), builder ->
            builder.persistent(CODEC).syncWith(PacketCodecs.codec(CODEC), AttachmentSyncPredicate.all()));

    /** A short-lived snapshot. Melee damage is immediate, a volley lands at the end of its flight. */
    public record Motion(long start, List<Blade> blades, List<Integer> targets, float volleyDamage) {
        private static final Codec<Motion> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("start").forGetter(Motion::start),
            BLADES.fieldOf("blades").forGetter(Motion::blades),
            Codec.INT.listOf(1, 4).fieldOf("targets").forGetter(Motion::targets),
            Codec.FLOAT.fieldOf("damage").forGetter(Motion::volleyDamage)
        ).apply(instance, Motion::new));

        public boolean volley() { return volleyDamage > 0; }
        public int duration() { return volley() ? FLIGHT_TICKS : SWING_TICKS; }
        public int target(int slot) { return targets.get(slot % targets.size()); }
    }

    public static final AttachmentType<Motion> MOTION = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "blade_motion"), builder ->
            builder.syncWith(PacketCodecs.codec(Motion.CODEC), AttachmentSyncPredicate.all()));

    public BladeDance {
        blades = List.copyOf(blades);
    }

    public static Blade material(Item item) {
        for (Blade blade : MATERIALS) if (blade.item == item) return blade;
        return null;
    }

    public static Blade infused(ItemStack stack) {
        Blade blade = material(stack.getItem());
        return blade != null && SolarInfusionSystem.isInfused(stack) ? blade : null;
    }

    public static BladeDance of(PlayerEntity player) {
        return player.getAttachedOrElse(COMBO, EMPTY);
    }

    public BladeDance gain(Blade blade, boolean critical) {
        if (points == MAX) return this;
        int next = Math.min(MAX, points + (critical ? 20 : 10));
        if (next / STEP == blades.size()) return new BladeDance(next, blades);
        var earned = new ArrayList<>(blades);
        earned.add(blade);
        return new BladeDance(next, earned);
    }

    public static Vec3d behind(Vec3d center, float yaw) {
        return center.subtract(Vec3d.fromPolar(0, yaw).multiply(0.85));
    }
}
