package com.cosmicwand.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.Random;

/**
 * Malhas estaticas enviadas uma unica vez para a GPU.
 * Estrelas = quads de 4 vertices no mesmo ponto; o vertex shader (cosmic_points) abre o quad
 * voltado para a camera, gira a galaxia e anima a nuvem. Atributos por vertice:
 * Position = centro da estrela, Normal = (canto x, canto y, tamanho 0..1),
 * Color = (raio normalizado, aleatorio 1, aleatorio 2).
 */
final class PointMeshes {
    private PointMeshes() {}

    private static final float TAU = (float) (Math.PI * 2);

    private static VertexBuffer galaxy;
    private static VertexBuffer cloud;
    private static VertexBuffer funnel;

    static VertexBuffer galaxy() {
        if (galaxy == null) galaxy = buildGalaxy();
        return galaxy;
    }

    static VertexBuffer cloud() {
        if (cloud == null) cloud = buildCloud();
        return cloud;
    }

    static VertexBuffer funnel() {
        if (funnel == null) funnel = buildFunnel();
        return funnel;
    }

    private static VertexBuffer upload(BufferBuilder bb) {
        VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vb.bind();
        vb.upload(bb.end());
        VertexBuffer.unbind();
        return vb;
    }

    private static void star(BufferBuilder bb, float x, float y, float z, float c0, float c1, float c2, float size) {
        for (int k = 0; k < 4; k++) {
            float cx = (k == 0 || k == 3) ? -1f : 1f;
            float cy = k < 2 ? -1f : 1f;
            bb.vertex(x, y, z).color(c0, c1, c2, 1f).normal(cx, cy, size).endVertex();
        }
    }

    /** Galaxia espiral de ~10 mil pontos: bojo central, 2 bracos com poeira, halo e nuvens fracas. */
    private static VertexBuffer buildGalaxy() {
        Random rnd = new Random(20261203L);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        int n = 10500;
        for (int i = 0; i < n; i++) {
            double u = rnd.nextDouble();
            float r;
            float ang;
            float y;
            float size;
            if (u < 0.14) {
                r = (float) (Math.pow(rnd.nextDouble(), 2.4) * 0.25);
                ang = rnd.nextFloat() * TAU;
                y = (float) (rnd.nextGaussian() * 0.03);
                size = rnd.nextFloat() * 0.25f;
            } else if (u < 0.86) {
                int arm = rnd.nextInt(2);
                r = (float) (0.07 + 0.93 * Math.pow(rnd.nextDouble(), 0.7));
                ang = (float) (arm * Math.PI + r * 6.4 + rnd.nextGaussian() * (0.10 + 0.22 * r));
                y = (float) (rnd.nextGaussian() * 0.012 * (1.0 - 0.6 * r));
                size = rnd.nextFloat() * 0.3f;
                if (rnd.nextFloat() < 0.06f) size = 0.75f + rnd.nextFloat() * 0.25f;
            } else {
                r = (float) (Math.sqrt(rnd.nextDouble()) * 1.15);
                ang = rnd.nextFloat() * TAU;
                y = (float) (rnd.nextGaussian() * 0.05);
                size = rnd.nextFloat() * 0.18f;
            }
            star(bb, (float) Math.cos(ang) * r, y, (float) Math.sin(ang) * r,
                    Math.min(1f, r), rnd.nextFloat(), rnd.nextFloat(), size);
        }
        return upload(bb);
    }

    /** Nuvem esferica de ~5 mil pontos (explosoes de poeira estelar). */
    private static VertexBuffer buildCloud() {
        Random rnd = new Random(77L);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        for (int i = 0; i < 5000; i++) {
            double ct = rnd.nextDouble() * 2 - 1;
            double ph = rnd.nextDouble() * Math.PI * 2;
            double st = Math.sqrt(1 - ct * ct);
            float rad = (float) Math.cbrt(rnd.nextDouble());
            float size = rnd.nextFloat() * 0.35f;
            if (rnd.nextFloat() < 0.05f) size = 0.8f;
            star(bb, (float) (st * Math.cos(ph)) * rad, (float) ct * rad, (float) (st * Math.sin(ph)) * rad,
                    rad, rnd.nextFloat(), rnd.nextFloat(), size);
        }
        return upload(bb);
    }

    private static float funnelY(float r) {
        return -0.22f / (0.1f + r * 2.6f) + 0.22f / 2.7f;
    }

    /** Funil de grade (poco gravitacional): raio 1 no topo, afunila para o centro. Coordenada = (x, z). */
    private static VertexBuffer buildFunnel() {
        int rings = 44;
        int segs = 88;
        float[] rr = new float[rings + 1];
        for (int k = 0; k <= rings; k++) {
            rr[k] = 0.025f + 0.975f * (float) Math.pow(k / (float) rings, 1.5);
        }
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        for (int k = 0; k < rings; k++) {
            for (int j = 0; j < segs; j++) {
                float a0 = TAU * j / segs;
                float a1 = TAU * (j + 1) / segs;
                float[][] q = {
                        pt(rr[k], a0), pt(rr[k], a1), pt(rr[k + 1], a1), pt(rr[k + 1], a0)};
                int[] order = {0, 1, 2, 0, 2, 3};
                for (int o : order) {
                    float[] p = q[o];
                    bb.vertex(p[0], p[1], p[2]).color(1f, 1f, 1f, 1f).normal(p[3], p[4], 0f).endVertex();
                }
            }
        }
        return upload(bb);
    }

    private static float[] pt(float r, float a) {
        float x = (float) Math.cos(a) * r;
        float z = (float) Math.sin(a) * r;
        return new float[]{x, funnelY(r), z, x, z};
    }
}
