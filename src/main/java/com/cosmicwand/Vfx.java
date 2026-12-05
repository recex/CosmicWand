package com.cosmicwand;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/** Dispara efeitos visuais 3D (renderizados no cliente com shaders GLSL). */
public final class Vfx {
    private Vfx() {}

    public static final int ORB = 0, BEAM = 1, SHOCK = 2, DISC = 3, STAR = 4, BLADE = 5, SLASH = 6,
            PORTAL = 7, CAGE = 8, RIFT = 9, PLANETS = 10, WINGS = 11, SCREEN = 12, MOVING = 13, DUST = 14, FUNNEL = 15;

    private static final Vec3 Z = Vec3.ZERO;

    private static Net.VfxMsg msg(int kind, int mode, Vec3 a, Vec3 b, int rgb, double p1, double p2, int ticks, int entity) {
        return new Net.VfxMsg(kind, mode, (float) a.x, (float) a.y, (float) a.z, (float) b.x, (float) b.y, (float) b.z,
                rgb, (float) p1, (float) p2, ticks, entity);
    }

    private static void emit(ServerLevel l, int kind, int mode, Vec3 a, Vec3 b, int rgb, double p1, double p2,
                             int ticks, int entity) {
        emitNear(l, a, msg(kind, mode, a, b, rgb, p1, p2, ticks, entity));
    }

    /** Envia para quem estiver ate 192 blocos do ponto "near". */
    private static void emitNear(ServerLevel l, Vec3 near, Net.VfxMsg m) {
        Net.CH.send(PacketDistributor.NEAR.with(
                () -> new PacketDistributor.TargetPoint(near.x, near.y, near.z, 192, l.dimension())), m);
    }

    /** Esfera procedural. mode: 0 estrela, 1 nebulosa, 2 buraco negro, 3 omniverso, 4 luz, 5 rocha. r1 <= 0 mantem r0. */
    public static void orb(ServerLevel l, Vec3 p, int rgb, double r0, double r1, int ticks, int mode) {
        emit(l, ORB, mode, p, Z, rgb, r0, r1, ticks, -1);
    }

    /** Esfera presa a uma entidade (yOff = altura relativa). */
    public static void orbOn(ServerLevel l, Entity e, double yOff, int rgb, double r0, double r1, int ticks, int mode) {
        emitNear(l, e.position(), msg(ORB, mode, new Vec3(0, yOff, 0), Z, rgb, r0, r1, ticks, e.getId()));
    }

    /** Esfera que viaja de a ate b. curve: 1 linear, 2 acelera (meteoro). mode 5 desenha rastro de fogo. */
    public static void moving(ServerLevel l, Vec3 a, Vec3 b, int rgb, double r, double curve, int ticks, int mode) {
        emit(l, MOVING, mode, a, b, rgb, r, curve, ticks, -1);
    }

    /** Feixe em fita voltada para a camera. mode: 0 normal, 1 eletrico, 2 escuro. */
    public static void beam(ServerLevel l, Vec3 a, Vec3 b, int rgb, double width, int ticks, int mode) {
        emit(l, BEAM, mode, a, b, rgb, width, 0, ticks, -1);
    }

    /** Onda de choque horizontal. */
    public static void shock(ServerLevel l, Vec3 p, int rgb, double maxR, int ticks) {
        emit(l, SHOCK, 0, p, Z, rgb, maxR, 0, ticks, -1);
    }

    /** Disco horizontal. mode: 1 galaxia espiral, 2 disco de acrecao. */
    public static void disc(ServerLevel l, Vec3 p, int rgb, double r, int ticks, int mode) {
        emit(l, DISC, mode, p, Z, rgb, r, 0, ticks, -1);
    }

    public static void star(ServerLevel l, Vec3 p, int rgb, double size, int ticks) {
        emit(l, STAR, 0, p, Z, rgb, size, 0, ticks, -1);
    }

    public static void blade(ServerLevel l, Vec3 p, int rgb, double len, double yawRad, int ticks) {
        emit(l, BLADE, 0, p, Z, rgb, len, yawRad, ticks, -1);
    }

    public static void slash(ServerLevel l, Vec3 a, Vec3 b, int rgb, double width, double yawRad, int ticks) {
        emit(l, SLASH, 0, a, b, rgb, width, yawRad, ticks, -1);
    }

    public static void portal(ServerLevel l, Vec3 p, int rgb, double r, double yawRad, int ticks) {
        emit(l, PORTAL, 0, p, Z, rgb, r, yawRad, ticks, -1);
    }

    public static void cage(ServerLevel l, Vec3 p, int rgb, double r, double h, int ticks) {
        emit(l, CAGE, 0, p, Z, rgb, r, h, ticks, -1);
    }

    public static void rift(ServerLevel l, Vec3 p, int rgb, double height, double halfW, int ticks) {
        emit(l, RIFT, 0, p, Z, rgb, height, halfW, ticks, -1);
    }

    public static void planets(ServerLevel l, Vec3 p, int rgb, double orbitR, int ticks) {
        emit(l, PLANETS, 0, p, Z, rgb, orbitR, 0, ticks, -1);
    }

    public static void wings(ServerLevel l, Entity e, int rgb, int ticks) {
        emitNear(l, e.position(), msg(WINGS, 0, Z, Z, rgb, 0, 0, ticks, e.getId()));
    }

    /** Disco/galaxia inclinada (tiltDeg em graus; 0 = padrao). */
    public static void disc(ServerLevel l, Vec3 p, int rgb, double r, int ticks, int mode, double tiltDeg) {
        emit(l, DISC, mode, p, Z, rgb, r, tiltDeg, ticks, -1);
    }

    /** Galaxia/disco preso a uma entidade (gira ao redor dela). */
    public static void discOn(ServerLevel l, Entity e, double yOff, int rgb, double r, int ticks, double tiltDeg) {
        emitNear(l, e.position(), msg(DISC, 1, new Vec3(0, yOff, 0), Z, rgb, r, tiltDeg, ticks, e.getId()));
    }

    /** Nuvem de estrelas parada (so pisca), usada dentro de nebulosas. */
    public static void dustHold(ServerLevel l, Vec3 p, int rgb, double radius, int ticks) {
        emit(l, DUST, 0, p, Z, rgb, radius, 0.65, ticks, -1);
    }

    /** Nuvem de poeira estelar brilhante que se expande (explosoes). */
    public static void dust(ServerLevel l, Vec3 p, int rgb, double radius, int ticks) {
        emit(l, DUST, 0, p, Z, rgb, radius, 0, ticks, -1);
    }

    /** Grade do espaco-tempo afunilando (poco gravitacional). */
    public static void funnel(ServerLevel l, Vec3 p, int rgb, double radius, int ticks) {
        emit(l, FUNNEL, 0, p, Z, rgb, radius, 0, ticks, -1);
    }

    /** Efeito de tela cheia (GLSL) para jogadores perto do centro. mode: 0 luz, 1 escuridao, 2 arco-iris. */
    public static void screen(ServerLevel l, Vec3 center, double radius, int mode, int rgb, int ticks) {
        Net.VfxMsg m = msg(SCREEN, mode, Z, Z, rgb, 0, 0, ticks, -1);
        for (ServerPlayer sp : l.players()) {
            if (sp.position().distanceTo(center) <= radius) {
                Net.CH.send(PacketDistributor.PLAYER.with(() -> sp), m);
            }
        }
    }
}
