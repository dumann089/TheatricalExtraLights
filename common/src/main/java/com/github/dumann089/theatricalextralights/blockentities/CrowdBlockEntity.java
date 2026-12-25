package com.github.dumann089.theatricalextralights.blockentities;

import com.github.dumann089.theatricalextralights.crowd.CrowdClientRegistry;
import com.github.dumann089.theatricalextralights.crowd.CrowdPersonality;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Guarda só uma semente aleatória, sorteada quando o bloco é colocado. Skin, fase, andamento e estilo de gesto
 * saem dela. O resto (humor, postura, alvo) é global; ver {@code CrowdSettings}.
 */
public class CrowdBlockEntity extends BlockEntity {

    private int seed;
    @Nullable
    private AABB renderBox;
    @Nullable
    private CrowdPersonality personality;

    // ---- estado só do cliente (suavização do olhar); nunca é salvo nem enviado
    public float clientBodyTurn;
    public float clientHeadPitch;
    /** 0 = olhando solto, 1 = encarando o alvo (transição suave entre os dois). */
    public float clientStare;
    public long clientLastMillis;
    @Nullable
    public UUID clientNearest;
    public long clientNearestTick = Long.MIN_VALUE;
    /** Seção de chunk (grupo) a que pertence; só no cliente. */
    @Nullable
    public CrowdClientRegistry.Section clientSection;

    public CrowdBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntities.CROWD.get(), pos, state);
        // Cada bloco novo sorteia a sua; load() sobrescreve com o valor salvo quando há um.
        this.seed = RandomSource.create().nextInt();
    }

    @Override
    public void setLevel(Level newLevel) {
        super.setLevel(newLevel);
        if (newLevel != null && newLevel.isClientSide()) {
            CrowdClientRegistry.add(this);
        }
    }

    @Override
    public void setRemoved() {
        CrowdClientRegistry.remove(this);
        super.setRemoved();
    }

    public int getSeed() {
        return seed;
    }

    public CrowdPersonality getPersonality() {
        if (personality == null) {
            personality = new CrowdPersonality(seed);
        }
        return personality;
    }

    /** O boneco tem ~1,7 bloco de altura: estende a caixa de renderização para cima. */
    public AABB getRenderBoundingBox() {
        AABB box = renderBox;
        if (box == null) {
            box = new AABB(worldPosition).expandTowards(0, 1, 0).inflate(0.5, 0, 0.5);
            renderBox = box;   // o Forge pergunta isto todo quadro, para todo bloco: não alocar
        }
        return box;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Seed", seed);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Seed")) {
            seed = tag.getInt("Seed");
            personality = null;
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
