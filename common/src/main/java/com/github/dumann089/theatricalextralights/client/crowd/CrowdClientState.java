package com.github.dumann089.theatricalextralights.client.crowd;

import com.github.dumann089.theatricalextralights.blockentities.CrowdBlockEntity;
import com.github.dumann089.theatricalextralights.crowd.CrowdSequence;
import com.github.dumann089.theatricalextralights.crowd.CrowdSettings;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Cópia local da configuração do público + estado do gravador + resolução do alvo do olhar (cache por tick). */
public final class CrowdClientState {

    /** Distância máxima para um boneco procurar o jogador mais próximo. */
    private static final double NEAREST_RANGE = 48.0;
    /** Depois disto (atraso máximo + duração máxima da transição, em ms) a animação antiga não é mais calculada. */
    public static final long TRANSITION_MAX_MS = 450L + 1300L + 50L;

    private static CrowdSettings settings = new CrowdSettings();
    private static CrowdSequence.Status status = new CrowdSequence.Status();

    // transição suave entre animações
    @Nullable
    private static CrowdSettings previous;
    private static long changeMillis;
    private static boolean everApplied;
    private static int appliedCount;

    // cache de alvo explícito (jogador por nome / entidade por UUID), renovado a cada tick
    private static Level cacheLevel;
    private static long cacheTick = Long.MIN_VALUE;
    @Nullable
    private static Entity cachedTarget;

    private CrowdClientState() {}

    public static CrowdSettings settings() {
        return settings;
    }

    public static CrowdSequence.Status status() {
        return status;
    }

    /** Sobe a cada sincronização recebida; a tela usa para saber quando se atualizar. */
    public static int appliedCount() {
        return appliedCount;
    }

    public static void apply(CrowdSettings incoming, CrowdSequence.Status incomingStatus) {
        // só postura / humor / assento pedem transição; o olhar já é suavizado à parte
        if (everApplied && settings.animationDiffers(incoming)) {
            previous = settings;
            changeMillis = Util.getMillis();
        }
        everApplied = true;
        settings = incoming;
        status = incomingStatus;
        appliedCount++;
        cacheTick = Long.MIN_VALUE;
        cachedTarget = null;
    }

    /** Ao sair do mundo: a próxima sincronização (de outro mundo) não deve virar transição. */
    public static void reset() {
        settings = new CrowdSettings();
        status = new CrowdSequence.Status();
        previous = null;
        everApplied = false;
        appliedCount++;
        cacheLevel = null;
        cachedTarget = null;
        com.github.dumann089.theatricalextralights.client.crowd.gpu.CrowdGpu.disposeAll();
    }

    /** Animação anterior se ainda houver transição em andamento, senão null. */
    @Nullable
    public static CrowdSettings previousIfActive(long nowMs) {
        if (previous == null) {
            return null;
        }
        if (nowMs - changeMillis > TRANSITION_MAX_MS) {
            previous = null;
            return null;
        }
        return previous;
    }

    public static long changeMillis() {
        return changeMillis;
    }

    /**
     * Alvo único para o caminho GPU (o shader não sabe "o jogador mais perto de cada boneco"): no modo "jogador mais
     * próximo" usa o jogador local; nos demais, o alvo escolhido. null = olhar solto.
     */
    @Nullable
    public static Vec3 globalTarget(Level level, float partialTick) {
        switch (settings.lookMode) {
            case NEAREST_PLAYER -> {
                Player p = Minecraft.getInstance().player;
                return p == null ? null : p.getEyePosition(partialTick);
            }
            case PLAYER, ENTITY -> {
                Entity e = explicitTarget(level);
                return e == null ? null : e.getEyePosition(partialTick);
            }
            default -> {
                return null;
            }
        }
    }

    /** Ponto (olhos) que o boneco deve encarar, ou null para olhar solto. */
    @Nullable
    public static Vec3 targetEyePos(CrowdBlockEntity be, Level level, float partialTick) {
        CrowdSettings s = settings;
        switch (s.lookMode) {
            case NEAREST_PLAYER -> {
                long now = level.getGameTime();
                if (be.clientNearest == null || now - be.clientNearestTick >= 10) {
                    be.clientNearestTick = now;
                    be.clientNearest = findNearestPlayer(level, be);
                }
                if (be.clientNearest == null) {
                    return null;
                }
                Player p = level.getPlayerByUUID(be.clientNearest);
                return p == null ? null : p.getEyePosition(partialTick);
            }
            case PLAYER, ENTITY -> {
                Entity e = explicitTarget(level);
                return e == null ? null : e.getEyePosition(partialTick);
            }
            default -> {
                return null;
            }
        }
    }

    @Nullable
    private static java.util.UUID findNearestPlayer(Level level, CrowdBlockEntity be) {
        double bx = be.getBlockPos().getX() + 0.5;
        double by = be.getBlockPos().getY() + 1.0;
        double bz = be.getBlockPos().getZ() + 0.5;
        double best = NEAREST_RANGE * NEAREST_RANGE;
        java.util.UUID id = null;
        for (Player p : level.players()) {
            if (p.isSpectator()) {
                continue;
            }
            double d = p.distanceToSqr(bx, by, bz);
            if (d < best) {
                best = d;
                id = p.getUUID();
            }
        }
        return id;
    }

    @Nullable
    private static Entity explicitTarget(Level level) {
        long now = level.getGameTime();
        if (cacheLevel == level && cacheTick == now) {
            return cachedTarget;
        }
        cacheLevel = level;
        cacheTick = now;
        cachedTarget = null;
        CrowdSettings s = settings;
        if (s.lookMode == CrowdSettings.LookMode.PLAYER && !s.targetPlayer.isEmpty()) {
            for (Player p : level.players()) {
                if (p.getGameProfile().getName().equalsIgnoreCase(s.targetPlayer)) {
                    cachedTarget = p;
                    break;
                }
            }
        } else if (s.lookMode == CrowdSettings.LookMode.ENTITY && s.targetEntity != null
                && level instanceof ClientLevel clientLevel) {
            for (Entity e : clientLevel.entitiesForRendering()) {
                if (e.getUUID().equals(s.targetEntity)) {
                    cachedTarget = e;
                    break;
                }
            }
        }
        return cachedTarget;
    }

    // ------------------------------------------------------------------ mira (usado ao abrir o menu)

    public record Aimed(java.util.UUID uuid, String label) {}

    /** Entidade que o jogador está mirando agora (alcance longo, ao contrário do crosshair vanilla). */
    @Nullable
    public static Aimed findAimedEntity(Minecraft mc, double range) {
        LocalPlayer player = mc.player;
        if (player == null) {
            return null;
        }
        Vec3 eye = player.getEyePosition(1.0f);
        Vec3 look = player.getViewVector(1.0f);
        Vec3 end = eye.add(look.scale(range));
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, box,
                e -> !e.isSpectator() && e.isPickable(), range * range);
        if (hit == null) {
            return null;
        }
        Entity e = hit.getEntity();
        return new Aimed(e.getUUID(), CrowdSettings.sanitizeLabel(e.getDisplayName().getString()));
    }
}
