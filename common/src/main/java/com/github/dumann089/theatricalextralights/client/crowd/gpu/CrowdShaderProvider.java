package com.github.dumann089.theatricalextralights.client.crowd.gpu;

import com.github.dumann089.theatricalextralights.client.gobo.ShimmerBBSFSCompat;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Injeta as luzes dinâmicas do Shimmer no vertex shader do público, do mesmo jeito que já é feito para o modelo do BBS:
 * troca o marcador {@code //EXTRALIGHTS_SHIMMER_GLSL} pelo {@code shimmer.glsl} (com {@code #define EXTRALIGHTS_SHIMMER}),
 * o que liga a chamada {@code color_light(...)} do shader. Sem Shimmer o marcador é só removido.
 *
 * <p>O gobo é aplicado depois, por cima, pelo {@code GoboShaderResourceProvider} (o mixin do ShaderInstance envolve este
 * provedor): por isso {@code crowd_gpu} consta na lista do patcher do gobo.
 */
public final class CrowdShaderProvider implements ResourceProvider {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String VSH = "shaders/core/crowd_gpu.vsh";
    private static final String MARKER = "//EXTRALIGHTS_SHIMMER_GLSL";

    private final ResourceProvider parent;

    public CrowdShaderProvider(ResourceProvider parent) {
        this.parent = parent;
    }

    @Override
    public Optional<Resource> getResource(ResourceLocation location) {
        Optional<Resource> original = parent.getResource(location);
        if (original.isEmpty() || !"minecraft".equals(location.getNamespace()) || !VSH.equals(location.getPath())) {
            return original;
        }
        try {
            String source;
            try (InputStream in = original.get().open()) {
                source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            String shimmer = ShimmerBBSFSCompat.shimmerGlsl();
            String replacement = (shimmer == null || shimmer.isBlank())
                    ? ""
                    : "#define EXTRALIGHTS_SHIMMER\n" + shimmer + "\n";
            byte[] bytes = source.replace(MARKER, replacement).getBytes(StandardCharsets.UTF_8);
            Resource base = original.get();
            return Optional.of(new Resource(base.source(), () -> new ByteArrayInputStream(bytes), base::metadata));
        } catch (Exception e) {
            LOGGER.error("[TheatricalExtraLights/Crowd] Could not inject Shimmer into the crowd shader", e);
            return original;
        }
    }
}
