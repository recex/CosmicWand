package com.cosmicwand;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/** Blocos de construcao dos efeitos. Tudo roda no servidor. */
public final class Fx {
    private Fx() {}

    // ---------- util

    public static ParticleOptions dust(int rgb, float size) {
        return new DustParticleOptions(
                new Vector3f(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f), size);
    }

    /** Cor RGB de uma particula dust (branco para as demais). */
    public static int rgbOf(ParticleOptions o) {
        if (o instanceof DustParticleOptions d) {
            Vector3f c = d.getColor();
            return ((int) (c.x() * 255) << 16) | ((int) (c.y() * 255) << 8) | (int) (c.z() * 255);
        }
        return 0xFFFFFF;
    }

    /** Ponto para onde o jogador esta olhando (bloco atingido ou fim do alcance). */
    public static Vec3 aim(Player p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(range));
        return p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p))
                .getLocation();
    }

    /** Direcao horizontal para onde o jogador olha (normalizada). */
    public static Vec3 flat(Player p) {
        Vec3 l = p.getLookAngle();
        Vec3 f = new Vec3(l.x, 0, l.z);
        return f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
    }

    public static Vec3 ground(ServerLevel l, double x, double z, double fallbackY) {
        BlockPos bp = BlockPos.containing(x, fallbackY, z);
        if (!l.hasChunkAt(bp)) return new Vec3(x, fallbackY, z);
        return new Vec3(x, l.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)), z);
    }

    /** Ponto aleatorio (xz) dentro do raio, mesma altura do centro. */
    public static Vec3 rnd(ServerLevel l, Vec3 c, double r) {
        double a = l.random.nextDouble() * Math.PI * 2;
        double d = Math.sqrt(l.random.nextDouble()) * r;
        return c.add(Math.cos(a) * d, 0, Math.sin(a) * d);
    }

    public static Vec3 groundNear(ServerLevel l, Vec3 center, double radius) {
        Vec3 p = rnd(l, center, radius);
        return ground(l, p.x, p.z, center.y);
    }

    // ---------- visual / som

    /** Envia particulas para todos os jogadores num raio grande (ate 160 blocos). */
    public static void fx(ServerLevel l, ParticleOptions o, Vec3 v, int n, double spread, double speed) {
        for (ServerPlayer sp : l.players()) {
            if (sp.distanceToSqr(v) < 160 * 160) {
                l.sendParticles(sp, o, true, v.x, v.y, v.z, Math.max(1, n), spread, spread, spread, speed);
            }
        }
    }

    public static void ring(ServerLevel l, ParticleOptions o, Vec3 c, double r, int n) {
        n = Math.max(1, n);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            fx(l, o, c.add(Math.cos(a) * r, 0, Math.sin(a) * r), 1, 0, 0);
        }
    }

    /** Esfera de particulas (distribuicao de Fibonacci). */
    public static void shell(ServerLevel l, ParticleOptions o, Vec3 c, double r, int n) {
        n = Math.max(1, n);
        double g = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < n; i++) {
            double y = 1 - 2.0 * (i + 0.5) / n;
            double rr = Math.sqrt(Math.max(0, 1 - y * y));
            double a = g * i;
            fx(l, o, c.add(Math.cos(a) * rr * r, y * r, Math.sin(a) * rr * r), 1, 0, 0);
        }
    }

    public static void line(ServerLevel l, ParticleOptions o, Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a);
        int n = Math.max(1, (int) (d.length() * 2));
        for (int i = 0; i <= n; i++) fx(l, o, a.add(d.scale(i / (double) n)), 1, 0, 0);
    }

    public static void snd(ServerLevel l, Vec3 v, SoundEvent s, float vol, float pitch) {
        l.playSound(null, v.x, v.y, v.z, s, SoundSource.PLAYERS, vol, pitch);
    }

    // ---------- dano / fisica

    public static boolean canHurt(Entity e, Player owner) {
        if (!(e instanceof LivingEntity) || !e.isAlive() || e == owner || e.isSpectator()) return false;
        if (e instanceof Player pl && (!Config.PVP.get() || pl.isCreative())) return false;
        if (e instanceof TamableAnimal t && t.isOwnedBy(owner)) return false;
        return true;
    }

    public static List<LivingEntity> near(ServerLevel l, Player owner, Vec3 c, double r) {
        return l.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r),
                e -> canHurt(e, owner) && e.position().distanceTo(c) <= r);
    }

    public static void hurt(ServerLevel l, Player owner, LivingEntity e, float dmg) {
        e.hurt(l.damageSources().indirectMagic(owner, owner), dmg * Tasks.ctx.dmg());
    }

    /** Dano em area com empurrao. */
    public static void blast(ServerLevel l, Player owner, Vec3 c, double r, float dmg, double kb) {
        r *= Tasks.ctx.size();
        for (LivingEntity e : near(l, owner, c, r)) {
            double f = 1.0 - e.position().distanceTo(c) / r * 0.6;
            hurt(l, owner, e, (float) (dmg * f));
            Vec3 d = e.position().subtract(c).normalize().scale(kb * f);
            e.push(d.x, 0.4 * f, d.z);
            e.hurtMarked = true;
        }
    }

    /** Puxa entidades para o centro. */
    public static void pull(ServerLevel l, Player owner, Vec3 c, double r, double s) {
        for (LivingEntity e : near(l, owner, c, r)) {
            Vec3 d = c.subtract(e.position().add(0, e.getBbHeight() / 2, 0));
            double len = d.length();
            if (len < 0.8) continue;
            e.setDeltaMovement(e.getDeltaMovement().scale(0.8).add(d.scale(s / len)));
            e.hurtMarked = true;
            e.fallDistance = 0;
        }
    }

    /** Feixe instantaneo: particulas, dano ao longo da linha e crateras ao longo do caminho. */
    public static void beam(ServerLevel l, Player owner, Vec3 from, Vec3 to, ParticleOptions core,
                            ParticleOptions edge, double width, float dmg, int carveR, int carveEvery) {
        Vec3 dir = to.subtract(from);
        double len = dir.length();
        if (len < 0.01) return;
        Vec3 n = dir.scale(1 / len);
        int vrgb = rgbOf(edge);
        boolean vertical = Math.abs(dir.y) > 0.92 * len;
        Vfx.beam(l, from, to, vrgb, Math.max(0.5, width * (vertical ? 0.9 : 0.75)), vertical ? 16 : 12, vertical ? 6 : 5);
        Vfx.star(l, from, vrgb, vertical ? 2.2 : 1.5, 8);
        Vfx.star(l, to, 0xFFFFFF, 2.8, 10);
        Vfx.shock(l, to.add(0, 0.2, 0), vrgb, 3.5 + width, 10);
        Vfx.dust(l, to, vrgb, 2.5 + width, 18);
        int steps = (int) len;
        for (int i = 0; i <= steps; i++) {
            Vec3 pt = from.add(n.scale(i));
            fx(l, core, pt, 2, 0.05, 0);
            if (i % 2 == 0) fx(l, edge, pt, 2, width * 0.5, 0.01);
            if (carveR > 0 && i % Math.max(1, carveEvery) == 0) Tasks.carve(l, BlockPos.containing(pt), carveR);
        }
        if (dmg > 0) {
            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(width + 1),
                    x -> canHurt(x, owner))) {
                Vec3 ep = e.position().add(0, e.getBbHeight() / 2, 0);
                double t = Mth.clamp(ep.subtract(from).dot(n), 0, len);
                if (from.add(n.scale(t)).distanceTo(ep) <= width + e.getBbWidth() / 2) hurt(l, owner, e, dmg);
            }
        }
    }

    /** Meteoro "virtual": desce em curva de aceleracao e chama onImpact ao chegar. */
    public static void fall(ServerLevel l, Vec3 impact, double height, int ticks, ParticleOptions trail,
                            ParticleOptions head, Runnable onImpact) {
        Vec3 start = impact.add(0, height, 0);
        Vfx.moving(l, start, impact, rgbOf(trail), 1.0, 2.0, ticks, 5);
        Tasks.repeat(0, 1, ticks, i -> {
            double t = (i + 1.0) / ticks;
            Vec3 pos = start.lerp(impact, t * t);
            fx(l, trail, pos, 10, 0.5, 0.02);
            fx(l, head, pos, 2, 0.2, 0);
        }, onImpact);
    }
}
