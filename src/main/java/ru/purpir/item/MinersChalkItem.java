package ru.purpir.item;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;

public final class MinersChalkItem extends Item {
    // Stable atlas and save order: eight clockwise arrows, seven pictograms, digits 0–9.
    public static final int SYMBOLS = 25;
    public static final ComponentType<Integer> SYMBOL = Registry.register(Registries.DATA_COMPONENT_TYPE,
        Identifier.of(Caveborn.MOD_ID, "chalk_symbol"), ComponentType.<Integer>builder()
            .codec(Codec.intRange(0, SYMBOLS - 1)).packetCodec(PacketCodecs.VAR_INT).build());
    public static final ComponentType<Boolean> GLOW = Registry.register(Registries.DATA_COMPONENT_TYPE,
        Identifier.of(Caveborn.MOD_ID, "chalk_glow"), ComponentType.<Boolean>builder()
            .codec(Codec.BOOL).packetCodec(PacketCodecs.BOOLEAN).build());

    public MinersChalkItem(Settings settings) {
        super(settings);
    }

    public static int color(ItemStack stack) {
        var dye = stack.get(DataComponentTypes.DYED_COLOR);
        return dye == null ? 0xFFFFFF : dye.rgb() & 0xFFFFFF;
    }

    @Override public Text getName(ItemStack stack) {
        return stack.getOrDefault(GLOW, false) ? Text.translatable("item.caveborn.miners_chalk.glowing") : super.getName(stack);
    }

    @Override public boolean hasGlint(ItemStack stack) {
        return stack.getOrDefault(GLOW, false) || super.hasGlint(stack);
    }

    public record Select(boolean offhand, int symbol) implements CustomPayload {
        public static final Id<Select> ID = new Id<>(Identifier.of(Caveborn.MOD_ID, "chalk_select"));
        static final PacketCodec<RegistryByteBuf, Select> CODEC = PacketCodec.tuple(
            PacketCodecs.BOOLEAN, Select::offhand, PacketCodecs.VAR_INT, Select::symbol, Select::new);

        @Override public Id<Select> getId() { return ID; }
    }

    public static void register() {
        ChalkRecipe.register();
        ChalkMark.register();
        PayloadTypeRegistry.playC2S().register(Select.ID, Select.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Select.ID, (choice, context) -> {
            var player = context.player();
            var stack = player.getStackInHand(choice.offhand ? Hand.OFF_HAND : Hand.MAIN_HAND);
            if (!player.isSpectator() && stack.isOf(ModItems.MINERS_CHALK)
                    && choice.symbol >= 0 && choice.symbol < SYMBOLS) {
                stack.set(SYMBOL, choice.symbol);
            }
        });
    }
}
