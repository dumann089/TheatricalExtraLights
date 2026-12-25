package com.github.dumann089.theatricalextralights.crowd;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Configuração GLOBAL do público (todos os blocos "Crowd Member" do mundo compartilham isto). É isso que
 * permite um único menu em vez de configurar bloco por bloco. Guardado no servidor, sincronizado com todos
 * os clientes; a animação em si é calculada só no cliente.
 */
public class CrowdSettings {

    public enum Posture { STANDING, SITTING }

    /**
     * RELAXED = tranquilo; CALM = música calma (braços lentos); PARTY = pulando e celebrando;
     * FRENZY = o mesmo, só que muito mais intenso. (A ordem é salva em disco: só acrescentar no fim.)
     */
    public enum Mood { RELAXED, CALM, PARTY, FRENZY }

    /** NONE = olha por aí; NEAREST_PLAYER = cada um olha o jogador mais perto; PLAYER = por nome; ENTITY = por UUID. */
    public enum LookMode { NONE, NEAREST_PLAYER, PLAYER, ENTITY }

    public static final int MAX_NAME = 16;
    public static final int MAX_LABEL = 48;

    public Posture posture = Posture.STANDING;
    public Mood mood = Mood.RELAXED;
    public LookMode lookMode = LookMode.NONE;
    /** Sentar numa superfície 0,5 bloco abaixo do bloco (degrau, banco) em vez de no chão. */
    public boolean seatOnStep = false;
    /** Nome do jogador alvo (LookMode.PLAYER). */
    public String targetPlayer = "";
    /** UUID da entidade alvo (LookMode.ENTITY). */
    @Nullable
    public UUID targetEntity = null;
    /** Nome mostrado no menu para a entidade alvo. */
    public String targetLabel = "";

    public CrowdSettings copy() {
        CrowdSettings c = new CrowdSettings();
        c.posture = posture;
        c.mood = mood;
        c.lookMode = lookMode;
        c.seatOnStep = seatOnStep;
        c.targetPlayer = targetPlayer;
        c.targetEntity = targetEntity;
        c.targetLabel = targetLabel;
        return c;
    }

    /** Mudou algo que muda a ANIMAÇÃO (e portanto pede transição suave)? O alvo do olhar já é suavizado à parte. */
    public boolean animationDiffers(CrowdSettings o) {
        return posture != o.posture || mood != o.mood || seatOnStep != o.seatOnStep;
    }

    // ---------------------------------------------------------------- rede (sempre validar: vem do cliente)

    public void write(FriendlyByteBuf buf) {
        buf.writeByte(posture.ordinal());
        buf.writeByte(mood.ordinal());
        buf.writeByte(lookMode.ordinal());
        buf.writeBoolean(seatOnStep);
        buf.writeUtf(targetPlayer, MAX_NAME);
        buf.writeBoolean(targetEntity != null);
        if (targetEntity != null) {
            buf.writeUUID(targetEntity);
        }
        buf.writeUtf(targetLabel, MAX_LABEL);
    }

    public static CrowdSettings read(FriendlyByteBuf buf) {
        CrowdSettings s = new CrowdSettings();
        s.posture = pick(Posture.values(), buf.readByte());
        s.mood = pick(Mood.values(), buf.readByte());
        s.lookMode = pick(LookMode.values(), buf.readByte());
        s.seatOnStep = buf.readBoolean();
        s.targetPlayer = sanitizeName(buf.readUtf(MAX_NAME));
        s.targetEntity = buf.readBoolean() ? buf.readUUID() : null;
        s.targetLabel = sanitizeLabel(buf.readUtf(MAX_LABEL));
        return s;
    }

    // ---------------------------------------------------------------- NBT (persistência no servidor)

    public CompoundTag save(CompoundTag tag) {
        tag.putByte("Posture", (byte) posture.ordinal());
        tag.putByte("Mood", (byte) mood.ordinal());
        tag.putByte("Look", (byte) lookMode.ordinal());
        tag.putBoolean("SeatOnStep", seatOnStep);
        tag.putString("TargetPlayer", targetPlayer);
        if (targetEntity != null) {
            tag.putUUID("TargetEntity", targetEntity);
        }
        tag.putString("TargetLabel", targetLabel);
        return tag;
    }

    public static CrowdSettings load(CompoundTag tag) {
        CrowdSettings s = new CrowdSettings();
        s.posture = pick(Posture.values(), tag.getByte("Posture"));
        s.mood = pick(Mood.values(), tag.getByte("Mood"));
        s.lookMode = pick(LookMode.values(), tag.getByte("Look"));
        s.seatOnStep = tag.getBoolean("SeatOnStep");
        s.targetPlayer = sanitizeName(tag.getString("TargetPlayer"));
        s.targetEntity = tag.hasUUID("TargetEntity") ? tag.getUUID("TargetEntity") : null;
        s.targetLabel = sanitizeLabel(tag.getString("TargetLabel"));
        return s;
    }

    // ---------------------------------------------------------------- helpers

    private static <E> E pick(E[] values, int ordinal) {
        return values[Math.floorMod(ordinal, values.length)];
    }

    /** Só caracteres válidos de nome de jogador do Minecraft. */
    public static String sanitizeName(String raw) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < MAX_NAME; i++) {
            char c = raw.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String sanitizeLabel(String raw) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < MAX_LABEL; i++) {
            char c = raw.charAt(i);
            if (c >= 32 && c != 127) {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
