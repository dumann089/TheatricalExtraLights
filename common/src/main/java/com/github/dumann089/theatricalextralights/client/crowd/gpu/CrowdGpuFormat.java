package com.github.dumann089.theatricalextralights.client.crowd.gpu;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

/**
 * Formato de vértice do público na GPU. O vértice carrega a geometria de REPOUSO da peça e os dados fixos do boneco
 * (origem, direção, "personalidade"); o shader calcula a pose a cada quadro. Por isso o buffer é montado uma vez e
 * nada é reenviado por quadro.
 *
 * <pre>
 * Position  float3  posição local da peça, relativa ao pivô (blocos)           12 B
 * UV0       float2  UV no atlas                                                 8 B
 * UV2       short2  luz (bloco, céu), como no vanilla                           4 B
 * Inst      float4  origem do boneco na seção (xyz) + direção base (graus)     16 B
 * PersA     ubyte4  fase, andamento, amplitude, pulo                            4 B
 * PersB     ubyte4  giro, balanço, ritmo da festa, r1                           4 B
 * PersC     ubyte4  r2, estilo tranquilo, estilo calmo, estilo festa            4 B
 * Part      ubyte4  peça da pose (0..5), face (0..5), braço fino, overlay        4 B
 * </pre>
 * Total: 56 bytes por vértice.
 */
public final class CrowdGpuFormat {

    public static final VertexFormat FORMAT;

    static {
        ImmutableMap.Builder<String, VertexFormatElement> b = ImmutableMap.builder();
        b.put("Position", generic(VertexFormatElement.Type.FLOAT, 3));
        b.put("UV0", generic(VertexFormatElement.Type.FLOAT, 2));
        b.put("UV2", DefaultVertexFormat.ELEMENT_UV2);
        b.put("Inst", generic(VertexFormatElement.Type.FLOAT, 4));
        b.put("PersA", generic(VertexFormatElement.Type.UBYTE, 4));
        b.put("PersB", generic(VertexFormatElement.Type.UBYTE, 4));
        b.put("PersC", generic(VertexFormatElement.Type.UBYTE, 4));
        b.put("Part", generic(VertexFormatElement.Type.UBYTE, 4));
        FORMAT = new VertexFormat(b.build());
    }

    private CrowdGpuFormat() {}

    private static VertexFormatElement generic(VertexFormatElement.Type type, int count) {
        return new VertexFormatElement(0, type, VertexFormatElement.Usage.GENERIC, count);
    }
}
