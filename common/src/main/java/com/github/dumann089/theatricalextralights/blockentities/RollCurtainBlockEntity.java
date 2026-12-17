
package com.github.dumann089.theatricalextralights.blockentities;

import com.github.dumann089.theatricalextralights.fixtures.Fixtures;
import com.github.dumann089.theatricalextralights.util.BlockEntitySync;
import dev.imabad.theatrical.api.Fixture;
import dev.imabad.theatrical.blockentities.light.BaseLightBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RollCurtainBlockEntity extends ExtraLightsLightBlockEntity {
    public enum TransitionMode {
        ROLL,
        WIPE
    }

    public static final int DMX_CHANNELS = 3;
    public static final int MAX_IMAGES = 64;
    public static final float MAX_CURTAIN_WIDTH = 64.0F;
    public static final float MAX_CURTAIN_HEIGHT = 128.0F;

    private final List<String> images = new ArrayList<>();

    private float panelWidth = 1.5F;
    private float curtainHeight = 5.0F;
    private float travelSeconds = 3.0F;

    private TransitionMode transitionMode = TransitionMode.ROLL;

    private int lastCueDmx;
    private int lastPositionDmx;
    private int lastSpeedDmx;

    private int cueIndex;
    private int pendingCue;
    private boolean cueChangePending;

    private boolean wipeTransitionActive;
    private int transitionFromCue;
    private int transitionToCue;
    private int wipeTargetCue;

    private float transitionProgress;
    private float previousTransitionProgress;

    private float deployment;
    private float previousDeployment;
    private float targetDeployment;
    private float dmxSpeed;

    private boolean clientMotionInitialized;
    private int saveTickCounter;

    public RollCurtainBlockEntity(BlockPos pos, BlockState state) {
        this(BlockEntities.ROLL_CURTAIN.get(), pos, state);
    }

    public RollCurtainBlockEntity(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(type, pos, state);
        setChannelCount(DMX_CHANNELS);
    }

    public static void tick(
            Level level,
            BlockPos pos,
            BlockState state,
            RollCurtainBlockEntity blockEntity
    ) {
        BaseLightBlockEntity.tick(level, pos, state, blockEntity);
        blockEntity.tickCurtain();
    }


    @Override
    public void consume(byte[] dmxValues) {
        if (level == null || level.isClientSide || dmxValues == null) {
            return;
        }

        int start = getChannelStart() > 0 ? getChannelStart() - 1 : 0;

        if (start + DMX_CHANNELS > dmxValues.length) {
            return;
        }

        int incomingCue = Byte.toUnsignedInt(dmxValues[start]);
        int incomingPosition = Byte.toUnsignedInt(dmxValues[start + 1]);
        int incomingSpeed = Byte.toUnsignedInt(dmxValues[start + 2]);

        boolean changed = false;

        // Channel 1: zero preserves the last image cue.
        if (incomingCue > 0 && incomingCue != lastCueDmx) {
            lastCueDmx = incomingCue;
            changed = true;

            if (!images.isEmpty()) {
                int requestedCue = Mth.clamp(
                        lastCueDmx * images.size() / 256,
                        0,
                        images.size() - 1
                );

                if (transitionMode == TransitionMode.WIPE) {
                    changed |= handleWipeCue(requestedCue);
                } else {
                    changed |= handleRollCue(requestedCue);
                }
            }
        }

        // Channel 2: zero preserves the last deployment command.
        if (incomingPosition > 0 && incomingPosition != lastPositionDmx) {
            lastPositionDmx = incomingPosition;

            float newDeployment = (lastPositionDmx - 1) / 254.0F;
            newDeployment = Mth.clamp(newDeployment, 0.0F, 1.0F);

            if (Math.abs(targetDeployment - newDeployment) > 0.0001F) {
                targetDeployment = newDeployment;
            }

            changed = true;
        }

        // Channel 3: zero preserves the last motor speed.
        if (incomingSpeed > 0 && incomingSpeed != lastSpeedDmx) {
            lastSpeedDmx = incomingSpeed;

            float newSpeed = lastSpeedDmx / 255.0F;

            if (Math.abs(dmxSpeed - newSpeed) > 0.0001F) {
                dmxSpeed = newSpeed;
            }

            changed = true;
        }

        // No timeout and no fallback to image 1 or deployment zero.
        if (changed) {
            syncState();
        }
    }

    private boolean handleRollCue(int requestedCue) {
        boolean changed = false;

        if (wipeTransitionActive) {
            cueIndex = transitionToCue;
            wipeTransitionActive = false;
            transitionFromCue = cueIndex;
            transitionToCue = cueIndex;
            transitionProgress = 0.0F;
            previousTransitionProgress = 0.0F;
            pendingCue = cueIndex;
            wipeTargetCue = cueIndex;
            changed = true;
        }

        if (requestedCue == cueIndex) {
            if (cueChangePending) {
                cueChangePending = false;
                pendingCue = cueIndex;
                changed = true;
            }
        } else if (!cueChangePending || pendingCue != requestedCue) {
            pendingCue = requestedCue;
            cueChangePending = true;
            changed = true;
        }

        return changed;
    }

    private boolean handleWipeCue(int requestedCue) {
        if (cueChangePending) {
            cueChangePending = false;
            pendingCue = cueIndex;
        }

        if (wipeTargetCue == requestedCue) {
            if (!wipeTransitionActive && cueIndex != wipeTargetCue) {
                return beginNextWipeStep();
            }
            return false;
        }

        wipeTargetCue = requestedCue;

        if (!wipeTransitionActive) {
            beginNextWipeStep();
        }

        return true;
    }

    private boolean beginNextWipeStep() {
        if (images.isEmpty()) {
            wipeTransitionActive = false;
            transitionFromCue = 0;
            transitionToCue = 0;
            transitionProgress = 0.0F;
            previousTransitionProgress = 0.0F;
            return false;
        }

        if (cueIndex == wipeTargetCue) {
            wipeTransitionActive = false;
            transitionFromCue = cueIndex;
            transitionToCue = cueIndex;
            transitionProgress = 0.0F;
            previousTransitionProgress = 0.0F;
            return false;
        }

        transitionFromCue = cueIndex;
        transitionToCue = cueIndex + Integer.signum(wipeTargetCue - cueIndex);

        transitionProgress = 0.0F;
        previousTransitionProgress = 0.0F;
        wipeTransitionActive = true;

        return true;
    }

    private void finishWipeStep() {
        cueIndex = transitionToCue;
        wipeTransitionActive = false;

        if (cueIndex != wipeTargetCue) {
            beginNextWipeStep();
        } else {
            transitionFromCue = cueIndex;
            transitionToCue = cueIndex;
            transitionProgress = 0.0F;
            previousTransitionProgress = 0.0F;
        }
    }

    private void tickCurtain() {
        if (level == null) {
            return;
        }

        previousDeployment = deployment;
        previousTransitionProgress = transitionProgress;

        float step = 1.0F / Math.max(
                1.0F,
                getEffectiveTravelSeconds() * 20.0F
        );

        boolean changed = false;
        boolean phaseChanged = false;
        boolean arrivedAtDeploymentTarget = false;

        float destination = transitionMode == TransitionMode.ROLL
                && cueChangePending
                ? 0.0F
                : targetDeployment;

        float nextDeployment = Mth.approach(
                deployment,
                destination,
                step
        );

        if (Math.abs(nextDeployment - deployment) > 0.00001F) {
            deployment = Mth.clamp(nextDeployment, 0.0F, 1.0F);
            changed = true;
        }

        if (Math.abs(deployment - destination) <= 0.0001F) {
            arrivedAtDeploymentTarget =
                    Math.abs(previousDeployment - deployment) > 0.00001F;
        }

        if (transitionMode == TransitionMode.ROLL
                && cueChangePending
                && deployment <= 0.0001F) {
            cueIndex = Mth.clamp(
                    pendingCue,
                    0,
                    Math.max(0, images.size() - 1)
            );

            pendingCue = cueIndex;
            cueChangePending = false;
            phaseChanged = true;
            changed = true;
        }

        if (transitionMode == TransitionMode.WIPE && wipeTransitionActive) {
            float nextProgress = Mth.approach(
                    transitionProgress,
                    1.0F,
                    step
            );

            if (Math.abs(nextProgress - transitionProgress) > 0.00001F) {
                transitionProgress = Mth.clamp(
                        nextProgress,
                        0.0F,
                        1.0F
                );
                changed = true;
            }

            if (transitionProgress >= 0.9999F) {
                finishWipeStep();
                phaseChanged = true;
                changed = true;
            }
        }

        if (!level.isClientSide && changed) {
            saveTickCounter++;

            if (phaseChanged
                    || arrivedAtDeploymentTarget
                    || saveTickCounter >= 20) {
                saveTickCounter = 0;
                setChanged();
            }
        }

        if (!level.isClientSide && phaseChanged
                && level instanceof ServerLevel) {
            BlockEntitySync.sendData(this);
        }
    }

    private float getEffectiveTravelSeconds() {
        float slow = travelSeconds * 2.0F;
        float fast = Math.max(0.25F, travelSeconds * 0.25F);

        return Mth.clamp(
                Mth.lerp(dmxSpeed, slow, fast),
                0.25F,
                40.0F
        );
    }

    private void syncState() {
        if (level == null || level.isClientSide) {
            return;
        }

        setChanged();
        BlockEntitySync.sendData(this);
    }

    public void applySettings(
            int ignoredCurtainCount,
            float width,
            float height,
            float seconds
    ) {
        applySettings(width, height, seconds);
    }

    public void applySettings(float width, float height, float seconds) {
        float newWidth = Mth.clamp(width, 0.5F, MAX_CURTAIN_WIDTH);
        float newHeight = Mth.clamp(height, 0.5F, MAX_CURTAIN_HEIGHT);
        float newSeconds = Mth.clamp(seconds, 0.5F, 20.0F);

        if (Math.abs(panelWidth - newWidth) < 0.001F
                && Math.abs(curtainHeight - newHeight) < 0.001F
                && Math.abs(travelSeconds - newSeconds) < 0.001F) {
            return;
        }

        panelWidth = newWidth;
        curtainHeight = newHeight;
        travelSeconds = newSeconds;

        syncState();
    }

    public void setTransitionMode(TransitionMode mode) {
        if (mode == null || mode == transitionMode) {
            return;
        }

        if (mode == TransitionMode.WIPE) {
            int requestedCue = cueChangePending ? pendingCue : cueIndex;

            transitionMode = TransitionMode.WIPE;
            cueChangePending = false;
            pendingCue = cueIndex;
            wipeTargetCue = requestedCue;
            wipeTransitionActive = false;

            beginNextWipeStep();
        } else {
            if (wipeTransitionActive) {
                cueIndex = transitionToCue;
            }

            int requestedCue = wipeTargetCue;

            transitionMode = TransitionMode.ROLL;
            wipeTransitionActive = false;
            transitionFromCue = cueIndex;
            transitionToCue = cueIndex;
            transitionProgress = 0.0F;
            previousTransitionProgress = 0.0F;

            pendingCue = requestedCue;
            cueChangePending = pendingCue != cueIndex;
            wipeTargetCue = cueIndex;
        }

        syncState();
    }

    public TransitionMode getTransitionMode() {
        return transitionMode;
    }

    public boolean isWipeTransitionActive() {
        return wipeTransitionActive;
    }

    public float getWipeTransitionProgress(float partialTick) {
        return Mth.clamp(
                Mth.lerp(
                        partialTick,
                        previousTransitionProgress,
                        transitionProgress
                ),
                0.0F,
                1.0F
        );
    }

    public String getWipeFromImage() {
        return getImageAt(transitionFromCue);
    }

    public String getWipeToImage() {
        return getImageAt(transitionToCue);
    }

    public boolean addImageFile(String filename) {
        if (level == null || level.isClientSide || !isValidImageName(filename)) {
            return false;
        }

        if (images.contains(filename) || images.size() >= MAX_IMAGES) {
            return false;
        }

        images.add(filename);

        if (images.size() == 1) {
            cueIndex = 0;
            pendingCue = 0;
            wipeTargetCue = 0;
            transitionFromCue = 0;
            transitionToCue = 0;
        }

        syncState();
        return true;
    }

    public void setImageOrder(List<String> requestedOrder) {
        if (level == null || level.isClientSide
                || requestedOrder == null
                || requestedOrder.size() > MAX_IMAGES) {
            return;
        }

        String currentImage = getCurrentImage();
        String pendingImage = cueChangePending ? getImageAt(pendingCue) : null;
        String wipeTargetImage = getImageAt(wipeTargetCue);
        String wipeFromImage = wipeTransitionActive ? getWipeFromImage() : null;
        String wipeToImage = wipeTransitionActive ? getWipeToImage() : null;

        List<String> reordered = new ArrayList<>();
        Set<String> used = new HashSet<>();

        for (String filename : requestedOrder) {
            if (isValidImageName(filename)
                    && images.contains(filename)
                    && used.add(filename)) {
                reordered.add(filename);
            }
        }

        if (reordered.equals(images)) {
            return;
        }

        images.clear();
        images.addAll(reordered);

        cueIndex = indexOfImage(currentImage, 0);
        pendingCue = indexOfImage(pendingImage, cueIndex);
        wipeTargetCue = indexOfImage(wipeTargetImage, cueIndex);

        if (cueChangePending && pendingImage == null) {
            cueChangePending = false;
            pendingCue = cueIndex;
        }

        if (wipeTransitionActive) {
            int newFrom = indexOfImage(wipeFromImage, -1);
            int newTo = indexOfImage(wipeToImage, -1);

            if (newFrom >= 0 && newTo >= 0) {
                transitionFromCue = newFrom;
                transitionToCue = newTo;
            } else {
                wipeTransitionActive = false;
                transitionFromCue = cueIndex;
                transitionToCue = cueIndex;
                transitionProgress = 0.0F;
                previousTransitionProgress = 0.0F;
            }
        } else {
            transitionFromCue = cueIndex;
            transitionToCue = cueIndex;
        }

        if (images.isEmpty()) {
            cueIndex = 0;
            pendingCue = 0;
            wipeTargetCue = 0;
            cueChangePending = false;
            wipeTransitionActive = false;
            transitionFromCue = 0;
            transitionToCue = 0;
            transitionProgress = 0.0F;
            previousTransitionProgress = 0.0F;
        } else if (transitionMode == TransitionMode.WIPE
                && !wipeTransitionActive
                && cueIndex != wipeTargetCue) {
            beginNextWipeStep();
        }

        syncState();
    }

    private int indexOfImage(String filename, int fallback) {
        if (filename == null) {
            return fallback;
        }

        int index = images.indexOf(filename);
        return index >= 0 ? index : fallback;
    }

    public static boolean isValidImageName(String filename) {
        return filename != null
                && filename.matches("[A-Za-z0-9_.-]{1,128}\\.png");
    }

    public List<String> getImages() {
        return List.copyOf(images);
    }

    public String getImageAt(int index) {
        return index >= 0 && index < images.size()
                ? images.get(index)
                : null;
    }

    public String getCurrentImage() {
        return getImageAt(cueIndex);
    }

    public String getCurrentPanelImage(int ignoredPanelIndex) {
        return getCurrentImage();
    }

    public int getCueIndex() {
        return cueIndex;
    }

    public float getPanelWidth() {
        return panelWidth;
    }

    public float getCurtainHeight() {
        return curtainHeight;
    }

    public float getTravelSeconds() {
        return travelSeconds;
    }

    public float getDeployment(float partialTick) {
        return Mth.lerp(partialTick, previousDeployment, deployment);
    }

    public int getLastCueDmx() {
        return lastCueDmx;
    }

    public int getLastPositionDmx() {
        return lastPositionDmx;
    }

    public int getLastSpeedDmx() {
        return lastSpeedDmx;
    }

    @Override
    public int getLightLuminance() {
        return 0;
    }

    @Override
    public AABB getRenderBoundingBox() {
        BlockPos pos = getBlockPos();
        float horizontal = panelWidth * 0.5F + 1.0F;

        return new AABB(
                pos.getX() + 0.5F - horizontal,
                pos.getY() - curtainHeight - 1.0F,
                pos.getZ() + 0.5F - horizontal,
                pos.getX() + 0.5F + horizontal,
                pos.getY() + 2.0F,
                pos.getZ() + 0.5F + horizontal
        );
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        tag.putBoolean("CurtainCommandSync", true);
        return tag;
    }

    @Override
    public void write(CompoundTag tag) {
        super.write(tag);

        tag.putFloat("CurtainWidth", panelWidth);
        tag.putFloat("CurtainHeight", curtainHeight);
        tag.putFloat("TravelSeconds", travelSeconds);

        tag.putString("TransitionMode", transitionMode.name());

        tag.putInt("LastCueDmx", lastCueDmx);
        tag.putInt("LastPositionDmx", lastPositionDmx);
        tag.putInt("LastSpeedDmx", lastSpeedDmx);

        tag.putInt("CueIndex", cueIndex);
        tag.putInt("PendingCue", pendingCue);
        tag.putBoolean("CueChangePending", cueChangePending);

        tag.putBoolean("WipeTransitionActive", wipeTransitionActive);
        tag.putInt("TransitionFromCue", transitionFromCue);
        tag.putInt("TransitionToCue", transitionToCue);
        tag.putInt("WipeTargetCue", wipeTargetCue);

        tag.putFloat("TransitionProgress", transitionProgress);

        tag.putFloat("Deployment", deployment);
        tag.putFloat("PreviousDeployment", previousDeployment);
        tag.putFloat("TargetDeployment", targetDeployment);
        tag.putFloat("DmxSpeed", dmxSpeed);

        ListTag imageList = new ListTag();

        for (String image : images) {
            imageList.add(StringTag.valueOf(image));
        }

        tag.put("Images", imageList);
    }

    @Override
    public void read(CompoundTag tag) {
        boolean preserveClientMotion =
                level != null
                        && level.isClientSide
                        && clientMotionInitialized
                        && tag.getBoolean("CurtainCommandSync");

        float localDeployment = deployment;
        float localPreviousDeployment = previousDeployment;
        float localTransitionProgress = transitionProgress;
        float localPreviousTransitionProgress = previousTransitionProgress;

        boolean localWipeActive = wipeTransitionActive;
        int localWipeFrom = transitionFromCue;
        int localWipeTo = transitionToCue;

        super.read(tag);

        panelWidth = Mth.clamp(
                tag.contains("CurtainWidth") ? tag.getFloat("CurtainWidth") : 1.5F,
                0.5F,
                MAX_CURTAIN_WIDTH
        );

        curtainHeight = Mth.clamp(
                tag.contains("CurtainHeight") ? tag.getFloat("CurtainHeight") : 5.0F,
                0.5F,
                MAX_CURTAIN_HEIGHT
        );

        travelSeconds = Mth.clamp(
                tag.contains("TravelSeconds") ? tag.getFloat("TravelSeconds") : 3.0F,
                0.5F,
                20.0F
        );

        try {
            transitionMode = TransitionMode.valueOf(
                    tag.getString("TransitionMode")
            );
        } catch (IllegalArgumentException exception) {
            transitionMode = TransitionMode.ROLL;
        }

        lastCueDmx = Mth.clamp(tag.getInt("LastCueDmx"), 0, 255);
        lastPositionDmx = Mth.clamp(tag.getInt("LastPositionDmx"), 0, 255);
        lastSpeedDmx = Mth.clamp(tag.getInt("LastSpeedDmx"), 0, 255);

        images.clear();

        ListTag imageList = tag.getList("Images", 8);
        Set<String> unique = new HashSet<>();

        for (int i = 0; i < imageList.size() && images.size() < MAX_IMAGES; i++) {
            String filename = imageList.getString(i);

            if (isValidImageName(filename) && unique.add(filename)) {
                images.add(filename);
            }
        }

        cueIndex = Mth.clamp(
                tag.getInt("CueIndex"),
                0,
                Math.max(0, images.size() - 1)
        );

        pendingCue = Mth.clamp(
                tag.getInt("PendingCue"),
                0,
                Math.max(0, images.size() - 1)
        );

        cueChangePending = tag.getBoolean("CueChangePending") && !images.isEmpty();

        wipeTransitionActive =
                tag.getBoolean("WipeTransitionActive") && !images.isEmpty();

        transitionFromCue = Mth.clamp(
                tag.getInt("TransitionFromCue"),
                0,
                Math.max(0, images.size() - 1)
        );

        transitionToCue = Mth.clamp(
                tag.getInt("TransitionToCue"),
                0,
                Math.max(0, images.size() - 1)
        );

        wipeTargetCue = Mth.clamp(
                tag.getInt("WipeTargetCue"),
                0,
                Math.max(0, images.size() - 1)
        );

        transitionProgress = Mth.clamp(
                tag.getFloat("TransitionProgress"),
                0.0F,
                1.0F
        );

        previousTransitionProgress = transitionProgress;

        deployment = Mth.clamp(
                tag.getFloat("Deployment"),
                0.0F,
                1.0F
        );

        previousDeployment = Mth.clamp(
                tag.getFloat("PreviousDeployment"),
                0.0F,
                1.0F
        );

        targetDeployment = Mth.clamp(
                tag.getFloat("TargetDeployment"),
                0.0F,
                1.0F
        );

        dmxSpeed = Mth.clamp(
                tag.getFloat("DmxSpeed"),
                0.0F,
                1.0F
        );

        if (images.isEmpty()) {
            cueIndex = 0;
            pendingCue = 0;
            wipeTargetCue = 0;
            cueChangePending = false;
            wipeTransitionActive = false;
            transitionFromCue = 0;
            transitionToCue = 0;
            transitionProgress = 0.0F;
            previousTransitionProgress = 0.0F;
        }

        if (wipeTransitionActive
                && (transitionFromCue >= images.size()
                || transitionToCue >= images.size())) {
            wipeTransitionActive = false;
            transitionFromCue = cueIndex;
            transitionToCue = cueIndex;
            transitionProgress = 0.0F;
            previousTransitionProgress = 0.0F;
        }

        if (preserveClientMotion) {
            deployment = localDeployment;
            previousDeployment = localPreviousDeployment;

            boolean sameWipeStep =
                    localWipeActive
                            && wipeTransitionActive
                            && localWipeFrom == transitionFromCue
                            && localWipeTo == transitionToCue;

            if (sameWipeStep) {
                transitionProgress = localTransitionProgress;
                previousTransitionProgress = localPreviousTransitionProgress;
            }
        }

        if (level != null && level.isClientSide) {
            clientMotionInitialized = true;
        }

        setChannelCount(DMX_CHANNELS);
    }

    @Override
    public Fixture getFixture() {
        return Fixtures.ROLL_CURTAIN.get();
    }

    @Override
    public ResourceLocation getFixtureId() {
        return Fixtures.ROLL_CURTAIN.getId();
    }

    @Override
    public int getActivePersonality() {
        return 0;
    }

    @Override
    public int getDeviceTypeId() {
        return 0x02;
    }

    @Override
    public String getModelName() {
        return "Roll Curtain";
    }

    @Override
    public String getTranslationKey() {
        return "block.theatricalextralights.roll_curtain";
    }
}
