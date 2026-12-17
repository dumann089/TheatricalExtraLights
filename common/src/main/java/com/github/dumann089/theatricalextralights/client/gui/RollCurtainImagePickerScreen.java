
package com.github.dumann089.theatricalextralights.client.gui;

import com.github.dumann089.theatricalextralights.client.RollCurtainTextureCache;
import com.github.dumann089.theatricalextralights.net.RollCurtainNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

public class RollCurtainImagePickerScreen extends Screen {

    private static final int MAX_VISIBLE_ENTRIES = 10;
    private static final int ENTRY_HEIGHT = 23;

    private final Screen parent;
    private final BlockPos pos;
    private final Set<Path> selectedFiles = new LinkedHashSet<>();

    private Path currentDirectory;
    private boolean showingRoots;
    private int page;
    private int pageSize;

    private List<Path> entries = List.of();
    private EditBox pathField;
    private Button importButton;
    private String statusMessage = "";

    public RollCurtainImagePickerScreen(Screen parent, BlockPos pos) {
        super(Component.literal("Select PNG Images"));
        this.parent = parent;
        this.pos = pos;

        currentDirectory = Minecraft.getInstance()
                .gameDirectory.toPath().toAbsolutePath().normalize();
    }

    @Override
    protected void init() {
        super.init();
        rebuildPickerWidgets();
    }

    private void rebuildPickerWidgets() {
        clearWidgets();

        pageSize = Math.max(1,
                Math.min(MAX_VISIBLE_ENTRIES, (height - 190) / ENTRY_HEIGHT));

        entries = scanEntries();

        int pageCount = Math.max(1, (entries.size() + pageSize - 1) / pageSize);
        page = Math.max(0, Math.min(page, pageCount - 1));

        int pathWidth = Math.max(80, width - 145);

        pathField = new EditBox(font, 20, 47, pathWidth, 20,
                Component.literal("Folder path"));
        pathField.setMaxLength(512);
        pathField.setValue(showingRoots ? "" : currentDirectory.toString());
        addRenderableWidget(pathField);

        addRenderableWidget(Button.builder(Component.literal("Go"), b -> openTypedPath())
                .bounds(width - 115, 47, 95, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Parent Folder"), b -> goParent())
                .bounds(20, 73, 110, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Drives"), b -> showRoots())
                .bounds(136, 73, 85, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Refresh"), b -> refreshDirectory())
                .bounds(227, 73, 100, 20).build());

        int start = page * pageSize;
        int end = Math.min(entries.size(), start + pageSize);

        for (int i = start; i < end; i++) {
            Path entry = entries.get(i);
            boolean directory = Files.isDirectory(entry);

            Button button = Button.builder(entryLabel(entry), b -> {
                if (directory) {
                    currentDirectory = entry.toAbsolutePath().normalize();
                    showingRoots = false;
                    page = 0;
                    statusMessage = "";
                    rebuildPickerWidgets();
                } else {
                    Path normalized = entry.toAbsolutePath().normalize();

                    if (!selectedFiles.add(normalized)) {
                        selectedFiles.remove(normalized);
                    }

                    b.setMessage(entryLabel(entry));
                    updateImportButton();
                }
            }).bounds(20, 108 + (i - start) * ENTRY_HEIGHT,
                    width - 40, 20).build();

            addRenderableWidget(button);
        }

        int totalPages = Math.max(1, (entries.size() + pageSize - 1) / pageSize);

        addRenderableWidget(Button.builder(Component.literal("Previous"), b -> {
            page = Math.max(0, page - 1);
            rebuildPickerWidgets();
        }).bounds(20, height - 55, 95, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Next"), b -> {
            page = Math.min(totalPages - 1, page + 1);
            rebuildPickerWidgets();
        }).bounds(121, height - 55, 95, 20).build());

        importButton = Button.builder(importLabel(), b -> importSelectedFiles())
                .bounds(width / 2 - 160, height - 28, 195, 20).build();
        addRenderableWidget(importButton);

        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose())
                .bounds(width / 2 + 42, height - 28, 118, 20).build());
    }

    private Component entryLabel(Path entry) {
        String name = entry.getFileName() == null
                ? entry.toString()
                : entry.getFileName().toString();

        if (name.length() > 65) {
            name = name.substring(0, 62) + "...";
        }

        if (Files.isDirectory(entry)) {
            return Component.literal("[FOLDER] " + name);
        }

        boolean selected = selectedFiles.contains(entry.toAbsolutePath().normalize());
        return Component.literal((selected ? "[X] " : "[ ] ") + name);
    }

    private Component importLabel() {
        return Component.literal("Import Selected (" + selectedFiles.size() + ")");
    }

    private void updateImportButton() {
        if (importButton != null) {
            importButton.setMessage(importLabel());
        }
    }

    private List<Path> scanEntries() {
        List<Path> found = new ArrayList<>();

        if (showingRoots) {
            for (Path root : FileSystems.getDefault().getRootDirectories()) {
                found.add(root);
            }
            return found;
        }

        try (Stream<Path> stream = Files.list(currentDirectory)) {
            stream.filter(path ->
                    Files.isDirectory(path)
                            || (Files.isRegularFile(path) && isPng(path))
            ).forEach(found::add);
        } catch (IOException | SecurityException exception) {
            statusMessage = "Unable to access this folder.";
        }

        found.sort(
                Comparator.comparingInt((Path path) -> Files.isDirectory(path) ? 0 : 1)
                        .thenComparing(path -> {
                            Path name = path.getFileName();
                            return (name == null ? path.toString() : name.toString())
                                    .toLowerCase(Locale.ROOT);
                        })
        );

        return found;
    }

    private static boolean isPng(Path path) {
        Path fileName = path.getFileName();
        return fileName != null
                && fileName.toString().toLowerCase(Locale.ROOT).endsWith(".png");
    }

    private void openTypedPath() {
        String value = pathField.getValue().trim();

        if (value.isEmpty()) {
            statusMessage = "Enter a valid folder path.";
            return;
        }

        try {
            Path path = Path.of(value).toAbsolutePath().normalize();

            if (!Files.isDirectory(path)) {
                statusMessage = "Folder does not exist.";
                return;
            }

            currentDirectory = path;
            showingRoots = false;
            page = 0;
            statusMessage = "";
            rebuildPickerWidgets();
        } catch (Exception exception) {
            statusMessage = "Invalid folder path.";
        }
    }

    private void goParent() {
        if (showingRoots) {
            showingRoots = false;
            rebuildPickerWidgets();
            return;
        }

        Path parentDirectory = currentDirectory.getParent();

        if (parentDirectory == null) {
            showingRoots = true;
        } else {
            currentDirectory = parentDirectory;
        }

        page = 0;
        statusMessage = "";
        rebuildPickerWidgets();
    }

    private void showRoots() {
        showingRoots = true;
        page = 0;
        statusMessage = "";
        rebuildPickerWidgets();
    }

    private void refreshDirectory() {
        statusMessage = "";
        rebuildPickerWidgets();
    }

    private void importSelectedFiles() {
        if (selectedFiles.isEmpty()) {
            statusMessage = "Select one or more PNG files first.";
            return;
        }

        int imported = 0;

        for (Path file : selectedFiles) {
            try {
                if (!Files.isRegularFile(file) || !isPng(file)) {
                    continue;
                }

                long fileSize = Files.size(file);

                if (fileSize <= 0 || fileSize > RollCurtainNetwork.MAX_IMAGE_BYTES) {
                    continue;
                }

                byte[] data = Files.readAllBytes(file);

                if (!isPngData(data)) {
                    continue;
                }

                String originalName = file.getFileName()
                        .toString()
                        .replaceAll("(?i)\\.png$", "")
                        .replaceAll("[^A-Za-z0-9_.-]", "_");

                if (originalName.length() > 100) {
                    originalName = originalName.substring(0, 100);
                }

                String uniqueName = UUID.randomUUID().toString().substring(0, 8)
                        + "_" + originalName + ".png";

                RollCurtainTextureCache.acceptImage(uniqueName, data);
                RollCurtainNetwork.uploadImage(pos, uniqueName, data);

                imported++;
            } catch (IOException | SecurityException exception) {
                exception.printStackTrace();
            }
        }

        selectedFiles.clear();

        if (imported > 0) {
            Minecraft.getInstance().setScreen(parent);
        } else {
            statusMessage = "No images imported. Check that PNG files are valid and under 1 MiB.";
            rebuildPickerWidgets();
        }
    }

    private static boolean isPngData(byte[] data) {
        return data.length >= 8
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47
                && data[4] == 0x0D
                && data[5] == 0x0A
                && data[6] == 0x1A
                && data[7] == 0x0A;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);

        graphics.drawCenteredString(font, "SELECT PNG IMAGES",
                width / 2, 15, 0xFFFFFF);

        graphics.drawString(font,
                showingRoots ? "Select a drive:" : "Current folder:",
                20, 32, 0xFFFFFF);

        graphics.drawString(font,
                "Click folders to open them. Click PNG files to select them.",
                20, 96, 0xB0B0B0);

        int totalPages = Math.max(1, (entries.size() + pageSize - 1) / pageSize);

        graphics.drawString(font,
                "Page " + (page + 1) + " / " + totalPages
                        + "     Entries: " + entries.size(),
                225, height - 49, 0xFFFFFF);

        graphics.drawString(font,
                "Selected: " + selectedFiles.size(),
                20, height - 76, 0xFFFFFF);

        if (entries.isEmpty()) {
            graphics.drawCenteredString(font,
                    showingRoots ? "No drives available."
                            : "No folders or PNG files found.",
                    width / 2, 145, 0xB0B0B0);
        }

        if (!statusMessage.isEmpty()) {
            graphics.drawCenteredString(font, statusMessage,
                    width / 2, height - 90, 0xFF5555);
        }
    }
}
