package com.github.dumann089.theatricalextralights.crowd;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Gravador de sequências do público, no mesmo molde da mesa de corte: enquanto grava, cada mudança feita no
 * menu é guardada com o tempo (em ticks) desde o início; ao tocar, o SERVIDOR refaz as mudanças nos mesmos
 * instantes (com loop opcional), então funciona sem ninguém no menu. Mexer na mão durante a reprodução a
 * interrompe (o operador assumiu).
 */
public final class CrowdSequence {

    public static final int MAX_STEPS = 512;
    public static final int MAX_LENGTH_TICKS = 20 * 60 * 60; // 1 hora

    public static final byte RECORD_START = 0;
    public static final byte RECORD_STOP = 1;
    public static final byte PLAY = 2;
    public static final byte STOP = 3;
    public static final byte CLEAR = 4;
    public static final byte TOGGLE_LOOP = 5;

    /** Uma mudança gravada: em que tick (desde o início) e qual configuração passou a valer. */
    public static final class Step {
        public final int tick;
        public final CrowdSettings settings;

        public Step(int tick, CrowdSettings settings) {
            this.tick = tick;
            this.settings = settings;
        }
    }

    /** O que o cliente precisa saber para desenhar REC / PLAY no menu. */
    public static final class Status {
        public boolean recording;
        public boolean playing;
        public boolean loop;
        public int steps;
        public int length;
        public long recordStart;
        public long playStart;

        public void write(FriendlyByteBuf buf) {
            buf.writeBoolean(recording);
            buf.writeBoolean(playing);
            buf.writeBoolean(loop);
            buf.writeVarInt(steps);
            buf.writeVarInt(length);
            buf.writeLong(recordStart);
            buf.writeLong(playStart);
        }

        public static Status read(FriendlyByteBuf buf) {
            Status s = new Status();
            s.recording = buf.readBoolean();
            s.playing = buf.readBoolean();
            s.loop = buf.readBoolean();
            s.steps = Math.max(0, Math.min(MAX_STEPS, buf.readVarInt()));
            s.length = Math.max(0, Math.min(MAX_LENGTH_TICKS, buf.readVarInt()));
            s.recordStart = buf.readLong();
            s.playStart = buf.readLong();
            return s;
        }
    }

    private final List<Step> steps = new ArrayList<>();
    private int length;
    private boolean loop;
    private boolean recording;
    private boolean playing;
    private long recordStart;
    private long playStart;
    private int playIndex;

    public boolean isPlaying() {
        return playing;
    }

    public Status status() {
        Status s = new Status();
        s.recording = recording;
        s.playing = playing;
        s.loop = loop;
        s.steps = steps.size();
        s.length = length;
        s.recordStart = recordStart;
        s.playStart = playStart;
        return s;
    }

    // ---------------------------------------------------------------- ações

    /** Começa a gravar (apaga a anterior). O que já está valendo vira o primeiro passo. */
    public void startRecording(long now, CrowdSettings current) {
        playing = false;
        steps.clear();
        length = 0;
        recording = true;
        recordStart = now;
        steps.add(new Step(0, current.copy()));
    }

    public void stopRecording(long now) {
        if (!recording) {
            return;
        }
        recording = false;
        int last = steps.isEmpty() ? 0 : steps.get(steps.size() - 1).tick;
        length = (int) Math.min(MAX_LENGTH_TICKS, Math.max(last, now - recordStart));
    }

    /** Toca do começo. O primeiro passo (tick 0) entra já. */
    public void startPlaying(long now, Consumer<CrowdSettings> apply) {
        if (steps.isEmpty()) {
            return;
        }
        if (recording) {
            stopRecording(now);
        }
        playing = true;
        playStart = now;
        playIndex = 0;
        tickPlayback(now, apply);
    }

    public void stopPlaying() {
        playing = false;
    }

    public void clear() {
        recording = false;
        playing = false;
        steps.clear();
        length = 0;
    }

    public void toggleLoop() {
        loop = !loop;
    }

    /** O operador mexeu no menu: interrompe a reprodução e, se estiver gravando, grava o passo. */
    public void onManualChange(long now, CrowdSettings changed) {
        if (playing) {
            playing = false;
        }
        if (recording && steps.size() < MAX_STEPS) {
            long offset = now - recordStart;
            if (offset >= 0 && offset <= MAX_LENGTH_TICKS) {
                Step last = steps.isEmpty() ? null : steps.get(steps.size() - 1);
                Step step = new Step((int) offset, changed.copy());
                if (last != null && last.tick == offset) {
                    steps.set(steps.size() - 1, step);   // duas mudanças no mesmo tick: vale a última
                } else {
                    steps.add(step);
                }
            }
        }
    }

    /** Avança a reprodução. Devolve true se o status (loop reiniciou / acabou) mudou e precisa ser reenviado. */
    public boolean tickPlayback(long now, Consumer<CrowdSettings> apply) {
        if (!playing) {
            return false;
        }
        boolean statusChanged = false;
        long elapsed = now - playStart;
        while (playing && playIndex < steps.size() && steps.get(playIndex).tick <= elapsed) {
            apply.accept(steps.get(playIndex++).settings.copy());
        }
        if (playing && playIndex >= steps.size() && elapsed >= length) {
            if (loop) {
                playStart = now;
                playIndex = 0;
            } else {
                playing = false;
            }
            statusChanged = true;
        }
        return statusChanged;
    }

    // ---------------------------------------------------------------- persistência (gravar/tocar nunca retomam)

    public void save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Step st : steps) {
            CompoundTag t = new CompoundTag();
            t.putInt("Tick", st.tick);
            t.put("S", st.settings.save(new CompoundTag()));
            list.add(t);
        }
        tag.put("Steps", list);
        tag.putInt("Length", length);
        tag.putBoolean("Loop", loop);
    }

    public static CrowdSequence load(CompoundTag tag) {
        CrowdSequence seq = new CrowdSequence();
        ListTag list = tag.getList("Steps", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && i < MAX_STEPS; i++) {
            CompoundTag t = list.getCompound(i);
            seq.steps.add(new Step(Math.max(0, Math.min(MAX_LENGTH_TICKS, t.getInt("Tick"))), CrowdSettings.load(t.getCompound("S"))));
        }
        seq.length = Math.max(0, Math.min(MAX_LENGTH_TICKS, tag.getInt("Length")));
        seq.loop = tag.getBoolean("Loop");
        return seq;
    }
}
