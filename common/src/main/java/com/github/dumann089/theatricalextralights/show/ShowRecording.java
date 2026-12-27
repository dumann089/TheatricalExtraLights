package com.github.dumann089.theatricalextralights.show;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.GZIPInputStream;

public final class ShowRecording {
    public static final int VERSION = 1;
    public static final int MAX_DURATION_TICKS = 36000;
    public static final int MAX_FRAMES = MAX_DURATION_TICKS + 1;
    public static final int MAX_COMPRESSED_BYTES = 8_000_000;
    /** Most memory that a show may take once unpacked: a small file can hold far more than its size. */
    private static final long MAX_UNPACKED_BYTES = 1L << 30;

    public String name = "New Show";
    public int durationTicks = 1;
    public transient String fileName;
    public final List<Fixture> fixtures = new ArrayList<>();
    public final List<Frame> frames = new ArrayList<>();

    public static final class Fixture {
        public int x;
        public int y;
        public int z;
        public String type;

        public Fixture(int x, int y, int z, String type) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.type = type;
        }
    }

    public static final class State {
        public int fixtureIndex;
        public CompoundTag data;

        public State(int fixtureIndex, CompoundTag data) {
            this.fixtureIndex = fixtureIndex;
            this.data = data.copy();
        }
    }

    public static final class Frame {
        public int tick;
        public final List<State> states = new ArrayList<>();

        public Frame(int tick) {
            this.tick = tick;
        }
    }

    public float durationSeconds() {
        return durationTicks / 20.0F;
    }

    public static String formatTime(float seconds) {
        int total = Math.max(0, (int) seconds);
        return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60);
    }

    public boolean isValid() {
        if (name == null || name.isBlank() || name.length() > 48) return false;
        if (fixtures.isEmpty()) return false;
        if (frames.isEmpty() || frames.size() > MAX_FRAMES) return false;
        if (durationTicks < 1 || durationTicks > MAX_DURATION_TICKS) return false;
        if (frames.get(0).tick != 0) return false;

        int previousTick = -1;

        for (Fixture fixture : fixtures) {
            if (fixture.type == null || ResourceLocation.tryParse(fixture.type) == null) {
                return false;
            }

            if (Math.abs((long) fixture.x) > 128
                    || Math.abs((long) fixture.y) > 128
                    || Math.abs((long) fixture.z) > 128) {
                return false;
            }
        }

        for (Frame frame : frames) {
            if (frame.tick < 0 || frame.tick > durationTicks || frame.tick < previousTick) {
                return false;
            }

            if (frame.states.size() > fixtures.size()) return false;
            previousTick = frame.tick;

            Set<Integer> seen = new HashSet<>();

            for (State state : frame.states) {
                if (state.fixtureIndex < 0 || state.fixtureIndex >= fixtures.size()) {
                    return false;
                }

                if (state.data == null || !seen.add(state.fixtureIndex)) {
                    return false;
                }
            }
        }

        return true;
    }

    public CompoundTag toNbt() {
        CompoundTag root = new CompoundTag();

        root.putInt("Version", VERSION);
        root.putString("Name", name);
        root.putInt("Duration", durationTicks);

        ListTag fixtureList = new ListTag();

        for (Fixture fixture : fixtures) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("X", fixture.x);
            tag.putInt("Y", fixture.y);
            tag.putInt("Z", fixture.z);
            tag.putString("Type", fixture.type);
            fixtureList.add(tag);
        }

        root.put("Fixtures", fixtureList);

        ListTag frameList = new ListTag();

        for (Frame frame : frames) {
            CompoundTag frameTag = new CompoundTag();
            frameTag.putInt("Tick", frame.tick);

            ListTag stateList = new ListTag();

            for (State state : frame.states) {
                CompoundTag stateTag = new CompoundTag();
                stateTag.putInt("Fixture", state.fixtureIndex);
                stateTag.put("Data", state.data.copy());
                stateList.add(stateTag);
            }

            frameTag.put("States", stateList);
            frameList.add(frameTag);
        }

        root.put("Frames", frameList);
        return root;
    }

    public static ShowRecording fromNbt(CompoundTag root) {
        if (root.getInt("Version") != VERSION) return null;

        ShowRecording recording = new ShowRecording();
        recording.name = root.getString("Name");
        recording.durationTicks = root.getInt("Duration");

        ListTag fixtureList = root.getList("Fixtures", Tag.TAG_COMPOUND);
        ListTag frameList = root.getList("Frames", Tag.TAG_COMPOUND);

        if (frameList.size() > MAX_FRAMES) return null;

        for (int i = 0; i < fixtureList.size(); i++) {
            CompoundTag tag = fixtureList.getCompound(i);

            recording.fixtures.add(new Fixture(
                    tag.getInt("X"),
                    tag.getInt("Y"),
                    tag.getInt("Z"),
                    tag.getString("Type")
            ));
        }

        for (int i = 0; i < frameList.size(); i++) {
            CompoundTag frameTag = frameList.getCompound(i);
            Frame frame = new Frame(frameTag.getInt("Tick"));
            ListTag stateList = frameTag.getList("States", Tag.TAG_COMPOUND);

            if (stateList.size() > fixtureList.size()) return null;

            for (int j = 0; j < stateList.size(); j++) {
                CompoundTag stateTag = stateList.getCompound(j);

                frame.states.add(new State(
                        stateTag.getInt("Fixture"),
                        stateTag.getCompound("Data")
                ));
            }

            recording.frames.add(frame);
        }

        return recording.isValid() ? recording : null;
    }

    public byte[] toCompressedBytes() throws IOException {
        if (!isValid()) throw new IOException("Invalid show");

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        NbtIo.writeCompressed(toNbt(), output);

        byte[] bytes = output.toByteArray();

        if (bytes.length > MAX_COMPRESSED_BYTES) {
            throw new IOException("Show exceeds maximum compressed size");
        }

        return bytes;
    }

    public static ShowRecording fromCompressedBytes(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_COMPRESSED_BYTES) {
            throw new IOException("Invalid show file size");
        }

        try (DataInputStream input = new DataInputStream(new BufferedInputStream(
                new GZIPInputStream(new ByteArrayInputStream(bytes))))) {
            CompoundTag root = NbtIo.read(input, new NbtAccounter(MAX_UNPACKED_BYTES));
            return fromNbt(root);
        } catch (RuntimeException e) {
            throw new IOException("Unreadable show", e);
        }
    }
}