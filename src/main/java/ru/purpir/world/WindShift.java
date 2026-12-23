package ru.purpir.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;

/** One server-chosen turn followed by a period of steady prevailing wind. Times are world ticks. */
record WindShift(float from, float degrees, long start, int duration, long next, boolean thunder) {
    static final Codec<WindShift> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.FLOAT.fieldOf("from").forGetter(WindShift::from),
        Codec.floatRange(-180, 180).fieldOf("degrees").forGetter(WindShift::degrees),
        Codec.LONG.fieldOf("start").forGetter(WindShift::start),
        Codec.intRange(1, 1800).fieldOf("duration").forGetter(WindShift::duration),
        Codec.LONG.fieldOf("next").forGetter(WindShift::next),
        Codec.BOOL.fieldOf("thunder").forGetter(WindShift::thunder)
    ).apply(instance, WindShift::new));

    static WindShift initial(Random random, long now, boolean thunder) {
        return new WindShift(random.nextFloat() * 360 - 180, 0, now, 1, now + hold(random, thunder), thunder);
    }

    WindShift update(Random random, long now, boolean thundering) {
        if (thunder && !thundering) {
            // Let the last gust finish instead of snapping back when the storm ends.
            return new WindShift(from, degrees, start, duration, Math.max(now, start + duration) + hold(random, false), false);
        }
        if (now < next && thunder == thundering) return this;

        boolean sharp = random.nextFloat() < (thundering ? 0.75f : 0.2f);
        int angle = sharp ? random.nextBetween(thundering ? 90 : 60, 180) : random.nextBetween(25, 120);
        int ticks = sharp ? random.nextBetween(20, 100) : random.nextBetween(400, 1800);
        // Give clients the new turn before it starts. A thunderfront may interrupt a slow turn.
        long begin = now + 10;
        return new WindShift(prevailing(now), random.nextBoolean() ? angle : -angle, begin, ticks,
            begin + ticks + hold(random, thundering), thundering);
    }

    private static int hold(Random random, boolean thunder) {
        return thunder ? random.nextBetween(45, 120) * 20 : random.nextBetween(5 * 60, 30 * 60) * 20;
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    private float prevailing(long time) {
        float progress = MathHelper.clamp((float)(time - start) / duration, 0, 1);
        return MathHelper.wrapDegrees(from + degrees * smooth(progress));
    }

    float yaw(long time) {
        return MathHelper.wrapDegrees(prevailing(time) + 9 * sway(time, 720) + 4 * sway(time, 140));
    }

    // Interpolate between irregular offsets without consuming RNG for each entity or particle.
    private static float sway(long time, int interval) {
        int index = (int)(time / interval);
        float start = MathHelper.idealHash(index ^ interval) * 0x1.0p-31f;
        float end = MathHelper.idealHash((index + 1) ^ interval) * 0x1.0p-31f;
        return MathHelper.lerp(smooth((time % interval) / (float)interval), start, end);
    }
}
