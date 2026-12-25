package com.github.dumann089.theatricalextralights.client.crowd;

import com.github.dumann089.theatricalextralights.TheatricalExtraLights;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Skins do público, juntadas num ÚNICO atlas de textura (uma textura = um lote de desenho).
 *
 * <p>Por que atlas: o BufferSource do vanilla fecha e desenha o lote toda vez que o RenderType muda, e a textura
 * faz parte do RenderType. Com uma textura por skin e blocos de skins diferentes lado a lado, isso virava quase
 * um draw call por boneco. Com o atlas é um só para todo o público; o resultado na tela é idêntico (os UVs são
 * já saem apontando para o tile certo, ver {@link CrowdRig}).
 *
 * <p>Também descobre, uma vez, quais camadas de overlay (chapéu, jaqueta, mangas, calças) têm algum pixel visível.
 * As totalmente transparentes nem são enviadas à GPU: some geometria sem mudar nada na imagem.
 *
 * <p>As skins vêm de {@code assets/<qualquer namespace>/textures/crowd/*.png} (64x64). Arquivos com "_slim" no
 * nome usam o modelo de braço fino. A lista é ordenada: a mesma semente dá a mesma skin em todo cliente.
 */
public final class CrowdSkinPool {

    public static final ResourceLocation ATLAS = new ResourceLocation(TheatricalExtraLights.MOD_ID, "dynamic/crowd_atlas");

    public static final int HAT = 1;
    public static final int JACKET = 2;
    public static final int R_SLEEVE = 4;
    public static final int L_SLEEVE = 8;
    public static final int R_PANTS = 16;
    public static final int L_PANTS = 32;

    private static final int TILE = 64;
    private static final int MAX_SKINS = 256;

    public static final class Skin {
        public final boolean slim;
        /** Máscara de camadas de overlay que têm algo visível. */
        public final int layers;
        /** Modelo com os UVs já apontando para o tile desta skin no atlas. */
        public final CrowdRig rig;

        private com.github.dumann089.theatricalextralights.client.crowd.gpu.CrowdGpuMesher.Captured gpuCapture;

        Skin(boolean slim, int layers, CrowdRig rig) {
            this.slim = slim;
            this.layers = layers;
            this.rig = rig;
        }

        /** Geometria do modelo para o buffer estático da GPU, gravada na primeira vez que precisa. */
        public com.github.dumann089.theatricalextralights.client.crowd.gpu.CrowdGpuMesher.Captured gpuCapture() {
            if (gpuCapture == null) {
                gpuCapture = com.github.dumann089.theatricalextralights.client.crowd.gpu.CrowdGpuMesher.capture(rig);
            }
            return gpuCapture;
        }

    }

    private static List<Skin> pool;

    private CrowdSkinPool() {}

    /** Chame ao recarregar resource packs: o atlas é refeito no próximo uso. */
    public static void invalidate() {
        pool = null;
    }

    public static Skin get(int seed) {
        List<Skin> list = pool;
        if (list == null) {
            list = build();
            pool = list;
        }
        int mixed = Integer.rotateLeft(seed * 0x9E3779B1, 7);
        return list.get(Math.floorMod(mixed, list.size()));
    }

    private static List<Skin> build() {
        Minecraft mc = Minecraft.getInstance();
        List<ResourceLocation> keys = new ArrayList<>();
        Map<ResourceLocation, Resource> found = Map.of();
        try {
            found = mc.getResourceManager().listResources("textures/crowd", rl -> rl.getPath().endsWith(".png"));
            keys.addAll(found.keySet());
            keys.sort((a, b) -> a.toString().compareTo(b.toString()));
        } catch (Exception e) {
            TheatricalExtraLights.LOGGER.warn("Crowd: could not list skins", e);
        }

        List<NativeImage> images = new ArrayList<>();
        List<Boolean> slims = new ArrayList<>();
        for (ResourceLocation rl : keys) {
            if (images.size() >= MAX_SKINS) {
                break;
            }
            try (InputStream in = found.get(rl).open()) {
                NativeImage img = NativeImage.read(in);
                if (img.getWidth() == TILE && img.getHeight() == TILE) {
                    images.add(img);
                    slims.add(rl.getPath().contains("_slim"));
                } else {
                    TheatricalExtraLights.LOGGER.warn("Crowd: skin {} ignored (must be 64x64, is {}x{})", rl, img.getWidth(), img.getHeight());
                    img.close();
                }
            } catch (Exception e) {
                TheatricalExtraLights.LOGGER.warn("Crowd: could not read skin {}", rl, e);
            }
        }

        int count = Math.max(1, images.size());
        int cols = (int) Math.ceil(Math.sqrt(count));
        int rows = (int) Math.ceil(count / (double) cols);
        NativeImage atlas = new NativeImage(cols * TILE, rows * TILE, true);
        int texW = atlas.getWidth();
        int texH = atlas.getHeight();

        List<Skin> out = new ArrayList<>();
        for (int i = 0; i < images.size(); i++) {
            NativeImage img = images.get(i);
            int cx = (i % cols) * TILE;
            int cy = (i / cols) * TILE;
            img.copyRect(atlas, 0, 0, cx, cy, TILE, TILE, false, false);
            int mask = layerMask(img);
            img.close();
            out.add(new Skin(slims.get(i), mask, CrowdRig.bake(slims.get(i), cx, cy, texW, texH)));
        }
        if (out.isEmpty()) {
            // nenhuma skin válida: um tile cinza para o público não ficar invisível
            for (int y = 0; y < TILE; y++) {
                for (int x = 0; x < TILE; x++) {
                    atlas.setPixelRGBA(x, y, 0xFF808080);
                }
            }
            out.add(new Skin(false, HAT | JACKET | R_SLEEVE | L_SLEEVE | R_PANTS | L_PANTS, CrowdRig.bake(false, 0, 0, texW, texH)));
        }

        DynamicTexture texture = new DynamicTexture(atlas);
        texture.setFilter(false, false);
        mc.getTextureManager().register(ATLAS, texture);   // substitui (e fecha) o atlas anterior, se houver
        return out;
    }

    /** Quais camadas de overlay têm ao menos um pixel não transparente (cantos da skin 64x64). */
    private static int layerMask(NativeImage img) {
        int mask = 0;
        if (hasAlpha(img, 32, 0, 32, 16)) mask |= HAT;
        if (hasAlpha(img, 16, 32, 24, 16)) mask |= JACKET;
        if (hasAlpha(img, 40, 32, 16, 16)) mask |= R_SLEEVE;
        if (hasAlpha(img, 48, 48, 16, 16)) mask |= L_SLEEVE;
        if (hasAlpha(img, 0, 32, 16, 16)) mask |= R_PANTS;
        if (hasAlpha(img, 0, 48, 16, 16)) mask |= L_PANTS;
        return mask;
    }

    private static boolean hasAlpha(NativeImage img, int x0, int y0, int w, int h) {
        for (int y = y0; y < y0 + h; y++) {
            for (int x = x0; x < x0 + w; x++) {
                if ((img.getPixelRGBA(x, y) >>> 24) != 0) {
                    return true;
                }
            }
        }
        return false;
    }
}
