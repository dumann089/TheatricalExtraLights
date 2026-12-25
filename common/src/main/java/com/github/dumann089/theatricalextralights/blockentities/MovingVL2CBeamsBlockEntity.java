
package com.github.dumann089.theatricalextralights.blockentities;

import com.github.dumann089.theatricalextralights.blocks.MovingVL2CBlock;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasColorWheel;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasFramingShutters;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasGobo;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasPersonality;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasProfileHead;
import com.github.dumann089.theatricalextralights.client.StrobeRenderHelper;
import com.github.dumann089.theatricalextralights.client.colorwheel.ColorWheelLibrary;
import com.github.dumann089.theatricalextralights.client.gobo.GoboLibrary;
import com.github.dumann089.theatricalextralights.client.gobo.GoboWheelAnimator;
import com.github.dumann089.theatricalextralights.fixtures.ColorWheelHeadChannels;
import com.github.dumann089.theatricalextralights.fixtures.Fixtures;
import com.github.dumann089.theatricalextralights.fixtures.FramingShutterChannels;
import com.github.dumann089.theatricalextralights.fixtures.ProfileHeadChannels;
import com.github.dumann089.theatricalextralights.util.BlockEntitySync;
import com.github.dumann089.theatricalextralights.util.DmxShutterStrobeHelper;
import com.github.dumann089.theatricalextralights.util.DmxStrobeFixture;
import com.github.dumann089.theatricalextralights.util.FramingShutterState;
import com.github.dumann089.theatricalextralights.util.ProfileHeadState;
import dev.imabad.theatrical.api.Fixture;
import dev.imabad.theatrical.api.dmx.DMXPersonality;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MovingVL2CBeamsBlockEntity extends ExtraLightsLightBlockEntity
        implements HasGobo, HasPersonality, HasFramingShutters,
        HasProfileHead, HasColorWheel, DmxStrobeFixture {

    private static final Map<Integer, Integer> GOBO_INDEX_CACHE = new HashMap<>();

    private int gobo = 0;
    /** Valor DMX bruto (0..255) do canal do gobo; -1 até chegar o primeiro valor. */
    private int goboRaw = -1;
    private int prevGobo = 0;
    private int zoom = 0;
    private int prevZoom = 0;
    private int goboSpin = 0;
    private float goboRotation = 0f;

    private int strobe = 255;
    private int prevStrobe = 255;

    private int activePersonalityIndex = 0;

    private final GoboWheelAnimator goboAnimator = new GoboWheelAnimator();
    private final FramingShutterState framingShutters = new FramingShutterState();
    private final ProfileHeadState profile = new ProfileHeadState();

    public MovingVL2CBeamsBlockEntity(
            BlockEntityType<?> blockEntityType,
            BlockPos blockPos,
            BlockState blockState
    ) {
        super(blockEntityType, blockPos, blockState);
        setChannelCount(10);
    }

    public MovingVL2CBeamsBlockEntity(BlockPos pos, BlockState state) {
        this(BlockEntities.MOVING_VL2C_BEAMS.get(), pos, state);
    }

    @Override
    public GoboLibrary getGoboLibrary() {
        return GoboLibrary.VL2C;
    }

    @Override
    public ColorWheelLibrary getColorWheelLibrary() {
        return ColorWheelLibrary.GENERIC_8;
    }

    @Override
    public GoboWheelAnimator getGoboAnimator() {
        this.goboAnimator.setContinuousPosition(getGoboPos());
        return goboAnimator;
    }

    public int getGobo() {
        return gobo;
    }

    @Override
    public float getGoboPos() {
        return GoboWheelAnimator.positionFromDmx(goboRaw, gobo, getGoboLibrary().getSlotCount());
    }

    public int getPrevGobo() {
        return prevGobo;
    }

    public int getZoom() {
        return zoom;
    }

    public int getPrevZoom() {
        return prevZoom;
    }

    public int getGoboSpin() {
        return goboSpin;
    }

    public float getGoboRotation() {
        return goboRotation;
    }

    public float getPartialZoom(float partialTicks) {
        return prevZoom + (zoom - prevZoom) * partialTicks;
    }

    private boolean usesColorWheel9ChannelPersonality() {
        return getChannelCount() == ColorWheelHeadChannels.TOTAL_CHANNELS;
    }

    @Override
    public boolean isColorWheelPersonalityActive() {
        return usesColorWheel9ChannelPersonality()
                && HasColorWheel.super.isColorWheelPersonalityActive();
    }

    private long getStrobeGameTimeInternal() {
        return level != null ? level.getGameTime() : 0L;
    }

    @Override
    public int getRawDimmer() {
        return intensity;
    }

    @Override
    public int getStrobeChannelValue() {
        if (profile.isActive()) {
            return profile.getShutter();
        }
        return usesColorWheel9ChannelPersonality() ? strobe : 255;
    }

    @Override
    public long getStrobeGameTime() {
        return getStrobeGameTimeInternal();
    }

    @Override
    public float getRenderedIntensity(float partialTick) {
        if (usesColorWheel9ChannelPersonality()) {
            return DmxStrobeFixture.super.getRenderedIntensity(partialTick);
        }
        return getDisplayIntensity(partialTick);
    }

    @Override
    public float getIntensity() {
        float base = super.getIntensity();

        if (profile.isActive() && level != null) {
            return base * profile.shutterFactor(level.getGameTime(), 0f);
        }

        if (usesColorWheel9ChannelPersonality()) {
            return DmxShutterStrobeHelper.computeEffectiveIntensity(
                    intensity,
                    strobe,
                    getStrobeGameTimeInternal()
            );
        }

        return base;
    }

    @Override
    public int getPrevIntensity() {
        int base = super.getPrevIntensity();

        if (profile.isActive() && level != null) {
            return Math.round(base * profile.shutterFactor(level.getGameTime(), 0f));
        }

        if (usesColorWheel9ChannelPersonality()) {
            return (int) DmxShutterStrobeHelper.computeEffectiveIntensity(
                    base,
                    prevStrobe,
                    Math.max(0L, getStrobeGameTimeInternal() - 1L)
            );
        }

        return base;
    }

    @Override
    public void lightTick() {
        super.lightTick();

        if (level != null && level.isClientSide) {
            prevGobo = gobo;
            prevZoom = zoom;
            prevStrobe = strobe;

            framingShutters.tickClient();
            profile.tickClient();

            if (goboSpin > 0) {
                float speed = (goboSpin / 255f) * 12f;
                goboRotation = (goboRotation + speed) % 360f;
            }

            if ((usesColorWheel9ChannelPersonality() || profile.isActive())
                    && shouldForceStrobeRepaint()) {
                StrobeRenderHelper.markSectionDirty(getBlockPos());
            }
        }
    }

    @Override
    public void consume(byte[] dmxValues) {
        if (dmxValues == null) {
            return;
        }

        int start = getChannelStart() > 0 ? getChannelStart() - 1 : 0;
        int end = Math.min(dmxValues.length, start + getChannelCount());

        if (start < 0 || start >= dmxValues.length || end <= start) {
            return;
        }

        byte[] ourValues = Arrays.copyOfRange(dmxValues, start, end);

        if (getChannelCount() == ColorWheelHeadChannels.TOTAL_CHANNELS
                && ourValues.length >= ColorWheelHeadChannels.TOTAL_CHANNELS) {

            boolean additionalChanged = profile.isActive();

            profile.setActive(false);
            additionalChanged |= framingShutters.reset();

            int newStrobe = convertByteToInt(ourValues[2]);

            if (newStrobe != strobe) {
                prevStrobe = strobe;
                strobe = newStrobe;
                additionalChanged = true;
            }

            // O gobo é o canal 7 deste modo; a roda também segue o valor DMX bruto.
            int newGoboRaw = convertByteToInt(ourValues[6]);
            if (newGoboRaw != goboRaw) {
                goboRaw = newGoboRaw;
                additionalChanged = true;
            }

            consumeColorWheel9Channel(
                    ourValues,
                    getGoboLibrary().getSlotCount(),
                    () -> gobo,
                    value -> gobo = value,
                    () -> zoom,
                    value -> zoom = value,
                    () -> goboSpin,
                    value -> goboSpin = value,
                    additionalChanged
            );

            return;
        }

        if (ourValues.length < 10) {
            return;
        }

        if (getChannelCount() >= ProfileHeadChannels.TOTAL_CHANNELS
                && ourValues.length >= ProfileHeadChannels.TOTAL_CHANNELS) {
            consumeProfilePersonality(ourValues);
            return;
        }

        profile.setActive(false);

        boolean prevAdvanced = beginDmxUpdate();

        int oldIntensity = intensity;
        int oldRed = red;
        int oldGreen = green;
        int oldBlue = blue;
        int oldFocus = focus;
        int oldPan = pan;
        int oldTilt = tilt;

        intensity = convertByteToInt(ourValues[0]);
        red = convertByteToInt(ourValues[1]);
        green = convertByteToInt(ourValues[2]);
        blue = convertByteToInt(ourValues[3]);
        focus = convertByteToInt(ourValues[4]);

        pan = (int) ((convertByteToInt(ourValues[5]) * 360) / 255f) - 180;
        tilt = (int) ((convertByteToInt(ourValues[6]) * 270) / 255f) - 225;

        int dmxGobo = convertByteToInt(ourValues[7]);
        int slotCount = getGoboLibrary().getSlotCount();

        int newGobo = Math.min(
                slotCount - 1,
                (int) ((dmxGobo / 255f) * slotCount)
        );

        int newZoom = convertByteToInt(ourValues[8]);
        int newGoboSpin = convertByteToInt(ourValues[9]);

        boolean customChanged = dmxGobo != goboRaw
                || newGobo != gobo
                || newZoom != zoom
                || newGoboSpin != goboSpin;

        if (customChanged) {
            gobo = newGobo;
            goboRaw = dmxGobo;
            zoom = newZoom;
            goboSpin = newGoboSpin;
        }

        boolean changed = intensity != oldIntensity
                || red != oldRed
                || green != oldGreen
                || blue != oldBlue
                || focus != oldFocus
                || pan != oldPan
                || tilt != oldTilt
                || customChanged;

        changed |= consumeFramingShutters(ourValues);
        finishDmxUpdate(changed, prevAdvanced);
    }

    private void consumeProfilePersonality(byte[] ourValues) {
        boolean prevAdvanced = beginDmxUpdate();
        boolean changed = consumeProfileHead(ourValues, profile);

        int slotCount = getGoboLibrary().getSlotCount();

        int newGobo = Math.min(
                slotCount - 1,
                Math.max(
                        0,
                        Math.round((profile.getGoboRaw(ourValues) / 255f) * (slotCount - 1))
                )
        );

        int newGoboRaw = profile.getGoboRaw(ourValues);
        int newZoom = profile.getZoomRaw(ourValues);
        int newSpin = profile.getGoboSpinRaw(ourValues);

        if (newGoboRaw != goboRaw || newGobo != gobo || newZoom != zoom || newSpin != goboSpin) {
            gobo = newGobo;
            goboRaw = newGoboRaw;
            zoom = newZoom;
            goboSpin = newSpin;
            changed = true;
        }

        changed |= framingShutters.consume(
                ourValues,
                ProfileHeadState.CHANNELS_BEFORE_SHUTTERS
        );

        finishDmxUpdate(changed, prevAdvanced);
    }

    private boolean consumeFramingShutters(byte[] ourValues) {
        if (getChannelCount() >= FramingShutterChannels.TOTAL_CHANNELS
                && ourValues.length >= FramingShutterChannels.TOTAL_CHANNELS) {
            return framingShutters.consume(
                    ourValues,
                    FramingShutterChannels.BASE_CHANNELS
            );
        }

        return framingShutters.reset();
    }

    @Override
    public void write(CompoundTag compoundTag) {
        super.write(compoundTag);

        compoundTag.putInt("gobo", gobo);
        compoundTag.putInt("goboRaw", goboRaw);
        compoundTag.putInt("zoom", zoom);
        compoundTag.putInt("goboSpin", goboSpin);
        compoundTag.putInt("strobe", strobe);
        compoundTag.putInt("prevStrobe", prevStrobe);
        compoundTag.putInt("activePersonality", activePersonalityIndex);

        framingShutters.write(compoundTag);
        profile.write(compoundTag);
    }

    @Override
    public void read(CompoundTag compoundTag) {
        super.read(compoundTag);

        gobo = compoundTag.getInt("gobo");
        goboRaw = compoundTag.contains("goboRaw") ? compoundTag.getInt("goboRaw") : -1;
        zoom = compoundTag.getInt("zoom");
        goboSpin = compoundTag.getInt("goboSpin");

        strobe = compoundTag.contains("strobe")
                ? compoundTag.getInt("strobe")
                : 255;

        prevStrobe = compoundTag.contains("prevStrobe")
                ? compoundTag.getInt("prevStrobe")
                : strobe;

        if (compoundTag.contains("activePersonality")) {
            applyPersonality(compoundTag.getInt("activePersonality"));
        }

        framingShutters.read(compoundTag);
        profile.read(compoundTag);

        prevGobo = gobo;
        prevZoom = zoom;
    }

    @Override
    public Fixture getFixture() {
        return Fixtures.MOVING_VL2C_BEAMS.get();
    }

    @Override
    public ResourceLocation getFixtureId() {
        return Fixtures.MOVING_VL2C_BEAMS.getId();
    }

    @Override
    public int getDeviceTypeId() {
        return 0x01;
    }

    @Override
    public String getModelName() {
        return "Moving VL2C Beams";
    }

    @Override
    public int getActivePersonality() {
        return activePersonalityIndex;
    }

    @Override
    public void setActivePersonality(int index) {
        if (!applyPersonality(index)) {
            return;
        }

        setChanged();

        if (level != null) {
            BlockEntitySync.sendData(this);
        }
    }

    private boolean applyPersonality(int index) {
        List<DMXPersonality> personalities = getFixture().getDMXPersonalities();

        if (index < 0 || index >= personalities.size()) {
            return false;
        }

        activePersonalityIndex = index;
        setChannelCount(personalities.get(index).getChannelCount());

        if (!usesColorWheel9ChannelPersonality()) {
            strobe = 255;
            prevStrobe = 255;
        }

        return true;
    }

    @Override
    public FramingShutterState getFramingShutters() {
        return framingShutters;
    }

    @Override
    public ProfileHeadState getProfileHead() {
        return profile;
    }

    @Override
    public int getFrost() {
        return profile.isActive() ? profile.getFrost() : 0;
    }

    @Override
    public int getPrismFacets() {
        return profile.isActive() ? profile.prismFacets() : 1;
    }

    @Override
    public float getPrismAngleDeg(float partialTicks) {
        return profile.isActive() ? profile.prismAngle(partialTicks) : 0f;
    }

    @Override
    public ResourceLocation getAnimationTexture() {
        return profile.isActive() ? profile.animationTexture() : null;
    }

    @Override
    public float getAnimationAngleDeg() {
        return profile.isActive() ? profile.animationAngleDeg() : 0f;
    }

    @Override
    public float getAnimationOffset(float partialTicks) {
        return profile.isActive() ? profile.animationOffset(partialTicks) : 0f;
    }

    @Override
    public String getTranslationKey() {
        return "block.theatricalextralights.moving_vl2c_beams";
    }

    @Override
    public int getBasePan() {
        return 0;
    }

    @Override
    public boolean isUpsideDown() {
        return getBlockState().getValue(MovingVL2CBlock.HANGING)
                && getBlockState().getValue(MovingVL2CBlock.HANG_DIRECTION) == Direction.UP;
    }

    @Override
    public float getPartialIntensity(float partialTicks) {
        return getRenderedIntensity(partialTicks);
    }

    @Override
    public int getPartialColour(float partialTicks) {
        return getDisplayColour(partialTicks);
    }

    @Override
    public int getColour() {
        return ((getRed() & 0xFF) << 16)
                | ((getGreen() & 0xFF) << 8)
                | (getBlue() & 0xFF);
    }

    @Override
    public float getPartialPanDeg(float partialTicks) {
        if (profile.isActive()) {
            return profile.partialPan(partialTicks);
        }

        return getPrevPan() + (getPan() - getPrevPan()) * partialTicks;
    }

    @Override
    public float getPartialTiltDeg(float partialTicks) {
        if (profile.isActive()) {
            return profile.partialTilt(partialTicks);
        }

        return getPrevTilt() + (getTilt() - getPrevTilt()) * partialTicks;
    }

    public int convertByteToInt(byte val) {
        return Byte.toUnsignedInt(val);
    }
}