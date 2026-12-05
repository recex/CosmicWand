package com.cosmicwand.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

/**
 * Bloom simples so para os efeitos do mod:
 * 1) efeitos aditivos sao desenhados num alvo separado (com a profundidade do mundo copiada);
 * 2) o alvo e desfocado em meia resolucao (gaussiano separavel, GLSL em cosmic_blur);
 * 3) o resultado e somado de volta no framebuffer principal.
 */
final class Bloom {
    private Bloom() {}

    private static TextureTarget fx;
    private static TextureTarget ta;
    private static TextureTarget tb;
    private static int lw = -1;
    private static int lh = -1;

    /** true enquanto os efeitos aditivos estao sendo desenhados no alvo separado. */
    static boolean active;

    private static void ensure(RenderTarget main) {
        int w = Math.max(1, main.width);
        int h = Math.max(1, main.height);
        if (fx == null) {
            fx = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            ta = new TextureTarget(Math.max(1, w / 2), Math.max(1, h / 2), false, Minecraft.ON_OSX);
            tb = new TextureTarget(Math.max(1, w / 2), Math.max(1, h / 2), false, Minecraft.ON_OSX);
        } else if (w != lw || h != lh) {
            fx.resize(w, h, Minecraft.ON_OSX);
            ta.resize(Math.max(1, w / 2), Math.max(1, h / 2), Minecraft.ON_OSX);
            tb.resize(Math.max(1, w / 2), Math.max(1, h / 2), Minecraft.ON_OSX);
        }
        lw = w;
        lh = h;
    }

    static void begin(RenderTarget main) {
        ensure(main);
        fx.setClearColor(0f, 0f, 0f, 0f);
        fx.clear(Minecraft.ON_OSX);
        fx.copyDepthFrom(main);
        fx.bindWrite(true);
        active = true;
    }

    /** Escolhe onde desenhar: efeitos aditivos vao para o alvo do bloom, os demais direto na tela. */
    static void bind(boolean additive) {
        (additive ? fx : Minecraft.getInstance().getMainRenderTarget()).bindWrite(true);
    }

    static void end(RenderTarget main) {
        if (!active) return;
        active = false;
        Matrix4f proj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sort = RenderSystem.getVertexSorting();
        try {
            // desfoque em meia resolucao: duas iteracoes (H, V) com raios crescentes
            pass(fx, ta, 1, 0, 1f, true, false);
            pass(ta, tb, 0, 1, 1f, true, false);
            pass(tb, ta, 2, 0, 1f, true, false);
            pass(ta, tb, 0, 2, 1f, true, false);
            // composicao aditiva: efeito nitido + brilho
            pass(fx, main, 0, 0, 1f, false, true);
            pass(tb, main, 0, 0, 1.5f, false, true);
        } catch (Exception ex) {
            ex.printStackTrace();
        } finally {
            RenderSystem.setProjectionMatrix(proj, sort);
            main.bindWrite(true);
        }
    }

    /** Desenha src em dst com o shader cosmic_blur (dx,dy = 0 copia sem desfoque). */
    private static void pass(RenderTarget src, RenderTarget dst, float dx, float dy, float intensity,
                             boolean clear, boolean additive) {
        ShaderInstance sh = CosmicShaders.BLUR;
        if (clear) {
            dst.setClearColor(0f, 0f, 0f, 0f);
            dst.clear(Minecraft.ON_OSX);
        }
        dst.bindWrite(true);
        int w = dst.width;
        int h = dst.height;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        if (additive) {
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        } else {
            RenderSystem.disableBlend();
        }
        Matrix4f ortho = new Matrix4f().setOrtho(0f, (float) w, (float) h, 0f, 1000f, 3000f);
        RenderSystem.setProjectionMatrix(ortho, VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        mv.setIdentity();
        mv.translate(0f, 0f, -2000f);
        RenderSystem.applyModelViewMatrix();

        RenderSystem.setShader(() -> sh);
        RenderSystem.setShaderTexture(0, src.getColorTextureId());
        sh.safeGetUniform("BlurDir").set(dx, dy);
        sh.safeGetUniform("TexelSize").set(1f / src.width, 1f / src.height);
        sh.safeGetUniform("Intensity").set(intensity);

        float u = (float) src.viewWidth / (float) src.width;
        float v = (float) src.viewHeight / (float) src.height;
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        bb.vertex(0, h, 0).uv(0, 0).endVertex();
        bb.vertex(w, h, 0).uv(u, 0).endVertex();
        bb.vertex(w, 0, 0).uv(u, v).endVertex();
        bb.vertex(0, 0, 0).uv(0, v).endVertex();
        BufferUploader.drawWithShader(bb.end());

        mv.popPose();
        RenderSystem.applyModelViewMatrix();
    }
}
