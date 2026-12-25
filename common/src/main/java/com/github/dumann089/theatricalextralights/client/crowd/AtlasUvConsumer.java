package com.github.dumann089.theatricalextralights.client.crowd;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Repassa os vértices ao consumidor real remapeando só os UVs: o modelo de jogador usa UVs 0..1 de uma skin
 * 64x64, e aqui eles viram a região correspondente dentro do atlas. Uma instância é reaproveitada por quadro
 * (sem alocação), no mesmo espírito do SpriteCoordinateExpander do vanilla.
 */
public final class AtlasUvConsumer implements VertexConsumer {

    private VertexConsumer delegate;
    private float u0;
    private float v0;
    private float uScale = 1f;
    private float vScale = 1f;

    public AtlasUvConsumer set(VertexConsumer delegate, float u0, float v0, float uScale, float vScale) {
        this.delegate = delegate;
        this.u0 = u0;
        this.v0 = v0;
        this.uScale = uScale;
        this.vScale = vScale;
        return this;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        delegate.vertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a) {
        delegate.color(r, g, b, a);
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {
        delegate.uv(u0 + u * uScale, v0 + v * vScale);
        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v) {
        delegate.overlayCoords(u, v);
        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v) {
        delegate.uv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        delegate.normal(x, y, z);
        return this;
    }

    @Override
    public void endVertex() {
        delegate.endVertex();
    }

    @Override
    public void defaultColor(int r, int g, int b, int a) {
        delegate.defaultColor(r, g, b, a);
    }

    @Override
    public void unsetDefaultColor() {
        delegate.unsetDefaultColor();
    }

    /** Caminho rápido usado pelo ModelPart: um único método por vértice. */
    @Override
    public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v,
                       int overlay, int light, float nx, float ny, float nz) {
        delegate.vertex(x, y, z, r, g, b, a, u0 + u * uScale, v0 + v * vScale, overlay, light, nx, ny, nz);
    }
}
