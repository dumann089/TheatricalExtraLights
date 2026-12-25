package com.github.dumann089.theatricalextralights.client.broadcast;

import com.github.dumann089.theatricalextralights.client.show.ShowPlaybackSender;
import com.github.dumann089.theatricalextralights.show.ShowRecording;
import com.github.dumann089.theatricalextralights.show.ShowRecordingStore;
import com.github.dumann089.theatricalextralights.items.ShowControl;
import com.github.dumann089.theatricalextralights.net.ModNetworkHandler;
import com.github.dumann089.theatricalextralights.net.ShowControlPacket;
import com.github.dumann089.theatricalextralights.net.ShowStatusPacket;
import com.github.dumann089.theatricalextralights.net.ShowStatusRequestPacket;
import com.github.dumann089.theatricalextralights.net.SyncCameraListPacket;
import com.github.dumann089.theatricalextralights.net.SyncRequestCamerasPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Menu do Show Master (junta o antigo sincronizador de animações e o Show Master): três abas com os tipos de
 * animação do mundo, cada uma com play/stop, e "Play all" / "Stop all" para tudo de uma vez.
 * <ul>
 *   <li><b>Câmeras</b>: lista as câmeras (o servidor informa), cada uma com a gravação escolhida (clicar troca para a
 *       próxima, e volta a "nenhuma"). Tocar entrega as gravações escolhidas e começa todas no mesmo instante.</li>
 *   <li><b>Mesas de corte</b>: a sequência gravada de cada switcher carregado; clicar toca ou para.</li>
 *   <li><b>Público</b>: a sequência gravada do público.</li>
 * </ul>
 */
public class AnimationSyncScreen extends Screen {

    private static final int ROWS = 4;

    private enum Tab {
        CAMERAS, DESKS, CROWD, SHOWS
    }

    private static boolean loop;
    private static Tab lastTab = Tab.CAMERAS;
    /** Gravação escolhida de cada câmera (por nome); fica guardada entre uma abertura e outra. */
    private static final Map<Integer, String> ASSIGNED = new HashMap<>();

    /** Arquivo do show escolhido; fica guardado entre uma abertura e outra. */
    private static String selectedShow;

    private final List<ShowRecording> shows = ShowRecordingStore.list();
    private final List<CameraRecording> broadcastRecordings = CameraRecordingStore.list(false);
    private final List<CameraRecording> jibRecordings = CameraRecordingStore.list(true);
    private List<SyncCameraListPacket.Entry> cameras = new ArrayList<>();
    private ShowStatusPacket status;
    private Tab tab = lastTab;
    private boolean received;
    private int page;
    private int refreshTicks;

    public AnimationSyncScreen() {
        super(Component.translatable("gui.theatricalextralights.sync.title"));
        requestAll();
    }

    /** Chamado quando o servidor manda o estado das mesas de corte e do público. */
    public static void onShowStatus(ShowStatusPacket packet) {
        if (Minecraft.getInstance().screen instanceof AnimationSyncScreen screen) {
            screen.updateStatus(packet);
        }
    }

    private void updateStatus(ShowStatusPacket packet) {
        boolean changed = status == null || !status.desks.equals(packet.desks) || status.crowdSteps != packet.crowdSteps
                || status.crowdPlaying != packet.crowdPlaying || status.crowdAllowed != packet.crowdAllowed;
        status = packet;
        if (changed) {
            rebuildWidgets();
        }
    }

    private static void requestAll() {
        requestCameras();
        ModNetworkHandler.CHANNEL.sendToServer(new ShowStatusRequestPacket());
    }

    /** Chamado quando o servidor manda a lista de câmeras. */
    public static void onCameraList(List<SyncCameraListPacket.Entry> list) {
        if (Minecraft.getInstance().screen instanceof AnimationSyncScreen screen) {
            screen.update(list);
        }
    }

    private static void requestCameras() {
        ModNetworkHandler.CHANNEL.sendToServer(new SyncRequestCamerasPacket());
    }

    private void update(List<SyncCameraListPacket.Entry> list) {
        LocalPlayer player = Minecraft.getInstance().player;
        List<SyncCameraListPacket.Entry> sorted = new ArrayList<>(list);
        if (player != null) {
            sorted.sort(Comparator.comparingDouble(e -> player.distanceToSqr(e.x() + 0.5, e.y(), e.z() + 0.5)));
        }
        if (!received || !sorted.equals(cameras)) {
            received = true;
            cameras = sorted;
            rebuildWidgets();
        }
    }

    @Override
    public void tick() {
        if (++refreshTicks >= 20) {
            refreshTicks = 0;
            requestAll(); // mantém as listas e as marcas "tocando" em dia
        }
    }

    private List<CameraRecording> recordingsFor(SyncCameraListPacket.Entry camera) {
        return camera.jib() ? jibRecordings : broadcastRecordings;
    }

    private CameraRecording assignedRecording(SyncCameraListPacket.Entry camera) {
        String name = ASSIGNED.get(camera.id());
        if (name == null) {
            return null;
        }
        for (CameraRecording recording : recordingsFor(camera)) {
            if (recording.name.equals(name)) {
                return recording;
            }
        }
        return null;
    }

    private boolean anyAssigned() {
        for (SyncCameraListPacket.Entry camera : cameras) {
            if (assignedRecording(camera) != null) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void init() {
        int left = width / 2 - 170;
        int y0 = Math.max(40, height / 2 - 100);

        // abas
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            Tab target = tabs[i];
            Button button = Button.builder(tabLabel(target), b -> {
                tab = target;
                lastTab = target;
                page = 0;
                rebuildWidgets();
            }).bounds(left + i * 86, y0, 82, 20).build();
            button.active = tab != target;
            addRenderableWidget(button);
        }

        int rowsTop = y0 + 26;
        int count = tab == Tab.CAMERAS ? cameras.size() : tab == Tab.DESKS ? desks().size()
                : tab == Tab.SHOWS ? shows.size() : 0;
        int pages = Math.max(1, (count + ROWS - 1) / ROWS);
        page = Mth.clamp(page, 0, pages - 1);
        for (int row = 0; row < ROWS; row++) {
            int index = page * ROWS + row;
            if (index >= count) {
                break;
            }
            if (tab == Tab.CAMERAS) {
                SyncCameraListPacket.Entry camera = cameras.get(index);
                addRenderableWidget(Button.builder(rowLabel(camera), button -> cycle(camera))
                        .bounds(left, rowsTop + row * 22, 340, 20).build());
            } else if (tab == Tab.SHOWS) {
                ShowRecording show = shows.get(index);
                String label = (show.fileName.equals(selectedShow) ? "> " : "") + show.name + "   "
                        + ShowRecording.formatTime(show.durationSeconds()) + "   " + show.fixtures.size() + " fixtures";
                addRenderableWidget(Button.builder(Component.literal(label), button -> {
                    // clicar de novo no escolhido desmarca
                    selectedShow = show.fileName.equals(selectedShow) ? null : show.fileName;
                    rebuildWidgets();
                }).bounds(left, rowsTop + row * 22, 340, 20).build());
            } else {
                ShowStatusPacket.Desk desk = desks().get(index);
                Button button = Button.builder(deskLabel(desk), b -> toggleDesk(desk))
                        .bounds(left, rowsTop + row * 22, 340, 20).build();
                button.active = desk.steps() > 0;
                addRenderableWidget(button);
            }
        }

        int navY = rowsTop + ROWS * 22 + 2;
        if (tab != Tab.CROWD) {
            Button previous = Button.builder(Component.literal("<"), button -> {
                page--;
                rebuildWidgets();
            }).bounds(left, navY, 20, 20).build();
            previous.active = page > 0;
            addRenderableWidget(previous);
            Button next = Button.builder(Component.literal(">"), button -> {
                page++;
                rebuildWidgets();
            }).bounds(left + 320, navY, 20, 20).build();
            next.active = page < pages - 1;
            addRenderableWidget(next);
        }

        // ações da aba
        int actionY = navY + 24;
        switch (tab) {
            case CAMERAS -> {
                Button play = Button.builder(Component.translatable("gui.theatricalextralights.sync.play_cameras"),
                        button -> playCameras()).bounds(left, actionY, 110, 20).build();
                play.active = anyAssigned();
                addRenderableWidget(play);
                addRenderableWidget(Button.builder(Component.translatable("gui.theatricalextralights.sync.stop_cameras"),
                        button -> stopCameras()).bounds(left + 115, actionY, 110, 20).build());
                addRenderableWidget(Button.builder(Component.translatable(loop
                                ? "gui.theatricalextralights.recorder.loop_on"
                                : "gui.theatricalextralights.recorder.loop_off"),
                        button -> {
                            loop = !loop;
                            rebuildWidgets();
                        }).bounds(left + 230, actionY, 110, 20).build());
            }
            case DESKS -> {
                addRenderableWidget(Button.builder(Component.translatable("gui.theatricalextralights.sync.play_desks"),
                        button -> control(true, ShowControl.NONE, new int[0], ShowControl.ALL, new long[0], false, false))
                        .bounds(left, actionY, 110, 20).build());
                addRenderableWidget(Button.builder(Component.translatable("gui.theatricalextralights.sync.stop_desks"),
                        button -> control(false, ShowControl.NONE, new int[0], ShowControl.ALL, new long[0], false, false))
                        .bounds(left + 115, actionY, 110, 20).build());
            }
            case SHOWS -> {
                Button play = Button.builder(Component.translatable("gui.theatricalextralights.sync.play_show"),
                        button -> playShow()).bounds(left, actionY, 110, 20).build();
                play.active = selectedRecording() != null;
                addRenderableWidget(play);
                addRenderableWidget(Button.builder(Component.translatable("gui.theatricalextralights.sync.stop_show"),
                        button -> control(false, ShowControl.NONE, new int[0], ShowControl.NONE, new long[0], false, true))
                        .bounds(left + 115, actionY, 110, 20).build());
                addRenderableWidget(Button.builder(Component.translatable(loop
                                ? "gui.theatricalextralights.recorder.loop_on"
                                : "gui.theatricalextralights.recorder.loop_off"),
                        button -> {
                            loop = !loop;
                            rebuildWidgets();
                        }).bounds(left + 230, actionY, 110, 20).build());
            }
            case CROWD -> {
                boolean allowed = status != null && status.crowdAllowed;
                Button play = Button.builder(Component.translatable("gui.theatricalextralights.sync.play_crowd"),
                        button -> control(true, ShowControl.NONE, new int[0], ShowControl.NONE, new long[0], true, false))
                        .bounds(left, actionY, 110, 20).build();
                play.active = allowed && status.crowdSteps > 0;
                addRenderableWidget(play);
                Button stop = Button.builder(Component.translatable("gui.theatricalextralights.sync.stop_crowd"),
                        button -> control(false, ShowControl.NONE, new int[0], ShowControl.NONE, new long[0], true, false))
                        .bounds(left + 115, actionY, 110, 20).build();
                stop.active = allowed;
                addRenderableWidget(stop);
            }
        }

        // tudo de uma vez
        int allY = actionY + 24;
        addRenderableWidget(Button.builder(Component.translatable("gui.theatricalextralights.sync.play_all"),
                button -> playAll()).bounds(left, allY, 110, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.theatricalextralights.sync.stop_all"),
                button -> control(false, ShowControl.ALL, new int[0], ShowControl.ALL, new long[0], true, true))
                .bounds(left + 115, allY, 110, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(left + 230, allY, 110, 20).build());
    }

    private List<ShowStatusPacket.Desk> desks() {
        List<ShowStatusPacket.Desk> list = status == null ? new ArrayList<>() : new ArrayList<>(status.desks);
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            list.sort(Comparator.comparingDouble(d -> player.distanceToSqr(
                    d.pos().getX() + 0.5, d.pos().getY(), d.pos().getZ() + 0.5)));
        }
        return list;
    }

    private Component tabLabel(Tab target) {
        String key = switch (target) {
            case CAMERAS -> "cameras";
            case DESKS -> "desks";
            case CROWD -> "crowd";
            case SHOWS -> "shows";
        };
        return Component.translatable("gui.theatricalextralights.sync.tab." + key);
    }

    private Component rowLabel(SyncCameraListPacket.Entry camera) {
        String base = Component.translatable(camera.entityKey()).getString()
                + (camera.owner().isEmpty() ? "" : " (" + camera.owner() + ")");
        String kind = camera.name().isEmpty() ? base : camera.name() + " [" + base + "]";
        CameraRecording recording = assignedRecording(camera);
        String animation = recording == null ? "—" : recording.name;
        LocalPlayer player = Minecraft.getInstance().player;
        int distance = player == null ? 0
                : (int) Math.sqrt(player.distanceToSqr(camera.x() + 0.5, camera.y(), camera.z() + 0.5));
        return Component.literal((camera.playing() ? "▶ " : "") + kind + "  " + camera.x() + ", " + camera.y()
                + ", " + camera.z() + "  (" + distance + "m)  →  " + animation);
    }

    private Component deskLabel(ShowStatusPacket.Desk desk) {
        LocalPlayer player = Minecraft.getInstance().player;
        int distance = player == null ? 0 : (int) Math.sqrt(player.distanceToSqr(
                desk.pos().getX() + 0.5, desk.pos().getY(), desk.pos().getZ() + 0.5));
        return Component.literal((desk.playing() ? "▶ " : "") + Component.translatable(
                "gui.theatricalextralights.sync.desk").getString() + "  " + desk.pos().getX() + ", "
                + desk.pos().getY() + ", " + desk.pos().getZ() + "  (" + distance + "m)  →  "
                + Component.translatable("gui.theatricalextralights.sync.steps", desk.steps()).getString());
    }

    /** Próxima gravação da variante; depois da última, volta a "nenhuma". */
    private void cycle(SyncCameraListPacket.Entry camera) {
        List<CameraRecording> options = recordingsFor(camera);
        CameraRecording current = assignedRecording(camera);
        int next = current == null ? 0 : options.indexOf(current) + 1;
        if (next >= options.size()) {
            ASSIGNED.remove(camera.id());
        } else {
            ASSIGNED.put(camera.id(), options.get(next).name);
        }
        rebuildWidgets();
    }

    private void toggleDesk(ShowStatusPacket.Desk desk) {
        control(!desk.playing(), ShowControl.NONE, new int[0], ShowControl.LIST,
                new long[]{desk.pos().asLong()}, false, false);
    }

    /** Entrega a gravação escolhida de cada câmera (sem tocar) e devolve os ids das câmeras armadas. */
    private int[] armAssigned() {
        List<Integer> ids = new ArrayList<>();
        for (SyncCameraListPacket.Entry camera : cameras) {
            CameraRecording recording = assignedRecording(camera);
            if (recording != null) {
                // Cada câmera recebe e guarda a sua gravação, sem tocar ainda.
                CameraRecordingSender.send(camera.id(), recording.frames, 0, 0, loop, true, recording);
                ids.add(camera.id());
            }
        }
        return ids.stream().mapToInt(Integer::intValue).toArray();
    }

    private void playCameras() {
        int[] ids = armAssigned();
        if (ids.length > 0) {
            // Chega depois de todos os pedaços (mesma conexão, em ordem) e dispara tudo junto.
            control(true, ShowControl.LIST, ids, ShowControl.NONE, new long[0], false, false);
        }
    }

    private void stopCameras() {
        int[] ids = cameras.stream().mapToInt(SyncCameraListPacket.Entry::id).toArray();
        if (ids.length > 0) {
            control(false, ShowControl.LIST, ids, ShowControl.NONE, new long[0], false, false);
        }
    }

    /** Tudo no mesmo tick: câmeras armadas (as escolhidas agora e as já armadas), mesas de corte e público. */
    private void playAll() {
        armAssigned();
        boolean show = armShow();
        control(true, ShowControl.ALL, new int[0], ShowControl.ALL, new long[0], true, show);
    }

    private ShowRecording selectedRecording() {
        for (ShowRecording show : shows) {
            if (show.fileName.equals(selectedShow)) {
                return show;
            }
        }
        return null;
    }

    /** Carrega o show escolhido (sem tocar). Falso se não há show escolhido. */
    private boolean armShow() {
        ShowRecording show = selectedRecording();
        if (show == null) {
            return false;
        }
        ShowPlaybackSender.arm(show, loop);
        return true;
    }

    private void playShow() {
        if (armShow()) {
            control(true, ShowControl.NONE, new int[0], ShowControl.NONE, new long[0], false, true);
        }
    }

    private void control(boolean start, int cameraMode, int[] cameraIds, int deskMode, long[] deskPositions,
                         boolean crowd, boolean show) {
        ModNetworkHandler.CHANNEL.sendToServer(
                new ShowControlPacket(start, cameraMode, cameraIds, deskMode, deskPositions, crowd, show));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        Component hint;
        switch (tab) {
            case CAMERAS -> hint = !received
                    ? Component.translatable("gui.theatricalextralights.sync.searching")
                    : cameras.isEmpty()
                    ? Component.translatable("gui.theatricalextralights.sync.none")
                    : Component.translatable("gui.theatricalextralights.sync.hint");
            case DESKS -> hint = status == null
                    ? Component.translatable("gui.theatricalextralights.sync.searching")
                    : status.desks.isEmpty()
                    ? Component.translatable("gui.theatricalextralights.sync.desks.none")
                    : Component.translatable("gui.theatricalextralights.sync.desks.hint");
            case SHOWS -> hint = Component.translatable(shows.isEmpty()
                    ? "gui.theatricalextralights.sync.shows.none"
                    : "gui.theatricalextralights.sync.shows.hint");
            default -> hint = Component.translatable("gui.theatricalextralights.sync.crowd.hint");
        }
        graphics.drawCenteredString(font, hint, width / 2, 26, 0xAAAAAA);
        if (tab == Tab.CROWD) {
            graphics.drawCenteredString(font, crowdInfo(), width / 2, Math.max(40, height / 2 - 100) + 40, 0xFFFFFF);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private Component crowdInfo() {
        if (status == null) {
            return Component.translatable("gui.theatricalextralights.sync.searching");
        }
        if (!status.crowdAllowed) {
            return Component.translatable("gui.theatricalextralights.sync.crowd.denied");
        }
        String state = Component.translatable(status.crowdSteps <= 0
                ? "gui.theatricalextralights.sync.crowd.empty"
                : status.crowdPlaying
                ? "gui.theatricalextralights.sync.crowd.playing"
                : "gui.theatricalextralights.sync.crowd.stopped").getString();
        return Component.translatable("gui.theatricalextralights.sync.crowd.info", status.crowdSteps, state);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
