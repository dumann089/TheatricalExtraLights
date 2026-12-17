
package com.github.dumann089.theatricalextralights.client.gui;

import com.github.dumann089.theatricalextralights.blockentities.ExtraLightsLightBlockEntity;
import com.github.dumann089.theatricalextralights.client.StrobeRenderHelper;
import com.github.dumann089.theatricalextralights.net.ModNetworkHandler;
import com.github.dumann089.theatricalextralights.net.SetFixtureScalePacket;
import com.github.dumann089.theatricalextralights.util.FixtureResizerController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Locale;
import java.util.function.DoubleConsumer;

public class FixtureResizerScreen extends Screen {

    private static final int PANEL_WIDTH = 228;
    private static final int ROW_HEIGHT = 22;
    private static final int BTN_SIZE = 20;
    private static final int TRACK_PAD = 3;

    private static final int COLOR_X = 0xFFFF5555;
    private static final int COLOR_Y = 0xFF55FF55;
    private static final int COLOR_Z = 0xFF5599FF;

    private final ExtraLightsLightBlockEntity blockEntity;
    private final BlockPos pos;

    private ScaleSlider xSlider;
    private ScaleSlider ySlider;
    private ScaleSlider zSlider;

    private int panelLeft;

    public FixtureResizerScreen(ExtraLightsLightBlockEntity blockEntity, BlockPos pos) {
        super(Component.literal("Fixture Resizer"));
        this.blockEntity = blockEntity;
        this.pos = pos;
    }

    @Override
    protected void init() {
        super.init();

        if (blockEntity == null) {
            Minecraft.getInstance().setScreen(null);
            return;
        }

        panelLeft = width - PANEL_WIDTH - 10;

        int sliderWidth = PANEL_WIDTH - 12;
        int x = panelLeft + 6;
        int y = 49;

        xSlider = addSlider(x, y, sliderWidth, blockEntity.getFixtureScaleX(),
                'X', COLOR_X, this::applyX);
        y += 29;

        ySlider = addSlider(x, y, sliderWidth, blockEntity.getFixtureScaleY(),
                'Y', COLOR_Y, this::applyY);
        y += 29;

        zSlider = addSlider(x, y, sliderWidth, blockEntity.getFixtureScaleZ(),
                'Z', COLOR_Z, this::applyZ);

        int buttonY = 137;
        int half = (PANEL_WIDTH - 16) / 2;

        addRenderableWidget(Button.builder(Component.literal("Reset"), button -> resetScale())
                .bounds(panelLeft + 6, buttonY, half, 20)
                .build());

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(panelLeft + 10 + half, buttonY, half, 20)
                .build());
    }

    private ScaleSlider addSlider(int x, int y, int width, float value,
                                  char axis, int color, DoubleConsumer callback) {
        ScaleSlider slider = new ScaleSlider(
                x, y, width, value, axis, color, callback
        );
        addRenderableWidget(slider);
        return slider;
    }

    private void applyX(double value) {
        blockEntity.setFixtureScale(
                (float) value,
                blockEntity.getFixtureScaleY(),
                blockEntity.getFixtureScaleZ()
        );
        sendUpdate();
    }

    private void applyY(double value) {
        blockEntity.setFixtureScale(
                blockEntity.getFixtureScaleX(),
                (float) value,
                blockEntity.getFixtureScaleZ()
        );
        sendUpdate();
    }

    private void applyZ(double value) {
        blockEntity.setFixtureScale(
                blockEntity.getFixtureScaleX(),
                blockEntity.getFixtureScaleY(),
                (float) value
        );
        sendUpdate();
    }

    private void resetScale() {
        blockEntity.resetFixtureScale();

        xSlider.setValue(1.0F);
        ySlider.setValue(1.0F);
        zSlider.setValue(1.0F);

        sendUpdate();
    }

    private void sendUpdate() {
        StrobeRenderHelper.markSectionDirty(pos);

        ModNetworkHandler.CHANNEL.sendToServer(
                new SetFixtureScalePacket(
                        pos,
                        blockEntity.getFixtureScaleX(),
                        blockEntity.getFixtureScaleY(),
                        blockEntity.getFixtureScaleZ()
                )
        );
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(
                panelLeft, 5,
                panelLeft + PANEL_WIDTH, 164,
                0xDD151515
        );

        guiGraphics.drawString(
                font,
                Component.literal("Fixture Resizer"),
                panelLeft + 8,
                15,
                0xFFFFFF,
                true
        );

        guiGraphics.drawString(
                font,
                Component.literal("Model Scale"),
                panelLeft + 8,
                34,
                0xFFBBBBBB,
                true
        );

        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics) {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static class ScaleSlider extends AbstractWidget {

        private final char axis;
        private final int axisColor;
        private final DoubleConsumer onChange;

        private double normalized;
        private boolean dragging;

        private ScaleSlider(int x, int y, int width, float currentValue,
                            char axis, int axisColor, DoubleConsumer onChange) {
            super(x, y, width, ROW_HEIGHT, Component.empty());

            this.axis = axis;
            this.axisColor = axisColor;
            this.onChange = onChange;

            setValue(currentValue);
        }

        void setValue(float value) {
            float clamped = FixtureResizerController.clampScale(value);

            normalized = (clamped - FixtureResizerController.MIN_SCALE)
                    / (FixtureResizerController.MAX_SCALE
                    - FixtureResizerController.MIN_SCALE);
        }

        private float getValue() {
            return FixtureResizerController.MIN_SCALE
                    + (float) normalized
                    * (FixtureResizerController.MAX_SCALE
                    - FixtureResizerController.MIN_SCALE);
        }

        private void nudge(float amount) {
            setValue(getValue() + amount);
            onChange.accept(getValue());
        }

        private void applyNormalized(double value) {
            normalized = Mth.clamp(value, 0.0D, 1.0D);
            onChange.accept(getValue());
        }

        private int trackLeft() {
            return getX() + BTN_SIZE + TRACK_PAD;
        }

        private int trackRight() {
            return getX() + width - BTN_SIZE - TRACK_PAD;
        }

        private int trackWidth() {
            return Math.max(1, trackRight() - trackLeft());
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX,
                                    int mouseY, float partialTick) {
            int y = getY();
            int trackL = trackLeft();
            int trackR = trackRight();

            drawButton(guiGraphics, getX(), y, "-", mouseX, mouseY);
            drawButton(guiGraphics, getX() + width - BTN_SIZE, y, "+", mouseX, mouseY);

            guiGraphics.fill(trackL - 1, y - 1, trackR + 1, y + height + 1, 0xFF080808);
            guiGraphics.fill(trackL, y, trackR, y + height, 0xFF333333);

            int handleWidth = 6;
            int handleX = trackL + (int) Math.round(
                    normalized * (trackWidth() - handleWidth)
            );

            guiGraphics.fill(
                    handleX, y,
                    handleX + handleWidth, y + height,
                    0xFFE0E0E0
            );

            String valueText = String.format(Locale.ROOT, "%.2f", getValue());

            int axisWidth = Minecraft.getInstance().font.width(String.valueOf(axis));
            int valueWidth = Minecraft.getInstance().font.width(valueText);
            int totalWidth = axisWidth + 5 + valueWidth;

            int textX = trackL + (trackWidth() - totalWidth) / 2;
            int textY = y + (height - 8) / 2;

            guiGraphics.drawString(
                    Minecraft.getInstance().font,
                    String.valueOf(axis),
                    textX,
                    textY,
                    axisColor,
                    true
            );

            guiGraphics.drawString(
                    Minecraft.getInstance().font,
                    valueText,
                    textX + axisWidth + 5,
                    textY,
                    0xFFFFFFFF,
                    true
            );
        }

        private void drawButton(GuiGraphics graphics, int x, int y, String text,
                                int mouseX, int mouseY) {
            boolean hovered = mouseX >= x && mouseX < x + BTN_SIZE
                    && mouseY >= y && mouseY < y + height;

            int background = hovered ? 0xFFAAAAAA : 0xFF777777;

            graphics.fill(x, y, x + BTN_SIZE, y + height, 0xFF111111);
            graphics.fill(x + 1, y + 1, x + BTN_SIZE - 1, y + height - 1, background);

            int textWidth = Minecraft.getInstance().font.width(text);

            graphics.drawString(
                    Minecraft.getInstance().font,
                    text,
                    x + (BTN_SIZE - textWidth) / 2,
                    y + (height - 8) / 2,
                    0xFF222222,
                    false
            );
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            if (mouseX < getX() + BTN_SIZE) {
                nudge(-FixtureResizerController.SCALE_STEP);
                return;
            }

            if (mouseX >= getX() + width - BTN_SIZE) {
                nudge(FixtureResizerController.SCALE_STEP);
                return;
            }

            dragging = true;

            applyNormalized(
                    (mouseX - trackLeft()) / (double) trackWidth()
            );
        }

        @Override
        protected void onDrag(double mouseX, double mouseY,
                              double dragX, double dragY) {
            if (dragging) {
                applyNormalized(
                        (mouseX - trackLeft()) / (double) trackWidth()
                );
            }
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            dragging = false;
        }

        @Override
        protected void updateWidgetNarration(
                NarrationElementOutput narrationElementOutput) {
            defaultButtonNarrationText(narrationElementOutput);
        }
    }
}