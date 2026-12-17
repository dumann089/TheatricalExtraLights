package com.github.dumann089.theatricalextralights.blockentities;

import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasExtendedBeamChannels;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasProfileHead;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasSafetyArm;
import com.github.dumann089.theatricalextralights.blockentities.interfaces.SmoothedLight;
import com.github.dumann089.theatricalextralights.client.StrobeRenderHelper;
import com.github.dumann089.theatricalextralights.compat.SupportCompat;
import com.github.dumann089.theatricalextralights.util.*;
import dev.imabad.theatrical.blockentities.light.BaseDMXConsumerLightBlockEntity;
import dev.imabad.theatrical.blocks.HangableBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.util.Optional;
import java.util.UUID;

import com.github.dumann089.theatricalextralights.blockentities.interfaces.HasColorWheel;
import com.github.dumann089.theatricalextralights.fixtures.ColorWheelProfileValues;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Base DMX Extra Lights : préserve tous les prev* au sync client et les avance côté client
 * à chaque tick (évite clignotement pan/tilt/intensité et désync jusqu'au clic).
 */
public abstract class ExtraLightsLightBlockEntity extends BaseDMXConsumerLightBlockEntity {

    private float mountOffsetX;
    private float mountOffsetY;
    private float mountOffsetZ;
    private float mountYaw;
    private float mountPitch;
    private float mountRoll;
    private static final float DEFAULT_GOBO_FIELD_ANGLE = 65.0F;

    private float fixtureScaleX = 1.0F;
    private float fixtureScaleY = 1.0F;
    private float fixtureScaleZ = 1.0F;

    private float goboFieldAngle = DEFAULT_GOBO_FIELD_ANGLE;

    /**
     * Cle d'armement des effets pyro (voir {@link HasSafetyArm}) : desarmee, le DMX est lu
     * mais l'intensite est forcee a zero. Armee par defaut pour ne rien changer aux mondes
     * existants. Persistee uniquement pour les block entities qui implementent l'interface.
     */
    protected boolean safetyArmed = true;

    protected ExtraLightsLightBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public float getFixtureScaleX() {
        return fixtureScaleX;
    }

    public float getFixtureScaleY() {
        return fixtureScaleY;
    }

    public float getFixtureScaleZ() {
        return fixtureScaleZ;
    }

    public boolean hasFixtureScale() {
        return Math.abs(fixtureScaleX - 1.0F) > 0.0001F
                || Math.abs(fixtureScaleY - 1.0F) > 0.0001F
                || Math.abs(fixtureScaleZ - 1.0F) > 0.0001F;
    }

    public void setFixtureScale(float x, float y, float z) {
        fixtureScaleX = FixtureResizerController.clampScale(x);
        fixtureScaleY = FixtureResizerController.clampScale(y);
        fixtureScaleZ = FixtureResizerController.clampScale(z);
    }

    public void resetFixtureScale() {
        setFixtureScale(1.0F, 1.0F, 1.0F);
    }

    public void syncFixtureScaleToClients() {
        if (level == null || level.isClientSide) {
            return;
        }

        setChanged();
        BlockEntitySync.sendData(this);
    }


    @Override
    public float getIntensity() {
        float value = super.getIntensity();
        return value;
    }

    @Override
    public int getPrevIntensity() {
        int value = super.getPrevIntensity();
        return value;
    }

    /** Applique l'armement : serveur = persiste + sync ; client = mise a jour locale. */
    protected void applySafetyArm(boolean armed) {
        if (safetyArmed == armed) {
            return;
        }
        safetyArmed = armed;
        if (!armed) {
            intensity = 0;
            prevIntensity = 0;
        }
        if (level != null && !level.isClientSide) {
            setChanged();
            BlockEntitySync.sendData(this);
        } else if (level != null) {
            StrobeRenderHelper.markSectionDirty(getBlockPos());
        }
    }

    public float getGoboFieldAngle() {
        return goboFieldAngle;
    }

    public void setGoboFieldAngle(float angle) {
        if (!Float.isFinite(angle)) {
            return;
        }

        float clamped = Mth.clamp(angle, 1.0F, 130.0F);

        if (Math.abs(goboFieldAngle - clamped) < 0.001F) {
            return;
        }

        goboFieldAngle = clamped;

        if (level != null && !level.isClientSide) {
            setChanged();
            BlockEntitySync.sendData(this);
        } else if (level != null) {
            StrobeRenderHelper.markSectionDirty(getBlockPos());
        }
    }

    protected final boolean consumeColorWheel9Channel(
            byte[] values,
            int slotCount,
            IntSupplier currentGobo,
            IntConsumer setGobo,
            IntSupplier currentZoom,
            IntConsumer setZoom,
            IntSupplier currentRotation,
            IntConsumer setRotation,
            boolean additionalChanged
    ) {
        if (values == null || values.length < 9) {
            return false;
        }

        ColorWheelProfileValues decoded =
                ColorWheelProfileValues.decode(values, slotCount);

        int oldIntensity = intensity;
        int oldRed = red;
        int oldGreen = green;
        int oldBlue = blue;
        int oldFocus = focus;
        int oldPan = pan;
        int oldTilt = tilt;

        int oldGobo = currentGobo.getAsInt();
        int oldZoom = currentZoom.getAsInt();
        int oldRotation = currentRotation.getAsInt();

        boolean prevAdvanced = beginDmxUpdate();

        intensity = decoded.dimmer();

        // In 9-channel mode these fields hold ColorWheel and Shutter/Strobe DMX.
        red = decoded.colorWheel();
        green = decoded.shutterStrobe();
        blue = 255;

        focus = decoded.focus();
        pan = decoded.pan();
        tilt = decoded.tilt();

        setGobo.accept(decoded.gobo());
        setZoom.accept(decoded.zoom());
        setRotation.accept(decoded.goboRotation());

        boolean changed = additionalChanged
                || intensity != oldIntensity
                || red != oldRed
                || green != oldGreen
                || blue != oldBlue
                || focus != oldFocus
                || pan != oldPan
                || tilt != oldTilt
                || decoded.gobo() != oldGobo
                || decoded.zoom() != oldZoom
                || decoded.goboRotation() != oldRotation;

        finishDmxUpdate(changed, prevAdvanced);
        return true;
    }

    /**
     * Luminance dynamique alignee sur {@link #getIntensity()} plutot que sur le champ brut :
     * un shutter ferme ou une cle desarmee doit aussi eteindre la lumiere Shimmer, sinon
     * Theatrical enregistre une source sans position d'emission (le raytrace ne tourne que
     * si getIntensity() > 0) et plante dans getLightPos.
     */
    @Override
    public int getLightLuminance() {
        // Gobo profile heads already draw their spot in world space with the GPU projector,
        // including the wheel pattern, frost and framing shutters. The old Theatrical/Shimmer
        // point light added a second, plain round pool of light on the floor; leave only the
        // projected spot.
        if (this instanceof HasProfileHead) {
            return 0;
        }
        return (int) (Math.max(0f, getDisplayIntensity(1f)) / 255f * 15f);
    }

    /**
     * Makes CSC trusses count as a supporting structure. Theatrical's default implementation only
     * accepts blocks implementing {@link dev.imabad.theatrical.api.Support}; without this the
     * renderer took its "no support" fallback and the fixture floated or clipped until a wrench
     * offset was entered manually.
     */
    @Override
    public Optional<BlockState> getSupportingStructure() {
        Optional<BlockState> vanilla = super.getSupportingStructure();
        if (vanilla.isPresent() || level == null) {
            return vanilla;
        }
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof HangableBlock) || !state.getValue(HangableBlock.HANGING)) {
            return Optional.empty();
        }
        BlockPos supportPos = getBlockPos().relative(state.getValue(HangableBlock.HANG_DIRECTION));
        BlockState support = level.getBlockState(supportPos);
        return SupportCompat.isSupport(support) ? Optional.of(support) : Optional.empty();
    }

    /**
     * Mesma conta do {@code BaseLightBlockEntity} original ({@code intensidade << 24 | cor}), só que
     * com a cor/intensidade suavizadas — e com o shutter/strobe da fixture por cima, como antes.
     */
    @Override
    public int getLightColour() {
        return ((int) getDisplayIntensity(1f) << 24) | (getDisplayColour(1f) & 0xFFFFFF);
    }

    /**
     * Intensidade (0-255) pra DESENHAR: dimmer suavizado pelo mixin × fator de shutter/strobe da
     * fixture ({@link #getIntensity()} já embute o shutter nas fixtures que têm). Se o mixin não
     * estiver ativo, cai na interpolação original de 1 tick — ou seja, o comportamento de antes,
     * sem suavização, nunca uma fixture apagada.
     */
    public float getDisplayIntensity(float partialTicks) {
        if (this instanceof SmoothedLight smoothed) {
            return Math.max(0f, smoothed.getSmoothedIntensity(partialTicks)) * shutterFactor();
        }
        return getPrevIntensity() + (getIntensity() - getPrevIntensity()) * partialTicks;
    }

    /** Cor RGB (0xRRGGBB) suavizada pra desenhar. Sem o mixin, a cor crua de sempre. */
    public int getDisplayColour(float partialTicks) {
        if (this instanceof SmoothedLight smoothed) {
            return smoothed.getSmoothedColour(partialTicks);
        }
        if (this instanceof HasColorWheel wheel
                && wheel.isColorWheelPersonalityActive()) {
            return 0xFFFFFF;
        }
        return getColour();
    }

    /** 0..1: quanto do dimmer o shutter/strobe deixa passar agora (1 = sem shutter). */
    private float shutterFactor() {
        if (intensity <= 0) {
            return 1f;
        }
        return Mth.clamp(getIntensity() / (float) intensity, 0f, 1f);
    }

    /** Position d'emission avec repli sur le bloc si aucun raytrace n'a encore ete fait. */
    @Override
    public Vector3f getLightPos() {
        BlockPos emission = getEmissionBlock();
        return Vec3.atCenterOf(emission != null ? emission : getBlockPos()).toVector3f();
    }

    public float getMountOffsetX() {
        return mountOffsetX;
    }

    public float getMountOffsetY() {
        return mountOffsetY;
    }

    public float getMountOffsetZ() {
        return mountOffsetZ;
    }

    public float getMountYaw() {
        return mountYaw;
    }

    public float getMountPitch() {
        return mountPitch;
    }

    public float getMountRoll() {
        return mountRoll;
    }

    public boolean hasMountTransform() {
        return mountOffsetX != 0.0F
                || mountOffsetY != 0.0F
                || mountOffsetZ != 0.0F
                || mountYaw != 0.0F
                || mountPitch != 0.0F
                || mountRoll != 0.0F;
    }

    public void setMountTransform(float offsetX, float offsetY, float offsetZ,
                                  float yaw, float pitch, float roll) {
        mountOffsetX = FixtureMountTransform.clampOffset(offsetX);
        mountOffsetY = FixtureMountTransform.clampOffset(offsetY);
        mountOffsetZ = FixtureMountTransform.clampOffset(offsetZ);
        mountYaw = FixtureMountTransform.clampAngle(yaw);
        mountPitch = FixtureMountTransform.clampAngle(pitch);
        mountRoll = FixtureMountTransform.clampAngle(roll);
    }

    public void resetMountTransform() {
        setMountTransform(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
    }

    public void syncMountTransformToClients() {
        if (level == null || level.isClientSide) {
            return;
        }
        setChanged();
        BlockEntitySync.sendData(this);
    }

    private void writeMountTransform(CompoundTag tag) {
        if (hasMountTransform()) {
            tag.putFloat("MountOffsetX", mountOffsetX);
            tag.putFloat("MountOffsetY", mountOffsetY);
            tag.putFloat("MountOffsetZ", mountOffsetZ);
            tag.putFloat("MountYaw", mountYaw);
            tag.putFloat("MountPitch", mountPitch);
            tag.putFloat("MountRoll", mountRoll);
            if (trackedEntity != null) {
                tag.putUUID("TrackedEntity", trackedEntity);

                if (trackAngles) {
                    tag.putFloat("TrackedPan", trackPan);
                    tag.putFloat("TrackedTilt", trackTilt);
                }
            }
        }
    }

    private void readMountTransform(CompoundTag tag) {
        mountOffsetX = tag.contains("MountOffsetX") ? tag.getFloat("MountOffsetX")
                : tag.contains("mountOffsetX") ? tag.getFloat("mountOffsetX") : 0.0F;
        mountOffsetY = tag.contains("MountOffsetY") ? tag.getFloat("MountOffsetY")
                : tag.contains("mountOffsetY") ? tag.getFloat("mountOffsetY") : 0.0F;
        mountOffsetZ = tag.contains("MountOffsetZ") ? tag.getFloat("MountOffsetZ")
                : tag.contains("mountOffsetZ") ? tag.getFloat("mountOffsetZ") : 0.0F;
        mountYaw = tag.contains("MountYaw") ? tag.getFloat("MountYaw")
                : tag.contains("mountYaw") ? tag.getFloat("mountYaw") : 0.0F;
        mountPitch = tag.contains("MountPitch") ? tag.getFloat("MountPitch")
                : tag.contains("mountPitch") ? tag.getFloat("mountPitch") : 0.0F;
        mountRoll = tag.contains("MountRoll") ? tag.getFloat("MountRoll")
                : tag.contains("mountRoll") ? tag.getFloat("mountRoll") : 0.0F;
    }

    /**
     * Lit la personnalite Profile 16 bit dans {@code state} et pousse le resultat dans les
     * champs de base (intensite, RGB, focus, pan, tilt). Retourne true si quelque chose a change.
     */
    protected boolean consumeProfileHead(byte[] values, com.github.dumann089.theatricalextralights.util.ProfileHeadState state) {
        int _pi = intensity, _pr = red, _pg = green, _pb = blue, _pf = focus, _pp = pan, _pt = tilt;
        boolean changed = state.consume(values);
        intensity = state.intensity8();
        int colour = state.staticColour();
        red = (colour >> 16) & 0xFF;
        green = (colour >> 8) & 0xFF;
        blue = colour & 0xFF;
        focus = state.getFocusRaw(values);
        pan = state.getPanInt();
        tilt = state.getTiltInt();
        return changed || intensity != _pi || red != _pr || green != _pg || blue != _pb
                || focus != _pf || pan != _pp || tilt != _pt;
    }

    /** Capture les prev* serveur avant lecture DMX. Retourne true si prev* étaient en retard. */
    protected boolean beginDmxUpdate() {
        return storePrev();
    }

    /**
     * DMX channels beyond the standard 7 (e.g. prism / gobo on 10ch personalities) are not
     * included in Theatrical's batched DmxFrame payload — force a block-entity sync so the
     * client renderer sees prism beam count, zoom, and rotation.
     */
    protected boolean hasExtraDmxChannelsBeyondBatch() {
        return getChannelCount() > 7;
    }

    /**
     * Sync client si valeurs changées OU si prev* serveur ont rattrapé (pattern Theatrical).
     * Utilise le batch DMXFrame si Theatrical récent est présent, sinon vanilla.
     */
    protected void finishDmxUpdate(boolean valuesChanged, boolean prevAdvanced) {
        restoreTrackedPanTilt();

        if (level == null || level.isClientSide) {
            return;
        }

        if (valuesChanged || prevAdvanced) {
            boolean batchQueued = !hasExtraDmxChannelsBeyondBatch()
                    && TheatricalDmxFrameBridge.markDirtyIfBatchEnabled(getBlockPos());

            if (!batchQueued) {
                BlockEntitySync.sendData(this);
            }
        }

        if (valuesChanged) {
            setChanged();
        }
    }

    /** Sync pan/tilt for operator mode — keeps prev* aligned to avoid interpolation flicker. */
    public void syncOperatorAngles(float pan, float tilt) {
        if (isFixtureTrackingActive()) {
            return;
        }

        int pi = FollowspotDmxHelper.quantizePan(pan);
        int ti = FollowspotDmxHelper.quantizeTilt(tilt);

        setPan(pi);
        setTilt(ti);

        prevPan = pi;
        prevTilt = ti;
    }

    /** Exact server-side values from the console — avoids DMX round-trip drift on pan/tilt. */
    public void applyDirectControl(int intensity, int red, int green, int blue, int focus, int pan, int tilt) {
        if (level == null || level.isClientSide) {
            return;
        }
        boolean tracking = isFixtureTrackingActive();

        int qi = tracking
                ? this.pan
                : FollowspotDmxHelper.quantizePan(pan);

        int qt = tracking
                ? this.tilt
                : FollowspotDmxHelper.quantizeTilt(tilt);

        boolean changed = (int) this.intensity != intensity
                || this.red != red
                || this.green != green
                || this.blue != blue
                || this.focus != focus
                || this.pan != qi
                || this.tilt != qt;
        if (!changed) {
            return;
        }

        this.intensity = intensity;
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.focus = focus;
        this.pan = qi;
        this.tilt = qt;
        prevPan = qi;
        prevTilt = qt;
        prevFocus = focus;
        prevIntensity = intensity;
        prevRed = red;
        prevGreen = green;
        prevBlue = blue;
        setChanged();
        BlockEntitySync.sendData(this);
    }

    /**
     * Rayon de la tache lumineuse, cale sur la section du cone la ou la lumiere arrive.
     *
     * <p>Theatrical derive ce rayon du seul canal focus, sans tenir compte de la distance : un
     * cone serre eclairant a 60 blocs produisait la meme tache qu'a 3 blocs, alors que le
     * faisceau dessine, lui, s'elargit avec la distance. Les deux tailles ne coincidaient qu'a
     * une distance precise.
     *
     * <p>Ne s'applique qu'aux projecteurs dont le renderer publie un cone, c'est-a-dire les
     * lyres a focus ou a zoom. Pour tous les autres — PAR a cone fixe notamment — aucun cone
     * n'est publie et le comportement d'origine est conserve. Les strobes et blinders
     * surchargent deja cette methode et ne passent pas ici.
     */
    @Override
    public float getLightSpread() {
        float spread = com.github.dumann089.theatricalextralights.client.render.beam.BeamSpotLighting
                .spotRadius(getLevel(), getBlockPos(), getDistance());
        return Float.isNaN(spread) ? super.getLightSpread() : spread;
    }

    /** Pan/tilt only — leaves intensity / RGB / focus to Art-Net / desk software. */
    public void applyDirectPanTilt(int pan, int tilt) {
        if (level == null || level.isClientSide || isFixtureTrackingActive()) {
            return;
        }
        int qi = FollowspotDmxHelper.quantizePan(pan);
        int qt = FollowspotDmxHelper.quantizeTilt(tilt);
        if (this.pan == qi && this.tilt == qt) {
            return;
        }
        this.pan = qi;
        this.tilt = qt;
        prevPan = qi;
        prevTilt = qt;
        setChanged();
        BlockEntitySync.sendData(this);
    }

    @Override
    public void lightTick() {
        super.lightTick();
        if (level != null && level.isClientSide) {
            if (com.github.dumann089.theatricalextralights.client.followspot.FollowspotFixtureCameraSession.isControlling(getBlockPos())
                    || com.github.dumann089.theatricalextralights.client.followspot.FollowspotFixtureCameraSession.shouldPreserveExitAngles(getBlockPos())) {
                return;
            }
            prevPan = pan;
            prevTilt = tilt;
            prevFocus = focus;
            prevIntensity = intensity;
            prevRed = red;
            prevGreen = green;
            prevBlue = blue;
            if (needsContinuousClientRender()) {
                StrobeRenderHelper.markSectionDirty(getBlockPos());
            }
        }
    }

    /**
     * Sodium met en cache le rendu des block entities — les faisceaux/lentilles passent
     * par LazyRenderers depuis {@code beforeRenderBeam}, donc il faut invalider le chunk
     * tant que la fixture est visuellement active.
     */
    protected boolean needsContinuousClientRender() {
        if (intensity > 0) {
            return true;
        }
        if (getDisplayIntensity(1f) > 0.5f) {
            return true;
        }
        if (getChannelCount() > 7 && this instanceof HasExtendedBeamChannels ext) {
            return ext.getGobo() > 0 || ext.getGoboSpin() > 0;
        }
        return false;
    }

    // Point d'entree du DmxFrame etendu de Theatrical. Pas de @Override ni d'appel a super :
    // BaseDMXConsumerLightBlockEntity ne declare ces methodes que dans les builds Theatrical
    // portant DmxFrameExtendedFixture, absente de la derniere version publiee
    // (alpha.28.120). On applique donc les valeurs directement sur les champs protected de
    // BaseLightBlockEntity — meme resultat, et la dependance reste souple comme le veut
    // ExtraLightsMixinPlugin, qui n'ajoute l'interface que lorsque l'API existe.

    public void applyDmxFrameBase(int intensity, int red, int green, int blue,
                                  int prevIntensity, int prevRed, int prevGreen, int prevBlue) {
        this.intensity = intensity;
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.prevIntensity = prevIntensity;
        this.prevRed = prevRed;
        this.prevGreen = prevGreen;
        this.prevBlue = prevBlue;
        if (level != null && level.isClientSide) {
            StrobeRenderHelper.markSectionDirty(getBlockPos());
        }
    }

    public void applyDmxFramePanTiltFocus(int pan, int tilt, int focus,
                                          int prevPan, int prevTilt, int prevFocus) {
        if (!isFixtureTrackingActive()) {
            this.pan = pan;
            this.tilt = tilt;
            this.prevPan = prevPan;
            this.prevTilt = prevTilt;
        }

        this.focus = focus;
        this.prevFocus = prevFocus;

        if (level != null && level.isClientSide) {
            StrobeRenderHelper.markSectionDirty(getBlockPos());
        }
    }

    // ─── Fixture Tracker ──────────────────────────────────────────────────────

    /** Entidade que o feixe segue (null = sem rastreamento). */
    private UUID trackedEntity;
    /** Angulos exatos (float) do rastreamento: pan/tilt inteiros quantizados travariam movimentos pequenos. */
    private float trackPan;
    private float trackTilt;
    private boolean trackAngles;

    /** So cabecas moveis (com modelo de pan ou tilt) podem rastrear. */
    public boolean supportsTracking() {
        try {
            var f = getFixture();
            return f != null && (f.hasPanModel() || f.hasTiltModel());
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean isFixtureTrackingActive() {
        return trackedEntity != null && supportsTracking();
    }

    protected void restoreTrackedPanTilt() {
        if (!isFixtureTrackingActive()) {
            return;
        }

        if (!trackAngles) {
            trackPan = pan;
            trackTilt = tilt;
            trackAngles = true;
        }

        pan = FollowspotDmxHelper.quantizePan(trackPan);
        tilt = FollowspotDmxHelper.quantizeTilt(trackTilt);
    }

    /**
     * Prevents DMX consumers from advancing or replacing the interpolation
     * state of pan/tilt while the Fixture Tracker owns those axes.
     */
    @Override
    protected boolean storePrev() {
        if (!isFixtureTrackingActive()) {
            return super.storePrev();
        }

        int savedPrevPan = prevPan;
        int savedPrevTilt = prevTilt;

        boolean nonAngularChanged =
                focus != prevFocus
                        || intensity != prevIntensity
                        || red != prevRed
                        || green != prevGreen
                        || blue != prevBlue;

        restoreTrackedPanTilt();

        super.storePrev();

        prevPan = savedPrevPan;
        prevTilt = savedPrevTilt;

        return nonAngularChanged;
    }

    public UUID getTrackedEntity() {
        return trackedEntity;
    }

    public void setTrackedEntity(UUID id) {
        UUID previousTarget = trackedEntity;
        trackedEntity = id;

        if (id == null) {
            trackAngles = false;
        } else if (!id.equals(previousTarget) || !trackAngles) {
            trackPan = pan;
            trackTilt = tilt;
            trackAngles = true;
        }

        if (level instanceof ServerLevel serverLevel) {
            FixtureTrackingRegistry.setTracking(serverLevel, getBlockPos(), id != null);
        }

        setChanged();

        if (level != null && !level.isClientSide) {
            BlockEntitySync.sendData(this);
        }
    }

    public boolean hasTrackAngles() {
        return trackAngles;
    }

    public float getTrackPan() {
        return trackPan;
    }

    public float getTrackTilt() {
        return trackTilt;
    }

    /** Aplica os angulos calculados pelo FixtureTrackingHelper (so no servidor). */
    private static int quantizeTrackedAngle(float angle, int current) {
        if (!Float.isFinite(angle)) {
            return current;
        }

        float difference = angle - current;

        if (Math.abs(difference) < 0.65F) {
            return current;
        }

        return Math.round(angle);
    }

    public void applyTrackedAngles(float newPan, float newTilt, boolean snap) {
        if (level == null || level.isClientSide) {
            return;
        }

        trackPan = newPan;
        trackTilt = newTilt;
        trackAngles = true;

        int qp = quantizeTrackedAngle(newPan, this.pan);
        int qt = quantizeTrackedAngle(newTilt, this.tilt);

        if (this.pan == qp && this.tilt == qt) {
            return;
        }

        prevPan = snap ? qp : this.pan;
        prevTilt = snap ? qt : this.tilt;

        this.pan = qp;
        this.tilt = qt;

        setChanged();
        BlockEntitySync.sendData(this);
    }

    /** Ao carregar o chunk, volta a registrar o bloco que ja estava rastreando. */
    @Override
    public void setLevel(Level newLevel) {
        super.setLevel(newLevel);
        if (trackedEntity != null && newLevel instanceof ServerLevel serverLevel) {
            FixtureTrackingRegistry.setTracking(serverLevel, getBlockPos(), true);
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        writeMountTransform(tag);
        FixtureResizerController.writeNbt(tag, this);
        tag.putFloat("GoboFieldAngle", goboFieldAngle);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void write(CompoundTag tag) {
        super.write(tag);
        tag.putInt("prevPan", prevPan);
        tag.putInt("prevTilt", prevTilt);
        tag.putInt("prevFocus", prevFocus);
        tag.putFloat("GoboFieldAngle", goboFieldAngle);
        writeMountTransform(tag);
        FixtureResizerController.writeNbt(tag, this);
        if (trackedEntity != null) {
            tag.putUUID("TrackedEntity", trackedEntity);
        }
        if (this instanceof HasSafetyArm) {
            tag.putBoolean("Armed", safetyArmed);
        }
    }

    @Override
    public void read(CompoundTag tag) {
        boolean preserveAngles = level != null && level.isClientSide
                && (com.github.dumann089.theatricalextralights.client.followspot.FollowspotFixtureCameraSession.isControlling(getBlockPos())
                || com.github.dumann089.theatricalextralights.client.followspot.FollowspotFixtureCameraSession.shouldPreserveExitAngles(getBlockPos()));
        int savedPan = pan;
        int savedTilt = tilt;
        int savedPrevPan = pan;
        int savedPrevTilt = tilt;
        if (preserveAngles) {
            if (com.github.dumann089.theatricalextralights.client.followspot.FollowspotFixtureCameraSession.isControlling(getBlockPos())) {
                savedPan = pan;
                savedTilt = tilt;
                savedPrevPan = prevPan;
                savedPrevTilt = prevTilt;
            } else {
                savedPan = com.github.dumann089.theatricalextralights.client.followspot.FollowspotFixtureCameraSession.getExitPan(getBlockPos());
                savedTilt = com.github.dumann089.theatricalextralights.client.followspot.FollowspotFixtureCameraSession.getExitTilt(getBlockPos());
                savedPrevPan = savedPan;
                savedPrevTilt = savedTilt;
            }
        } else {
            savedPrevPan = tag.contains("prevPan") ? tag.getInt("prevPan") : prevPan;
            savedPrevTilt = tag.contains("prevTilt") ? tag.getInt("prevTilt") : prevTilt;
        }
        int savedPrevFocus = tag.contains("prevFocus") ? tag.getInt("prevFocus") : prevFocus;
        int savedPrevIntensity = tag.contains("prevIntensity") ? tag.getInt("prevIntensity") : prevIntensity;
        int savedPrevRed = tag.contains("prevRed") ? tag.getInt("prevRed") : prevRed;
        int savedPrevGreen = tag.contains("prevGreen") ? tag.getInt("prevGreen") : prevGreen;
        int savedPrevBlue = tag.contains("prevBlue") ? tag.getInt("prevBlue") : prevBlue;

        // Cote client, la longueur du faisceau vient du raytrace local (chaque tick) : ne pas
        // la remplacer par celle du serveur a chaque paquet DMX, sinon le faisceau saute
        // d'une longueur a l'autre a chaque changement de valeur.
        if (level != null && level.isClientSide && getDistance() > 0 && tag.contains("distance")) {
            tag.putDouble("distance", getDistance());
        }

        super.read(tag);

        float loadedFieldAngle = tag.contains("GoboFieldAngle")
                ? tag.getFloat("GoboFieldAngle")
                : DEFAULT_GOBO_FIELD_ANGLE;

        goboFieldAngle = Float.isFinite(loadedFieldAngle)
                ? Mth.clamp(loadedFieldAngle, 1.0F, 130.0F)
                : DEFAULT_GOBO_FIELD_ANGLE;

        if (preserveAngles) {
            pan = savedPan;
            tilt = savedTilt;
            prevPan = savedPan;
            prevTilt = savedTilt;
        } else {
            prevPan = savedPrevPan;
            prevTilt = savedPrevTilt;
        }
        prevFocus = savedPrevFocus;
        prevIntensity = savedPrevIntensity;
        prevRed = savedPrevRed;
        prevGreen = savedPrevGreen;
        prevBlue = savedPrevBlue;

        readMountTransform(tag);
        FixtureResizerController.readNbt(tag, this);
        trackedEntity = tag.hasUUID("TrackedEntity")
                ? tag.getUUID("TrackedEntity")
                : null;

        if (trackedEntity != null) {
            trackPan = tag.contains("TrackedPan")
                    ? tag.getFloat("TrackedPan")
                    : pan;

            trackTilt = tag.contains("TrackedTilt")
                    ? tag.getFloat("TrackedTilt")
                    : tilt;

            trackAngles = true;
        } else {
            trackAngles = false;
        }

        if (this instanceof HasSafetyArm) {
            safetyArmed = !tag.contains("Armed") || tag.getBoolean("Armed");
        }
    }
}
