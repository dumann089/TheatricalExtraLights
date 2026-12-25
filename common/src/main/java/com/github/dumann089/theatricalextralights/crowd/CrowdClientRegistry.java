package com.github.dumann089.theatricalextralights.crowd;

import com.github.dumann089.theatricalextralights.blockentities.CrowdBlockEntity;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

import java.util.ArrayList;
import java.util.List;

/**
 * Todos os membros do público carregados no cliente, agrupados por seção de chunk (16x16x16). Cada seção é um
 * "grupo": o renderer GPU monta UM buffer estático por seção. Só plain Java, sem classes de cliente do Minecraft,
 * para o block entity poder registrar-se daqui em qualquer lado.
 */
public final class CrowdClientRegistry {

    public static final class Section {
        public final long key;
        public final int minX;
        public final int minY;
        public final int minZ;
        public final List<CrowdBlockEntity> list = new ArrayList<>();
        /** Sobe sempre que entra ou sai alguém: o buffer estático fica velho. */
        public int version;

        // ---- estado do renderer GPU (Object para esta classe não importar nada de cliente)
        public Object buffer;
        public int builtVersion = -1;
        public long builtTick = Long.MIN_VALUE;
        /** true = o buffer está pronto: o block entity renderer NÃO desenha os bonecos desta seção. */
        public boolean gpuReady;
        public double dist2;
        public boolean visible;

        Section(long key, BlockPos pos) {
            this.key = key;
            this.minX = (pos.getX() >> 4) << 4;
            this.minY = (pos.getY() >> 4) << 4;
            this.minZ = (pos.getZ() >> 4) << 4;
        }
    }

    private static final Long2ObjectOpenHashMap<Section> SECTIONS = new Long2ObjectOpenHashMap<>();

    private CrowdClientRegistry() {}

    public static ObjectCollection<Section> sections() {
        return SECTIONS.values();
    }

    public static void add(CrowdBlockEntity be) {
        if (be.clientSection != null) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        long key = SectionPos.asLong(pos);
        Section s = SECTIONS.get(key);
        if (s == null) {
            s = new Section(key, pos);
            SECTIONS.put(key, s);
        }
        s.list.add(be);
        s.version++;
        be.clientSection = s;
    }

    public static void remove(CrowdBlockEntity be) {
        Section s = be.clientSection;
        if (s == null) {
            return;
        }
        s.list.remove(be);
        s.version++;
        be.clientSection = null;
        // seções vazias são limpas (e o buffer liberado) pelo renderer, que é quem sabe fechar o VertexBuffer
    }

    public static void clear() {
        SECTIONS.clear();
    }
}
