
package com.github.dumann089.theatricalextralights.client.gui;

import com.github.dumann089.theatricalextralights.blockentities.RollCurtainBlockEntity;
import com.github.dumann089.theatricalextralights.net.RollCurtainNetwork;
import com.github.dumann089.theatricalextralights.net.RollCurtainTransitionNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Consumer;

public class RollCurtainScreen extends ExtraLightsConfigScreen {
    private final RollCurtainBlockEntity curtain;
    private final BlockPos curtainPos;

    private float workingWidth;
    private float workingHeight;
    private float workingTravelSeconds;

    private RollCurtainBlockEntity.TransitionMode originalTransitionMode;
    private RollCurtainBlockEntity.TransitionMode workingTransitionMode;

    private TelUi.FlatButton transitionModeButton;

    private int curtainSectionY;
    private int widthLabelY;
    private int heightLabelY;
    private int speedLabelY;
    private int transitionSectionY;
    private int imageSectionY;

    public RollCurtainScreen(RollCurtainBlockEntity blockEntity, BlockPos pos) {
        super(blockEntity, pos, blockEntity.getTranslationKey(), false);

        curtain = blockEntity;
        curtainPos = pos;

        workingWidth = blockEntity.getPanelWidth();
        workingHeight = blockEntity.getCurtainHeight();
        workingTravelSeconds = blockEntity.getTravelSeconds();

        originalTransitionMode = blockEntity.getTransitionMode();
        workingTransitionMode = originalTransitionMode;
    }

    @Override
    protected int buildExtraWidgets(int y) {
        curtainSectionY = y;
        y += LABEL_GAP + 3;

        widthLabelY = y;
        y += LABEL_GAP;

        addRenderableWidget(new CurtainSlider(
                contentLeft,
                y,
                contentWidth,
                workingWidth,
                0.5F,
                RollCurtainBlockEntity.MAX_CURTAIN_WIDTH,
                "blocks",
                value -> workingWidth = value
        ));

        y += WIDGET_HEIGHT + ROW_GAP;

        heightLabelY = y;
        y += LABEL_GAP;

        addRenderableWidget(new CurtainSlider(
                contentLeft,
                y,
                contentWidth,
                workingHeight,
                0.5F,
                RollCurtainBlockEntity.MAX_CURTAIN_HEIGHT,
                "blocks",
                value -> workingHeight = value
        ));

        y += WIDGET_HEIGHT + ROW_GAP;

        speedLabelY = y;
        y += LABEL_GAP;

        addRenderableWidget(new CurtainSlider(
                contentLeft,
                y,
                contentWidth,
                workingTravelSeconds,
                0.5F,
                20.0F,
                "s",
                value -> workingTravelSeconds = value
        ));

        y += WIDGET_HEIGHT + SECTION_GAP;

        transitionSectionY = y;
        y += LABEL_GAP;

        transitionModeButton = addRenderableWidget(new TelUi.FlatButton(
                contentLeft,
                y,
                contentWidth,
                WIDGET_HEIGHT,
                getTransitionModeLabel(),
                TelUi.ButtonStyle.NORMAL,
                button -> cycleTransitionMode()
        ));

        y += WIDGET_HEIGHT + SECTION_GAP;

        imageSectionY = y;
        y += LABEL_GAP + 3;

        addRenderableWidget(new TelUi.FlatButton(
                contentLeft,
                y,
                contentWidth,
                WIDGET_HEIGHT,
                Component.literal(
                        "Manage Image Order (" + curtain.getImages().size() + ")"
                ),
                TelUi.ButtonStyle.NORMAL,
                button -> Minecraft.getInstance().setScreen(
                        new RollCurtainImageOrderScreen(this, curtain, curtainPos)
                )
        ));

        y += WIDGET_HEIGHT + SECTION_GAP;

        return y;
    }

    private Component getTransitionModeLabel() {
        return Component.literal(
                workingTransitionMode == RollCurtainBlockEntity.TransitionMode.ROLL
                        ? "Roll Transition"
                        : "Wipe Transition"
        );
    }

    private void cycleTransitionMode() {
        workingTransitionMode =
                workingTransitionMode == RollCurtainBlockEntity.TransitionMode.ROLL
                        ? RollCurtainBlockEntity.TransitionMode.WIPE
                        : RollCurtainBlockEntity.TransitionMode.ROLL;

        if (transitionModeButton != null) {
            transitionModeButton.setMessage(getTransitionModeLabel());
        }
    }

    @Override
    protected void renderExtraLabels(GuiGraphics guiGraphics) {
        drawSectionLabel(
                guiGraphics,
                Component.literal("Curtain"),
                curtainSectionY
        );

        drawFieldLabel(
                guiGraphics,
                Component.literal("Width"),
                widthLabelY
        );

        drawFieldLabel(
                guiGraphics,
                Component.literal("Height"),
                heightLabelY
        );

        drawFieldLabel(
                guiGraphics,
                Component.literal("Travel Time"),
                speedLabelY
        );

        drawSectionLabel(
                guiGraphics,
                Component.literal("Transition Mode"),
                transitionSectionY
        );

        TelUi.text(
                guiGraphics,
                font,
                Component.literal(
                        workingTransitionMode == RollCurtainBlockEntity.TransitionMode.ROLL
                                ? "Retracts the curtain before changing the image."
                                : "The next image replaces the current image from top to bottom."
                ),
                contentLeft,
                transitionSectionY + LABEL_GAP + WIDGET_HEIGHT + 4,
                TelUi.SUB
        );

        drawSectionLabel(
                guiGraphics,
                Component.literal("Image Sequence"),
                imageSectionY
        );

        String activeImage = curtain.getCurrentImage();

        String activeText = activeImage == null
                ? "No image selected"
                : String.format(
                Locale.ROOT,
                "Current cue %02d: %s",
                curtain.getCueIndex() + 1,
                activeImage
        );

        TelUi.text(
                guiGraphics,
                font,
                Component.literal(activeText),
                contentLeft,
                imageSectionY + LABEL_GAP + 5,
                TelUi.SUB
        );
    }

    @Override
    protected void commitExtraChanges() {
        RollCurtainNetwork.sendConfiguration(
                curtainPos,
                workingWidth,
                workingHeight,
                workingTravelSeconds
        );

        if (workingTransitionMode != originalTransitionMode) {
            RollCurtainTransitionNetwork.sendMode(
                    curtainPos,
                    workingTransitionMode
            );
        }
    }

    private static final class CurtainSlider extends TelUi.FlatSlider {
        private final float minValue;
        private final float maxValue;
        private final String unit;
        private final Consumer<Float> onValueChanged;

        private CurtainSlider(
                int x,
                int y,
                int width,
                float initialValue,
                float minValue,
                float maxValue,
                String unit,
                Consumer<Float> onValueChanged
        ) {
            super(
                    x,
                    y,
                    width,
                    WIDGET_HEIGHT,
                    (initialValue - minValue) / (maxValue - minValue)
            );

            this.minValue = minValue;
            this.maxValue = maxValue;
            this.unit = unit;
            this.onValueChanged = onValueChanged;

            updateMessage();
        }

        private float getFloatValue() {
            return minValue + (float) getRawValue() * (maxValue - minValue);
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(
                    String.format(
                            Locale.ROOT,
                            "%.2f %s",
                            getFloatValue(),
                            unit
                    )
            ));
        }

        @Override
        protected void applyValue() {
            onValueChanged.accept(getFloatValue());
            updateMessage();
        }
    }
}
