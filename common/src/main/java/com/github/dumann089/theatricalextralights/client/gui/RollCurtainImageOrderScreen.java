
package com.github.dumann089.theatricalextralights.client.gui;

import com.github.dumann089.theatricalextralights.blockentities.RollCurtainBlockEntity;
import com.github.dumann089.theatricalextralights.net.RollCurtainNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RollCurtainImageOrderScreen extends TelScaledScreen {
    private static final int PANEL_WIDTH = 440;
    private static final int PANEL_HEIGHT = 330;
    private static final int PADDING = 14;
    private static final int ROW_HEIGHT = 25;
    private static final int ROW_GAP = 4;
    private static final int VISIBLE_ROWS = 8;

    private final Screen parent;
    private final RollCurtainBlockEntity curtain;
    private final BlockPos pos;

    private final List<String> orderedImages = new ArrayList<>();
    private final List<String> lastServerImages = new ArrayList<>();
    private final Set<String> locallyRemoved = new HashSet<>();

    private boolean initialized;
    private boolean localChanges;

    private int panelX;
    private int panelY;
    private int listX;
    private int listY;
    private int listWidth;
    private int scrollOffset;

    public RollCurtainImageOrderScreen(
            Screen parent,
            RollCurtainBlockEntity curtain,
            BlockPos pos
    ) {
        super(Component.literal("Curtain Image Order"));
        this.parent = parent;
        this.curtain = curtain;
        this.pos = pos;
    }

    @Override
    protected void init() {
        super.init();

        if (!initialized) {
            orderedImages.clear();
            lastServerImages.clear();

            List<String> serverImages = curtain.getImages();
            orderedImages.addAll(serverImages);
            lastServerImages.addAll(serverImages);

            initialized = true;
        } else {
            syncServerImages();
        }

        fitToScreen(PANEL_WIDTH, PANEL_HEIGHT);

        panelX = (vw - PANEL_WIDTH) / 2;
        panelY = (vh - PANEL_HEIGHT) / 2;

        listX = panelX + PADDING;
        listY = panelY + 56;
        listWidth = PANEL_WIDTH - PADDING * 2;

        clampScroll();
        buildWidgets();
    }

    @Override
    public void tick() {
        super.tick();

        if (syncServerImages()) {
            clampScroll();
            buildWidgets();
        }
    }

    private boolean syncServerImages() {
        List<String> serverImages = curtain.getImages();

        if (serverImages.equals(lastServerImages)) {
            return false;
        }

        if (!localChanges) {
            orderedImages.clear();
            orderedImages.addAll(serverImages);
            locallyRemoved.clear();
        } else {
            for (String previous : lastServerImages) {
                if (!serverImages.contains(previous)) {
                    orderedImages.remove(previous);
                    locallyRemoved.remove(previous);
                }
            }

            for (String current : serverImages) {
                if (!lastServerImages.contains(current)
                        && !locallyRemoved.contains(current)
                        && !orderedImages.contains(current)) {
                    orderedImages.add(current);
                }
            }
        }

        lastServerImages.clear();
        lastServerImages.addAll(serverImages);

        return true;
    }

    private void clampScroll() {
        scrollOffset = Math.max(
                0,
                Math.min(
                        scrollOffset,
                        Math.max(0, orderedImages.size() - VISIBLE_ROWS)
                )
        );
    }

    private void buildWidgets() {
        clearWidgets();

        int visibleRows = Math.min(
                VISIBLE_ROWS,
                Math.max(0, orderedImages.size() - scrollOffset)
        );

        for (int row = 0; row < visibleRows; row++) {
            int index = scrollOffset + row;
            int rowY = listY + row * (ROW_HEIGHT + ROW_GAP);

            int buttonWidth = 34;
            int buttonHeight = ROW_HEIGHT - 4;
            int buttonY = rowY + 2;

            TelUi.FlatButton upButton = new TelUi.FlatButton(
                    listX + listWidth - buttonWidth * 3 - 12,
                    buttonY,
                    buttonWidth,
                    buttonHeight,
                    Component.literal("Up"),
                    TelUi.ButtonStyle.NORMAL,
                    button -> moveImage(index, -1)
            );

            upButton.active = index > 0;
            addRenderableWidget(upButton);

            TelUi.FlatButton downButton = new TelUi.FlatButton(
                    listX + listWidth - buttonWidth * 2 - 6,
                    buttonY,
                    buttonWidth,
                    buttonHeight,
                    Component.literal("Down"),
                    TelUi.ButtonStyle.NORMAL,
                    button -> moveImage(index, 1)
            );

            downButton.active = index < orderedImages.size() - 1;
            addRenderableWidget(downButton);

            addRenderableWidget(new TelUi.FlatButton(
                    listX + listWidth - buttonWidth,
                    buttonY,
                    buttonWidth,
                    buttonHeight,
                    Component.literal("X"),
                    TelUi.ButtonStyle.DANGER,
                    button -> removeImage(index)
            ));
        }

        int footerY = panelY + PANEL_HEIGHT - 34;

        int addWidth = 105;
        int cancelWidth = 88;
        int saveWidth = 112;
        int footerGap = 6;

        addRenderableWidget(new TelUi.FlatButton(
                panelX + PADDING,
                footerY,
                addWidth,
                20,
                Component.literal("Add PNG"),
                TelUi.ButtonStyle.NORMAL,
                button -> Minecraft.getInstance().setScreen(
                        new RollCurtainImagePickerScreen(this, pos)
                )
        ));

        addRenderableWidget(new TelUi.FlatButton(
                panelX + PANEL_WIDTH - PADDING - saveWidth - cancelWidth - footerGap,
                footerY,
                cancelWidth,
                20,
                Component.literal("Cancel"),
                TelUi.ButtonStyle.NORMAL,
                button -> Minecraft.getInstance().setScreen(parent)
        ));

        addRenderableWidget(new TelUi.FlatButton(
                panelX + PANEL_WIDTH - PADDING - saveWidth,
                footerY,
                saveWidth,
                20,
                Component.literal("Save Order"),
                TelUi.ButtonStyle.PRIMARY,
                button -> saveOrder()
        ));
    }

    private void moveImage(int index, int direction) {
        int destination = index + direction;

        if (index < 0 || index >= orderedImages.size()
                || destination < 0 || destination >= orderedImages.size()) {
            return;
        }

        Collections.swap(orderedImages, index, destination);
        localChanges = true;

        if (destination < scrollOffset) {
            scrollOffset = destination;
        } else if (destination >= scrollOffset + VISIBLE_ROWS) {
            scrollOffset = destination - VISIBLE_ROWS + 1;
        }

        clampScroll();
        buildWidgets();
    }

    private void removeImage(int index) {
        if (index < 0 || index >= orderedImages.size()) {
            return;
        }

        String removed = orderedImages.remove(index);

        locallyRemoved.add(removed);
        localChanges = true;

        clampScroll();
        buildWidgets();
    }

    private void saveOrder() {
        RollCurtainNetwork.sendImageOrder(pos, orderedImages);

        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    protected boolean scaledMouseScrolled(double mouseX, double mouseY, double delta) {
        boolean overList = mouseX >= listX
                && mouseX <= listX + listWidth
                && mouseY >= listY
                && mouseY < listY + VISIBLE_ROWS * (ROW_HEIGHT + ROW_GAP);

        if (!overList || delta == 0.0) {
            return super.scaledMouseScrolled(mouseX, mouseY, delta);
        }

        int direction = delta < 0 ? 1 : -1;
        int maximum = Math.max(0, orderedImages.size() - VISIBLE_ROWS);

        scrollOffset = Math.max(
                0,
                Math.min(maximum, scrollOffset + direction)
        );

        buildWidgets();
        return true;
    }

    @Override
    protected void renderScaled(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        TelUi.panel(
                graphics,
                panelX,
                panelY,
                PANEL_WIDTH,
                PANEL_HEIGHT
        );

        graphics.fill(
                panelX,
                panelY + 2,
                panelX + PANEL_WIDTH,
                panelY + 28,
                TelUi.HEADER
        );

        TelUi.hairline(
                graphics,
                panelX,
                panelY + 28,
                PANEL_WIDTH
        );

        graphics.drawString(
                font,
                Component.literal("Curtain Image Order"),
                panelX + PADDING,
                panelY + 9,
                TelUi.TITLE,
                false
        );

        TelUi.text(
                graphics,
                font,
                Component.literal("Top of the list = first DMX image cue"),
                panelX + PADDING,
                panelY + 37,
                TelUi.SUB
        );

        int visibleRows = Math.min(
                VISIBLE_ROWS,
                Math.max(0, orderedImages.size() - scrollOffset)
        );

        for (int row = 0; row < visibleRows; row++) {
            int index = scrollOffset + row;
            int rowY = listY + row * (ROW_HEIGHT + ROW_GAP);

            TelUi.card(
                    graphics,
                    listX,
                    rowY,
                    listWidth,
                    ROW_HEIGHT
            );

            String priority = String.format(
                    java.util.Locale.ROOT,
                    "%02d",
                    index + 1
            );

            TelUi.text(
                    graphics,
                    font,
                    Component.literal(priority),
                    listX + 8,
                    rowY + 8,
                    TelUi.ACCENT
            );

            String filename = TelUi.ellipsize(
                    font,
                    orderedImages.get(index),
                    listWidth - 160
            );

            TelUi.text(
                    graphics,
                    font,
                    Component.literal(filename),
                    listX + 40,
                    rowY + 8,
                    TelUi.TEXT
            );
        }

        if (orderedImages.isEmpty()) {
            TelUi.centered(
                    graphics,
                    font,
                    Component.literal("No images assigned"),
                    panelX + PANEL_WIDTH / 2,
                    panelY + 160,
                    TelUi.SUB
            );
        }

        String range = orderedImages.isEmpty()
                ? "0 images"
                : "Images " + (scrollOffset + 1)
                + "-" + (scrollOffset + visibleRows)
                + " of " + orderedImages.size();

        TelUi.text(
                graphics,
                font,
                Component.literal(range),
                panelX + PADDING,
                panelY + PANEL_HEIGHT - 50,
                TelUi.SUB
        );

        renderWidgets(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}