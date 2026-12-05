package com.cosmicwand.client;

import com.cosmicwand.CosmicWand;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

/** Programas GLSL do mod (assets/cosmicwand/shaders/core). */
@Mod.EventBusSubscriber(modid = CosmicWand.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CosmicShaders {
    private CosmicShaders() {}

    /** Esferas procedurais (estrela, nebulosa, buraco negro, omniverso, luz, rocha, halo). */
    public static ShaderInstance SPHERE;
    /** Fitas de feixe/laser/raio. */
    public static ShaderInstance BEAM;
    /** Formas planas: choque, galaxia, acrecao, portal, corte, fenda, grade, pena, estrela, lamina. */
    public static ShaderInstance FLAT;
    /** Efeito de tela cheia. */
    public static ShaderInstance SCREEN;
    /** Estrelas como pontos brilhantes (galaxia, poeira estelar). */
    public static ShaderInstance POINTS;
    /** Desfoque gaussiano / copia usado pelo bloom. */
    public static ShaderInstance BLUR;

    public static boolean ready() {
        return SPHERE != null && BEAM != null && FLAT != null && POINTS != null;
    }

    @SubscribeEvent
    public static void register(RegisterShadersEvent e) throws IOException {
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                new ResourceLocation(CosmicWand.MODID, "cosmic_sphere"), DefaultVertexFormat.POSITION_COLOR_NORMAL),
                s -> SPHERE = s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                new ResourceLocation(CosmicWand.MODID, "cosmic_beam"), DefaultVertexFormat.POSITION_COLOR_NORMAL),
                s -> BEAM = s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                new ResourceLocation(CosmicWand.MODID, "cosmic_flat"), DefaultVertexFormat.POSITION_COLOR_NORMAL),
                s -> FLAT = s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                new ResourceLocation(CosmicWand.MODID, "cosmic_screen"), DefaultVertexFormat.POSITION_COLOR),
                s -> SCREEN = s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                new ResourceLocation(CosmicWand.MODID, "cosmic_blur"), DefaultVertexFormat.POSITION_TEX),
                s -> BLUR = s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                new ResourceLocation(CosmicWand.MODID, "cosmic_points"), DefaultVertexFormat.POSITION_COLOR_NORMAL),
                s -> POINTS = s);
    }
}
