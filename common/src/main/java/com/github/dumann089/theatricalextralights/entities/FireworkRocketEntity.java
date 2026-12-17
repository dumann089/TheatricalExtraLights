
package com.github.dumann089.theatricalextralights.entities;

import com.github.dumann089.theatricalextralights.client.firework.DetachedPyroSparks;
import com.github.dumann089.theatricalextralights.client.firework.FireworkSmokeEffects;
import com.github.dumann089.theatricalextralights.compat.FireworkLightCompat;
import com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig;
import com.github.dumann089.theatricalextralights.firework.BurstPattern;
import com.github.dumann089.theatricalextralights.firework.FireworkColorUtil;
import com.github.dumann089.theatricalextralights.firework.FireworkLaunchData;
import com.github.dumann089.theatricalextralights.firework.FireworkPreset;
import com.github.dumann089.theatricalextralights.firework.FireworkRenderDistances;
import com.github.dumann089.theatricalextralights.firework.FireworkRocketTracker;
import com.github.dumann089.theatricalextralights.firework.Spark;
import dev.architectury.extensions.network.EntitySpawnExtension;
import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.api.DynamicLightProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class FireworkRocketEntity extends Entity implements EntitySpawnExtension, DynamicLightProvider {
    private static final int MAX_TOTAL_TICKS = 400;

    private static final EntityDataAccessor<Boolean> DATA_EXPLODED =
            SynchedEntityData.defineId(FireworkRocketEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_FADING =
            SynchedEntityData.defineId(FireworkRocketEntity.class, EntityDataSerializers.BOOLEAN);

    private static final ThreadLocal<FireworkRocketEntity> ACTIVE_EFFECT_ROCKET = new ThreadLocal<>();

    private FireworkPreset preset = FireworkPreset.RED_COMET;
    private BlockPos launcherPos = BlockPos.ZERO;

    private int life;
    private int burstTickIndex;
    private int fadeTicks;

    private boolean exploded;
    private boolean fading;
    private boolean burstStarted;

    private final List<Spark> sparks = new ArrayList<>();
    private boolean shimmerLightRegistered;
    private boolean daytimeFanFired;
    private boolean daytimeBurstFired;

    private int[] customColors;
    private double fadeStartY = Double.NaN;

    private final List<Vec3> cometPathHistory = new ArrayList<>();

    private boolean hasLaunchData;
    private boolean effectGeneration;
    private boolean nextDeltaMovementIsLocal;

    private Vec3 localLauncherOrigin = Vec3.ZERO;
    private Vec3 launcherOrigin = Vec3.ZERO;

    private Vec3 localLaunchDirection = new Vec3(0.0, 1.0, 0.0);
    private Vec3 localLaunchRight = new Vec3(1.0, 0.0, 0.0);
    private Vec3 localLaunchUp = new Vec3(0.0, 0.0, -1.0);

    private Vec3 mountX = new Vec3(1.0, 0.0, 0.0);
    private Vec3 mountY = new Vec3(0.0, 1.0, 0.0);
    private Vec3 mountZ = new Vec3(0.0, 0.0, 1.0);

    private float launchPowerMultiplier = 1.0f;

    public FireworkRocketEntity(EntityType<? extends FireworkRocketEntity> entityType, Level level) {
        super(entityType, level);
        noPhysics = true;
    }

    public FireworkRocketEntity(Level level, FireworkPreset preset, BlockPos launcherPos) {
        this(ModEntities.FIREWORK_ROCKET.get(), level);
        this.preset = preset;
        this.launcherPos = launcherPos.immutable();
    }

    public FireworkPreset getPreset() {
        return preset;
    }

    public void setCustomColors(int red, int green, int blue) {
        customColors = FireworkColorUtil.paletteFromRgb(red, green, blue);
    }

    public int getLaunchColor() {
        return customColors != null ? customColors[0] : preset.getLaunchColor();
    }

    public int[] getColors() {
        return customColors != null ? customColors : preset.getColors();
    }

    public boolean hasCustomColors() {
        return customColors != null;
    }

    public boolean isExploded() {
        return exploded;
    }

    public boolean isFading() {
        return fading;
    }

    public int getBurstTickIndex() {
        return burstTickIndex;
    }

    public int getFadeTicks() {
        return fadeTicks;
    }

    public void setLaunchData(FireworkLaunchData data) {
        if (data == null) {
            return;
        }

        localLauncherOrigin = data.getLocalLauncherOrigin();
        launcherOrigin = data.getLauncherOrigin();

        localLaunchDirection = normalizeOr(
                data.getLocalDirection(),
                new Vec3(0.0, 1.0, 0.0)
        );

        localLaunchRight = normalizeOr(
                data.getLocalRight(),
                perpendicularRight(localLaunchDirection)
        );

        localLaunchUp = normalizeOr(
                data.getLocalUp(),
                localLaunchRight.cross(localLaunchDirection).normalize()
        );

        mountX = normalizeOr(data.getMountX(), new Vec3(1.0, 0.0, 0.0));
        mountY = normalizeOr(data.getMountY(), new Vec3(0.0, 1.0, 0.0));
        mountZ = normalizeOr(data.getMountZ(), new Vec3(0.0, 0.0, 1.0));

        launchPowerMultiplier = data.getPowerMultiplier();
        hasLaunchData = true;
    }

    public void copyLaunchDataTo(FireworkRocketEntity target) {
        if (target == null || !hasLaunchData) {
            return;
        }

        target.localLauncherOrigin = localLauncherOrigin;
        target.launcherOrigin = launcherOrigin;

        target.localLaunchDirection = localLaunchDirection;
        target.localLaunchRight = localLaunchRight;
        target.localLaunchUp = localLaunchUp;

        target.mountX = mountX;
        target.mountY = mountY;
        target.mountZ = mountZ;

        target.launchPowerMultiplier = launchPowerMultiplier;
        target.hasLaunchData = true;
    }

    public void markNextDeltaMovementAsLocal() {
        if (hasLaunchData) {
            nextDeltaMovementIsLocal = true;
        }
    }

    public static FireworkRocketEntity getActiveEffectRocket() {
        return ACTIVE_EFFECT_ROCKET.get();
    }

    public void runEffectGeneration(Runnable action) {
        if (action == null) {
            return;
        }

        boolean previousGeneration = effectGeneration;
        FireworkRocketEntity previousRocket = ACTIVE_EFFECT_ROCKET.get();

        effectGeneration = true;
        ACTIVE_EFFECT_ROCKET.set(this);

        try {
            action.run();
        } finally {
            effectGeneration = previousGeneration;

            if (previousRocket == null) {
                ACTIVE_EFFECT_ROCKET.remove();
            } else {
                ACTIVE_EFFECT_ROCKET.set(previousRocket);
            }
        }
    }

    private static Vec3 normalizeOr(Vec3 value, Vec3 fallback) {
        if (value == null || value.lengthSqr() < 1.0E-8) {
            return fallback;
        }

        return value.normalize();
    }

    private static Vec3 perpendicularRight(Vec3 direction) {
        Vec3 referenceUp = Math.abs(direction.y) < 0.99
                ? new Vec3(0.0, 1.0, 0.0)
                : new Vec3(1.0, 0.0, 0.0);

        Vec3 result = direction.cross(referenceUp);

        return result.lengthSqr() > 1.0E-8
                ? result.normalize()
                : new Vec3(1.0, 0.0, 0.0);
    }

    public Vec3 transformMountVector(Vec3 vector) {
        if (!hasLaunchData) {
            return vector;
        }

        return mountX.scale(vector.x)
                .add(mountY.scale(vector.y))
                .add(mountZ.scale(vector.z));
    }

    public Vec3 inverseMountVector(Vec3 vector) {
        if (!hasLaunchData) {
            return vector;
        }

        return new Vec3(
                dot(vector, mountX),
                dot(vector, mountY),
                dot(vector, mountZ)
        );
    }

    private static double dot(Vec3 a, Vec3 b) {
        return a.x * b.x + a.y * b.y + a.z * b.z;
    }

    @Override
    public Vec3 getDeltaMovement() {
        Vec3 movement = super.getDeltaMovement();

        return effectGeneration && hasLaunchData
                ? inverseMountVector(movement)
                : movement;
    }

    @Override
    public void setDeltaMovement(Vec3 deltaMovement) {
        if (nextDeltaMovementIsLocal) {
            nextDeltaMovementIsLocal = false;
            super.setDeltaMovement(transformMountVector(deltaMovement));
            return;
        }

        super.setDeltaMovement(deltaMovement);
    }

    public boolean hasLaunchData() {
        return hasLaunchData;
    }

    public Vec3 getLocalLauncherOrigin() {
        if (hasLaunchData) {
            return localLauncherOrigin;
        }

        return new Vec3(
                launcherPos.getX() + 0.5,
                launcherPos.getY() + 0.2,
                launcherPos.getZ() + 0.5
        );
    }

    public Vec3 getWorldLauncherOrigin() {
        if (hasLaunchData) {
            return launcherOrigin;
        }

        return getLocalLauncherOrigin();
    }

    public Vec3 getLauncherOrigin() {
        return effectGeneration
                ? getLocalLauncherOrigin()
                : getWorldLauncherOrigin();
    }

    public Vec3 getLaunchDirection() {
        if (!hasLaunchData) {
            Vec3 movement = super.getDeltaMovement();

            return movement.lengthSqr() > 1.0E-8
                    ? movement.normalize()
                    : new Vec3(0.0, 1.0, 0.0);
        }

        return effectGeneration
                ? localLaunchDirection
                : transformMountVector(localLaunchDirection).normalize();
    }

    public Vec3 getLaunchRight() {
        if (!hasLaunchData) {
            return perpendicularRight(getLaunchDirection());
        }

        return effectGeneration
                ? localLaunchRight
                : transformMountVector(localLaunchRight).normalize();
    }

    public Vec3 getLaunchUp() {
        if (!hasLaunchData) {
            Vec3 direction = getLaunchDirection();
            return getLaunchRight().cross(direction).normalize();
        }

        return effectGeneration
                ? localLaunchUp
                : transformMountVector(localLaunchUp).normalize();
    }

    public float getLaunchPowerMultiplier() {
        return launchPowerMultiplier;
    }

    public float getCometVisualStrength(float partialTick) {
        if (!fading) {
            return 1.0f;
        }

        BurstPattern pattern = preset.getPattern();
        int fadeMax = Math.max(1, pattern.getCometFadeTicks());
        int emberMax = Math.max(0, pattern.getCometEmberTicks());
        float ticks = fadeTicks - partialTick;

        if (ticks > 0.0f) {
            float phase = ticks / fadeMax;
            float smooth = phase * phase * (3.0f - 2.0f * phase);
            return 0.15f + 0.85f * smooth;
        }

        if (emberMax <= 0) {
            return 0.0f;
        }

        float ember = Mth.clamp((ticks + emberMax) / emberMax, 0.0f, 1.0f);
        float smooth = ember * ember * (3.0f - 2.0f * ember);
        return smooth * 0.22f;
    }

    public int getFlightLife() {
        return life;
    }

    public int getServerHoldTicks() {
        return preset.getPattern().getServerHoldTicks();
    }

    public boolean shouldForceCleanup(ServerLevel level) {
        BurstPattern pattern = getPreset().getPattern();
        int hold = pattern.getServerHoldTicks();

        if (tickCount > hold || tickCount > MAX_TOTAL_TICKS) {
            return true;
        }

        Vec3 origin = getWorldLauncherOrigin();
        double dx = getX() - origin.x;
        double dz = getZ() - origin.z;

        double maxDrift = FireworkRenderDistances.maxHorizontalDriftBlocks(level);

        if (dx * dx + dz * dz > maxDrift * maxDrift) {
            return true;
        }

        if (getY() > 316.0) {
            return true;
        }

        return tickCount > hold - 24 && !FireworkRocketTracker.hasNearbyPlayer(level, this);
    }

    public BlockPos getLauncherPos() {
        return launcherPos;
    }

    public boolean tryFireDaytimeFan() {
        if (daytimeFanFired) {
            return false;
        }

        daytimeFanFired = true;
        return true;
    }

    public boolean tryFireDaytimeBurst() {
        if (daytimeBurstFired) {
            return false;
        }

        daytimeBurstFired = true;
        return true;
    }

    public List<Spark> getSparks() {
        return sparks;
    }

    public void addSpark(Spark spark) {
        if (spark == null) {
            return;
        }

        int maxSparks = TheatricalExtraLightsConfig.getMaxSparksPerRocket();

        if (maxSparks > 0 && sparks.size() >= maxSparks) {
            return;
        }

        if (!effectGeneration || !hasLaunchData) {
            sparks.add(spark);
            return;
        }

        boolean launcherAnchored = preset == FireworkPreset.FIREWORK_FLAME_PROJECTOR;

        Vec3 sourcePivot = launcherAnchored
                ? localLauncherOrigin
                : new Vec3(getX(), getY(), getZ());

        Vec3 targetPivot = launcherAnchored
                ? launcherOrigin
                : new Vec3(getX(), getY(), getZ());

        Vec3 sourcePosition = new Vec3(spark.x, spark.y, spark.z);
        Vec3 worldPosition = targetPivot.add(
                transformMountVector(sourcePosition.subtract(sourcePivot))
        );

        Vec3 worldVelocity = transformMountVector(
                new Vec3(spark.vx, spark.vy, spark.vz)
        );

        double transformedFloor = spark.minFloorY;

        if (launcherAnchored && !Double.isNaN(spark.minFloorY)) {
            Vec3 sourceFloor = new Vec3(
                    sourcePivot.x,
                    spark.minFloorY,
                    sourcePivot.z
            );

            transformedFloor = targetPivot.add(
                    transformMountVector(sourceFloor.subtract(sourcePivot))
            ).y;
        }

        sparks.add(new Spark(
                worldPosition.x,
                worldPosition.y,
                worldPosition.z,
                worldVelocity.x,
                worldVelocity.y,
                worldVelocity.z,
                spark.color,
                spark.scale,
                spark.lifetime,
                spark.gravity,
                spark.drag,
                spark.trail,
                spark.strobe,
                spark.powder,
                transformedFloor
        ));
    }

    public void addEffectParticle(
            Level level,
            ParticleOptions particle,
            double x,
            double y,
            double z,
            double vx,
            double vy,
            double vz
    ) {
        if (level == null || particle == null) {
            return;
        }

        Vec3 position = new Vec3(x, y, z);
        Vec3 velocity = new Vec3(vx, vy, vz);

        if (effectGeneration && hasLaunchData) {
            Vec3 center = new Vec3(getX(), getY(), getZ());

            position = center.add(
                    transformMountVector(position.subtract(center))
            );

            velocity = transformMountVector(velocity);
        }

        level.addParticle(
                particle,
                position.x,
                position.y,
                position.z,
                velocity.x,
                velocity.y,
                velocity.z
        );
    }

    private static void writeVector(CompoundTag tag, String key, Vec3 value) {
        tag.putDouble(key + "X", value.x);
        tag.putDouble(key + "Y", value.y);
        tag.putDouble(key + "Z", value.z);
    }

    private static Vec3 readVector(CompoundTag tag, String key, Vec3 fallback) {
        if (!tag.contains(key + "X") || !tag.contains(key + "Y") || !tag.contains(key + "Z")) {
            return fallback;
        }

        return new Vec3(
                tag.getDouble(key + "X"),
                tag.getDouble(key + "Y"),
                tag.getDouble(key + "Z")
        );
    }

    private static void writeVector(FriendlyByteBuf buf, Vec3 value) {
        buf.writeDouble(value.x);
        buf.writeDouble(value.y);
        buf.writeDouble(value.z);
    }

    private static Vec3 readVector(FriendlyByteBuf buf) {
        return new Vec3(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble()
        );
    }

    private void writeLaunchData(CompoundTag tag) {
        tag.putBoolean("HasLaunchData", hasLaunchData);

        if (!hasLaunchData) {
            return;
        }

        writeVector(tag, "LocalLauncherOrigin", localLauncherOrigin);
        writeVector(tag, "LauncherOrigin", launcherOrigin);
        writeVector(tag, "LocalLaunchDirection", localLaunchDirection);
        writeVector(tag, "LocalLaunchRight", localLaunchRight);
        writeVector(tag, "LocalLaunchUp", localLaunchUp);
        writeVector(tag, "MountX", mountX);
        writeVector(tag, "MountY", mountY);
        writeVector(tag, "MountZ", mountZ);

        tag.putFloat("LaunchPowerMultiplier", launchPowerMultiplier);
    }

    private void readLaunchData(CompoundTag tag) {
        hasLaunchData = tag.getBoolean("HasLaunchData");

        if (!hasLaunchData) {
            return;
        }

        Vec3 fallbackOrigin = new Vec3(
                launcherPos.getX() + 0.5,
                launcherPos.getY() + 0.2,
                launcherPos.getZ() + 0.5
        );

        localLauncherOrigin = readVector(tag, "LocalLauncherOrigin", fallbackOrigin);
        launcherOrigin = readVector(tag, "LauncherOrigin", fallbackOrigin);

        localLaunchDirection = normalizeOr(
                readVector(tag, "LocalLaunchDirection", new Vec3(0.0, 1.0, 0.0)),
                new Vec3(0.0, 1.0, 0.0)
        );

        localLaunchRight = normalizeOr(
                readVector(tag, "LocalLaunchRight", perpendicularRight(localLaunchDirection)),
                perpendicularRight(localLaunchDirection)
        );

        localLaunchUp = normalizeOr(
                readVector(tag, "LocalLaunchUp", localLaunchRight.cross(localLaunchDirection)),
                localLaunchRight.cross(localLaunchDirection).normalize()
        );

        mountX = normalizeOr(readVector(tag, "MountX", new Vec3(1.0, 0.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
        mountY = normalizeOr(readVector(tag, "MountY", new Vec3(0.0, 1.0, 0.0)), new Vec3(0.0, 1.0, 0.0));
        mountZ = normalizeOr(readVector(tag, "MountZ", new Vec3(0.0, 0.0, 1.0)), new Vec3(0.0, 0.0, 1.0));

        launchPowerMultiplier = Mth.clamp(tag.getFloat("LaunchPowerMultiplier"), 0.0f, 10.0f);
    }

    private void writeLaunchData(FriendlyByteBuf buf) {
        buf.writeBoolean(hasLaunchData);

        if (!hasLaunchData) {
            return;
        }

        writeVector(buf, localLauncherOrigin);
        writeVector(buf, launcherOrigin);
        writeVector(buf, localLaunchDirection);
        writeVector(buf, localLaunchRight);
        writeVector(buf, localLaunchUp);
        writeVector(buf, mountX);
        writeVector(buf, mountY);
        writeVector(buf, mountZ);

        buf.writeFloat(launchPowerMultiplier);
    }

    private void readLaunchData(FriendlyByteBuf buf) {
        hasLaunchData = buf.readBoolean();

        if (!hasLaunchData) {
            return;
        }

        localLauncherOrigin = readVector(buf);
        launcherOrigin = readVector(buf);

        localLaunchDirection = normalizeOr(readVector(buf), new Vec3(0.0, 1.0, 0.0));
        localLaunchRight = normalizeOr(readVector(buf), perpendicularRight(localLaunchDirection));
        localLaunchUp = normalizeOr(
                readVector(buf),
                localLaunchRight.cross(localLaunchDirection).normalize()
        );

        mountX = normalizeOr(readVector(buf), new Vec3(1.0, 0.0, 0.0));
        mountY = normalizeOr(readVector(buf), new Vec3(0.0, 1.0, 0.0));
        mountZ = normalizeOr(readVector(buf), new Vec3(0.0, 0.0, 1.0));

        launchPowerMultiplier = Mth.clamp(buf.readFloat(), 0.0f, 10.0f);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DATA_EXPLODED, false);
        entityData.define(DATA_FADING, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        preset = FireworkPreset.byBlockId(tag.getString("Preset"));
        launcherPos = BlockPos.of(tag.getLong("LauncherPos"));
        life = tag.getInt("Life");
        burstTickIndex = tag.getInt("BurstTickIndex");
        fadeTicks = tag.getInt("FadeTicks");
        exploded = tag.getBoolean("Exploded");
        fading = tag.getBoolean("Fading");
        burstStarted = tag.getBoolean("BurstStarted");

        if (tag.contains("CustomColorCount")) {
            int count = Mth.clamp(tag.getInt("CustomColorCount"), 0, 256);
            customColors = new int[count];

            for (int i = 0; i < count; i++) {
                customColors[i] = tag.getInt("CustomColor" + i);
            }
        } else {
            customColors = null;
        }

        readLaunchData(tag);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("Preset", preset.getBlockId());
        tag.putLong("LauncherPos", launcherPos.asLong());
        tag.putInt("Life", life);
        tag.putInt("BurstTickIndex", burstTickIndex);
        tag.putInt("FadeTicks", fadeTicks);
        tag.putBoolean("Exploded", exploded);
        tag.putBoolean("Fading", fading);
        tag.putBoolean("BurstStarted", burstStarted);

        if (customColors != null) {
            tag.putInt("CustomColorCount", customColors.length);

            for (int i = 0; i < customColors.length; i++) {
                tag.putInt("CustomColor" + i, customColors[i]);
            }
        }

        writeLaunchData(tag);
    }

    @Override
    public void tick() {
        super.tick();

        BurstPattern pattern = preset.getPattern();
        boolean clientSide = level().isClientSide;

        if (tickCount > MAX_TOTAL_TICKS) {
            releaseLight();

            if (!clientSide) {
                discard();
            }

            return;
        }

        if (!clientSide && tickCount > pattern.getServerHoldTicks()) {
            releaseLight();
            discard();
            return;
        }

        if (!clientSide && level() instanceof ServerLevel serverLevel && shouldForceCleanup(serverLevel)) {
            releaseLight();
            discard();
            return;
        }

        if (clientSide) {
            syncVisualPhaseFromNetwork(pattern);
            tickClientLight();
            tickSparks();

            if (preset == FireworkPreset.PYRO_FAN_COMET && !exploded) {
                recordCometPath();
            }

            if (!exploded && !fading) {
                runEffectGeneration(() -> pattern.onFlightTick(this, random));

                if (pattern.isDaytimePowder()) {
                    FireworkSmokeEffects.trySpawnDaytimeLaunchPlume(this, random, life);
                    FireworkSmokeEffects.trySpawnDaytimeFlightTrail(this, random, life);
                } else if (!pattern.hasInvisibleFlight()) {
                    FireworkSmokeEffects.trySpawnFlightSmoke(this, random, life);
                    FireworkSmokeEffects.trySpawnPowderParticle(this, random, life);
                }
            } else if (exploded) {
                if (!burstStarted) {
                    runEffectGeneration(() -> pattern.onBurstStart(this, random));
                    burstStarted = true;
                }

                runEffectGeneration(() -> pattern.onBurstTick(this, random, burstTickIndex));
            } else {
                runEffectGeneration(() -> pattern.onFadeTick(this, random, fadeTicks));
            }
        }

        if (exploded) {
            burstTickIndex++;

            if (clientSide && burstTickIndex >= pattern.getBurstDuration()) {
                sparks.removeIf(Spark::isDead);

                if (sparks.isEmpty() || burstTickIndex >= pattern.getBurstDuration() + 80) {
                    sparks.clear();
                    releaseLight();
                }
            }

            return;
        }

        if (fading) {
            tickFadeMotion(pattern);

            if (clientSide) {
                fadeTicks--;
                sparks.removeIf(Spark::isDead);

                int emberEnd = -pattern.getCometEmberTicks();

                if (fadeTicks <= emberEnd && sparks.isEmpty()) {
                    releaseLight();
                }
            }

            return;
        }

        life++;

        Vec3 motion = super.getDeltaMovement();
        double drag = pattern.getDrag();
        double gravity = pattern.getGravity();
        double wobble = pattern.getFlightWobble();
        double wx = 0.0;
        double wz = 0.0;

        if (wobble > 0.0 && life > 5) {
            double phase = life * 0.25 + getId() * 0.7;
            wx = Math.sin(phase) * wobble;
            wz = Math.cos(phase * 0.83 + getId() * 0.31) * wobble;
        }

        setDeltaMovement(
                motion.x * drag + wx,
                (motion.y - gravity) * drag,
                motion.z * drag + wz
        );

        move(MoverType.SELF, super.getDeltaMovement());

        boolean reachedApex = !pattern.continuesAfterApex()
                && super.getDeltaMovement().y <= 0.0
                && life > 10;

        boolean endFlight = life >= pattern.getFlightLifetime() || reachedApex;

        if (endFlight) {
            if (clientSide) {
                beginClientEndPhase(pattern);
            } else {
                triggerEnd();
            }
        }
    }

    private void beginClientEndPhase(BurstPattern pattern) {
        if (exploded || fading) {
            return;
        }

        if (pattern.isBurst()) {
            exploded = true;
            fading = false;
            burstTickIndex = 0;
            burstStarted = false;
            setDeltaMovement(Vec3.ZERO);
        } else if (pattern.getCometFadeTicks() > 0) {
            beginFadePhase(pattern);
        }
    }

    private void beginFadePhase(BurstPattern pattern) {
        fading = true;
        exploded = false;
        fadeTicks = pattern.getCometFadeTicks();

        if (pattern.getFadeDescentBlocks() > 0.0) {
            fadeStartY = getY();
        }
    }

    private void tickFadeMotion(BurstPattern pattern) {
        Vec3 fadeMotion = super.getDeltaMovement();
        double fadeDrag = 0.94;
        double maxDescent = pattern.getFadeDescentBlocks();

        if (maxDescent > 0.0) {
            if (Double.isNaN(fadeStartY)) {
                fadeStartY = getY();
            }

            int totalFade = pattern.getCometFadeTicks();
            int elapsed = totalFade - fadeTicks;

            float progress = Math.min(
                    1.0f,
                    Math.max(0.0f, elapsed / (float) Math.max(1, totalFade))
            );

            double minY = fadeStartY - maxDescent;
            double targetY = fadeStartY - maxDescent * progress;

            setPos(getX(), Math.max(minY, targetY), getZ());
            setDeltaMovement(fadeMotion.x * fadeDrag, 0.0, fadeMotion.z * fadeDrag);
            return;
        }

        setDeltaMovement(
                fadeMotion.x * fadeDrag,
                fadeMotion.y * fadeDrag - 0.025,
                fadeMotion.z * fadeDrag
        );

        move(MoverType.SELF, super.getDeltaMovement());
    }

    @Override
    public void lerpTo(
            double x,
            double y,
            double z,
            float yRot,
            float xRot,
            int steps,
            boolean teleport
    ) {
        if (level().isClientSide) {
            if (teleport) {
                setPos(x, y, z);
            }
            return;
        }

        super.lerpTo(x, y, z, yRot, xRot, steps, teleport);
    }

    private void syncVisualPhaseFromNetwork(BurstPattern pattern) {
        boolean syncedExploded = entityData.get(DATA_EXPLODED);
        boolean syncedFading = entityData.get(DATA_FADING);

        if (syncedExploded) {
            if (!exploded) {
                burstTickIndex = 0;
                burstStarted = false;
                setDeltaMovement(Vec3.ZERO);
            }

            exploded = true;
            fading = false;
            return;
        }

        if (syncedFading) {
            if (!fading) {
                beginFadePhase(pattern);
            }

            fading = true;
            exploded = false;
        }
    }

    private void setSyncedExploded() {
        exploded = true;
        fading = false;
        burstTickIndex = 0;
        setDeltaMovement(Vec3.ZERO);
        entityData.set(DATA_EXPLODED, true);
        entityData.set(DATA_FADING, false);
    }

    private void setSyncedFading(BurstPattern pattern) {
        beginFadePhase(pattern);
        entityData.set(DATA_FADING, true);
        entityData.set(DATA_EXPLODED, false);
    }

    private void recordCometPath() {
        cometPathHistory.add(new Vec3(getX(), getY(), getZ()));

        int maxSamples = 48;

        if (cometPathHistory.size() > maxSamples) {
            cometPathHistory.subList(
                    0,
                    cometPathHistory.size() - maxSamples
            ).clear();
        }
    }

    private void tickSparks() {
        for (Spark spark : sparks) {
            spark.tick(level());
        }

        sparks.removeIf(Spark::isDead);
    }

    private void triggerEnd() {
        if (exploded || fading) {
            return;
        }

        BurstPattern pattern = preset.getPattern();

        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        if (pattern.isBurst()) {
            if (!pattern.isDaytimePowder()) {
                serverLevel.playSound(
                        null,
                        getX(),
                        getY(),
                        getZ(),
                        SoundEvents.FIREWORK_ROCKET_BLAST,
                        SoundSource.BLOCKS,
                        1.0f,
                        0.95f + random.nextFloat() * 0.1f
                );

                if (pattern.hasCrackleSound()) {
                    serverLevel.playSound(
                            null,
                            getX(),
                            getY(),
                            getZ(),
                            SoundEvents.FIREWORK_ROCKET_TWINKLE,
                            SoundSource.BLOCKS,
                            0.9f,
                            0.9f + random.nextFloat() * 0.2f
                    );
                }
            }

            setSyncedExploded();
        } else if (pattern.getCometFadeTicks() > 0) {
            serverLevel.playSound(
                    null,
                    getX(),
                    getY(),
                    getZ(),
                    SoundEvents.FIREWORK_ROCKET_BLAST_FAR,
                    SoundSource.BLOCKS,
                    0.4f,
                    1.1f + random.nextFloat() * 0.15f
            );

            setSyncedFading(pattern);
        } else {
            discard();
        }
    }

    private void tickClientLight() {
        if (isRemoved()) {
            releaseLight();
            return;
        }

        if (getLightLuminance() > 0) {
            FireworkLightCompat.sync(this);
            shimmerLightRegistered = true;
        } else if (shimmerLightRegistered) {
            releaseLight();
        }
    }

    private void releaseLight() {
        if (!shimmerLightRegistered) {
            return;
        }

        FireworkLightCompat.remove(this);
        shimmerLightRegistered = false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkManager.createAddEntityPacket(this);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double max = FireworkRenderDistances.effectiveClientRenderBlocks();
        return distance < max * max;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        AABB bounds = getBoundingBox().inflate(4.0);

        if (preset == FireworkPreset.PYRO_FAN_COMET) {
            Vec3 origin = getWorldLauncherOrigin();

            bounds = bounds.minmax(new AABB(
                    origin.x,
                    origin.y,
                    origin.z,
                    getX(),
                    getY(),
                    getZ()
            )).inflate(6.0);
        }

        if (level().isClientSide && !sparks.isEmpty()) {
            for (Spark spark : sparks) {
                bounds = bounds.minmax(new AABB(
                        spark.x - 2.5,
                        spark.y - 2.5,
                        spark.z - 2.5,
                        spark.x + 2.5,
                        spark.y + 2.5,
                        spark.z + 2.5
                ));
            }

            bounds = bounds.inflate(12.0);
        }

        return bounds;
    }

    @Override
    public void saveAdditionalSpawnData(FriendlyByteBuf buf) {
        buf.writeUtf(preset.getBlockId());
        buf.writeBlockPos(launcherPos);
        buf.writeBoolean(exploded);
        buf.writeBoolean(fading);
        buf.writeInt(burstTickIndex);
        buf.writeInt(fadeTicks);
        buf.writeBoolean(customColors != null);

        if (customColors != null) {
            buf.writeVarInt(customColors.length);

            for (int color : customColors) {
                buf.writeInt(color);
            }
        }

        writeLaunchData(buf);
    }

    @Override
    public void loadAdditionalSpawnData(FriendlyByteBuf buf) {
        preset = FireworkPreset.byBlockId(buf.readUtf());
        launcherPos = buf.readBlockPos();
        exploded = buf.readBoolean();
        fading = buf.readBoolean();
        burstTickIndex = buf.readInt();
        fadeTicks = buf.readInt();

        if (buf.readBoolean()) {
            int count = Mth.clamp(buf.readVarInt(), 0, 256);
            customColors = new int[count];

            for (int i = 0; i < count; i++) {
                customColors[i] = buf.readInt();
            }
        } else {
            customColors = null;
        }

        readLaunchData(buf);

        entityData.set(DATA_EXPLODED, exploded);
        entityData.set(DATA_FADING, fading);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level().isClientSide && preset == FireworkPreset.PYRO_FAN_COMET) {
            DetachedPyroSparks.adoptComet(
                    new ArrayList<>(sparks),
                    new ArrayList<>(cometPathHistory),
                    getX(),
                    getY(),
                    getZ(),
                    getLaunchColor(),
                    getCometVisualStrength(0.0f)
            );

            cometPathHistory.clear();
        }

        if (!level().isClientSide && level() instanceof ServerLevel serverLevel) {
            FireworkRocketTracker.onRemoved(serverLevel);
        }

        releaseLight();
        FireworkLightCompat.remove(this);
        shimmerLightRegistered = false;

        super.remove(reason);
    }

    @Override
    public BlockPos getOwnerPos() {
        UUID uuid = getUUID();
        long combined = uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits();

        int x = (int) (combined & 0xFFFF) - 32768;
        int y = 4096 + (int) ((combined >> 16) & 0x3FF);
        int z = (int) ((combined >> 28) & 0xFFFF) - 32768;

        return new BlockPos(x, y, z);
    }

    @Override
    public Vector3f getLightPos() {
        return new Vector3f(
                (float) getX(),
                (float) getY(),
                (float) getZ()
        );
    }

    @Override
    public Level getLightWorld() {
        return level();
    }

    @Override
    public void resetLight() {
    }

    @Override
    public int getLightLuminance() {
        if (!level().isClientSide || !TheatricalExtraLightsConfig.isFireworkDynamicLightEnabled()) {
            return 0;
        }

        BurstPattern pattern = preset.getPattern();

        if (exploded) {
            return pattern.getBurstLuminance(burstTickIndex);
        }

        if (fading) {
            return 0;
        }

        return pattern.getFlightLuminance();
    }

    @Override
    public void lightTick() {
    }

    @Override
    public boolean shouldUpdateLight() {
        return false;
    }

    @Override
    public boolean updateDynamicLight(net.minecraft.client.renderer.LevelRenderer renderer) {
        return false;
    }

    @Override
    public void scheduleTrackedChunksRebuild(net.minecraft.client.renderer.LevelRenderer renderer) {
    }

    @Override
    public int getLightColour() {
        int color = getLaunchColor();
        int luminance = getLightLuminance();
        int intensity = luminance <= 0 ? 0 : luminance * 10;
        return (intensity << 24) | color;
    }

    @Override
    public float getLightSpread() {
        BurstPattern pattern = preset.getPattern();

        if (exploded) {
            return pattern.getBurstLightSpread(burstTickIndex);
        }

        if (fading) {
            return 0.0f;
        }

        return pattern.getFlightLightSpread();
    }
}