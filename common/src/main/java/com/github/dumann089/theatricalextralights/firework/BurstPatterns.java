package com.github.dumann089.theatricalextralights.firework;

import com.github.dumann089.theatricalextralights.blockentities.FireworkLauncherBlockEntity;
import com.github.dumann089.theatricalextralights.client.firework.FireworkSmokeEffects;
import com.github.dumann089.theatricalextralights.entities.FireworkRocketEntity;
import com.github.dumann089.theatricalextralights.entities.MineRocketEntity;
import com.github.dumann089.theatricalextralights.sounds.ModSounds;
import dev.imabad.theatrical.blocks.light.BaseLightBlock;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Concrete burst patterns. Each one is a fundamentally different algorithm — not
 * shared spawn helper with parameter tweaks. Each populates the rocket's spark list
 * with its own characteristic geometry. Speeds and lifetimes tuned for big visible
 * explosions (50-100 block diameter typical).
 */
public final class BurstPatterns {
    private BurstPatterns() {
    }

    private static final int FLIGHT_LIFETIME = 160;


    private static int paletteAt(int[] palette, int index) {
        return palette[Math.floorMod(index, palette.length)];
    }

    private static void emitFlightTrail(FireworkRocketEntity rocket, RandomSource random, int color, float scale, int lifetime, boolean trail) {
        Vec3 motion = rocket.getDeltaMovement().scale(-0.05);
        double jitter = 0.06;
        double jx = (random.nextDouble() - 0.5) * jitter;
        double jy = (random.nextDouble() - 0.5) * jitter * 0.4;
        double jz = (random.nextDouble() - 0.5) * jitter;
        rocket.addSpark(new Spark(
                rocket.getX() + jx,
                rocket.getY() + jy,
                rocket.getZ() + jz,
                motion.x + jx * 0.4,
                motion.y + jy * 0.4,
                motion.z + jz * 0.4,
                color, scale, lifetime, 0.0f, 0.95f, trail, false));
    }

    /**
     * Perles de chase pyro — restent quasi fixes dans le monde pendant que la tête avance.
     */
    private static void emitChaseBead(FireworkRocketEntity rocket, RandomSource random, int color,
                                      float scale, int lifetime, double lagBlocks) {
        Vec3 motion = rocket.getDeltaMovement();
        Vec3 back = motion.lengthSqr() > 1.0E-6 ? motion.normalize() : new Vec3(0.0, -1.0, 0.0);
        double jitter = 0.04;
        double lag = lagBlocks + random.nextDouble() * 0.35;
        double px = rocket.getX() - back.x * lag + (random.nextDouble() - 0.5) * jitter;
        double py = rocket.getY() - back.y * lag + (random.nextDouble() - 0.5) * jitter * 0.45;
        double pz = rocket.getZ() - back.z * lag + (random.nextDouble() - 0.5) * jitter;
        rocket.addSpark(new Spark(
                px, py, pz,
                -back.x * 0.006, -back.y * 0.004, -back.z * 0.006,
                color, scale, lifetime, 0.0012f, 0.993f, true, false));
    }

    /** Thick colored smoke puff left in the flight trail — turbulence + slow fall. */
    private static void emitDaytimeTrailPuff(FireworkRocketEntity rocket, RandomSource random, int color) {
        Vec3 motion = rocket.getDeltaMovement();
        double turb = 0.10;
        for (int i = 0; i < 2; i++) {
            double jx = (random.nextDouble() - 0.5) * turb;
            double jy = (random.nextDouble() - 0.5) * turb * 0.4;
            double jz = (random.nextDouble() - 0.5) * turb;
            rocket.addSpark(new Spark(
                    rocket.getX() + jx,
                    rocket.getY() + jy,
                    rocket.getZ() + jz,
                    motion.x * -0.04 + jx * 0.2 + (random.nextDouble() - 0.5) * 0.025,
                    motion.y * -0.02 + jy * 0.15 + (random.nextDouble() - 0.5) * 0.015,
                    motion.z * -0.04 + jz * 0.2 + (random.nextDouble() - 0.5) * 0.025,
                    color,
                    0.38f + random.nextFloat() * 0.22f,
                    32 + random.nextInt(18),
                    0.008f,
                    0.990f,
                    false,
                    false
            ));
        }
    }

    /** Cone/stream of colored powder — fan or directed burst. */
    private static void emitDaytimePowderStream(
            FireworkRocketEntity rocket,
            RandomSource random,
            double x, double y, double z,
            double vx, double vy, double vz,
            int color,
            int count
    ) {
        for (int i = 0; i < count; i++) {
            double spread = 0.04;
            rocket.addSpark(new Spark(
                    x + (random.nextDouble() - 0.5) * spread,
                    y + (random.nextDouble() - 0.5) * spread * 0.35,
                    z + (random.nextDouble() - 0.5) * spread,
                    vx + (random.nextDouble() - 0.5) * 0.025,
                    vy + (random.nextDouble() - 0.5) * 0.018,
                    vz + (random.nextDouble() - 0.5) * 0.025,
                    color,
                    0.42f + random.nextFloat() * 0.28f,
                    100 + random.nextInt(80),
                    0.010f,
                    0.986f,
                    false,
                    false
            ));
        }
    }

    /** Tiny color pop at apex — subtle, not a full Holi cloud. */
    private static void emitDaytimeColorBurst(FireworkRocketEntity rocket, RandomSource random) {
        int[] palette = rocket.getColors();
        double cx = rocket.getX();
        double cy = rocket.getY();
        double cz = rocket.getZ();
        int count = 6 + random.nextInt(6);
        for (int i = 0; i < count; i++) {
            double theta = random.nextDouble() * Math.PI * 2.0;
            double cosPhi = random.nextDouble() * 0.55 + 0.2;
            double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
            double speed = 0.04 + random.nextDouble() * 0.10;
            double vx = sinPhi * Math.cos(theta) * speed;
            double vy = cosPhi * speed * 0.45 + 0.01;
            double vz = sinPhi * Math.sin(theta) * speed;
            int color = paletteAt(palette, i);
            rocket.addSpark(new Spark(
                    cx + (random.nextDouble() - 0.5) * 0.08,
                    cy + (random.nextDouble() - 0.5) * 0.08,
                    cz + (random.nextDouble() - 0.5) * 0.08,
                    vx,
                    vy,
                    vz,
                    color,
                    0.06f + random.nextFloat() * 0.05f,
                    22 + random.nextInt(16),
                    0.009f,
                    0.990f,
                    false,
                    false
            ));
        }
        FireworkSmokeEffects.spawnDaytimeBurstParticles(rocket, random, palette, cx, cy, cz, 3);
    }

    private static double launchYaw(FireworkRocketEntity rocket) {
        Vec3 motion = rocket.getDeltaMovement();
        if (motion.horizontalDistanceSqr() > 1.0E-4) {
            return Math.atan2(-motion.x, motion.z);
        }
        if (rocket.level() != null) {
            BlockState state = rocket.level().getBlockState(rocket.getLauncherPos());
            if (state.hasProperty(BaseLightBlock.FACING)) {
                Direction launchFacing = state.getValue(BaseLightBlock.FACING).getClockWise();
                return Math.toRadians(launchFacing.toYRot());
            }
        }
        return 0.0;
    }

    private static void emitOrientedPowderFan(FireworkRocketEntity rocket, RandomSource random) {
        int[] palette = rocket.getColors();
        double baseYaw = launchYaw(rocket);
        double cx = rocket.getX();
        double cy = rocket.getY();
        double cz = rocket.getZ();
        int streams = 44;
        float spread = 155.0f;
        for (int stream = 0; stream < streams; stream++) {
            float yawOffset = (-spread * 0.5f) + (spread * stream / Math.max(1, streams - 1));
            double yaw = baseYaw + Math.toRadians(yawOffset);
            double pitch = Math.toRadians(30.0 + random.nextDouble() * 50.0);
            double speed = 0.55 + random.nextDouble() * 0.55;
            double horizontal = Math.cos(pitch) * speed;
            double vx = -Math.sin(yaw) * horizontal;
            double vy = Math.sin(pitch) * speed;
            double vz = Math.cos(yaw) * horizontal;
            int color = paletteAt(palette, stream);
            emitDaytimePowderStream(rocket, random, cx, cy, cz, vx, vy, vz, color, 3);
        }
        FireworkSmokeEffects.spawnDaytimeFanParticles(rocket, random, palette, cx, cy, cz, baseYaw, spread);
    }

    /**
     * Uniform expanding sphere. Brief, clean, no gravity bias. The benchmark "boule"
     * burst — sparks shoot outward in all directions and fade in place.
     */
    public static class Peony extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 64; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 260;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double cosPhi = 2.0 * random.nextDouble() - 1.0;
                double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                double speed = 1.6 + random.nextDouble() * 0.55;
                double vx = sinPhi * Math.cos(theta) * speed;
                double vy = cosPhi * speed;
                double vz = sinPhi * Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.45f, 60, 0.0025f, 0.992f, false, false));
            }
            spawnEmbers(rocket, random, 110);
        }
    }

    /**
     * Sphere with immediate heavy droop. Sparks emit radially then fall hard, drawing
     * long downward streaks like willow branches.
     */
    public static class Willow extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public boolean hasCrackleSound() { return true; }
        @Override public int getBurstDuration() { return 110; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.40f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 280;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double phi = Math.acos(2.0 * random.nextDouble() - 1.0);
                double speed = 0.85 + random.nextDouble() * 0.30;
                double vx = Math.sin(phi) * Math.cos(theta) * speed;
                double vy = Math.cos(phi) * speed + 0.10;
                double vz = Math.sin(phi) * Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.40f, 105, 0.015f, 0.992f, true, false));
            }
            spawnEmbers(rocket, random, 150);
        }
    }

    /**
     * Chaotic flickering scatter. Very wide speed range, short lifetime, every spark
     * strobes between bright and dim.
     */
    public static class Strobe extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public boolean hasCrackleSound() { return true; }
        @Override public int getBurstDuration() { return 40; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 260;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double cosPhi = 2.0 * random.nextDouble() - 1.0;
                double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                double speed = 0.90 + random.nextDouble() * 1.95;
                double vx = sinPhi * Math.cos(theta) * speed;
                double vy = cosPhi * speed;
                double vz = sinPhi * Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.45f, 32 + random.nextInt(10), 0.001f, 0.992f, false, true));
            }
            spawnEmbers(rocket, random, 110);
        }
    }

    /**
     * Silent ascent (no trail), then a fixed aerial strobe for four seconds at apex.
     */
    public static class AerialStrobe extends BurstPattern {
        private static final int BURST_DURATION = 80;

        @Override public boolean isBurst() { return true; }
        @Override public boolean isAerialStrobe() { return true; }
        @Override public boolean hasInvisibleFlight() { return true; }
        @Override public int getBurstDuration() { return BURST_DURATION; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }
        @Override public int getFlightLuminance() { return 0; }
        @Override public float getFlightLightSpread() { return 0.0f; }
        @Override public float getFlightHaloInnerSize() { return 0.0f; }
        @Override public float getFlightHaloOuterSize() { return 0.0f; }

        @Override
        public int getBurstLuminance(int tickIndex) {
            if (tickIndex >= BURST_DURATION) {
                return 0;
            }
            return tickIndex % 4 < 2 ? 15 : 0;
        }

        @Override
        public float getBurstLightSpread(int tickIndex) {
            if (tickIndex >= BURST_DURATION) {
                return 0.0f;
            }
            return tickIndex % 4 < 2 ? 60.0f : 4.0f;
        }

        @Override
        public float getBurstHaloInnerSize(int tickIndex) {
            if (tickIndex >= BURST_DURATION) {
                return 0.0f;
            }
            return tickIndex % 4 < 2 ? 14.0f : 4.0f;
        }

        @Override
        public float getBurstHaloOuterSize(int tickIndex) {
            if (tickIndex >= BURST_DURATION) {
                return 0.0f;
            }
            return tickIndex % 4 < 2 ? 22.0f : 6.0f;
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            spawnAerialStrobeSparks(rocket, random, BURST_DURATION);
        }

        @Override
        public void onBurstTick(FireworkRocketEntity rocket, RandomSource random, int tickIndex) {
            if (tickIndex > 0 && tickIndex % 6 == 0) {
                spawnAerialStrobeSparks(rocket, random, BURST_DURATION - tickIndex);
            }
        }

        private static void spawnAerialStrobeSparks(FireworkRocketEntity rocket, RandomSource random, int remainingTicks) {
            if (remainingTicks <= 0) {
                return;
            }
            int color = rocket.getLaunchColor();
            int count = 4 + random.nextInt(3);
            double radius = 0.35;
            for (int i = 0; i < count; i++) {
                double jx = (random.nextDouble() - 0.5) * radius;
                double jy = (random.nextDouble() - 0.5) * radius * 0.5;
                double jz = (random.nextDouble() - 0.5) * radius;
                rocket.addSpark(new Spark(
                        rocket.getX() + jx,
                        rocket.getY() + jy,
                        rocket.getZ() + jz,
                        0.0,
                        0.0,
                        0.0,
                        color,
                        0.55f + random.nextFloat() * 0.25f,
                        Math.min(remainingTicks, 10 + random.nextInt(8)),
                        0.0f,
                        1.0f,
                        false,
                        true
                ));
            }
        }
    }

    /**
     * Three concentric color shells expanding at different speeds. Each shell is a
     * full uniform sphere in its own color from the preset palette, so three rings
     * are visible separating outward.
     */
    public static class Multicolor extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 70; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int[] palette = rocket.getColors();
            double[] shellSpeeds = {0.85, 1.45, 2.05};
            int[] shellCounts = {100, 115, 130};
            for (int shell = 0; shell < shellSpeeds.length; shell++) {
                int color = paletteAt(palette, shell);
                double baseSpeed = shellSpeeds[shell];
                int count = shellCounts[shell];
                for (int i = 0; i < count; i++) {
                    double theta = random.nextDouble() * Math.PI * 2.0;
                    double cosPhi = 2.0 * random.nextDouble() - 1.0;
                    double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                    double speed = baseSpeed + random.nextDouble() * 0.10;
                    double vx = sinPhi * Math.cos(theta) * speed;
                    double vy = cosPhi * speed;
                    double vz = sinPhi * Math.sin(theta) * speed;
                    rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                            vx, vy, vz, color, 0.42f, 64, 0.005f, 0.992f, false, false));
                }
            }
            spawnEmbers(rocket, random, 130);
        }
    }

    /**
     * Sphere of sparks each leaving a long visible streak (long lifetime, smooth alpha
     * curve from trail flag). Looks like a flower made of streaks rather than dots.
     */
    public static class Chrysanthemum extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public boolean hasCrackleSound() { return true; }
        @Override public int getBurstDuration() { return 90; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int[] palette = rocket.getColors();
            int count = 280;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double cosPhi = 2.0 * random.nextDouble() - 1.0;
                double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                double speed = 1.50 + random.nextDouble() * 0.55;
                double vx = sinPhi * Math.cos(theta) * speed;
                double vy = cosPhi * speed + 0.08;
                double vz = sinPhi * Math.sin(theta) * speed;
                int color = paletteAt(palette, i);
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.45f, 85, 0.009f, 0.992f, true, false));
            }
            spawnEmbers(rocket, random, 170);
        }
    }

    /**
     * Two-phase silhouette: a thin vertical trunk shoots up at burst start, then over
     * the next several ticks the apex blooms with falling fronds. The result is a
     * recognisable palm-tree shape.
     */
    public static class Palm extends BurstPattern {
        private static final double APEX_Y_OFFSET = 14.0;

        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 110; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }
        @Override public float getLaunchSpeedMultiplier() { return 0.90f; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.46f, 12, true);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int trunkCount = 50;
            for (int i = 0; i < trunkCount; i++) {
                double sx = (random.nextDouble() - 0.5) * 0.06;
                double sz = (random.nextDouble() - 0.5) * 0.06;
                double sy = 1.30 + random.nextDouble() * 0.55;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        sx, sy, sz, color, 0.50f, 55, 0.012f, 0.993f, true, false));
            }
            spawnEmbers(rocket, random, 60);
        }

        @Override
        public void onBurstTick(FireworkRocketEntity rocket, RandomSource random, int tickIndex) {
            if (tickIndex == 14 || tickIndex == 22 || tickIndex == 30 || tickIndex == 38) {
                int color = rocket.getLaunchColor();
                int frondCount = 50;
                double apexX = rocket.getX();
                double apexY = rocket.getY() + APEX_Y_OFFSET;
                double apexZ = rocket.getZ();
                for (int i = 0; i < frondCount; i++) {
                    double theta = random.nextDouble() * Math.PI * 2.0;
                    double horiz = 0.55 + random.nextDouble() * 0.30;
                    double drop = -0.65 - random.nextDouble() * 0.30;
                    Vec3 dir = new Vec3(Math.cos(theta) * horiz, drop, Math.sin(theta) * horiz);
                    Vec3 motion = dir.normalize().scale(1.55 + random.nextDouble() * 0.45);
                    rocket.addSpark(new Spark(apexX, apexY, apexZ,
                            motion.x, motion.y, motion.z, color, 0.45f, 80, 0.015f, 0.992f, true, false));
                }
            }
        }
    }

    /**
     * Tight downward cone — sparks only travel below the burst point in near-parallel
     * lines. Long lifetime, heavy falloff. Looks like a long horse tail of falling
     * silver streaks.
     */
    public static class Horsetail extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 130; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.44f, 11, true);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 260;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double horiz = 0.18 + random.nextDouble() * 0.25;
                double down = -(0.85 + random.nextDouble() * 0.40);
                Vec3 dir = new Vec3(Math.cos(theta) * horiz, down, Math.sin(theta) * horiz);
                Vec3 motion = dir.normalize().scale(1.30 + random.nextDouble() * 0.40);
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        motion.x, motion.y, motion.z, color, 0.42f, 110, 0.010f, 0.996f, true, false));
            }
            spawnEmbers(rocket, random, 100);
        }
    }

    /**
     * Flat horizontal ring expansion — every spark travels on a plane perpendicular
     * to the vertical axis. Tight Y range so the ring stays clean and visible.
     */
    public static class Ring extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 50; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 220;
            double speed = 1.85;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double yJitter = (random.nextDouble() - 0.5) * 0.05;
                double vx = Math.cos(theta) * speed;
                double vy = yJitter;
                double vz = Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.45f, 48, 0.005f, 0.993f, false, false));
            }
            spawnEmbers(rocket, random, 70);
        }
    }

    /**
     * Bell-shape comet that flies high, lingers, then explodes into a dense gold
     * sphere. Combines pure comet flight (long bright trail) with a final burst.
     */
    public static class BellComet extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public boolean hasCrackleSound() { return true; }
        @Override public int getBurstDuration() { return 95; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }
        @Override public double getGravity() { return 0.018; }
        @Override public double getDrag() { return 0.99; }
        @Override public float getLaunchSpeedMultiplier() { return 1.05f; }
        @Override public float getFlightLightSpread() { return 38.0f; }
        @Override public float getFlightHaloInnerSize() { return 2.5f; }
        @Override public float getFlightHaloOuterSize() { return 4.2f; }
        @Override public boolean spawnsFlightSmoke() { return true; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            for (int i = 0; i < 2; i++) {
                emitFlightTrail(rocket, random, color, 0.55f, 14, true);
            }
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 320;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double cosPhi = 2.0 * random.nextDouble() - 1.0;
                double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                double speed = 1.20 + random.nextDouble() * 1.20;
                double vx = sinPhi * Math.cos(theta) * speed;
                double vy = cosPhi * speed + 0.10;
                double vz = sinPhi * Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.55f, 90, 0.011f, 0.992f, true, false));
            }
            spawnEmbers(rocket, random, 140);
        }
    }

    /**
     * Spirals upward — emits trail sparks in a rotating circle around the rocket so
     * the flight trail forms a corkscrew/helix. Standard sphere burst at apex.
     */
    public static class Spinner extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 60; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            double baseAngle = rocket.tickCount * 0.55;
            double radius = 0.55;
            for (int i = 0; i < 3; i++) {
                double a = baseAngle + i * (Math.PI * 2.0 / 3.0);
                double dx = Math.cos(a) * radius;
                double dz = Math.sin(a) * radius;
                rocket.addSpark(new Spark(rocket.getX() + dx, rocket.getY(), rocket.getZ() + dz,
                        dx * 0.18, -0.03, dz * 0.18, color, 0.36f, 18, 0.003f, 0.96f, true, false));
            }
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 220;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double cosPhi = 2.0 * random.nextDouble() - 1.0;
                double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                double speed = 1.4 + random.nextDouble() * 0.5;
                double vx = sinPhi * Math.cos(theta) * speed;
                double vy = cosPhi * speed;
                double vz = sinPhi * Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.42f, 50, 0.004f, 0.992f, false, false));
            }
            spawnEmbers(rocket, random, 90);
        }
    }

    /**
     * Crossette: each main spark explodes again into a small cross. The main burst
     * spawns ~30 sparks outward, then at tick 12 every still-living main spark
     * detonates into 6 perpendicular sub-sparks (±X, ±Y, ±Z) creating the classic
     * crisscross-pattern signature of a real crossette.
     */
    public static class Crossette extends BurstPattern {
        private static final float MAIN_SPARK_SCALE = 0.55f;

        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 70; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }


        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 30;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double cosPhi = 2.0 * random.nextDouble() - 1.0;
                double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                double speed = 0.95 + random.nextDouble() * 0.30;
                double vx = sinPhi * Math.cos(theta) * speed;
                double vy = cosPhi * speed;
                double vz = sinPhi * Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, MAIN_SPARK_SCALE, 60, 0.005f, 0.992f, true, false));
            }
            spawnEmbers(rocket, random, 50);
        }

        @Override
        public void onBurstTick(FireworkRocketEntity rocket, RandomSource random, int tickIndex) {
            if (tickIndex != 12) {
                return;
            }
            int color = rocket.getLaunchColor();
            double subSpeed = 0.55;
            double[][] dirs = {
                    { subSpeed, 0, 0}, {-subSpeed, 0, 0},
                    {0,  subSpeed, 0}, {0, -subSpeed, 0},
                    {0, 0,  subSpeed}, {0, 0, -subSpeed}
            };
            java.util.List<Spark> sparks = rocket.getSparks();
            int snapshotSize = sparks.size();
            for (int i = 0; i < snapshotSize; i++) {
                Spark main = sparks.get(i);
                if (main.scale < MAIN_SPARK_SCALE - 0.01f || main.isDead() || main.age > 13) {
                    continue;
                }
                for (double[] d : dirs) {
                    double jitter = 0.05;
                    double vx = d[0] + (random.nextDouble() - 0.5) * jitter;
                    double vy = d[1] + (random.nextDouble() - 0.5) * jitter;
                    double vz = d[2] + (random.nextDouble() - 0.5) * jitter;
                    rocket.addSpark(new Spark(main.x, main.y, main.z, vx, vy, vz,
                            color, 0.34f, 28, 0.004f, 0.992f, false, false));
                }
            }
        }
    }

    /**
     * Comet exclusivo para Mine.
     */
    public static class MineComet extends BurstPattern {
        @Override public boolean isBurst() { return false; }
        @Override public int getBurstDuration() { return 0; }
        @Override public int getCometFadeTicks() { return 14; }
        @Override public int getFlightLifetime() { return 80; }
        @Override public int getServerHoldTicks() {
            return 88 + getCometFadeTicks() + 16;
        }
        @Override public float getFlightLightSpread() { return 45.0f; }
        @Override public float getFlightHaloInnerSize() { return 0.35f; }
        @Override public float getFlightHaloOuterSize() { return 0.55f; }
        @Override public boolean spawnsFlightSmoke() { return true; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            emitFlightTrail(rocket, random, color, 0.13f, 12, true);
        }

        @Override
        public void onFadeTick(
                FireworkRocketEntity rocket,
                RandomSource random,
                int remainingTicks
        ) {
            int color = rocket.getLaunchColor();
            int fadeTicks = getCometFadeTicks();
            float fade = remainingTicks / (float) Math.max(1, fadeTicks);

            if (fade <= 0.0f || random.nextFloat() > fade * 0.85f) {
                return;
            }

            Vec3 motion = rocket.getDeltaMovement().scale(-0.05);
            double scatter = 0.06;

            double vx = motion.x + (random.nextDouble() - 0.5) * scatter;
            double vy = motion.y + (random.nextDouble() - 0.5) * scatter * 0.5;
            double vz = motion.z + (random.nextDouble() - 0.5) * scatter;

            rocket.addSpark(new Spark(
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ(),
                    vx,
                    vy,
                    vz,
                    color,
                    0.30f + random.nextFloat() * 0.12f,
                    6,
                    0.065f,
                    0.97f,
                    true,
                    false
            ));
        }
    }

    /**
     * Mine: a ground-level directional fountain. The launcher fires no rocket —
     * instead the burst happens immediately at the launcher position, throwing
     * many sparks into a narrow cone oriented by CH2.
     *
     * CH2 = inclination/direction
     * CH3 = height
     */
    public static class Mine extends BurstPattern {
        private static final int COMET_COUNT = 25;
        private static final double MIN_CONE_ANGLE = 1.0;
        private static final double MAX_CONE_ANGLE = 9.0;
        private static final double MIN_HEIGHT_FACTOR = 0.72;
        private static final double MAX_HEIGHT_FACTOR = 0.90;
        private static int NEXT_MINE_ROCKET_ID = -1000000;

        @Override public boolean isBurst() { return true; }
        @Override public boolean hasCrackleSound() { return true; }
        @Override public int getBurstDuration() { return 1; }
        @Override public int getFlightLifetime() { return 1; }
        @Override public float getLaunchSpeedMultiplier() { return 0.0f; }
        @Override public boolean isTriggerShot() { return true; }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            if (!(rocket.level() instanceof ClientLevel clientLevel)) {
                return;
            }

            int[] palette = rocket.getColors();

            float pitchDegrees = 90.0f;
            float heightMultiplier = 1.0f;
            Direction facing = Direction.NORTH;

            if (rocket.level().getBlockEntity(rocket.getLauncherPos())
                    instanceof FireworkLauncherBlockEntity launcher) {

                pitchDegrees = launcher.getPitchDegrees();

                float power = launcher.getLaunchPowerMultiplier();
                float normalizedHeight = Mth.clamp(
                        (power - 0.7f) / 1.9f,
                        0.0f,
                        1.0f
                );

                heightMultiplier = Mth.lerp(
                        normalizedHeight,
                        0.70f,
                        3.50f
                );

                if (rocket.level().getBlockState(rocket.getLauncherPos())
                        .hasProperty(BaseLightBlock.FACING)) {

                    facing = rocket.level()
                            .getBlockState(rocket.getLauncherPos())
                            .getValue(BaseLightBlock.FACING)
                            .getClockWise();
                }
            }

            double pitch = pitchDegrees * Mth.DEG_TO_RAD;
            double yaw = facing.toYRot() * Mth.DEG_TO_RAD;

            Vec3 axis = new Vec3(
                    -Math.sin(yaw) * Math.cos(pitch),
                    Math.sin(pitch),
                    Math.cos(yaw) * Math.cos(pitch)
            ).normalize();

            Vec3 referenceUp = Math.abs(axis.y) < 0.99
                    ? new Vec3(0.0, 1.0, 0.0)
                    : new Vec3(1.0, 0.0, 0.0);

            Vec3 right = axis.cross(referenceUp).normalize();
            Vec3 up = right.cross(axis).normalize();

            double azimuthOffset = random.nextDouble() * Math.PI * 2.0;

            for (int i = 0; i < COMET_COUNT; i++) {
                double azimuth = azimuthOffset + Math.PI * 2.0 * i / COMET_COUNT;

                double coneAngle = (
                        MIN_CONE_ANGLE
                                + random.nextDouble() * (MAX_CONE_ANGLE - MIN_CONE_ANGLE)
                ) * Mth.DEG_TO_RAD;

                Vec3 radial = right.scale(Math.cos(azimuth))
                        .add(up.scale(Math.sin(azimuth)))
                        .normalize();

                Vec3 direction = axis.scale(Math.cos(coneAngle))
                        .add(radial.scale(Math.sin(coneAngle)))
                        .normalize();

                int heightGroup = i % 6;
                double groupT = heightGroup / 5.0;

                double heightFactor = Mth.lerp(
                        (float) groupT,
                        (float) MIN_HEIGHT_FACTOR,
                        (float) MAX_HEIGHT_FACTOR
                );

                heightFactor += (random.nextDouble() - 0.5) * 0.04;

                double speed =
                        heightMultiplier
                                * heightFactor;

                Vec3 velocity = direction.scale(speed);

                int color = paletteAt(palette, i);
                int red = (color >> 16) & 0xFF;
                int green = (color >> 8) & 0xFF;
                int blue = color & 0xFF;

                MineRocketEntity comet = new MineRocketEntity(
                        clientLevel,
                        rocket.getLauncherPos()
                );

                comet.setId(NEXT_MINE_ROCKET_ID--);
                comet.setPos(
                        rocket.getX(),
                        rocket.getY(),
                        rocket.getZ()
                );
                comet.setDeltaMovement(velocity);
                comet.setCustomColors(red, green, blue);

                clientLevel.putNonPlayerEntity(
                        comet.getId(),
                        comet
                );
            }
        }
    }

    // Silver Jet
    public static class SilverJet extends BurstPattern {
        private static final double HEIGHT = 9.5;

        private static final double START_SIZE = 0.05;
        private static final double MIDDLE_SIZE = 1.95;
        private static final double END_SIZE = 0.85;

        private static final double START_HEIGHT = 0.40;
        private static final double END_HEIGHT = 0.40;

        private static final double SPREAD = 1.0;

        @Override public boolean isBurst() { return true; }
        @Override public boolean hasCrackleSound() { return true; }
        @Override public int getBurstDuration() { return 85; }
        @Override public int getFlightLifetime() { return 1; }
        @Override public float getLaunchSpeedMultiplier() { return 0.0f; }
        @Override public float getFlightLightSpread() { return 75.0f; }
        @Override public boolean isTriggerShot() { return true; }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
        }

        @Override
        public void onBurstTick(
                FireworkRocketEntity rocket,
                RandomSource random,
                int tick
        ) {
            if (tick >= 10) {
                return;
            }

            spawnSilverJet(rocket, random, 135, tick);
        }

        private void spawnSilverJet(
                FireworkRocketEntity rocket,
                RandomSource random,
                int count,
                int tick
        ) {
            int[] palette = rocket.getColors();

            float pitchDegrees = 180.0f;
            float heightMultiplier = 1.0f;
            Direction facing = Direction.NORTH;

            if (rocket.level().getBlockEntity(rocket.getLauncherPos())
                    instanceof FireworkLauncherBlockEntity launcher) {

                // CH2 = inclinación
                pitchDegrees = launcher.getPitchDegrees();

                // CH3 = altura
                float power = launcher.getLaunchPowerMultiplier();
                float normalizedHeight = Mth.clamp(
                        (power - 0.7f) / 1.9f,
                        0.0f,
                        1.0f
                );

                heightMultiplier = Mth.lerp(
                        normalizedHeight,
                        0.70f,
                        1.80f
                );

                if (rocket.level().getBlockState(rocket.getLauncherPos())
                        .hasProperty(BaseLightBlock.FACING)) {
                    facing = rocket.level()
                            .getBlockState(rocket.getLauncherPos())
                            .getValue(BaseLightBlock.FACING)
                            .getClockWise();
                }
            }

            double pitch = pitchDegrees * Mth.DEG_TO_RAD;
            double yaw = facing.toYRot() * Mth.DEG_TO_RAD;

            Vec3 axis = new Vec3(
                    -Math.sin(yaw) * Math.cos(pitch),
                    Math.sin(pitch),
                    Math.cos(yaw) * Math.cos(pitch)
            ).normalize();

            Vec3 referenceUp = Math.abs(axis.y) < 0.99
                    ? new Vec3(0.0, 1.0, 0.0)
                    : new Vec3(1.0, 0.0, 0.0);

            Vec3 right = axis.cross(referenceUp).normalize();
            Vec3 up = right.cross(axis).normalize();

            double baseX = rocket.getX();
            double baseY = rocket.getY();
            double baseZ = rocket.getZ();

            double actualHeight = HEIGHT * heightMultiplier;

            for (int i = 0; i < count; i++) {
                double h = random.nextDouble();
                double width;

                if (h < START_HEIGHT) {
                    double t = h / START_HEIGHT;
                    width = START_SIZE +
                            (MIDDLE_SIZE - START_SIZE) * t;
                } else if (h < 1.0 - END_HEIGHT) {
                    width = MIDDLE_SIZE;
                } else {
                    double t = (h - (1.0 - END_HEIGHT)) / END_HEIGHT;
                    width = MIDDLE_SIZE +
                            (END_SIZE - MIDDLE_SIZE) * t;
                }

                width *= 0.85 + random.nextDouble() * 0.30;

                double theta = random.nextDouble() * Math.PI * 2.0;
                double radius =
                        Math.pow(random.nextDouble(), 0.45)
                                * width
                                * SPREAD;

                radius += random.nextGaussian() * 0.04;

                Vec3 radial = right.scale(Math.cos(theta) * radius)
                        .add(up.scale(Math.sin(theta) * radius));

                Vec3 position = new Vec3(baseX, baseY, baseZ)
                        .add(axis.scale(h * actualHeight))
                        .add(radial);

                Vec3 velocity = axis.scale(
                        0.25 + random.nextDouble() * 0.35
                ).add(
                        radial.normalize().scale(0.025)
                ).add(
                        right.scale(random.nextGaussian() * 0.02)
                ).add(
                        up.scale(random.nextGaussian() * 0.02)
                );

                rocket.addSpark(new Spark(
                        position.x,
                        position.y,
                        position.z,
                        velocity.x,
                        velocity.y,
                        velocity.z,
                        paletteAt(palette, tick * count + i),
                        0.09f + random.nextFloat() * 0.08f,
                        15 + random.nextInt(12),
                        0.035f,
                        0.985f,
                        true,
                        false
                ));
            }
        }
    }

    /**
     * Airbursts-style effect: a brilliant spherical white flash followed by
     * one uniform spherical burst of silver or white stars.
     * No repeated launches, smoke trail or secondary fallout.
     */
    public static class Airbursts extends BurstPattern {
        private static final int FLASH_COUNT = 40;
        private static final int STAR_COUNT = 420;

        private static final int SMOKE_COUNT = 60;
        private static final float SMOKE_RADIUS_SCALE = 2.5f;

        private static final int STAR_BURST_TICK = 1;
        private static final int BURST_DURATION = 32;
        private static final int FLASH_DURATION = 3;

        private static final float RADIUS_SCALE = 0.65f;

        private static final double ORIGIN_SPREAD = 0.75;
        private static final double VELOCITY_SPREAD = 0.42;

        @Override
        public boolean isBurst() {
            return true;
        }

        @Override
        public boolean isTriggerShot() {
            return true;
        }

        @Override
        public boolean hasInvisibleFlight() {
            return true;
        }

        @Override
        public boolean hasCrackleSound() {
            return false;
        }

        @Override
        public int getBurstDuration() {
            return BURST_DURATION;
        }

        @Override
        public int getFlightLifetime() {
            return 1;
        }

        @Override
        public float getLaunchSpeedMultiplier() {
            return 0.0f;
        }

        @Override
        public int getFlightLuminance() {
            return 0;
        }

        @Override
        public float getFlightLightSpread() {
            return 0.0f;
        }

        @Override
        public float getFlightHaloInnerSize() {
            return 0.0f;
        }

        @Override
        public float getFlightHaloOuterSize() {
            return 0.0f;
        }

        private static float flashIntensity(int tick) {
            if (tick < 0 || tick >= FLASH_DURATION) {
                return 0.0f;
            }

            return switch (tick) {
                case 0 -> 1.0f;
                case 1 -> 0.48f;
                default -> 0.12f;
            };
        }

        @Override
        public int getBurstLuminance(int tick) {
            return Math.round(15.0f * flashIntensity(tick));
        }

        @Override
        public float getBurstLightSpread(int tick) {
            return 105.0f * flashIntensity(tick);
        }

        @Override
        public float getBurstHaloInnerSize(int tick) {
            return 5.5f * flashIntensity(tick);
        }

        @Override
        public float getBurstHaloOuterSize(int tick) {
            return 9.0f * flashIntensity(tick);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            spawnFlash(rocket, random);
            spawnSmokeSphere(rocket, random);
        }

        private static void spawnSmokeSphere(FireworkRocketEntity rocket, RandomSource random) {
            if (!(rocket.level() instanceof ClientLevel level)) {
                return;
            }

            double x = rocket.getX();
            double y = rocket.getY();
            double z = rocket.getZ();

            double windX = (random.nextDouble() - 0.5) * 0.002;
            double windZ = (random.nextDouble() - 0.5) * 0.002;

            for (int i = 0; i < SMOKE_COUNT; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double vertical = random.nextDouble() * 2.0 - 1.0;
                double horizontal = Math.sqrt(1.0 - vertical * vertical);

                double dx = horizontal * Math.cos(theta);
                double dy = vertical;
                double dz = horizontal * Math.sin(theta);

                // Large initial spherical distribution.
                double radius = Math.cbrt(random.nextDouble()) * SMOKE_RADIUS_SCALE;

                // Very slow outward movement.
                double speed = 0.010 + random.nextDouble() * 0.016;

                level.addParticle(
                        ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                        x + dx * radius,
                        y + dy * radius,
                        z + dz * radius,
                        dx * speed + windX,
                        dy * speed + 0.002,
                        dz * speed + windZ
                );
            }
        }

        @Override
        public void onBurstTick(
                FireworkRocketEntity rocket,
                RandomSource random,
                int tickIndex
        ) {
            if (tickIndex != STAR_BURST_TICK) {
                return;
            }

            spawnStars(rocket, random);
        }

        private void spawnFlash(
                FireworkRocketEntity rocket,
                RandomSource random
        ) {
            double cx = rocket.getX();
            double cy = rocket.getY();
            double cz = rocket.getZ();

            for (int i = 0; i < FLASH_COUNT; i++) {
                double ox = (random.nextDouble() - 0.5) * 0.20;
                double oy = (random.nextDouble() - 0.5) * 0.20;
                double oz = (random.nextDouble() - 0.5) * 0.20;

                double vx = (random.nextDouble() - 0.5) * 0.08;
                double vy = (random.nextDouble() - 0.5) * 0.08;
                double vz = (random.nextDouble() - 0.5) * 0.08;

                rocket.addSpark(new Spark(
                        cx + ox,
                        cy + oy,
                        cz + oz,
                        vx,
                        vy,
                        vz,
                        0xFFFFFF,
                        0.80f + random.nextFloat() * 0.30f,
                        3,
                        0.0f,
                        0.90f,
                        false,
                        false
                ));
            }
        }

        private void spawnStars(
                FireworkRocketEntity rocket,
                RandomSource random
        ) {
            int[] palette = rocket.getColors();

            double cx = rocket.getX();
            double cy = rocket.getY();
            double cz = rocket.getZ();

            for (int i = 0; i < STAR_COUNT; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double vertical = random.nextDouble() * 2.0 - 1.0;
                double horizontal = Math.sqrt(
                        Math.max(0.0, 1.0 - vertical * vertical)
                );

                double dx = Math.cos(theta) * horizontal;
                double dy = vertical;
                double dz = Math.sin(theta) * horizontal;

                double speed = (0.85 + random.nextDouble() * 0.75) * RADIUS_SCALE;

                double vx = (dx * speed + (random.nextDouble() - 0.5) * 0.42) * RADIUS_SCALE;
                double vy = (dy * speed + (random.nextDouble() - 0.5) * 0.42) * RADIUS_SCALE;
                double vz = (dz * speed + (random.nextDouble() - 0.5) * 0.42) * RADIUS_SCALE;

                double ox = (random.nextDouble() - 0.5) * ORIGIN_SPREAD * RADIUS_SCALE;
                double oy = (random.nextDouble() - 0.5) * ORIGIN_SPREAD * RADIUS_SCALE;
                double oz = (random.nextDouble() - 0.5) * ORIGIN_SPREAD * RADIUS_SCALE;

                int color = paletteAt(palette, random.nextInt(palette.length));

                float scale = 0.22f + random.nextFloat() * 0.15f;
                int lifetime = 10 + random.nextInt(7);
                float gravity = 0.075f + random.nextFloat() * 0.035f;
                float drag = 0.965f + random.nextFloat() * 0.018f;

                rocket.addSpark(new Spark(
                        cx + ox,
                        cy + oy,
                        cz + oz,
                        vx,
                        vy,
                        vz,
                        color,
                        scale,
                        lifetime,
                        gravity,
                        drag,
                        true,
                        false
                ));
            }
        }
    }



    // FLAME PROJECTOR
    public static class FlameProjector extends BurstPattern {
        private static final double FLAME_HEIGHT = 2.0;
        private static final double EMITTER_RADIUS = 0.08;
        private static final double TURBULENCE = 0.015;
        private static final double VERTICAL_SPEED = 0.6;
        private static final int MAX_PARTICLES = 40;
        private static final int DURATION = 85;
        private static final double FADE_IN = 0.15;
        private static final double FADE_OUT = 0.50;
        private static final float MIN_SIZE = 0.05f;
        private static final float MAX_SIZE = 0.35f;
        private static final double PARTICLE_CURVE = 1.5;

        @Override
        public boolean isBurst() {
            return true;
        }

        @Override
        public boolean hasCrackleSound() {
            return true;
        }

        @Override
        public int getFlightLifetime() {
            return 1;
        }

        @Override
        public float getLaunchSpeedMultiplier() {
            return 0.0f;
        }

        @Override
        public float getFlightLightSpread() {
            return 75.0f;
        }

        @Override
        public int getFlightLuminance() {
            return 9;
        }

        @Override
        public int getBurstDuration() {
            return DURATION;
        }

        @Override
        public float getBurstLightSpread(int tick) {
            double progress = tick / (double) DURATION;
            double fade;

            if (progress < FADE_IN) {
                fade = progress / FADE_IN;
            } else if (progress > FADE_OUT) {
                fade = 1.0 - ((progress - FADE_OUT) / (1.0 - FADE_OUT));
            } else {
                fade = 1.0;
            }

            fade = Mth.clamp(fade, 0.0, 1.0);
            return (float) (25.0 * fade);
        }

        @Override
        public int getBurstLuminance(int tick) {
            double progress = tick / (double) DURATION;
            double fade;

            if (progress < FADE_IN) {
                fade = progress / FADE_IN;
            } else if (progress > FADE_OUT) {
                fade = 1.0 - ((progress - FADE_OUT) / (1.0 - FADE_OUT));
            } else {
                fade = 1.0;
            }

            fade = Mth.clamp(fade, 0.0, 1.0);
            return Math.max(0, (int) Math.round(9 * fade));
        }

        @Override
        public boolean isTriggerShot() {
            return true;
        }

        @Override
        public void onBurstTick(
                FireworkRocketEntity rocket,
                RandomSource random,
                int tick
        ) {
            spawnFlameProjector(rocket, random, tick);
        }

        private void spawnFlameProjector(
                FireworkRocketEntity rocket,
                RandomSource random,
                int tick
        ) {
            int[] palette = rocket.getColors();

            BlockPos launcherPos = rocket.getLauncherPos();

            double baseX = launcherPos.getX() + 0.5;
            double baseY = launcherPos.getY() + 0.2;
            double baseZ = launcherPos.getZ() + 0.5;

            double progress = tick / (double) DURATION;
            double fade;

            if (progress < FADE_IN) {
                fade = progress / FADE_IN;
            } else if (progress > FADE_OUT) {
                fade = 1.0 - ((progress - FADE_OUT) / (1.0 - FADE_OUT));
            } else {
                fade = 1.0;
            }

            fade = Mth.clamp(fade, 0.0, 1.0);

            if (fade <= 0.01) {
                return;
            }

            int count = (int) (MAX_PARTICLES * Math.pow(fade, PARTICLE_CURVE));
            if (count <= 0) {
                return;
            }

            double flameHeight = FLAME_HEIGHT * (0.30 + 0.70 * fade);
            double emitterRadius = EMITTER_RADIUS * fade * fade;
            double turbulence = TURBULENCE * (0.35 + 0.65 * fade);
            double verticalSpeed = VERTICAL_SPEED * (0.40 + 0.60 * fade);

            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double r = Math.sqrt(random.nextDouble()) * emitterRadius;

                double x = baseX + Math.cos(theta) * r;
                double y = baseY + random.nextDouble() * 0.12;
                double z = baseZ + Math.sin(theta) * r;

                double vx = random.nextGaussian() * turbulence;
                double vy = verticalSpeed
                        + random.nextDouble() * (flameHeight * 0.025);
                double vz = random.nextGaussian() * turbulence;

                float size =
                        (MIN_SIZE + random.nextFloat() * (MAX_SIZE - MIN_SIZE))
                                * (0.35f + 0.65f * (float) fade);

                rocket.addSpark(new Spark(
                        x,
                        y,
                        z,
                        vx,
                        vy,
                        vz,
                        paletteAt(palette, tick * MAX_PARTICLES + i),
                        size,
                        11 + random.nextInt(5),
                        0.050f,
                        0.975f,
                        true,
                        false,
                        false,
                        baseY
                ));
            }
        }
    }

    // MORTAR HIT
    public static class MortarHit extends BurstPattern {
        @Override
        public boolean isBurst() {
            return true;
        }
        @Override
        public boolean isTriggerShot() {
            return true;
        }
        @Override
        public boolean hasCrackleSound() {
            return false;
        }
        @Override
        public int getBurstDuration() {
            return 6;
        }

        @Override
        public int getFlightLifetime() {
            return 1;
        }
        @Override public float
        getFlightLightSpread() { return 255.0f; }

        @Override
        public float getLaunchSpeedMultiplier() {
            return 0.0f;
        }

        @Override
        public int getBurstLuminance(int tick) {
            final int LIGHT_DURATION = 10;
            if (tick >= LIGHT_DURATION) {
                return 0;
            }
            double t = tick / (double) LIGHT_DURATION;
            double fade = Math.pow(1.0 - t, 4.0);
            return Math.max(0, (int) Math.round(18 * fade));
        }

        @Override
        public float getBurstLightSpread(int tick) {
            final int LIGHT_DURATION = 10;
            if (tick >= LIGHT_DURATION) {
                return 0.0f;
            }
            double t = tick / (double) LIGHT_DURATION;
            double fade = Math.pow(1.0 - t, 4.0);
            return (float) (420.0 * fade);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            rocket.level().playLocalSound(
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ(),
                    ModSounds.MORTAR_HIT.get(),
                    SoundSource.MASTER,
                    3.0F,
                    1.0F,
                    false
            );

            FireworkSmokeEffects.spawnMortarHit(rocket, random);
        }

        @Override
        public void onBurstTick(FireworkRocketEntity rocket, RandomSource random, int tick) {
            if (tick > 1) {
                return;
            }
            spawnFlash(rocket, random, tick == 0 ? 140 : 60);
        }

        private void spawnFlash(
                FireworkRocketEntity rocket,
                RandomSource random,
                int count
        ) {

            int[] palette = rocket.getColors();

            double x = rocket.getX();
            double y = rocket.getY() + 3.8;
            double z = rocket.getZ();

            for (int i = 0; i < count; i++) {

                double theta = random.nextDouble() * Math.PI * 2.0;
                double phi = Math.acos(2.0 * random.nextDouble() - 1.0);

                double speed = 0.18 + random.nextDouble() * 0.35;

                double vx = Math.sin(phi) * Math.cos(theta) * speed;
                double vy = Math.cos(phi) * speed * 0.55;
                double vz = Math.sin(phi) * Math.sin(theta) * speed;

                rocket.addSpark(new Spark(
                        x,
                        y,
                        z,
                        vx,
                        vy,
                        vz,
                        paletteAt(palette, i),
                        0.0f + random.nextFloat() * 0.00f,
                        1 + random.nextInt(2),
                        0.0f,
                        0.92f,
                        true,
                        false
                ));
            }
        }
    }


    /**
     * Wide flat fan — sparks spread mostly horizontally with a tight Y range. Quick
     * and dramatic, like a spider web exploding outward.
     */
    public static class Spider extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 32; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 240;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double yJitter = (random.nextDouble() - 0.5) * 0.35;
                double speed = 2.10 + random.nextDouble() * 0.45;
                double vx = Math.cos(theta) * speed;
                double vy = yJitter * speed;
                double vz = Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.40f, 30, 0.004f, 0.993f, false, false));
            }
            spawnEmbers(rocket, random, 90);
        }
    }

    /**
     * Slow lingering sphere — sparks barely fall, holding their shape for a long
     * fade. Looks like a glowing crown of stars suspended in the sky.
     */
    public static class Diadem extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 110; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 280;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double cosPhi = 2.0 * random.nextDouble() - 1.0;
                double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                double speed = 0.90 + random.nextDouble() * 0.25;
                double vx = sinPhi * Math.cos(theta) * speed;
                double vy = cosPhi * speed;
                double vz = sinPhi * Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.50f, 100, 0.0010f, 0.997f, false, false));
            }
            spawnEmbers(rocket, random, 140);
        }
    }

    /**
     * Pure flash — a brief, very bright detonation with minimal trailing sparks.
     * Loud bang, big halo, scattered embers. Classic salute / aerial bomb feel.
     */
    public static class Salute extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public boolean hasCrackleSound() { return true; }
        @Override public int getBurstDuration() { return 16; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 80;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double cosPhi = 2.0 * random.nextDouble() - 1.0;
                double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                double speed = 3.0 + random.nextDouble() * 1.5;
                double vx = sinPhi * Math.cos(theta) * speed;
                double vy = cosPhi * speed;
                double vz = sinPhi * Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.55f, 14, 0.003f, 0.99f, false, false));
            }
            spawnEmbers(rocket, random, 130);
        }
    }

    /**
     * Heart-shaped burst — sparks emit along a parametric heart curve in the camera
     * plane. Uses the classic 16sin³(t)/13cos(t)-... heart equation.
     */
    public static class Heart extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 70; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            int count = 220;
            double scale = 0.11;
            for (int i = 0; i < count; i++) {
                double t = (i / (double) count) * Math.PI * 2.0 + random.nextDouble() * 0.04;
                double hx = 16.0 * Math.pow(Math.sin(t), 3);
                double hy = 13.0 * Math.cos(t) - 5.0 * Math.cos(2.0 * t) - 2.0 * Math.cos(3.0 * t) - Math.cos(4.0 * t);
                double zJitter = (random.nextDouble() - 0.5) * 0.06;
                double vx = hx * scale;
                double vy = hy * scale;
                double vz = zJitter;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color, 0.42f, 65, 0.0025f, 0.995f, false, false));
            }
            spawnEmbers(rocket, random, 90);
        }
    }

    /**
     * Two distinct expansion phases: a small inner sphere immediately, then a larger
     * outer sphere at tickIndex 14 in a different palette color. Layered explosion.
     */
    public static class DoubleBurst extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public int getBurstDuration() { return 75; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            emitFlightTrail(rocket, random, rocket.getLaunchColor(), 0.42f, 10, false);
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            int[] palette = rocket.getColors();
            int color1 = palette[0];
            int count = 130;
            for (int i = 0; i < count; i++) {
                double theta = random.nextDouble() * Math.PI * 2.0;
                double cosPhi = 2.0 * random.nextDouble() - 1.0;
                double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                double speed = 0.85 + random.nextDouble() * 0.20;
                double vx = sinPhi * Math.cos(theta) * speed;
                double vy = cosPhi * speed;
                double vz = sinPhi * Math.sin(theta) * speed;
                rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz, color1, 0.42f, 38, 0.004f, 0.992f, false, false));
            }
        }

        @Override
        public void onBurstTick(FireworkRocketEntity rocket, RandomSource random, int tickIndex) {
            if (tickIndex == 14) {
                int[] palette = rocket.getColors();
                int color2 = palette.length > 1 ? palette[1] : palette[0];
                int count = 220;
                for (int i = 0; i < count; i++) {
                    double theta = random.nextDouble() * Math.PI * 2.0;
                    double cosPhi = 2.0 * random.nextDouble() - 1.0;
                    double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                    double speed = 1.75 + random.nextDouble() * 0.45;
                    double vx = sinPhi * Math.cos(theta) * speed;
                    double vy = cosPhi * speed;
                    double vz = sinPhi * Math.sin(theta) * speed;
                    rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                            vx, vy, vz, color2, 0.50f, 60, 0.005f, 0.992f, false, false));
                }
                spawnEmbers(rocket, random, 110);
            }
        }
    }

    /**
     * Whistler — pure flying comet (no burst) with a thicker oscillating trail and a
     * crackle sound. Side sparks alternate left/right as it climbs.
     */
    public static class Whistler extends BurstPattern {
        @Override public boolean isBurst() { return false; }
        @Override public boolean hasCrackleSound() { return true; }
        @Override public int getBurstDuration() { return 0; }
        @Override public int getCometFadeTicks() { return 4; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }
        @Override public float getFlightLightSpread() { return 34.0f; }
        @Override public float getFlightHaloInnerSize() { return 1.9f; }
        @Override public float getFlightHaloOuterSize() { return 2.85f; }
        @Override public double getFlightWobble() { return 0.025; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            for (int i = 0; i < 3; i++) {
                emitFlightTrail(rocket, random, color, 0.50f, 12, true);
            }
            double baseAngle = rocket.tickCount * 0.65;
            Vec3 baseVel = rocket.getDeltaMovement().scale(-0.05);
            int sparkCount = 4;
            for (int i = 0; i < sparkCount; i++) {
                double angle = baseAngle + i * (Math.PI * 2.0 / sparkCount) + (random.nextDouble() - 0.5) * 0.4;
                double radius = 0.50 + random.nextDouble() * 0.80;
                double dx = Math.cos(angle) * radius;
                double dz = Math.sin(angle) * radius;
                double outwardSpeed = 0.18 + random.nextDouble() * 0.15;
                double inv = 1.0 / Math.max(0.001, radius);
                double ovx = dx * inv * outwardSpeed;
                double ovz = dz * inv * outwardSpeed;
                int life = 14 + random.nextInt(6);
                float scale = 0.30f + random.nextFloat() * 0.10f;
                rocket.addSpark(new Spark(
                        rocket.getX() + dx, rocket.getY() + (random.nextDouble() - 0.5) * 0.4, rocket.getZ() + dz,
                        baseVel.x + ovx, baseVel.y, baseVel.z + ovz,
                        color, scale, life, 0.003f, 0.96f, true, false));
            }
        }

        @Override
        public void onFadeTick(FireworkRocketEntity rocket, RandomSource random, int remainingTicks) {
            // Silent fade — no new sparks. Rocket despawns shortly after apex.
        }
    }

    /**
     * Pure flying comet with a soft fade — never explodes. Used for the basic
     * single-color comets: red, blue, green, gold.
     */
    public static class Comet extends BurstPattern {
        @Override public boolean isBurst() { return false; }
        @Override public int getBurstDuration() { return 0; }
        @Override public int getCometFadeTicks() { return 12; }
        @Override public int getFlightLifetime() { return FLIGHT_LIFETIME; }
        @Override public int getServerHoldTicks() {
            return 88 + getCometFadeTicks() + 16;
        }
        @Override public float getFlightLightSpread() { return 32.0f; }
        @Override public float getFlightHaloInnerSize() { return 0.7f; }
        @Override public float getFlightHaloOuterSize() { return 1.55f; }
        @Override public boolean spawnsFlightSmoke() { return true; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            emitFlightTrail(rocket, random, color, 0.20f, 16, true);
        }

        @Override
        public void onFadeTick(FireworkRocketEntity rocket, RandomSource random, int remainingTicks) {
            int color = rocket.getLaunchColor();
            int fadeTicks = getCometFadeTicks();
            float fade = remainingTicks / (float) Math.max(1, fadeTicks);
            if (fade <= 0.0f || random.nextFloat() > fade * 0.85f) {
                return;
            }
            Vec3 motion = rocket.getDeltaMovement().scale(-0.05);
            double scatter = 0.06;
            double vx = motion.x + (random.nextDouble() - 0.5) * scatter;
            double vy = motion.y + (random.nextDouble() - 0.5) * scatter * 0.5;
            double vz = motion.z + (random.nextDouble() - 0.5) * scatter;
            rocket.addSpark(new Spark(rocket.getX(), rocket.getY(), rocket.getZ(),
                    vx, vy, vz, color, 0.30f + random.nextFloat() * 0.12f, 14, 0.006f, 0.97f, true, false));
        }
    }

    /**
     * Comet for the 10-tube pyro fan — longer server life and denser trail so outer
     * tubes stay visible as high as the center ones.
     */
    public static class PyroFanComet extends Comet {
        private static final int FAN_FLIGHT_LIFETIME = 200;
        private static final double FADE_DESCENT_BLOCKS = 6.0;

        @Override public int getCometFadeTicks() { return 64; }
        @Override public int getCometEmberTicks() { return 88; }
        @Override public int getFlightLifetime() { return FAN_FLIGHT_LIFETIME; }
        /** Tubes latéraux ont une composante horizontale — ne pas couper au premier vy <= 0. */
        @Override public boolean continuesAfterApex() { return true; }
        @Override public double getFadeDescentBlocks() { return FADE_DESCENT_BLOCKS; }
        @Override public int getServerHoldTicks() {
            return getFlightLifetime() + getCometFadeTicks() + getCometEmberTicks() + 32;
        }
        @Override public float getLaunchSpeedMultiplier() { return 1.12f; }
        @Override public float getFlightLightSpread() { return 42.0f; }
        @Override public float getFlightHaloInnerSize() { return 2.4f; }
        @Override public float getFlightHaloOuterSize() { return 3.6f; }
        @Override public double getGravity() { return 0.022; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            int color = rocket.getLaunchColor();
            emitFlightTrail(rocket, random, color, 0.58f, 28, true);
            emitFlightTrail(rocket, random, color, 0.48f, 22, true);
            emitChaseBead(rocket, random, color, 0.36f, 52, 0.45);
            emitChaseBead(rocket, random, color, 0.30f, 46, 0.95);
            if (random.nextFloat() < 0.6f) {
                emitChaseBead(rocket, random, color, 0.24f, 40, 1.55);
            }
        }

        @Override
        public void onFadeTick(FireworkRocketEntity rocket, RandomSource random, int remainingTicks) {
            int color = rocket.getLaunchColor();
            int fadeTicks = getCometFadeTicks();
            int emberTicks = getCometEmberTicks();

            if (remainingTicks > 0) {
                float fade = remainingTicks / (float) Math.max(1, fadeTicks);
                emitFlightTrail(rocket, random, color, 0.36f * fade, 24, true);
                emitChaseBead(rocket, random, color, 0.28f * fade, 50, 0.35 + (1.0f - fade) * 0.8);
                emitChaseBead(rocket, random, color, 0.22f * fade, 44, 0.85 + (1.0f - fade) * 1.2);
                if (random.nextFloat() < fade * 0.5f) {
                    emitChaseBead(rocket, random, color, 0.18f * fade, 38, 1.45 + (1.0f - fade) * 1.6);
                }
                return;
            }

            if (emberTicks <= 0 || remainingTicks <= -emberTicks) {
                return;
            }
            float ember = (remainingTicks + emberTicks) / (float) emberTicks;
            emitChaseBead(rocket, random, color, 0.16f * ember, 36, 0.25);
            if (random.nextFloat() < ember * 0.35f) {
                emitChaseBead(rocket, random, color, 0.12f * ember, 32, 0.65);
            }
        }
    }

    /**
     * Long ascending comet with dense trail, then a short controlled drop after apex.
     */
    public static class LongTrailComet extends BurstPattern {
        private static final double FADE_DESCENT_BLOCKS = 3.0;

        @Override public boolean isBurst() { return false; }
        @Override public int getBurstDuration() { return 0; }
        @Override public int getCometFadeTicks() { return 52; }
        @Override public int getFlightLifetime() { return 220; }
        @Override public boolean continuesAfterApex() { return false; }
        @Override public double getFadeDescentBlocks() { return FADE_DESCENT_BLOCKS; }
        @Override public int getServerHoldTicks() {
            return getFlightLifetime() + getCometFadeTicks() + 24;
        }
        @Override public float getLaunchSpeedMultiplier() { return 1.12f; }
        @Override public float getFlightLightSpread() { return 34.0f; }
        @Override public float getFlightHaloInnerSize() { return 1.8f; }
        @Override public float getFlightHaloOuterSize() { return 2.7f; }
        @Override public boolean spawnsFlightSmoke() { return true; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            int[] palette = rocket.getColors();
            int primary = rocket.getLaunchColor();
            int secondary = palette.length > 1 ? palette[1] : primary;
            emitFlightTrail(rocket, random, primary, 0.56f, 18, true);
            if (random.nextFloat() < 0.45f) {
                emitFlightTrail(rocket, random, secondary, 0.42f, 14, true);
            }
        }

        @Override
        public void onFadeTick(FireworkRocketEntity rocket, RandomSource random, int remainingTicks) {
            int[] palette = rocket.getColors();
            int primary = rocket.getLaunchColor();
            int secondary = palette.length > 1 ? palette[1] : primary;
            float fade = remainingTicks / (float) Math.max(1, getCometFadeTicks());
            if (fade <= 0.0f) {
                return;
            }
            int count = 2 + random.nextInt(3);
            for (int i = 0; i < count; i++) {
                double scatter = 0.10 * fade;
                double vx = (random.nextDouble() - 0.5) * scatter;
                double vy = -0.04 - random.nextDouble() * 0.10 * fade;
                double vz = (random.nextDouble() - 0.5) * scatter;
                int color = random.nextBoolean() ? primary : secondary;
                rocket.addSpark(new Spark(
                        rocket.getX(), rocket.getY(), rocket.getZ(),
                        vx, vy, vz,
                        color,
                        0.28f + random.nextFloat() * 0.14f,
                        24 + random.nextInt(18),
                        0.012f,
                        0.975f,
                        true,
                        false
                ));
            }
        }
    }

    /**
     * Daytime smoke rocket — launch plume, colored ascent trail, Holi burst at apex.
     */
    public static class DaytimePowder extends BurstPattern {
        @Override public boolean isBurst() { return false; }
        @Override public boolean isDaytimePowder() { return true; }
        @Override public int getBurstDuration() { return 0; }
        @Override public int getCometFadeTicks() { return 120; }
        @Override public int getFlightLifetime() { return 62; }
        @Override public boolean continuesAfterApex() { return false; }
        @Override public double getFlightWobble() { return 0.012; }
        @Override public double getGravity() { return 0.028; }
        @Override public double getDrag() { return 0.991; }
        @Override public float getLaunchSpeedMultiplier() { return 0.72f; }
        @Override public int getFlightLuminance() { return 0; }
        @Override public float getFlightLightSpread() { return 0.0f; }
        @Override public float getFlightHaloInnerSize() { return 0.0f; }
        @Override public float getFlightHaloOuterSize() { return 0.0f; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            int[] palette = rocket.getColors();
            emitDaytimeTrailPuff(rocket, random, rocket.getLaunchColor());
            if (palette.length > 1 && random.nextFloat() < 0.35f) {
                emitDaytimeTrailPuff(rocket, random, palette[1]);
            }
        }

        @Override
        public void onFadeTick(FireworkRocketEntity rocket, RandomSource random, int remainingTicks) {
            if (rocket.tryFireDaytimeBurst()) {
                emitDaytimeColorBurst(rocket, random);
            }
        }
    }

    /**
     * Rainbow daytime powder fan — ground cone burst, no night flash.
     */
    public static class DaytimePowderFan extends BurstPattern {
        @Override public boolean isBurst() { return true; }
        @Override public boolean isDaytimePowder() { return true; }
        @Override public int getBurstDuration() { return 200; }
        @Override public int getFlightLifetime() { return 1; }
        @Override public float getLaunchSpeedMultiplier() { return 0.02f; }
        @Override public double getFlightWobble() { return 0.0; }
        @Override public int getFlightLuminance() { return 0; }
        @Override public float getFlightLightSpread() { return 0.0f; }
        @Override public float getFlightHaloInnerSize() { return 0.0f; }
        @Override public float getFlightHaloOuterSize() { return 0.0f; }

        @Override
        public void onFlightTick(FireworkRocketEntity rocket, RandomSource random) {
            if (rocket.tryFireDaytimeFan()) {
                emitOrientedPowderFan(rocket, random);
            }
        }

        @Override
        public void onBurstStart(FireworkRocketEntity rocket, RandomSource random) {
            if (rocket.tryFireDaytimeFan()) {
                emitOrientedPowderFan(rocket, random);
            }
        }
    }
}
