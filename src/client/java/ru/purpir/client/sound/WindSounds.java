package ru.purpir.client.sound;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.biome.Biome;
import ru.purpir.Caveborn;
import ru.purpir.world.Wind;

/** Listener-relative weather. Only the background roar loops, gusts have their own natural tails. */
public final class WindSounds {
    private static final SoundEvent ROAR = SoundEvent.of(Identifier.of(Caveborn.MOD_ID, "sandstorm"));
    private static final SoundEvent WHISTLE = SoundEvent.of(Identifier.of(Caveborn.MOD_ID, "wind_whistle"));
    private static final int CHECK_INTERVAL = 10 * 20;
    private Track roar, sand, whistle;
    private int retry, sandDelay, whistleDelay = CHECK_INTERVAL;

    public void clear() {
        if (roar != null) roar.finish();
        if (sand != null) sand.finish();
        if (whistle != null) whistle.finish();
        roar = sand = whistle = null;
        retry = sandDelay = 0;
        whistleDelay = CHECK_INTERVAL;
    }

    public void tick(MinecraftClient client, BlockPos pos, int height, Wind wind, float local) {
        ClientWorld world = client.world;
        if (client.options.getSoundVolume(SoundCategory.WEATHER) == 0) {
            clear();
            return;
        }
        SoundManager sounds = client.getSoundManager();
        // Sample weather on the roof. Fade below the surface so underground tunnels stay quiet.
        BlockPos surface = height < 0 ? pos.up(-height) : pos;
        float proximity = MathHelper.clamp((height + 18) / 10f, 0, 1)
            * MathHelper.clamp((24 - height) / 14f, 0, 1);
        float outside = proximity > 0 && Wind.desert(world, surface) ? wind.storm() * proximity : 0;
        float force = MathHelper.clamp((float)wind.strength() / 2.15f, 0, 1.6f);
        float volume = (0.13f * outside + 0.45f * local) * force;
        float pitch = 0.54f + 0.24f * local + 0.08f * force;
        if (roar != null && !sounds.isPlaying(roar)) roar = null;
        if (roar != null) {
            roar.adjust(volume, pitch);
        } else if (volume > 0.005f && --retry <= 0) {
            roar = new Track(ROAR, true, 0.005f, pitch);
            roar.adjust(volume, pitch);
            sounds.play(roar);
            retry = 20;
        }

        if (sand != null && !sounds.isPlaying(sand)) sand = null;
        if (sand != null) sand.adjust(0.85f * local, 0.82f);
        if (local > 0.05f && --sandDelay <= 0) {
            if (sand == null) {
                sand = new Track(SoundEvents.BLOCK_SAND_IDLE, false, 0.85f * local, 0.82f);
                sounds.play(sand);
            }
            sandDelay = 80 + world.random.nextInt(50);
        }

        if (whistle != null && !sounds.isPlaying(whistle)) whistle = null;
        boolean covered = height < 0 && proximity > 0 && outside == 0
            && world.getBiome(surface).value().getPrecipitation(surface, world.getSeaLevel()) == Biome.Precipitation.RAIN;
        if (whistle != null) {
            whistle.adjust(covered ? 0.65f * proximity * wind.storm() : 0, whistle.getPitch());
        }
        if (!covered) {
            whistleDelay = Math.max(CHECK_INTERVAL, whistleDelay - 1);
        } else if (--whistleDelay <= 0) {
            whistleDelay = CHECK_INTERVAL;
            if (whistle == null && enclosed(world, pos) && world.random.nextInt(5) == 0) {
                whistle = new Track(WHISTLE, false, 0.65f * proximity * wind.storm(),
                    1.58f + world.random.nextFloat() * 0.3f);
                sounds.play(whistle);
                whistleDelay = 30 * 20;
            }
        }
    }

    // Exclude lone awnings and tree canopies. A doorway or an open window is fine.
    static boolean enclosed(ClientWorld world, BlockPos pos) {
        int walls = 0;
        BlockPos.Mutable probe = pos.mutableCopy();
        for (Direction side : Direction.Type.HORIZONTAL) {
            probe.set(pos);
            for (int i = 0; i < 10; i++) {
                probe.move(side);
                if (!world.isChunkLoaded(probe)) break;
                var state = world.getBlockState(probe);
                if (state.isIn(BlockTags.LEAVES) || state.getCollisionShape(world, probe).isEmpty()) continue;
                if (++walls == 2) return true;
                break;
            }
        }
        return false;
    }

    private static final class Track extends MovingSoundInstance {
        private float targetVolume, targetPitch;

        Track(SoundEvent event, boolean loop, float gain, float tone) {
            super(event, SoundCategory.WEATHER, SoundInstance.createRandom());
            relative = true;
            attenuationType = AttenuationType.NONE;
            repeat = loop;
            volume = targetVolume = gain;
            pitch = targetPitch = tone;
        }

        void adjust(float gain, float tone) {
            targetVolume = gain;
            targetPitch = tone;
        }

        @Override public void tick() {
            volume = MathHelper.lerp(0.18f, volume, targetVolume);
            pitch = MathHelper.lerp(0.12f, pitch, targetPitch);
            if (targetVolume == 0 && volume < 0.002f) setDone();
        }

        void finish() {
            setDone();
        }
    }
}
