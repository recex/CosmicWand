package com.cosmicwand.client;

import com.cosmicwand.Config;
import com.cosmicwand.CosmicWand;
import com.cosmicwand.Net;
import com.cosmicwand.Vfx;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Guarda os efeitos recebidos do servidor e desenha cada um com shaders GLSL proprios.
 *
 * Referencias visuais: galaxias como nuvem de pontos brilhantes, buraco negro estilo Interstellar
 * (sombra, anel de fotons, arcos da lente, disco em filamentos), grade do espaco-tempo e
 * cupula rachada com luz saindo das fendas.
 */
@Mod.EventBusSubscriber(modid = CosmicWand.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class VfxManager {
    private VfxManager() {}

    private static final List<Inst> WORLD = new ArrayList<>();
    private static final List<Inst> SCREEN = new ArrayList<>();

    private static final float[] UV_QUAD = {-1, -1, 1, -1, 1, 1, -1, 1};
    private static final float[] UV_STRIP = {-1, 0, 1, 0, 1, 1, -1, 1};

    private static final class Inst {
        final Net.VfxMsg m;
        int age;

        Inst(Net.VfxMsg m) {
            this.m = m;
        }
    }

    /** Dados da camera compartilhados por todas as formas. */
    private record View(Matrix4f base, Camera cam, Vec3 cp) {}

    public static void add(Net.VfxMsg m) {
        List<Inst> l = m.kind() == Vfx.SCREEN ? SCREEN : WORLD;
        if (l.size() < 500) l.add(new Inst(m));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || Minecraft.getInstance().isPaused()) return;
        age(WORLD);
        age(SCREEN);
    }

    private static void age(List<Inst> l) {
        Iterator<Inst> it = l.iterator();
        while (it.hasNext()) {
            Inst i = it.next();
            if (++i.age > i.m.ticks()) it.remove();
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        WORLD.clear();
        SCREEN.clear();
    }

    // ------------------------------------------------------------------ util

    private static float[] rgb(int c) {
        return new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
    }

    private static BufferBuilder begin() {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        return bb;
    }

    /** Envia a malha para a GPU usando o shader dado. Params = (tempo, modo, fade, extra). */
    private static void flush(BufferBuilder bb, Supplier<ShaderInstance> sh, float time, int mode, float fade,
                              float extra, boolean additive) {
        if (Bloom.active) Bloom.bind(additive);
        RenderSystem.setShader(sh);
        sh.get().safeGetUniform("Params").set(time, (float) mode, fade, extra);
        if (additive) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.applyModelViewMatrix();
        BufferUploader.drawWithShader(bb.end());
    }

    private static PoseStack push(View v, Vec3 rel) {
        PoseStack mv = RenderSystem.getModelViewStack();
        mv.pushPose();
        mv.mulPoseMatrix(v.base());
        mv.translate(rel.x, rel.y, rel.z);
        return mv;
    }

    // ------------------------------------------------------------------ render do mundo

    @SubscribeEvent
    public static void render(RenderLevelStageEvent ev) {
        if (ev.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || WORLD.isEmpty()) return;
        if (!CosmicShaders.ready()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Camera cam = ev.getCamera();
        View view = new View(new Matrix4f(ev.getPoseStack().last().pose()), cam, cam.getPosition());
        float pt = ev.getPartialTick();

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        boolean bloom = Config.BLOOM.get() && CosmicShaders.BLUR != null;
        if (bloom) Bloom.begin(mc.getMainRenderTarget());
        for (Inst e : new ArrayList<>(WORLD)) {
            try {
                drawOne(e, mc, view, pt);
            } catch (Exception ex) {
                ex.printStackTrace();
                e.age = Integer.MAX_VALUE - 1;
                PoseStack mv = RenderSystem.getModelViewStack();
                while (!mv.clear()) mv.popPose();
            }
        }
        if (bloom) Bloom.end(mc.getMainRenderTarget());
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.applyModelViewMatrix();
    }

    private static void drawOne(Inst e, Minecraft mc, View v, float pt) {
        Net.VfxMsg m = e.m;
        float age = e.age + pt;
        float life = Mth.clamp(age / Math.max(1, m.ticks()), 0f, 1f);
        float fade = Math.min(1f, age / 3f) * Math.min(1f, (1f - life) * 5f);
        float time = age / 20f;
        int rgb = m.rgb();

        Vec3 pos = new Vec3(m.x(), m.y(), m.z());
        if (m.entityId() >= 0) {
            Entity en = mc.level.getEntity(m.entityId());
            if (en == null) return;
            pos = en.getPosition(pt).add(pos);
        }
        Vec3 rel = pos.subtract(v.cp());

        switch (m.kind()) {
            case Vfx.ORB -> {
                float rad = m.p2() > 0 ? Mth.lerp(life, m.p1(), m.p2()) : m.p1();
                orb(v, rel, rad, rgb, m.mode(), fade, life, time);
            }
            case Vfx.MOVING -> {
                Vec3 to = new Vec3(m.x2(), m.y2(), m.z2());
                double k = Math.pow(life, m.p2() <= 0 ? 1.0 : m.p2());
                Vec3 cur = pos.lerp(to, k);
                orb(v, cur.subtract(v.cp()), m.p1(), rgb, m.mode(), fade, life, time);
                if (m.mode() == 5) {
                    Vec3 back = pos.subtract(to).normalize().scale(7);
                    ribbon(v, cur, cur.add(back), m.p1() * 1.1f, rgb, 3, fade * 0.9f, time);
                }
                if (m.mode() == 2) {
                    Vec3 back2 = pos.subtract(to).normalize().scale(5);
                    ribbon(v, cur, cur.add(back2), m.p1() * 0.9f, rgb, 2, fade * 0.8f, time);
                }
            }
            case Vfx.BEAM -> {
                Vec3 to = new Vec3(m.x2(), m.y2(), m.z2());
                ribbon(v, pos, to, m.p1() * (1f - 0.5f * life), rgb, m.mode(), fade, time);
            }
            case Vfx.SHOCK -> flatDisc(v, rel, m.p1(), rgb, 0, 1f - (float) Math.pow(1f - life, 2), fade, time, null);
            case Vfx.DISC -> {
                if (m.mode() == 1) {
                    float tilt = m.p2() == 0 ? 62f : m.p2();
                    float roll = (float) (Math.abs(m.x() * 12.9898 + m.z() * 78.233 + m.y() * 37.719 + m.rgb() * 0.001) % (Math.PI * 2));
                    float rad = m.p1() * Math.min(1f, 0.25f + age / 12f);
                    points(PointMeshes.galaxy(), v, rel, mv -> {
                        mv.mulPose(Axis.YP.rotation(roll));
                        mv.mulPose(Axis.XP.rotationDegrees(tilt));
                    }, rad, rgb, 0, fade, time, 0f, 0.02f * rad);
                    billboard(v, rel, rad * 0.55f, 0xFFE9B8, 13, fade * 0.9f, time, 0f);
                } else {
                    flatDisc(v, rel, m.p1(), rgb, 2, 0f, fade, time, mv -> mv.mulPose(Axis.XP.rotationDegrees(78f)));
                }
            }
            case Vfx.STAR -> {
                float s = m.p1() * (1f + 0.12f * (float) Math.sin(age * 0.8f));
                billboard(v, rel, s, rgb, 8, fade, time, 0f);
            }
            case Vfx.BLADE -> {
                for (int k = 0; k < 6; k++) {
                    float ang = m.p2() + (float) Math.toRadians(-70 + life * 140 - k * 14);
                    float len = m.p1();
                    float[] quad = {-0.9f, 0, 0, 0.9f, 0, 0, 0.9f, 0, len, -0.9f, 0, len};
                    float f = fade * (1f - k / 6f);
                    flatQuad(v, rel, mv -> mv.mulPose(Axis.YP.rotation(-ang)), quad, UV_STRIP, rgb, 16, f, time, 0f, false);
                    flatQuad(v, rel, mv -> mv.mulPose(Axis.YP.rotation(-ang)), quad, UV_STRIP, rgb, 9, f, time, 0f, true);
                }
            }
            case Vfx.SLASH -> {
                Vec3 cur = pos.lerp(new Vec3(m.x2(), m.y2(), m.z2()), life);
                float yaw = m.p2();
                float hw = m.p1() / 2f;
                float[] quad = {-hw, 0.2f, 0, hw, 0.2f, 0, hw, 7.2f, 0, -hw, 7.2f, 0};
                flatQuad(v, cur.subtract(v.cp()), mv -> mv.mulPose(Axis.YP.rotation(-yaw)), quad, UV_QUAD, rgb, 14, fade, time, 0f, false);
                flatQuad(v, cur.subtract(v.cp()), mv -> mv.mulPose(Axis.YP.rotation(-yaw)), quad, UV_QUAD, rgb, 4, fade, time, 0f, true);
            }
            case Vfx.PORTAL -> {
                float r = m.p1() * Math.min(1f, age / 4f);
                float yaw = m.p2();
                flatDisc(v, rel, r, rgb, 15, life, fade, time, mv -> {
                    mv.mulPose(Axis.YP.rotation(-yaw));
                    mv.mulPose(Axis.XP.rotationDegrees(90f));
                }, false);
                flatDisc(v, rel, r, rgb, 3, life, fade, time, mv -> {
                    mv.mulPose(Axis.YP.rotation(-yaw));
                    mv.mulPose(Axis.XP.rotationDegrees(90f));
                }, true);
            }
            case Vfx.CAGE -> {
                PoseStack mv = push(v, rel);
                float[] c = rgb(rgb);
                BufferBuilder bb = begin();
                Meshes.cylinder(bb, 28, m.p1(), m.p2(), c[0], c[1], c[2], 1f);
                flush(bb, () -> CosmicShaders.FLAT, time, 6, fade, 0f, true);
                mv.popPose();
            }
            case Vfx.RIFT -> {
                float h = m.p1() * Mth.clamp(0.1f + life * 1.4f, 0f, 1f);
                float hw = m.p2();
                float ang = (float) Math.atan2(v.cp().x - pos.x, v.cp().z - pos.z);
                flatQuad(v, rel, mv -> mv.mulPose(Axis.YP.rotation(ang)),
                        new float[]{-hw, 0, 0, hw, 0, 0, hw, h, 0, -hw, h, 0},
                        UV_STRIP, rgb, 5, fade, time, 0f, true);
            }
            case Vfx.PLANETS -> {
                for (int i = 0; i < 5; i++) {
                    float a = age * 0.25f + i * 1.2566f;
                    float rr = m.p1() + i * 1.4f;
                    Vec3 pp = pos.add(Math.cos(a) * rr, Math.sin(a * 0.5f) * 1.5, Math.sin(a) * rr);
                    orb(v, pp.subtract(v.cp()), 0.55f + 0.1f * i, i % 2 == 0 ? rgb : (0xFFFFFF ^ rgb), 0, fade, life, time + i);
                }
            }
            case Vfx.WINGS -> {
                Entity en = mc.level.getEntity(m.entityId());
                if (en != null) wings(v, en, pt, rgb, fade, time);
            }
            case Vfx.DUST -> points(PointMeshes.cloud(), v, rel, null, m.p1(), rgb, 1, fade, time, m.p2() > 0 ? m.p2() : life, 0.11f);
            case Vfx.FUNNEL -> funnel(v, rel, m.p1(), rgb, fade, time);
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ esferas e buraco negro

    /**
     * Esfera procedural. mode: 0 estrela granulada (+ corona), 1 nebulosa, 2 buraco negro (Gargantua),
     * 3 omniverso, 4 luz (+ corona), 5 rocha derretida, 6 cupula rachada.
     */
    private static void orb(View v, Vec3 rel, float rad, int rgb, int mode, float fade, float life, float time) {
        switch (mode) {
            case 1 -> nebula(v, rel, rad, rgb, fade, time);
            case 2 -> blackHole(v, rel, rad, rgb, fade, time);
            case 6 -> {
                sphere(v, rel, rad, rgb, 6, fade, life, time, false);          // paineis escuros
                sphere(v, rel, rad * 1.004f, rgb, 7, fade, life, time, true);  // luz saindo das rachaduras
            }
            case 0, 4 -> {
                sphere(v, rel, rad, rgb, mode, fade, life, time, true);
                billboard(v, rel, rad * 3.2f, rgb, 12, fade, time, 0f);        // corona com raios finos
            }
            default -> {
                sphere(v, rel, rad, rgb, mode, fade, life, time, mode != 5);
                sphere(v, rel, rad * 1.45f, rgb, 9, fade, life, time, true);   // halo
            }
        }
    }

    /** Nebulosa: faixas de poeira escura, nuvens de emissao em camadas e estrelas dentro. */
    private static void nebula(View v, Vec3 rel, float rad, int rgb, float fade, float time) {
        for (int i = 0; i < 4; i++) {
            billboard(v, rel.add(nebOff(i, rad)), rad * (0.9f + 0.25f * (i % 3)), 0x000000, 18, fade * 0.8f, time, i * 1.7f, false);
        }
        for (int i = 0; i < 7; i++) {
            int tint = i % 2 == 0 ? rgb : 0x55E0FF;
            billboard(v, rel.add(nebOff(i + 9, rad)), rad * (0.7f + 0.2f * (i % 4)), tint, 17, fade, time, i * 2.3f, true);
        }
        points(PointMeshes.cloud(), v, rel, null, rad, rgb, 1, fade, time, 0.65f, 0.07f);
    }

    private static Vec3 nebOff(int i, float rad) {
        return new Vec3(Math.sin(i * 12.9898) * 0.6, Math.sin(i * 78.233) * 0.35, Math.sin(i * 37.719) * 0.6).scale(rad);
    }

    private static void sphere(View v, Vec3 rel, float rad, int rgb, int mode, float fade, float extra, float time,
                               boolean additive) {
        PoseStack mv = push(v, rel);
        mv.scale(rad, rad, rad);
        float[] c = rgb(rgb);
        BufferBuilder bb = begin();
        Meshes.sphere(bb, 32, 20, c[0], c[1], c[2], 1f);
        flush(bb, () -> CosmicShaders.SPHERE, time, mode, fade, extra, additive);
        mv.popPose();
    }

    /**
     * Buraco negro estilo Interstellar: sombra opaca, metade proxima do disco de acrecao (filamentos),
     * e um billboard com o anel de fotons e os arcos da lente (lado de tras do disco curvado).
     */
    private static void blackHole(View v, Vec3 rel, float rad, int rgb, float fade, float time) {
        sphere(v, rel, rad, 0x000000, 2, fade, 0f, time, false);
        float tilt = 78f;
        Vector3f cv = new Vector3f((float) -rel.x, (float) -rel.y, (float) -rel.z);
        new Quaternionf(Axis.XP.rotationDegrees(tilt)).conjugate().transform(cv);
        float camAng = (float) Math.atan2(cv.z, cv.x);
        flatDisc(v, rel, rad * 3.4f, rgb, 2, camAng, fade, time, mv -> mv.mulPose(Axis.XP.rotationDegrees(tilt)));
        billboard(v, rel, rad * 3.4f, rgb, 10, fade, time, 0f);
    }

    // ------------------------------------------------------------------ formas planas

    /** Quad voltado para a camera. half = meia largura. */
    private static void billboard(View v, Vec3 rel, float half, int rgb, int mode, float fade, float time, float extra) {
        billboard(v, rel, half, rgb, mode, fade, time, extra, true);
    }

    private static void billboard(View v, Vec3 rel, float half, int rgb, int mode, float fade, float time, float extra,
                                  boolean additive) {
        Vector3f lf = v.cam().getLeftVector();
        Vector3f up = v.cam().getUpVector();
        float s = half;
        float[] p = {
                (lf.x() - up.x()) * s, (lf.y() - up.y()) * s, (lf.z() - up.z()) * s,
                (-lf.x() - up.x()) * s, (-lf.y() - up.y()) * s, (-lf.z() - up.z()) * s,
                (-lf.x() + up.x()) * s, (-lf.y() + up.y()) * s, (-lf.z() + up.z()) * s,
                (lf.x() + up.x()) * s, (lf.y() + up.y()) * s, (lf.z() + up.z()) * s};
        flatQuad(v, rel, null, p, UV_QUAD, rgb, mode, fade, time, extra, additive);
    }

    private static void flatQuad(View v, Vec3 rel, Consumer<PoseStack> xf, float[] p, float[] uv, int rgb, int mode,
                                 float fade, float time, float extra, boolean additive) {
        PoseStack mv = push(v, rel);
        if (xf != null) xf.accept(mv);
        float[] c = rgb(rgb);
        BufferBuilder bb = begin();
        Meshes.quad(bb, p, uv, c[0], c[1], c[2], 1f);
        flush(bb, () -> CosmicShaders.FLAT, time, mode, fade, extra, additive);
        mv.popPose();
    }

    /** Disco plano (choque, acrecao, portal). w vai para Params.w. */
    private static void flatDisc(View v, Vec3 rel, float radius, int rgb, int mode, float w, float fade, float time,
                                 Consumer<PoseStack> xf) {
        flatDisc(v, rel, radius, rgb, mode, w, fade, time, xf, true);
    }

    private static void flatDisc(View v, Vec3 rel, float radius, int rgb, int mode, float w, float fade, float time,
                                 Consumer<PoseStack> xf, boolean additive) {
        PoseStack mv = push(v, rel);
        if (xf != null) xf.accept(mv);
        mv.scale(radius, radius, radius);
        float[] c = rgb(rgb);
        BufferBuilder bb = begin();
        Meshes.disc(bb, 64, c[0], c[1], c[2], 1f);
        flush(bb, () -> CosmicShaders.FLAT, time, mode, fade, w, additive);
        mv.popPose();
    }

    /** Fita de feixe voltada para a camera. */
    private static void ribbon(View v, Vec3 a, Vec3 b, float w, int rgb, int mode, float fade, float time) {
        Vec3 dir = b.subtract(a);
        double len = dir.length();
        if (len < 0.05) return;
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 side = dir.cross(v.cp().subtract(mid));
        if (side.lengthSqr() < 1e-8) side = new Vec3(1, 0, 0);
        side = side.normalize().scale(w);
        PoseStack mv = push(v, a.subtract(v.cp()));
        float[] c = rgb(rgb);
        BufferBuilder bb = begin();
        float sx = (float) side.x, sy = (float) side.y, sz = (float) side.z;
        float dx = (float) dir.x, dy = (float) dir.y, dz = (float) dir.z;
        Meshes.quad(bb, new float[]{-sx, -sy, -sz, sx, sy, sz, dx + sx, dy + sy, dz + sz, dx - sx, dy - sy, dz - sz},
                UV_STRIP, c[0], c[1], c[2], 1f);
        flush(bb, () -> CosmicShaders.BEAM, time, mode, fade, (float) len, true);
        mv.popPose();
    }

    // ------------------------------------------------------------------ pontos (VBO) e funil

    /** Desenha uma malha estatica de pontos (galaxia/nuvem) com o shader cosmic_points. */
    private static void points(VertexBuffer vb, View v, Vec3 rel, Consumer<PoseStack> xf, float scale, int rgb,
                               int mode, float fade, float time, float progress, float size) {
        PoseStack mv = push(v, rel);
        if (xf != null) xf.accept(mv);
        mv.scale(scale, scale, scale);
        float[] c = rgb(rgb);
        ShaderInstance sh = CosmicShaders.POINTS;
        if (Bloom.active) Bloom.bind(true);
        RenderSystem.setShader(() -> sh);
        sh.safeGetUniform("Params").set(time, (float) mode, fade, 0f);
        sh.safeGetUniform("Extra").set(progress, size, 0f, 0f);
        sh.safeGetUniform("Tint").set(c[0], c[1], c[2], 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.applyModelViewMatrix();
        vb.bind();
        vb.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), sh);
        VertexBuffer.unbind();
        mv.popPose();
    }

    /** Grade do espaco-tempo afunilando para o centro. */
    private static void funnel(View v, Vec3 rel, float r, int rgb, float fade, float time) {
        PoseStack mv = push(v, rel);
        mv.scale(r, r * 0.6f, r);
        float[] c = rgb(rgb);
        ShaderInstance sh = CosmicShaders.FLAT;
        if (Bloom.active) Bloom.bind(true);
        RenderSystem.setShader(() -> sh);
        sh.safeGetUniform("Params").set(time, 11f, fade, 0f);
        sh.safeGetUniform("Tint").set(c[0], c[1], c[2], 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.applyModelViewMatrix();
        VertexBuffer vb = PointMeshes.funnel();
        vb.bind();
        vb.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), sh);
        VertexBuffer.unbind();
        sh.safeGetUniform("Tint").set(1f, 1f, 1f, 1f);
        mv.popPose();
    }

    /** Asas de penas de luz presas as costas da entidade. */
    private static void wings(View v, Entity en, float pt, int rgb, float fade, float time) {
        Vec3 p = en.getPosition(pt).add(0, 1.3, 0).subtract(v.cp());
        float body = en instanceof LivingEntity le ? Mth.rotLerp(pt, le.yBodyRotO, le.yBodyRot) : en.getYRot();
        PoseStack mv = push(v, p);
        mv.mulPose(Axis.YP.rotationDegrees(-body));
        float[] c = rgb(rgb);
        BufferBuilder bb = begin();
        float flap = (float) Math.sin(time * 7f) * 0.22f + 0.38f;
        for (int layer = 0; layer < 3; layer++) {
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 9; i++) {
                float alpha = -0.35f + i * 0.17f + flap - layer * 0.08f;
                float len = (1.3f + 0.9f * (1f - Math.abs(i - 4) / 5f)) * (1f - 0.27f * layer);
                float cx = (float) Math.cos(alpha);
                float sy = (float) Math.sin(alpha);
                float bx = side * 0.28f, by = 0f, bz = -0.22f;
                float tx = bx + side * cx * len, ty = by + sy * len, tz = bz - 0.3f * len;
                float wx = -sy * 0.17f, wy = side * cx * 0.17f;
                Meshes.quad(bb, new float[]{bx - wx, by - wy, bz, bx + wx, by + wy, bz,
                                tx + wx, ty + wy, tz, tx - wx, ty - wy, tz},
                        UV_STRIP, c[0], c[1], c[2], 1f);
            }
        }
        }
        flush(bb, () -> CosmicShaders.FLAT, time, 7, fade, 0f, true);
        mv.popPose();
    }

    // ------------------------------------------------------------------ efeito de tela (GLSL)

    @SubscribeEvent
    public static void gui(RenderGuiEvent.Pre ev) {
        if (SCREEN.isEmpty() || CosmicShaders.SCREEN == null) return;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = ev.getGuiGraphics();
        int w = g.guiWidth();
        int h = g.guiHeight();
        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        for (Inst s : new ArrayList<>(SCREEN)) {
            Net.VfxMsg m = s.m;
            float age = s.age + ev.getPartialTick();
            float life = Mth.clamp(age / Math.max(1, m.ticks()), 0f, 1f);
            float inten = Math.min(1f, age / 8f) * Math.min(1f, (1f - life) * 3f);
            float[] c = rgb(m.rgb());
            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            bb.vertex(mat, 0, h, 0).color(c[0], c[1], c[2], 1f).endVertex();
            bb.vertex(mat, w, h, 0).color(c[0], c[1], c[2], 1f).endVertex();
            bb.vertex(mat, w, 0, 0).color(c[0], c[1], c[2], 1f).endVertex();
            bb.vertex(mat, 0, 0, 0).color(c[0], c[1], c[2], 1f).endVertex();
            RenderSystem.setShader(() -> CosmicShaders.SCREEN);
            ShaderInstance sh = CosmicShaders.SCREEN;
            sh.safeGetUniform("Params").set(age / 20f, (float) m.mode(), inten, 0f);
            sh.safeGetUniform("ScreenSize").set((float) mc.getWindow().getWidth(), (float) mc.getWindow().getHeight());
            BufferUploader.drawWithShader(bb.end());
        }
        RenderSystem.enableDepthTest();
    }
}
