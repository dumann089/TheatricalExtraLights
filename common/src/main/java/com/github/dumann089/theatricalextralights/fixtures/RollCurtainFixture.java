
package com.github.dumann089.theatricalextralights.fixtures;

import ch.bildspur.artnet.rdm.RDMSlotID;
import ch.bildspur.artnet.rdm.RDMSlotType;
import com.github.dumann089.theatricalextralights.TheatricalExtraLights;
import dev.imabad.theatrical.api.Fixture;
import dev.imabad.theatrical.api.HangType;
import dev.imabad.theatrical.api.dmx.DMXPersonality;
import dev.imabad.theatrical.api.dmx.DMXSlot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collections;
import java.util.List;

public class RollCurtainFixture extends Fixture {

    private static final List<DMXPersonality> PERSONALITIES = Collections.singletonList(
            new DMXPersonality(3, "3-Channel Standard")
                    .addSlot(new DMXSlot("Image Cue", RDMSlotType.ST_PRIMARY, RDMSlotID.SD_PAN))
                    .addSlot(new DMXSlot("Curtain Position", RDMSlotType.ST_PRIMARY, RDMSlotID.SD_PAN))
                    .addSlot(new DMXSlot("Motor Speed", RDMSlotType.ST_PRIMARY, RDMSlotID.SD_PAN))
    );

    private static final ResourceLocation STATIC_MODEL =
            new ResourceLocation(TheatricalExtraLights.MOD_ID, "block/roll_curtain/roll_curtain_static");

    @Override
    public ResourceLocation getTiltModel() {
        return null;
    }

    @Override
    public ResourceLocation getPanModel() {
        return null;
    }

    @Override
    public ResourceLocation getStaticModel() {
        return STATIC_MODEL;
    }

    @Override
    public float[] getTiltRotationPosition() {
        return new float[3];
    }

    @Override
    public float[] getPanRotationPosition() {
        return new float[3];
    }

    @Override
    public float[] getBeamStartPosition() {
        return new float[3];
    }

    @Override
    public float getDefaultRotation() {
        return 0;
    }

    @Override
    public float getBeamWidth() {
        return 0;
    }

    @Override
    public float getRayTraceRotation() {
        return 0;
    }

    @Override
    public HangType getHangType() {
        return HangType.BRACE_BAR;
    }

    @Override
    public boolean hasBeam() {
        return false;
    }

    @Override
    public float[] getTransforms(BlockState fixtureBlockState, BlockState supportBlockState) {
        return new float[]{0, 0, 0};
    }

    @Override
    public List<DMXPersonality> getDMXPersonalities() {
        return PERSONALITIES;
    }

    @Override
    public double getLightRadius() {
        return 0;
    }
}
