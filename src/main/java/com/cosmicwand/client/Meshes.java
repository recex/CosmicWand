package com.cosmicwand.client;

import com.mojang.blaze3d.vertex.BufferBuilder;

/**
 * Malhas procedurais (TRIANGLES, formato POSITION_COLOR_NORMAL).
 * O atributo "Normal" carrega a coordenada que o shader usa:
 * esfera = direcao unitaria; disco = (x, z) em [-1,1]; quad/cilindro = coordenadas dadas.
 */
final class Meshes {
    private Meshes() {}

    static void v(BufferBuilder b, float x, float y, float z, float nx, float ny, float nz,
                  float r, float g, float bl, float a) {
        b.vertex(x, y, z).color(r, g, bl, a).normal(nx, ny, nz).endVertex();
    }

    private static float[] sp(double theta, double phi) {
        double st = Math.sin(theta);
        return new float[]{(float) (st * Math.cos(phi)), (float) Math.cos(theta), (float) (st * Math.sin(phi))};
    }

    /** Esfera de raio 1. */
    static void sphere(BufferBuilder b, int lon, int lat, float r, float g, float bl, float a) {
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI * i / lat;
            double t1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = 2 * Math.PI * j / lon;
                double p1 = 2 * Math.PI * (j + 1) / lon;
                float[] a0 = sp(t0, p0), a1 = sp(t0, p1), a2 = sp(t1, p1), a3 = sp(t1, p0);
                v(b, a0[0], a0[1], a0[2], a0[0], a0[1], a0[2], r, g, bl, a);
                v(b, a1[0], a1[1], a1[2], a1[0], a1[1], a1[2], r, g, bl, a);
                v(b, a2[0], a2[1], a2[2], a2[0], a2[1], a2[2], r, g, bl, a);
                v(b, a0[0], a0[1], a0[2], a0[0], a0[1], a0[2], r, g, bl, a);
                v(b, a2[0], a2[1], a2[2], a2[0], a2[1], a2[2], r, g, bl, a);
                v(b, a3[0], a3[1], a3[2], a3[0], a3[1], a3[2], r, g, bl, a);
            }
        }
    }

    /** Disco de raio 1 no plano XZ (coordenada = (x, z)). */
    static void disc(BufferBuilder b, int seg, float r, float g, float bl, float a) {
        for (int j = 0; j < seg; j++) {
            double a0 = 2 * Math.PI * j / seg;
            double a1 = 2 * Math.PI * (j + 1) / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            v(b, 0, 0, 0, 0, 0, 0, r, g, bl, a);
            v(b, c0, 0, s0, c0, s0, 0, r, g, bl, a);
            v(b, c1, 0, s1, c1, s1, 0, r, g, bl, a);
        }
    }

    /**
     * Quad generico. p = 4 cantos (x,y,z); uv = coordenada (x,y) de cada canto, passada ao shader.
     * Os valores de uv precisam estar em [-1, 1].
     */
    static void quad(BufferBuilder b, float[] p, float[] uv, float r, float g, float bl, float a) {
        int[] order = {0, 1, 2, 0, 2, 3};
        for (int k : order) {
            v(b, p[k * 3], p[k * 3 + 1], p[k * 3 + 2], uv[k * 2], uv[k * 2 + 1], 0, r, g, bl, a);
        }
    }

    /** Cilindro aberto (coordenada = (volta 0..1, altura 0..1)). */
    static void cylinder(BufferBuilder b, int seg, float rad, float h, float r, float g, float bl, float a) {
        for (int j = 0; j < seg; j++) {
            double a0 = 2 * Math.PI * j / seg;
            double a1 = 2 * Math.PI * (j + 1) / seg;
            float x0 = (float) Math.cos(a0) * rad, z0 = (float) Math.sin(a0) * rad;
            float x1 = (float) Math.cos(a1) * rad, z1 = (float) Math.sin(a1) * rad;
            float u0 = (float) j / seg, u1 = (float) (j + 1) / seg;
            quad(b, new float[]{x0, 0, z0, x1, 0, z1, x1, h, z1, x0, h, z0},
                    new float[]{u0, 0, u1, 0, u1, 1, u0, 1}, r, g, bl, a);
        }
    }
}
