
package com.github.dumann089.theatricalextralights.client.gui;

import com.github.dumann089.theatricalextralights.client.show.ShowPlaybackSender;
import com.github.dumann089.theatricalextralights.show.ShowRecorder;
import com.github.dumann089.theatricalextralights.show.ShowRecording;
import com.github.dumann089.theatricalextralights.show.ShowRecordingStore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class ShowManagerScreen extends Screen {
    private static final int PANEL_WIDTH = 390;
    private static final int PANEL_HEIGHT = 286;
    private static final int ROWS = 5;
    private static final int ROW_HEIGHT = 22;

    private static boolean loop;

    private List<ShowRecording> recordings;

    private String selectedFile;
    private String nameDraft = "";

    private EditBox nameBox;

    private int page;
    private int panelLeft;
    private int panelTop;

    private boolean confirmDelete;

    public ShowManagerScreen() {
        super(Component.literal("Show Recorder & Player"));
        recordings = ShowRecordingStore.list();

        if (ShowRecorder.isRecording()) {
            nameDraft = ShowRecorder.getRecordingName();
        }
    }

    @Override
    protected void init() {
        panelLeft = (width - PANEL_WIDTH) / 2;
        panelTop = Math.max(6, (height - PANEL_HEIGHT) / 2);

        int pages = Math.max(
                1,
                (recordings.size() + ROWS - 1) / ROWS
        );

        page = Mth.clamp(page, 0, pages - 1);

        int listY = panelTop + 42;

        for (int row = 0; row < ROWS; row++) {
            int index = page * ROWS + row;

            if (index >= recordings.size()) break;

            ShowRecording recording = recordings.get(index);

            boolean selected = recording.fileName.equals(selectedFile);

            String label = (selected ? "> " : "")
                    + recording.name
                    + "   "
                    + ShowRecording.formatTime(recording.durationSeconds())
                    + "   "
                    + recording.fixtures.size()
                    + " fixtures";

            addRenderableWidget(Button.builder(
                    Component.literal(label),
                    button -> {
                        selectedFile = recording.fileName;
                        nameDraft = recording.name;
                        confirmDelete = false;
                        refresh();
                    }
            ).bounds(
                    panelLeft,
                    listY + row * ROW_HEIGHT,
                    PANEL_WIDTH,
                    20
            ).build());
        }

        int navigationY = panelTop + 154;

        Button previous = Button.builder(
                Component.literal("<"),
                button -> {
                    page--;
                    refresh();
                }
        ).bounds(panelLeft, navigationY, 40, 20).build();

        previous.active = page > 0;
        addRenderableWidget(previous);

        Button next = Button.builder(
                Component.literal(">"),
                button -> {
                    page++;
                    refresh();
                }
        ).bounds(
                panelLeft + PANEL_WIDTH - 40,
                navigationY,
                40,
                20
        ).build();

        next.active = page < pages - 1;
        addRenderableWidget(next);

        int nameY = panelTop + 181;

        nameBox = new EditBox(
                font,
                panelLeft,
                nameY,
                260,
                20,
                Component.literal("Show name")
        );

        nameBox.setMaxLength(48);
        nameBox.setHint(Component.literal("Enter show name"));
        nameBox.setValue(nameDraft);

        addRenderableWidget(nameBox);

        Button rename = Button.builder(
                Component.literal("RENAME"),
                button -> rename()
        ).bounds(
                panelLeft + 266,
                nameY,
                124 - 6,
                20
        ).build();

        rename.active = getSelected() != null;
        addRenderableWidget(rename);

        int actionY = panelTop + 209;
        int buttonWidth = 93;
        int buttonGap = 6;

        String recordLabel = ShowRecorder.isRecording()
                ? "STOP & SAVE"
                : "REC";

        addRenderableWidget(Button.builder(
                Component.literal(recordLabel),
                button -> record()
        ).bounds(
                panelLeft,
                actionY,
                buttonWidth,
                20
        ).build());

        Button play = Button.builder(
                Component.literal("PLAY"),
                button -> play()
        ).bounds(
                panelLeft + buttonWidth + buttonGap,
                actionY,
                buttonWidth,
                20
        ).build();

        play.active = getSelected() != null && !ShowRecorder.isRecording();
        addRenderableWidget(play);

        addRenderableWidget(Button.builder(
                Component.literal("STOP"),
                button -> ShowPlaybackSender.stop()
        ).bounds(
                panelLeft + (buttonWidth + buttonGap) * 2,
                actionY,
                buttonWidth,
                20
        ).build());

        Button delete = Button.builder(
                Component.literal(confirmDelete ? "CONFIRM" : "DELETE"),
                button -> delete()
        ).bounds(
                panelLeft + (buttonWidth + buttonGap) * 3,
                actionY,
                buttonWidth,
                20
        ).build();

        delete.active = getSelected() != null;
        addRenderableWidget(delete);

        int footerY = panelTop + 237;

        int loopWidth = 120;
        int folderWidth = 134;
        int doneWidth = 120;
        int footerGap = 8;

        addRenderableWidget(Button.builder(
                Component.literal(loop ? "LOOP: ON" : "LOOP: OFF"),
                button -> {
                    loop = !loop;
                    refresh();
                }
        ).bounds(
                panelLeft,
                footerY,
                loopWidth,
                20
        ).build());

        addRenderableWidget(Button.builder(
                Component.literal("SHOWS FOLDER"),
                button -> ShowRecordingStore.openDirectory()
        ).bounds(
                panelLeft + loopWidth + footerGap,
                footerY,
                folderWidth,
                20
        ).build());

        addRenderableWidget(Button.builder(
                CommonComponents.GUI_DONE,
                button -> onClose()
        ).bounds(
                panelLeft + loopWidth + footerGap + folderWidth + footerGap,
                footerY,
                doneWidth,
                20
        ).build());
    }

    private ShowRecording getSelected() {
        if (selectedFile == null) return null;

        for (ShowRecording recording : recordings) {
            if (recording.fileName.equals(selectedFile)) {
                return recording;
            }
        }

        return null;
    }

    private void refresh() {
        if (nameBox != null) {
            nameDraft = nameBox.getValue();
        }

        recordings = ShowRecordingStore.list();

        if (getSelected() == null) {
            selectedFile = null;
        }

        rebuildWidgets();
    }

    private void record() {
        Minecraft minecraft = Minecraft.getInstance();

        if (ShowRecorder.isRecording()) {
            ShowRecording recording = ShowRecorder.stop();

            if (recording == null) return;

            try {
                ShowRecordingStore.save(recording);

                selectedFile = recording.fileName;
                nameDraft = recording.name;
                confirmDelete = false;

                refresh();
            } catch (IOException e) {
                if (minecraft.player != null) {
                    minecraft.player.displayClientMessage(
                            Component.literal("Could not save show: " + e.getMessage()),
                            false
                    );
                }
            }

            return;
        }

        String requestedName = nameBox == null
                ? "Show"
                : nameBox.getValue().trim();

        if (!ShowRecorder.start(minecraft, requestedName)) {
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.literal(
                                "No compatible fixtures found or the Stage exceeds the recording limit."
                        ),
                        false
                );
            }

            return;
        }

        minecraft.setScreen(null);
    }

    private void play() {
        ShowRecording selected = getSelected();

        if (selected == null || ShowRecorder.isRecording()) return;

        ShowPlaybackSender.play(selected, loop);
        onClose();
    }

    private void rename() {
        ShowRecording selected = getSelected();

        if (selected == null || nameBox == null) return;

        String newName = nameBox.getValue().trim();

        if (newName.isBlank()) return;

        if (ShowRecordingStore.rename(selected.fileName, newName)) {
            nameDraft = newName;
            confirmDelete = false;
            refresh();
        }
    }

    private void delete() {
        ShowRecording selected = getSelected();

        if (selected == null) return;

        if (!confirmDelete) {
            confirmDelete = true;
            refresh();
            return;
        }

        ShowRecordingStore.delete(selected.fileName);

        selectedFile = null;
        nameDraft = "";
        confirmDelete = false;
        page = 0;

        refresh();
    }

    @Override
    public void render(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        renderBackground(graphics);

        graphics.fill(
                panelLeft - 7,
                panelTop - 7,
                panelLeft + PANEL_WIDTH + 7,
                panelTop + PANEL_HEIGHT + 7,
                0xE9101016
        );

        graphics.renderOutline(
                panelLeft - 7,
                panelTop - 7,
                PANEL_WIDTH + 14,
                PANEL_HEIGHT + 14,
                0xFF383840
        );

        graphics.drawCenteredString(
                font,
                title,
                width / 2,
                panelTop + 9,
                0xFFFFFF
        );

        String status;

        if (ShowRecorder.isRecording()) {
            status = "RECORDING  "
                    + ShowRecording.formatTime(
                    ShowRecorder.getElapsedTicks() / 20.0F
            )
                    + "  |  "
                    + ShowRecorder.getFixtureCount()
                    + " fixtures";
        } else {
            status = "SHOW LIBRARY  |  " + recordings.size() + " shows";
        }

        graphics.drawCenteredString(
                font,
                status,
                width / 2,
                panelTop + 26,
                ShowRecorder.isRecording() ? 0xFFFF5555 : 0xFFAAAAAA
        );

        if (recordings.isEmpty()) {
            graphics.drawCenteredString(
                    font,
                    "No shows recorded yet.",
                    width / 2,
                    panelTop + 90,
                    0xFFAAAAAA
            );
        } else if (getSelected() != null) {
            ShowRecording selected = getSelected();

            String information = selected.frames.size()
                    + " recorded frames  |  "
                    + selected.fixtures.size()
                    + " fixtures";

            graphics.drawCenteredString(
                    font,
                    information,
                    width / 2,
                    panelTop + 171,
                    0xFF888888
            );
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}