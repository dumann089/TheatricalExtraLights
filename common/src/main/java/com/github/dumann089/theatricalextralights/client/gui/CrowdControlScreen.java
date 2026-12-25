package com.github.dumann089.theatricalextralights.client.gui;

import com.github.dumann089.theatricalextralights.client.crowd.CrowdClientState;
import com.github.dumann089.theatricalextralights.client.crowd.gpu.CrowdGpu;
import com.github.dumann089.theatricalextralights.crowd.CrowdNet;
import com.github.dumann089.theatricalextralights.crowd.CrowdSequence;
import com.github.dumann089.theatricalextralights.crowd.CrowdSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Menu único do público (tecla J). Não lista blocos: age sobre TODOS os "Crowd Member" do mundo. Cada mudança é
 * enviada na hora ao servidor (precisa de op, criativo ou ser o dono do mundo) e volta sincronizada a todos.
 * A linha de baixo é o gravador de sequências, no mesmo molde da mesa de corte: REC grava as suas mudanças com o
 * tempo, PLAY repete (no servidor, sem precisar ficar no menu), LOOP repete em círculo.
 */
public class CrowdControlScreen extends Screen {

    private static final int W = 240;
    private static final int ROW = 22;
    private static final int LIST_ROW = 19;

    @Nullable
    private final Screen parent;
    @Nullable
    private final CrowdClientState.Aimed aimed;
    private CrowdSettings draft;
    private int lastApplied;
    private int statusY;
    private int listY;
    private final List<String> players = new ArrayList<>();

    public CrowdControlScreen(@Nullable Screen parent, @Nullable CrowdClientState.Aimed aimed) {
        super(Component.translatable("tel.crowd.title"));
        this.parent = parent;
        this.aimed = aimed;
        this.draft = CrowdClientState.settings().copy();
        this.lastApplied = CrowdClientState.appliedCount();
    }

    @Override
    protected void init() {
        loadPlayers();
        CrowdSequence.Status st = CrowdClientState.status();
        boolean sit = draft.posture == CrowdSettings.Posture.SITTING;
        boolean pickPlayer = draft.lookMode == CrowdSettings.LookMode.PLAYER;
        boolean pickEntity = draft.lookMode == CrowdSettings.LookMode.ENTITY;
        // altura total, para centralizar: lista (cabeçalho + 4) + assento + olhar (+ alvo) + gravador + Pronto
        int total = 12 + 4 * LIST_ROW + 6 + (sit ? ROW : 0) + ROW + ((pickPlayer || pickEntity) ? ROW : 0) + 14 + ROW + ROW + ROW + ROW + ROW + 28;
        int x = this.width / 2 - W / 2;
        int y = Math.max(26, this.height / 2 - total / 2);

        // ---- lista de animações: escolhe a animação exata (postura + clima), uma coluna para cada postura
        int colW = (W - 4) / 2;
        listY = y;
        y += 12;
        CrowdSettings.Mood[] moods = CrowdSettings.Mood.values();
        for (int col = 0; col < 2; col++) {
            CrowdSettings.Posture posture = col == 0 ? CrowdSettings.Posture.STANDING : CrowdSettings.Posture.SITTING;
            int bx = x + col * (colW + 4);
            for (int i = 0; i < moods.length; i++) {
                CrowdSettings.Mood mood = moods[i];
                boolean selected = draft.posture == posture && draft.mood == mood;
                Component name = Component.translatable("tel.crowd.anim." + mood.name().toLowerCase());
                Component text = selected
                        ? Component.literal("\u25B6 ").append(name).withStyle(net.minecraft.ChatFormatting.YELLOW)
                        : name;
                addRenderableWidget(Button.builder(text, b -> {
                    draft.posture = posture;
                    draft.mood = mood;
                    changed();
                }).bounds(bx, y + i * LIST_ROW, colW, LIST_ROW - 2).build());
            }
        }
        y += 4 * LIST_ROW + 6;

        if (sit) {
            addRenderableWidget(Button.builder(label("tel.crowd.seat", draft.seatOnStep ? "tel.crowd.seat.step" : "tel.crowd.seat.floor"),
                    b -> {
                        draft.seatOnStep = !draft.seatOnStep;
                        changed();
                    }).bounds(x, y, W, 20).build());
            y += ROW;
        }

        addRenderableWidget(Button.builder(label("tel.crowd.look", "tel.crowd.look." + draft.lookMode.name().toLowerCase()),
                b -> {
                    draft.lookMode = cycle(CrowdSettings.LookMode.values(), draft.lookMode);
                    if (draft.lookMode == CrowdSettings.LookMode.PLAYER && draft.targetPlayer.isEmpty() && !players.isEmpty()) {
                        draft.targetPlayer = players.get(0);
                    }
                    changed();
                }).bounds(x, y, W, 20).build());
        y += ROW;

        if (pickPlayer) {
            int idx = players.indexOf(draft.targetPlayer);
            Button prev = Button.builder(Component.literal("<"), b -> stepPlayer(-1)).bounds(x, y, 24, 20).build();
            Button name = Button.builder(Component.literal(draft.targetPlayer.isEmpty()
                            ? Component.translatable("tel.crowd.no_players").getString() : draft.targetPlayer), b -> stepPlayer(1))
                    .bounds(x + 26, y, W - 52, 20).build();
            Button next = Button.builder(Component.literal(">"), b -> stepPlayer(1)).bounds(x + W - 24, y, 24, 20).build();
            prev.active = next.active = players.size() > 1 || idx < 0;
            name.active = !players.isEmpty();
            addRenderableWidget(prev);
            addRenderableWidget(name);
            addRenderableWidget(next);
            y += ROW;
        } else if (pickEntity) {
            Component text;
            if (aimed != null) {
                text = Component.translatable("tel.crowd.use_aimed", aimed.label());
            } else if (draft.targetEntity != null) {
                text = Component.translatable("tel.crowd.current_entity", draft.targetLabel);
            } else {
                text = Component.translatable("tel.crowd.no_aimed");
            }
            Button pick = Button.builder(text, b -> {
                if (aimed != null) {
                    draft.targetEntity = aimed.uuid();
                    draft.targetLabel = aimed.label();
                    changed();
                }
            }).bounds(x, y, W, 20).build();
            pick.active = aimed != null;
            addRenderableWidget(pick);
            y += ROW;
        }

        // ---- gravador (REC / PLAY / LOOP / Limpar), como na mesa de corte
        statusY = y + 4;
        y += 14;
        int gap = 4;
        int bw = (W - gap * 3) / 4;
        Button rec = Button.builder(Component.translatable(st.recording ? "tel.crowd.seq.rec_stop" : "tel.crowd.seq.rec"),
                b -> CrowdNet.sendSequence(st.recording ? CrowdSequence.RECORD_STOP : CrowdSequence.RECORD_START))
                .bounds(x, y, bw, 20).build();
        Button play = Button.builder(Component.translatable(st.playing ? "tel.crowd.seq.stop" : "tel.crowd.seq.play"),
                b -> CrowdNet.sendSequence(st.playing ? CrowdSequence.STOP : CrowdSequence.PLAY))
                .bounds(x + (bw + gap), y, bw, 20).build();
        play.active = st.steps > 0 || st.playing;
        Button loop = Button.builder(Component.translatable(st.loop ? "tel.crowd.seq.loop_on" : "tel.crowd.seq.loop_off"),
                b -> CrowdNet.sendSequence(CrowdSequence.TOGGLE_LOOP))
                .bounds(x + (bw + gap) * 2, y, bw, 20).build();
        Button clear = Button.builder(Component.translatable("tel.crowd.seq.clear"),
                b -> CrowdNet.sendSequence(CrowdSequence.CLEAR))
                .bounds(x + (bw + gap) * 3, y, bw, 20).build();
        clear.active = st.steps > 0 || st.recording;
        addRenderableWidget(rec);
        addRenderableWidget(play);
        addRenderableWidget(loop);
        addRenderableWidget(clear);
        y += ROW;

        // desempenho (só deste computador): GPU = grupos estáticos animados no shader; Padrão = um por um
        addRenderableWidget(Button.builder(Component.translatable("tel.crowd.gpu",
                Component.translatable("tel.crowd.gpu." + CrowdGpu.mode())), b -> {
            CrowdGpu.cycleMode();
            this.clearWidgets();
            this.init();
        }).bounds(x, y, W, 20).build());
        y += ROW;

        if (CrowdGpu.mode() == 0) {
            addRenderableWidget(Button.builder(Component.translatable("tel.crowd.shimmer",
                    CrowdGpu.shimmerRange < 0 ? Component.translatable("tel.crowd.shimmer.none")
                            : CrowdGpu.shimmerRange == 0 ? Component.translatable("tel.crowd.shimmer.off")
                            : Component.literal(String.valueOf(CrowdGpu.shimmerRange))), b -> {
                CrowdGpu.cycleShimmerRange();
                this.clearWidgets();
                this.init();
            }).bounds(x, y, W, 20).build());
            y += ROW;

            addRenderableWidget(Button.builder(Component.translatable("tel.crowd.lod",
                    Component.translatable("tel.crowd.lod." + CrowdGpu.lodPreset), CrowdGpu.lodDistances()[0], CrowdGpu.lodDistances()[1]), b -> {
                CrowdGpu.cycleLod();
                this.clearWidgets();
                this.init();
            }).bounds(x, y, W, 20).build());
            y += ROW;

            addRenderableWidget(Button.builder(Component.translatable("tel.crowd.gobocap",
                    CrowdGpu.goboCap <= 0 ? Component.translatable("tel.crowd.gobocap.all")
                            : Component.literal(String.valueOf(CrowdGpu.goboCap))), b -> {
                CrowdGpu.cycleGoboCap();
                this.clearWidgets();
                this.init();
            }).bounds(x, y, W, 20).build());
            y += ROW;
        }

        addRenderableWidget(Button.builder(Component.translatable("tel.crowd.done"), b -> onClose())
                .bounds(x, y + 4, W, 20).build());
    }

    private void stepPlayer(int dir) {
        if (players.isEmpty()) {
            return;
        }
        int idx = players.indexOf(draft.targetPlayer);
        idx = Math.floorMod(idx + dir, players.size());
        draft.targetPlayer = players.get(idx);
        changed();
    }

    private void loadPlayers() {
        players.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
                players.add(info.getProfile().getName());
            }
        }
        players.sort(Comparator.comparing(String::toLowerCase));
    }

    /** Envia a configuração ao servidor e reconstrói os botões (os textos e as linhas mudam). */
    private void changed() {
        CrowdNet.sendUpdate(draft);
        this.clearWidgets();
        this.init();
    }

    /**
     * Quando chega uma sincronização do servidor (por exemplo, a reprodução de uma sequência mudou o humor, ou o
     * estado de REC/PLAY mudou), a tela adota o valor do servidor e se redesenha.
     */
    @Override
    public void tick() {
        int applied = CrowdClientState.appliedCount();
        if (applied != lastApplied) {
            lastApplied = applied;
            draft = CrowdClientState.settings().copy();
            this.clearWidgets();
            this.init();
        }
    }

    private static Component label(String key, String valueKey) {
        return Component.translatable(key, Component.translatable(valueKey));
    }

    private static <E extends Enum<E>> E cycle(E[] values, E current) {
        return values[(current.ordinal() + 1) % values.length];
    }

    private static String clock(long ticks) {
        long s = Math.max(0, ticks) / 20;
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        g.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);
        super.render(g, mouseX, mouseY, partialTick);
        int hx = this.width / 2 - W / 2;
        int colW = (W - 4) / 2;
        g.drawCenteredString(this.font, Component.translatable("tel.crowd.list.standing"), hx + colW / 2, listY + 1, 0xCCCCCC);
        g.drawCenteredString(this.font, Component.translatable("tel.crowd.list.sitting"), hx + colW + 4 + colW / 2, listY + 1, 0xCCCCCC);

        // estado do gravador, no estilo da mesa de corte
        CrowdSequence.Status st = CrowdClientState.status();
        Minecraft mc = Minecraft.getInstance();
        long now = mc.level != null ? mc.level.getGameTime() : 0L;
        String loopMark = st.loop ? "  \u21BB" : "";
        Component text;
        int color;
        if (st.recording) {
            text = Component.literal("\u25CF REC " + clock(now - st.recordStart) + "  (" + st.steps + ")");
            color = 0xFF4444;
        } else if (st.playing) {
            long elapsed = Math.min(now - st.playStart, st.length);
            text = Component.literal("\u25B6 PLAY " + clock(elapsed) + " / " + clock(st.length) + loopMark);
            color = 0x55FF55;
        } else if (st.steps > 0) {
            text = Component.literal("\u25A0 SEQ " + st.steps + " \u00B7 " + clock(st.length) + loopMark);
            color = 0xAAAAAA;
        } else {
            text = Component.translatable("tel.crowd.seq.empty");
            color = 0x777777;
        }
        g.drawCenteredString(this.font, text, this.width / 2, statusY, color);

        if (CrowdGpu.hasFailed()) {
            String err = CrowdGpu.lastError();
            g.drawCenteredString(this.font, Component.literal("GPU OFF - " + (err.length() > 90 ? err.substring(0, 90) : err)),
                    this.width / 2, this.height - 54, 0xFF5555);
        }
        g.drawCenteredString(this.font, Component.literal(CrowdGpu.debugLine()), this.width / 2, this.height - 42, 0x6FA8DC);
        g.drawCenteredString(this.font, Component.translatable("tel.crowd.seq.hint"), this.width / 2, this.height - 30, 0x777777);
        g.drawCenteredString(this.font, Component.translatable("tel.crowd.hint"), this.width / 2, this.height - 18, 0x9A9A9A);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
