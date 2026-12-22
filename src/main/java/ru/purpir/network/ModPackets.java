package ru.purpir.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import ru.purpir.Caveborn;
import ru.purpir.city.CityPlan.District;

import java.util.List;

public class ModPackets {
    public record HpLogPayload(boolean enabled) implements CustomPayload {
        public static final Id<HpLogPayload> ID = new Id<>(Identifier.of(Caveborn.MOD_ID, "hplog"));
        public static final PacketCodec<RegistryByteBuf, HpLogPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.BOOLEAN, HpLogPayload::enabled, HpLogPayload::new);
        @Override public Id<HpLogPayload> getId() { return ID; }
    }
    
    public static final Identifier OPEN_ALTAR_SCREEN = Identifier.of(Caveborn.MOD_ID, "open_altar_screen");
    public static final Identifier SUBMIT_ALTAR_TASK = Identifier.of(Caveborn.MOD_ID, "submit_altar_task");
    public static final Identifier ALTAR_ACTION = Identifier.of(Caveborn.MOD_ID, "altar_action");
    public static final Identifier ALTAR_SCENE = Identifier.of(Caveborn.MOD_ID, "altar_scene");
    public static final Identifier SOLAR_POINTS = Identifier.of(Caveborn.MOD_ID, "solar_points");
    public static final Identifier BRONZE_AXE_DOUBLE_JUMP = Identifier.of(Caveborn.MOD_ID, "bronze_axe_double_jump");
    public static final Identifier ROOT_BINDING_CHAINS = Identifier.of(Caveborn.MOD_ID, "root_binding_chains");
    public static final Identifier MINECART_SPEED_CONTROL = Identifier.of(Caveborn.MOD_ID, "minecart_speed_control");
    public static final Identifier MINECART_CHAINS = Identifier.of(Caveborn.MOD_ID, "minecart_chains");
    
    /** One snapshot per interaction. Positions and masks share District declaration order. */
    public record OpenCityMapPayload(List<BlockPos> sites, int powered, int defeated) implements CustomPayload {
        public static final Id<OpenCityMapPayload> ID = new Id<>(Identifier.of(Caveborn.MOD_ID, "open_city_map"));
        public static final PacketCodec<RegistryByteBuf, OpenCityMapPayload> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC.collect(PacketCodecs.toList(District.values().length)), OpenCityMapPayload::sites,
            PacketCodecs.VAR_INT, OpenCityMapPayload::powered,
            PacketCodecs.VAR_INT, OpenCityMapPayload::defeated,
            OpenCityMapPayload::new);

        public OpenCityMapPayload {
            if (sites.size() != District.values().length) throw new IllegalArgumentException("Invalid city map size");
            sites = List.copyOf(sites);
        }

        public BlockPos at(District district) { return sites.get(district.ordinal()); }
        public boolean powered(District district) { return (powered & (1 << district.ordinal())) != 0; }
        public boolean defeated(District district) { return (defeated & (1 << district.ordinal())) != 0; }
        @Override public Id<OpenCityMapPayload> getId() { return ID; }
    }

    public record OpenAltarScreenPayload(String data) implements CustomPayload {
        public static final Id<OpenAltarScreenPayload> ID = new Id<>(OPEN_ALTAR_SCREEN);
        public static final PacketCodec<RegistryByteBuf, OpenAltarScreenPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.STRING, OpenAltarScreenPayload::data,
            OpenAltarScreenPayload::new
        );
        
        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record SolarPointsPayload(int points) implements CustomPayload {
        public static final Id<SolarPointsPayload> ID = new Id<>(SOLAR_POINTS);
        public static final PacketCodec<RegistryByteBuf, SolarPointsPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.INTEGER, SolarPointsPayload::points,
            SolarPointsPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record BronzeAxeDoubleJumpPayload() implements CustomPayload {
        public static final Id<BronzeAxeDoubleJumpPayload> ID = new Id<>(BRONZE_AXE_DOUBLE_JUMP);
        public static final PacketCodec<RegistryByteBuf, BronzeAxeDoubleJumpPayload> CODEC = PacketCodec.unit(new BronzeAxeDoubleJumpPayload());

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record TitaniumArcPayload(List<Integer> targets) implements CustomPayload {
        public static final Id<TitaniumArcPayload> ID = new Id<>(Identifier.of(Caveborn.MOD_ID, "titanium_arc"));
        public static final PacketCodec<RegistryByteBuf, TitaniumArcPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT.collect(PacketCodecs.toList(3)), TitaniumArcPayload::targets, TitaniumArcPayload::new);

        public TitaniumArcPayload {
            targets = List.copyOf(targets);
        }

        @Override public Id<TitaniumArcPayload> getId() { return ID; }
    }

    public record RootLink(int fromEntityId, int toEntityId, boolean lunar, long pulseAt) {
        static final PacketCodec<RegistryByteBuf, RootLink> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, RootLink::fromEntityId, PacketCodecs.VAR_INT, RootLink::toEntityId,
            PacketCodecs.BOOLEAN, RootLink::lunar, PacketCodecs.VAR_LONG, RootLink::pulseAt, RootLink::new);
    }

    public record RootBindingChainsPayload(List<RootLink> entityLinks) implements CustomPayload {
        public static final Id<RootBindingChainsPayload> ID = new Id<>(ROOT_BINDING_CHAINS);
        public static final PacketCodec<RegistryByteBuf, RootBindingChainsPayload> CODEC = PacketCodec.tuple(
            RootLink.CODEC.collect(PacketCodecs.toList()), RootBindingChainsPayload::entityLinks,
            RootBindingChainsPayload::new
        );

        public RootBindingChainsPayload {
            entityLinks = List.copyOf(entityLinks);
        }

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record MinecartChainsPayload(java.util.List<Integer> entityLinks) implements CustomPayload {
        public static final Id<MinecartChainsPayload> ID = new Id<>(MINECART_CHAINS);
        public static final PacketCodec<RegistryByteBuf, MinecartChainsPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.collection(java.util.ArrayList::new, PacketCodecs.INTEGER), MinecartChainsPayload::entityLinks,
            MinecartChainsPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record MinecartControlPayload(boolean forward, boolean back) implements CustomPayload {
        public static final Id<MinecartControlPayload> ID = new Id<>(MINECART_SPEED_CONTROL);
        public static final PacketCodec<RegistryByteBuf, MinecartControlPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.BOOLEAN, MinecartControlPayload::forward,
            PacketCodecs.BOOLEAN, MinecartControlPayload::back,
            MinecartControlPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record SubmitAltarTaskPayload(int x, int y, int z) implements CustomPayload {
        public static final Id<SubmitAltarTaskPayload> ID = new Id<>(SUBMIT_ALTAR_TASK);
        public static final PacketCodec<RegistryByteBuf, SubmitAltarTaskPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.INTEGER, SubmitAltarTaskPayload::x,
            PacketCodecs.INTEGER, SubmitAltarTaskPayload::y,
            PacketCodecs.INTEGER, SubmitAltarTaskPayload::z,
            SubmitAltarTaskPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record AltarActionPayload(String data) implements CustomPayload {
        public static final Id<AltarActionPayload> ID = new Id<>(ALTAR_ACTION);
        public static final PacketCodec<RegistryByteBuf, AltarActionPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.STRING, AltarActionPayload::data,
            AltarActionPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record AltarScenePayload(String data) implements CustomPayload {
        public static final Id<AltarScenePayload> ID = new Id<>(ALTAR_SCENE);
        public static final PacketCodec<RegistryByteBuf, AltarScenePayload> CODEC = PacketCodec.tuple(
            PacketCodecs.STRING, AltarScenePayload::data,
            AltarScenePayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }
    
    public static void registerServer() {
        PayloadTypeRegistry.playS2C().register(ru.purpir.engineering.MechanismFx.ID,ru.purpir.engineering.MechanismFx.CODEC);
        PayloadTypeRegistry.playS2C().register(HpLogPayload.ID, HpLogPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenCityMapPayload.ID, OpenCityMapPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenAltarScreenPayload.ID, OpenAltarScreenPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SubmitAltarTaskPayload.ID, SubmitAltarTaskPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(AltarActionPayload.ID, AltarActionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(AltarScenePayload.ID, AltarScenePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SolarPointsPayload.ID, SolarPointsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TitaniumArcPayload.ID, TitaniumArcPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RootBindingChainsPayload.ID, RootBindingChainsPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(BronzeAxeDoubleJumpPayload.ID, BronzeAxeDoubleJumpPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(MinecartControlPayload.ID, MinecartControlPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MinecartChainsPayload.ID, MinecartChainsPayload.CODEC);
    }
}
