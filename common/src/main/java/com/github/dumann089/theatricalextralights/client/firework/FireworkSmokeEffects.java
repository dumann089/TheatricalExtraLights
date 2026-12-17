
package com.github.dumann089.theatricalextralights.client.firework;

import com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig;
import com.github.dumann089.theatricalextralights.entities.FireworkRocketEntity;
import com.github.dumann089.theatricalextralights.entities.MineRocketEntity;
import com.github.dumann089.theatricalextralights.firework.FireworkRenderDistances;
import com.github.dumann089.theatricalextralights.firework.Spark;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class FireworkSmokeEffects {
    private static int budgetThisTick;
    private static long budgetTick = Long.MIN_VALUE;
    private static int mortarSmokeBudget;
    private static int mineSmokeBudgetThisTick;

    private static final int MAX_MINE_SMOKE_PER_TICK = 1500;
    private static final int MAX_MORTAR_SMOKE_PARTICLES = 1500;

    private FireworkSmokeEffects() {
    }

    public static void beginClientTick(long gameTime) {
        if (gameTime != budgetTick) {
            budgetTick = gameTime;
            budgetThisTick = TheatricalExtraLightsConfig.getFireworkSmokeBudgetPerTick();
            mineSmokeBudgetThisTick = MAX_MINE_SMOKE_PER_TICK;
            mortarSmokeBudget = 0;
        }
    }

    private static boolean canSpawnNearPlayer(
            double x,
            double y,
            double z,
            double maxRange
    ) {
        if (Minecraft.getInstance().player == null) {
            return false;
        }

        double dx = x - Minecraft.getInstance().player.getX();
        double dy = y - Minecraft.getInstance().player.getY();
        double dz = z - Minecraft.getInstance().player.getZ();

        return dx * dx + dy * dy + dz * dz <= maxRange * maxRange;
    }

    private static boolean consumeBudget() {
        if (!TheatricalExtraLightsConfig.isFireworkSmokeEnabled() || budgetThisTick <= 0) {
            return false;
        }

        budgetThisTick--;
        return true;
    }

    private static void addParticle(
            FireworkRocketEntity rocket,
            Level level,
            net.minecraft.core.particles.ParticleOptions particle,
            double x,
            double y,
            double z,
            double vx,
            double vy,
            double vz
    ) {
        rocket.addEffectParticle(level, particle, x, y, z, vx, vy, vz);
    }

    public static void trySpawnFlightSmoke(
            FireworkRocketEntity rocket,
            RandomSource random,
            int flightLife
    ) {
        rocket.runEffectGeneration(() -> {
            if (!TheatricalExtraLightsConfig.isFireworkSmokeEnabled()) {
                return;
            }

            int interval = Math.max(
                    1,
                    TheatricalExtraLightsConfig.getFireworkSmokeSpawnInterval()
            );

            if (flightLife % interval != 0) {
                return;
            }

            if (!(rocket.level() instanceof ClientLevel level)) {
                return;
            }

            if (!canSpawnNearPlayer(
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ(),
                    FireworkRenderDistances.clientSmokeRange(0.6)
            )) {
                return;
            }

            boolean mineRocket = rocket instanceof MineRocketEntity;

            if (mineRocket) {
                if (!rocket.getPreset().getPattern().spawnsFlightSmoke()
                        || mineSmokeBudgetThisTick <= 0) {
                    return;
                }

                mineSmokeBudgetThisTick--;
            } else {
                if (budgetThisTick <= 0
                        || !rocket.getPreset().getPattern().spawnsFlightSmoke()
                        || rocket.getPreset().getPattern().isDaytimePowder()) {
                    return;
                }

                budgetThisTick--;
            }

            Vec3 movement = rocket.getDeltaMovement();

            double vx = movement.x * -0.04
                    + (random.nextDouble() - 0.5) * 0.01;

            double vy = movement.y * -0.04 + 0.01;

            double vz = movement.z * -0.04
                    + (random.nextDouble() - 0.5) * 0.01;

            addParticle(
                    rocket,
                    level,
                    ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ(),
                    vx,
                    vy,
                    vz
            );
        });
    }

    public static void trySpawnPowderParticle(
            FireworkRocketEntity rocket,
            RandomSource random,
            int flightLife
    ) {
        rocket.runEffectGeneration(() -> {
            if (!TheatricalExtraLightsConfig.isFireworkSmokeEnabled() || budgetThisTick <= 0) {
                return;
            }

            if (!rocket.getPreset().getPattern().usesColoredPowderParticles()) {
                return;
            }

            int interval = Math.max(
                    1,
                    TheatricalExtraLightsConfig.getFireworkSmokeSpawnInterval()
            );

            if (flightLife % interval != 0) {
                return;
            }

            if (!(rocket.level() instanceof ClientLevel level)) {
                return;
            }

            if (!canSpawnNearPlayer(
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ(),
                    FireworkRenderDistances.clientSmokeRange(0.6)
            )) {
                return;
            }

            budgetThisTick--;

            Vec3 movement = rocket.getDeltaMovement();

            spawnColoredDust(
                    rocket,
                    level,
                    rocket.getLaunchColor(),
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ(),
                    movement.x * -0.025 + (random.nextDouble() - 0.5) * 0.004,
                    movement.y * -0.015,
                    movement.z * -0.025 + (random.nextDouble() - 0.5) * 0.004,
                    0.55f + random.nextFloat() * 0.35f
            );
        });
    }

    public static void trySpawnDaytimeLaunchPlume(
            FireworkRocketEntity rocket,
            RandomSource random,
            int flightLife
    ) {
        rocket.runEffectGeneration(() -> {
            if (flightLife > 6 || flightLife % 2 != 0) {
                return;
            }

            if (!(rocket.level() instanceof ClientLevel level)) {
                return;
            }

            if (!canSpawnNearPlayer(
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ(),
                    FireworkRenderDistances.clientSmokeRange(0.75)
            )) {
                return;
            }

            for (int i = 0; i < 3; i++) {
                if (!consumeBudget()) {
                    return;
                }

                double spread = 0.12;

                addParticle(
                        rocket,
                        level,
                        ParticleTypes.CLOUD,
                        rocket.getX() + (random.nextDouble() - 0.5) * spread,
                        rocket.getY() + (random.nextDouble() - 0.5) * spread * 0.4,
                        rocket.getZ() + (random.nextDouble() - 0.5) * spread,
                        (random.nextDouble() - 0.5) * 0.04,
                        0.06 + random.nextDouble() * 0.08,
                        (random.nextDouble() - 0.5) * 0.04
                );
            }

            if (consumeBudget()) {
                addParticle(
                        rocket,
                        level,
                        ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        rocket.getX(),
                        rocket.getY(),
                        rocket.getZ(),
                        (random.nextDouble() - 0.5) * 0.02,
                        0.12,
                        (random.nextDouble() - 0.5) * 0.02
                );
            }
        });
    }

    public static void trySpawnDaytimeFlightTrail(
            FireworkRocketEntity rocket,
            RandomSource random,
            int flightLife
    ) {
        rocket.runEffectGeneration(() -> {
            if (!rocket.getPreset().getPattern().isDaytimePowder()) {
                return;
            }

            if (flightLife % 2 != 0) {
                return;
            }

            if (!(rocket.level() instanceof ClientLevel)) {
                return;
            }

            if (!canSpawnNearPlayer(
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ(),
                    FireworkRenderDistances.clientSmokeRange(0.75)
            )) {
                return;
            }

            int[] palette = rocket.getColors();
            int color = palette[Math.floorMod(flightLife, palette.length)];

            Vec3 movement = rocket.getDeltaMovement();

            for (int i = 0; i < 2; i++) {
                if (!consumeBudget()) {
                    return;
                }

                double turbulence = 0.08;

                spawnDaytimePowderSpark(
                        rocket,
                        color,
                        rocket.getX() + (random.nextDouble() - 0.5) * turbulence,
                        rocket.getY() + (random.nextDouble() - 0.5) * turbulence * 0.35,
                        rocket.getZ() + (random.nextDouble() - 0.5) * turbulence,
                        movement.x * -0.03 + (random.nextDouble() - 0.5) * 0.03,
                        movement.y * -0.02 + (random.nextDouble() - 0.5) * 0.02,
                        movement.z * -0.03 + (random.nextDouble() - 0.5) * 0.03,
                        0.55f + random.nextFloat() * 0.35f,
                        14 + random.nextInt(10)
                );
            }
        });
    }

    public static void spawnDaytimeBurstParticles(
            FireworkRocketEntity rocket,
            RandomSource random,
            int[] palette,
            double originX,
            double originY,
            double originZ,
            int count
    ) {
        rocket.runEffectGeneration(() -> {
            if (!(rocket.level() instanceof ClientLevel)) {
                return;
            }

            if (palette == null || palette.length == 0) {
                return;
            }

            if (!canSpawnNearPlayer(
                    originX,
                    originY,
                    originZ,
                    FireworkRenderDistances.effectiveClientRenderBlocks()
            )) {
                return;
            }

            for (int i = 0; i < count; i++) {
                if (!consumeBudget()) {
                    return;
                }

                double theta = random.nextDouble() * Math.PI * 2.0;
                double cosPhi = random.nextDouble() * 0.75 + 0.05;
                double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
                double speed = 0.03 + random.nextDouble() * 0.10;

                double vx = sinPhi * Math.cos(theta) * speed;
                double vy = cosPhi * speed * 0.5 + 0.008;
                double vz = sinPhi * Math.sin(theta) * speed;

                int color = palette[random.nextInt(palette.length)];

                spawnDaytimePowderSpark(
                        rocket,
                        color,
                        originX + (random.nextDouble() - 0.5) * 0.08,
                        originY + (random.nextDouble() - 0.5) * 0.08,
                        originZ + (random.nextDouble() - 0.5) * 0.08,
                        vx,
                        vy,
                        vz,
                        0.22f + random.nextFloat() * 0.12f,
                        18 + random.nextInt(10)
                );
            }
        });
    }

    public static void spawnDaytimeFanParticles(
            FireworkRocketEntity rocket,
            RandomSource random,
            int[] palette,
            double originX,
            double originY,
            double originZ,
            double baseYaw,
            float spreadDegrees
    ) {
        rocket.runEffectGeneration(() -> {
            if (!(rocket.level() instanceof ClientLevel)) {
                return;
            }

            if (palette == null || palette.length == 0) {
                return;
            }

            if (!canSpawnNearPlayer(
                    originX,
                    originY,
                    originZ,
                    FireworkRenderDistances.effectiveClientRenderBlocks()
            )) {
                return;
            }

            int streams = 32;

            for (int stream = 0; stream < streams; stream++) {
                if (!consumeBudget()) {
                    return;
                }

                float yawOffset = -spreadDegrees * 0.5f
                        + spreadDegrees * stream / Math.max(1, streams - 1);

                double yaw = baseYaw + Math.toRadians(yawOffset);
                double pitch = Math.toRadians(28.0 + random.nextDouble() * 38.0);
                double speed = 0.35 + random.nextDouble() * 0.45;

                double horizontal = Math.cos(pitch) * speed;
                double vx = -Math.sin(yaw) * horizontal;
                double vy = Math.sin(pitch) * speed;
                double vz = Math.cos(yaw) * horizontal;

                int color = palette[Math.floorMod(stream, palette.length)];

                spawnDaytimePowderSpark(
                        rocket,
                        color,
                        originX + (random.nextDouble() - 0.5) * 0.1,
                        originY + (random.nextDouble() - 0.5) * 0.05,
                        originZ + (random.nextDouble() - 0.5) * 0.1,
                        vx,
                        vy,
                        vz,
                        0.75f + random.nextFloat() * 0.35f,
                        45 + random.nextInt(25)
                );
            }
        });
    }

    private static void spawnDaytimePowderSpark(
            FireworkRocketEntity rocket,
            int color,
            double x,
            double y,
            double z,
            double vx,
            double vy,
            double vz,
            float scale,
            int lifetime
    ) {
        rocket.addSpark(new Spark(
                x,
                y,
                z,
                vx,
                vy,
                vz,
                color,
                scale,
                lifetime,
                0.010f,
                0.986f,
                false,
                false,
                true
        ));
    }

    private static void spawnColoredDust(
            FireworkRocketEntity rocket,
            ClientLevel level,
            int color,
            double x,
            double y,
            double z,
            double vx,
            double vy,
            double vz,
            float size
    ) {
        float red = ((color >> 16) & 0xFF) / 255.0f;
        float green = ((color >> 8) & 0xFF) / 255.0f;
        float blue = (color & 0xFF) / 255.0f;

        DustParticleOptions dust = new DustParticleOptions(
                new Vector3f(red, green, blue),
                size
        );

        addParticle(rocket, level, dust, x, y, z, vx, vy, vz);
    }

    public static void spawnMortarHit(
            FireworkRocketEntity rocket,
            RandomSource random
    ) {
        rocket.runEffectGeneration(() -> {
            if (!(rocket.level() instanceof ClientLevel level)) {
                return;
            }

            if (!canSpawnNearPlayer(
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ(),
                    160.0
            )) {
                return;
            }

            double x = rocket.getX();
            double y = rocket.getY();
            double z = rocket.getZ();

            double columnHeight = 7.5;
            double columnRadius = 0.68;

            double mushroomRadius = 1.6;
            double mushroomHeight = 1.5;
            double spreadRandomness = 3.65;

            for (int i = 0; i < 40; i++) {
                if (mortarSmokeBudget >= MAX_MORTAR_SMOKE_PARTICLES) {
                    break;
                }

                mortarSmokeBudget++;

                double h = random.nextDouble();
                double theta = random.nextDouble() * Math.PI * 2.0;

                double radius = Math.sqrt(random.nextDouble())
                        * columnRadius
                        * (1.0 + (random.nextDouble() - 0.5) * spreadRandomness);

                addParticle(
                        rocket,
                        level,
                        ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                        x + Math.cos(theta) * radius,
                        y + h * columnHeight,
                        z + Math.sin(theta) * radius,
                        random.nextGaussian() * 0.023,
                        0.025 + random.nextDouble() * 0.020,
                        random.nextGaussian() * 0.023
                );
            }

            double topY = y + columnHeight;

            for (int i = 0; i < 60; i++) {
                if (mortarSmokeBudget >= MAX_MORTAR_SMOKE_PARTICLES) {
                    break;
                }

                mortarSmokeBudget++;

                double yy = (random.nextDouble() * 2.0 - 1.0) * mushroomHeight;
                double profile = 1.0 - Math.abs(yy) / mushroomHeight;

                profile = Math.max(profile, 0.0);
                profile = Math.pow(profile, 0.45);

                double radius = profile
                        * mushroomRadius
                        * (0.75 + random.nextDouble() * 0.35)
                        * (1.0 + (random.nextDouble() - 0.5) * spreadRandomness);

                double theta = random.nextDouble() * Math.PI * 2.0;

                addParticle(
                        rocket,
                        level,
                        ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                        x + Math.cos(theta) * radius,
                        topY + yy,
                        z + Math.sin(theta) * radius,
                        random.nextGaussian() * 0.023,
                        0.025 + random.nextDouble() * 0.020,
                        random.nextGaussian() * 0.023
                );
            }
        });
    }

    public static void spawnMineSmoke(
            FireworkRocketEntity rocket,
            RandomSource random
    ) {
        rocket.runEffectGeneration(() -> {
            if (!(rocket.level() instanceof ClientLevel level)) {
                return;
            }

            if (!canSpawnNearPlayer(
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ(),
                    160.0
            )) {
                return;
            }

            Vec3 axis = rocket.getLaunchDirection().normalize();
            Vec3 right = rocket.getLaunchRight().normalize();
            Vec3 up = rocket.getLaunchUp().normalize();

            float power = rocket.getLaunchPowerMultiplier();

            float normalizedPower = Mth.clamp(
                    (power - 0.7f) / (2.6f - 0.7f),
                    0.0f,
                    1.0f
            );

            double heightMultiplier = Mth.lerp(
                    normalizedPower,
                    0.70f,
                    1.80f
            );

            double x = rocket.getX();
            double y = rocket.getY();
            double z = rocket.getZ();

            double columnHeight = 8.5 * heightMultiplier;
            double columnRadius = 0.68;

            double mushroomRadius = 1.1;
            double mushroomHeight = 1.1;

            double spreadRandomness = 7.65;

            Vec3 origin = new Vec3(x, y, z);

            for (int i = 0; i < 20; i++) {
                if (mortarSmokeBudget >= MAX_MORTAR_SMOKE_PARTICLES) {
                    break;
                }

                mortarSmokeBudget++;

                double h = random.nextDouble() * columnHeight;
                double theta = random.nextDouble() * Math.PI * 2.0;

                double radius = Math.sqrt(random.nextDouble())
                        * columnRadius
                        * (1.0 + (random.nextDouble() - 0.5) * spreadRandomness);

                Vec3 radial = right.scale(Math.cos(theta) * radius)
                        .add(up.scale(Math.sin(theta) * radius));

                Vec3 position = origin
                        .add(axis.scale(h))
                        .add(radial);

                Vec3 drift = axis.scale(0.025 + random.nextDouble() * 0.020)
                        .add(right.scale(random.nextGaussian() * 0.023))
                        .add(up.scale(random.nextGaussian() * 0.023));

                addParticle(
                        rocket,
                        level,
                        ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                        position.x,
                        position.y,
                        position.z,
                        drift.x,
                        drift.y,
                        drift.z
                );
            }

            Vec3 top = origin.add(axis.scale(columnHeight));

            for (int i = 0; i < 20; i++) {
                if (mortarSmokeBudget >= MAX_MORTAR_SMOKE_PARTICLES) {
                    break;
                }

                mortarSmokeBudget++;

                double yy = (random.nextDouble() * 2.0 - 1.0) * mushroomHeight;
                double profile = 1.0 - Math.abs(yy) / mushroomHeight;

                profile = Math.max(profile, 0.0);
                profile = Math.pow(profile, 0.45);

                double radius = profile
                        * mushroomRadius
                        * (0.75 + random.nextDouble() * 0.35)
                        * (1.0 + (random.nextDouble() - 0.5) * spreadRandomness);

                double theta = random.nextDouble() * Math.PI * 2.0;

                Vec3 radial = right.scale(Math.cos(theta) * radius)
                        .add(up.scale(Math.sin(theta) * radius));

                Vec3 position = top
                        .add(axis.scale(yy))
                        .add(radial);

                Vec3 drift = axis.scale(0.025 + random.nextDouble() * 0.020)
                        .add(right.scale(random.nextGaussian() * 0.023))
                        .add(up.scale(random.nextGaussian() * 0.023));

                addParticle(
                        rocket,
                        level,
                        ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                        position.x,
                        position.y,
                        position.z,
                        drift.x,
                        drift.y,
                        drift.z
                );
            }
        });
    }

    public static void spawnCometSmoke(
            FireworkRocketEntity rocket,
            RandomSource random,
            Vec3 direction,
            double speed
    ) {
        rocket.runEffectGeneration(() -> {
            Level level = rocket.level();

            Vec3 origin = new Vec3(
                    rocket.getX(),
                    rocket.getY(),
                    rocket.getZ()
            );

            for (int i = 0; i < 8; i++) {
                double distance = i * (0.10 + random.nextDouble() * 0.08);

                Vec3 position = origin.add(direction.scale(distance));

                Vec3 velocity = direction.scale(
                        speed * (0.18 + random.nextDouble() * 0.08)
                ).add(
                        (random.nextDouble() - 0.5) * 0.025,
                        0.015 + random.nextDouble() * 0.02,
                        (random.nextDouble() - 0.5) * 0.025
                );

                addParticle(
                        rocket,
                        level,
                        ParticleTypes.SMOKE,
                        position.x,
                        position.y,
                        position.z,
                        velocity.x,
                        velocity.y,
                        velocity.z
                );
            }
        });
    }
}