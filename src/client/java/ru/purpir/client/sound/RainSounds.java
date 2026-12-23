package ru.purpir.client.sound;

import net.minecraft.client.render.Camera;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.Heightmap;

/** One shelter check per weather tick, shared by new and already playing rain sounds. */
public final class RainSounds {
    private float indoors;

    public void tick(ClientWorld world, Camera camera) {
        if (world.getRainGradient(1) <= 0 || !camera.isReady()) return;
        BlockPos eye = BlockPos.ofFloored(camera.getFocusedEntity().getEyePos());
        boolean inside = world.isChunkLoaded(eye)
            && world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, eye) > eye.getY()
            && WindSounds.enclosed(world, eye);
        indoors = MathHelper.stepTowards(indoors, inside ? 1 : 0, 1 / 12f);
    }

    public final class Drop extends MovingSoundInstance {
        private final float baseVolume, basePitch;

        public Drop(BlockPos pos, SoundEvent event, float volume, float pitch) {
            super(event, SoundCategory.WEATHER, SoundInstance.createRandom());
            x = pos.getX() + 0.5;
            y = pos.getY() + 0.5;
            z = pos.getZ() + 0.5;
            baseVolume = volume;
            basePitch = pitch;
            tick();
        }

        @Override public void tick() {
            volume = baseVolume * (1 - 0.65f * indoors);
            // Rain landing overhead already plays at Minecraft's minimum pitch.
            pitch = Math.max(0.5f, basePitch * (1 - 0.2f * indoors));
        }
    }
}
