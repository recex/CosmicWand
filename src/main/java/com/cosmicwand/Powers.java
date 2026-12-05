package com.cosmicwand;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

public final class Powers {
    private Powers() {}

    private static final int AIM = 96;

    public enum Tier {
        MITICO("Mítico", ChatFormatting.LIGHT_PURPLE),
        DIVINO("Divino", ChatFormatting.AQUA),
        LENDARIO("Lendário", ChatFormatting.GOLD),
        SUPREMO("Supremo Secreto", ChatFormatting.RED);

        public final String label;
        public final ChatFormatting color;

        Tier(String label, ChatFormatting color) {
            this.label = label;
            this.color = color;
        }
    }

    public record Ctx(ServerPlayer p, ServerLevel l, int color) {
        public Vec3 aim(double range) { return Fx.aim(p, range); }
        public Vec3 eye() { return p.getEyePosition(); }
        public Vec3 look() { return p.getLookAngle(); }
        public Vec3 flat() { return Fx.flat(p); }
    }

    public record Skill(String name, int cooldown, Consumer<Ctx> run) {}

    public record Power(String name, Tier tier, int color, Skill q, Skill e, Skill r, Skill f) {
        public Skill skill(int slot) {
            return switch (slot) {
                case 0 -> q;
                case 1 -> e;
                case 2 -> r;
                default -> f;
            };
        }
    }

    public static final List<Power> ALL = List.of(
            galaxy(), nebula(), blackHole(), supernova(), constellation(),
            dimension(), darkMatter(), cosmicLight(), omniverse());

    // ------------------------------------------------------------ disparo + cooldown

    private static final Map<UUID, long[]> CD = new HashMap<>();

    public static void cast(ServerPlayer p, int powerIdx, int slot, Tasks.Settings cfg) {
        if (powerIdx < 0 || powerIdx >= ALL.size() || slot < 0 || slot > 3) return;
        Power pw = ALL.get(powerIdx);
        Skill s = pw.skill(slot);
        ServerLevel l = p.serverLevel();
        long[] arr = CD.computeIfAbsent(p.getUUID(), k -> new long[ALL.size() * 4]);
        int id = powerIdx * 4 + slot;
        long now = l.getGameTime();
        if (now < arr[id]) {
            long secs = (arr[id] - now + 19) / 20;
            p.displayClientMessage(Component.literal("Recarregando: " + secs + "s").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        int cd = Math.max(1, Math.round(s.cooldown() / cfg.speed()));
        arr[id] = now + cd;
        Net.CH.send(PacketDistributor.PLAYER.with(() -> p), new Net.CdMsg(powerIdx, slot, cd));
        p.displayClientMessage(Component.literal(pw.name() + " • " + s.name()).withStyle(pw.tier().color), true);
        try {
            Tasks.ctx = cfg;
            try {
                s.run().accept(new Ctx(p, l, pw.color()));
            } finally {
                Tasks.ctx = Tasks.Settings.DEFAULT;
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    // ------------------------------------------------------------ helpers de skill

    private static ParticleOptions rainbow(float h, float size) {
        return Fx.dust(Mth.hsvToRgb(h - (float) Math.floor(h), 1f, 1f), size);
    }

    /** Explosao grande: particulas, som, dano e cratera. */
    private static void boom(Ctx c, Vec3 t, double r0, float dmg, int carve) {
        double r = r0 * Tasks.ctx.size();
        ServerLevel l = c.l();
        Fx.fx(l, ParticleTypes.EXPLOSION_EMITTER, t, (int) Mth.clamp(r / 4, 1, 6), r * 0.3, 0);
        Fx.fx(l, ParticleTypes.FLASH, t.add(0, 1, 0), 1, 0, 0);
        Fx.shell(l, ParticleTypes.END_ROD, t, r, (int) (r * 6));
        Fx.ring(l, ParticleTypes.CLOUD, t.add(0, 0.5, 0), r, (int) (r * 4));
        Fx.snd(l, t, SoundEvents.GENERIC_EXPLODE, (float) Math.min(8, 2 + r / 4), 0.7f);
        Vfx.orb(l, t.add(0, 0.5, 0), c.color(), r * 0.12, r * 0.95, 14, 4);
        Vfx.shock(l, t.add(0, 0.25, 0), c.color(), r * 1.3, 18);
        Vfx.shock(l, t.add(0, 0.3, 0), 0xFFFFFF, r * 0.8, 12);
        Vfx.dust(l, t.add(0, 0.8, 0), c.color(), r * 1.1, 34);
        Fx.blast(l, c.p(), t, r0, dmg, 1.5);
        Tasks.carve(l, BlockPos.containing(t), carve);
    }

    /** Vortice que puxa entidades e causa dano periodico. */
    private static void vortex(Ctx c, Vec3 t, int ticks, double r, double pull, float dmg,
                               ParticleOptions pa, ParticleOptions pb, Runnable done) {
        ServerLevel l = c.l();
        Vfx.orb(l, t, 0xFF9A4A, 1.0, 1.0 + r * 0.1, ticks, 2);
        Tasks.repeat(0, 1, ticks, i -> {
            Fx.pull(l, c.p(), t, r, pull);
            double ang = i * 0.45;
            for (int k = 0; k < 4; k++) {
                double rr = r * (0.2 + 0.8 * ((i * 7 + k * 13) % 20) / 20.0);
                double aa = ang + k * Math.PI / 2 + rr * 0.3;
                Fx.fx(l, k % 2 == 0 ? pa : pb, t.add(Math.cos(aa) * rr, (rr / r) * 1.5, Math.sin(aa) * rr), 2, 0.1, 0);
            }
            if (i % 10 == 0 && dmg > 0) {
                for (LivingEntity x : Fx.near(l, c.p(), t, r)) Fx.hurt(l, c.p(), x, dmg);
            }
        }, done);
    }

    /** Chuva de meteoros. */
    private static void rain(Ctx c, Vec3 t, int count, int span, double radius, double height,
                             ParticleOptions trail, ParticleOptions head, int carve, double br, float dmg,
                             boolean crystal) {
        ServerLevel l = c.l();
        for (int n = 0; n < count; n++) {
            Tasks.later(span * n / count, () -> {
                Vec3 g = Fx.groundNear(l, t, radius);
                Fx.fall(l, g, height, 18, trail, head, () -> {
                    Fx.fx(l, ParticleTypes.EXPLOSION, g, 3, 1.0, 0);
                    Fx.fx(l, ParticleTypes.FLASH, g.add(0, 1, 0), 1, 0, 0);
                    Fx.snd(l, g, SoundEvents.GENERIC_EXPLODE, 3f, 1.2f);
                    Vfx.dust(l, g.add(0, 0.5, 0), 0xFFB070, 5, 28);
                    Vfx.star(l, g.add(0, 1.2, 0), 0xFFFFFF, 3.5, 10);
                    Vfx.shock(l, g.add(0, 0.2, 0), 0xFFB070, br * 1.4, 14);
                    Fx.blast(l, c.p(), g, br, dmg, 1.2);
                    BlockPos gp = BlockPos.containing(g);
                    if (crystal) {
                        BlockPos floor = gp.below(carve);
                        Tasks.carve(l, gp, carve, () -> {
                            if (l.getBlockState(floor).isAir()) {
                                l.setBlock(floor, Blocks.AMETHYST_BLOCK.defaultBlockState(), 3);
                            }
                        });
                    } else {
                        Tasks.carve(l, gp, carve);
                    }
                });
            });
        }
    }

    /** Raio vertical vindo do ceu. */
    private static void skyBeam(Ctx c, Vec3 g, double h, ParticleOptions core, ParticleOptions edge,
                                double w, float dmg, int carve, double blastR) {
        ServerLevel l = c.l();
        Fx.beam(l, c.p(), g.add(0, h, 0), g, core, edge, w, dmg, 0, 1);
        Fx.fx(l, ParticleTypes.FLASH, g.add(0, 1, 0), 1, 0, 0);
        Fx.snd(l, g, SoundEvents.LIGHTNING_BOLT_IMPACT, 3f, 1.4f);
        if (blastR > 0) Fx.blast(l, c.p(), g, blastR, dmg, 1.2);
        Tasks.carve(l, BlockPos.containing(g), carve);
    }

    // ------------------------------------------------------------ 1. GALAXY

    private static Power galaxy() {
        int col = 0x9A6BFF;
        ParticleOptions a = Fx.dust(col, 1.6f);
        ParticleOptions b = Fx.dust(0x4DA8FF, 1.3f);

        Skill s1 = new Skill("Galáxia Explosiva", 100, c -> {
            Vec3 vt = c.aim(AIM); Vfx.disc(c.l(), vt.add(0, 0.8, 0), col, 11, 30, 1);
            Vec3 t = c.aim(AIM);
            Fx.snd(c.l(), t, SoundEvents.BEACON_ACTIVATE, 4f, 0.5f);
            Tasks.repeat(0, 1, 30, i -> {
                double r = 10 - i * 0.3;
                for (int arm = 0; arm < 3; arm++) {
                    double ang = i * 0.5 + arm * 2.094;
                    Fx.fx(c.l(), a, t.add(Math.cos(ang) * r, 0.3 + i * 0.1, Math.sin(ang) * r), 4, 0.1, 0);
                    Fx.fx(c.l(), b, t.add(Math.cos(ang + 0.3) * r * 0.7, 0.3 + i * 0.1, Math.sin(ang + 0.3) * r * 0.7), 2, 0.1, 0);
                }
            }, () -> boom(c, t, 12, 30f, 6));
        });

        Skill s2 = new Skill("Órbita Gravitacional", 160, c -> {
            Vec3 vt = c.aim(AIM).add(0, 2, 0); Vfx.planets(c.l(), vt, col, 4, 80); Vfx.orb(c.l(), vt, col, 0.9, 0, 80, 0);
            Vec3 t = c.aim(AIM).add(0, 2, 0);
            Tasks.repeat(0, 1, 80, i -> {
                for (int k = 0; k < 5; k++) {
                    double ang = i * 0.25 + k * 1.2566;
                    double r = 4 + k * 1.4;
                    Fx.fx(c.l(), k % 2 == 0 ? a : b, t.add(Math.cos(ang) * r, Math.sin(ang * 0.5) * 1.5, Math.sin(ang) * r), 3, 0.15, 0);
                }
                Fx.fx(c.l(), ParticleTypes.END_ROD, t, 2, 0.3, 0.02);
                Fx.pull(c.l(), c.p(), t, 12, 0.12);
                if (i % 10 == 0) {
                    for (LivingEntity x : Fx.near(c.l(), c.p(), t, 10)) Fx.hurt(c.l(), c.p(), x, 4f);
                }
            }, null);
        });

        Skill s3 = new Skill("Buraco Galáctico", 300, c -> {
            Vec3 t = c.aim(AIM).add(0, 3, 0);
            Fx.snd(c.l(), t, SoundEvents.ENDER_DRAGON_GROWL, 5f, 0.5f);
            vortex(c, t, 80, 20, 0.15, 3f, a, ParticleTypes.PORTAL, () -> boom(c, t, 16, 40f, 8));
        });

        Skill s4 = new Skill("Universo Infinito", 900, c -> {
            Vec3 vt = c.aim(AIM); int[] gcol = {0xC77DFF, 0xFF6FA8, 0x6FA8FF, 0xFFB86F, 0x9F7BFF}; for (int vg = 0; vg < 5; vg++) { double va = vg * 1.2566 + 0.4; Vfx.disc(c.l(), vt.add(Math.cos(va) * 24, 14 + vg * 3, Math.sin(va) * 24), gcol[vg], 9 + vg * 2, 100, 1, 25 + vg * 14); } Vfx.orb(c.l(), vt.add(0, 8, 0), col, 0.6, 3.5, 100, 3);
            Vec3 t = c.aim(AIM);
            Fx.snd(c.l(), t, SoundEvents.END_PORTAL_SPAWN, 8f, 0.6f);
            Tasks.repeat(0, 1, 100, i -> {
                double r = 4 + i * 0.2;
                for (int k = 0; k < 6; k++) {
                    double ang = i * 0.3 + k * 1.047;
                    Fx.fx(c.l(), k % 2 == 0 ? a : b, t.add(Math.cos(ang) * r, 6 + Math.sin(i * 0.1 + k) * 3, Math.sin(ang) * r), 6, 0.2, 0.01);
                }
                if (i % 4 == 0) boom(c, Fx.groundNear(c.l(), t, 20), 5, 15f, 3);
            }, () -> boom(c, t, 24, 70f, 12));
        });

        return new Power("Galaxy", Tier.MITICO, col, s1, s2, s3, s4);
    }

    // ------------------------------------------------------------ 2. NEBULA

    private static Power nebula() {
        int col = 0xFF66CC;
        ParticleOptions a = Fx.dust(col, 1.8f);
        ParticleOptions b = Fx.dust(0x55E0FF, 1.5f);
        ParticleOptions g = Fx.dust(0xFFE066, 1.4f);

        Skill s1 = new Skill("Névoa Estelar", 80, c -> {
            Vec3 vt = c.aim(AIM); Vfx.orb(c.l(), vt.add(0, 1.5, 0), col, 7.5, 0, 100, 1);
            Vec3 t = c.aim(AIM);
            Tasks.repeat(0, 2, 50, i -> {
                for (int k = 0; k < 40; k++) {
                    Vec3 pt = Fx.rnd(c.l(), t, 8).add(0, c.l().random.nextDouble() * 3, 0);
                    Fx.fx(c.l(), k % 3 == 0 ? a : (k % 3 == 1 ? b : g), pt, 1, 0.3, 0.01);
                }
                for (LivingEntity x : Fx.near(c.l(), c.p(), t, 8)) {
                    x.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2));
                    x.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0));
                    Fx.hurt(c.l(), c.p(), x, 2f);
                }
            }, null);
        });

        Skill s2 = new Skill("Explosão Nebular", 100, c -> {
            Vec3 vt = c.aim(AIM); Vfx.orb(c.l(), vt, col, 1, 12, 16, 1); Vfx.orb(c.l(), vt, 0x55E0FF, 1, 9, 12, 1);
            Vec3 t = c.aim(AIM);
            Tasks.later(0, () -> { boom(c, t, 6, 15f, 3); Fx.shell(c.l(), a, t, 6, 120); });
            Tasks.later(6, () -> { boom(c, t, 10, 25f, 5); Fx.shell(c.l(), b, t, 10, 160); });
            Tasks.later(12, () -> { boom(c, t, 14, 35f, 6); Fx.shell(c.l(), g, t, 14, 200); });
        });

        Skill s3 = new Skill("Chuva Cósmica", 260, c ->
                rain(c, c.aim(AIM), 30, 60, 14, 45, b, ParticleTypes.END_ROD, 2, 4, 12f, true));

        Skill s4 = new Skill("Nascimento de uma Estrela", 900, c -> {
            Vec3 vt = c.aim(AIM).add(0, 14, 0); Vfx.orb(c.l(), vt, 0xFFE066, 0.8, 8, 80, 0); Vfx.star(c.l(), vt, 0xFFFFFF, 14, 80);
            Vec3 t = c.aim(AIM);
            Vec3 st = t.add(0, 14, 0);
            Fx.snd(c.l(), t, SoundEvents.BEACON_ACTIVATE, 8f, 0.5f);
            Tasks.repeat(0, 1, 80, i -> {
                double r = 1 + i * 0.1;
                Fx.shell(c.l(), g, st, r, 40);
                Fx.shell(c.l(), ParticleTypes.END_ROD, st, r * 0.6, 20);
                Fx.pull(c.l(), c.p(), st, 20, 0.05);
            }, () -> {
                boom(c, st, 28, 80f, 0);
                boom(c, t, 18, 40f, 12);
            });
        });

        return new Power("Nebula", Tier.MITICO, col, s1, s2, s3, s4);
    }

    // ------------------------------------------------------------ 3. BLACK HOLE

    private static Power blackHole() {
        int col = 0x2A0A4A;
        ParticleOptions a = Fx.dust(0x1A0030, 2.2f);
        ParticleOptions b = Fx.dust(0xB04CFF, 1.2f);

        Skill s1 = new Skill("Absorção", 60, c -> {
            Vec3 t = c.aim(40).add(0, 1, 0);
            Fx.snd(c.l(), t, SoundEvents.ENDERMAN_TELEPORT, 3f, 0.4f);
            vortex(c, t, 40, 12, 0.25, 0f, a, ParticleTypes.PORTAL, null);
            Tasks.repeat(10, 10, 4, i -> {
                int n = Fx.near(c.l(), c.p(), t, 12).size();
                if (n > 0) c.p().heal(Math.min(8f, n * 2f));
            }, null);
        });

        Skill s2 = new Skill("Gravidade Extrema", 120, c -> {
            Vec3 vt = c.aim(AIM); Vfx.funnel(c.l(), vt.add(0, 7, 0), 0x4DA8FF, 11, 40); Vfx.orb(c.l(), vt.add(0, 1.2, 0), 0xFF9A4A, 1.1, 0, 40, 2);
            Vec3 t = c.aim(AIM);
            Tasks.repeat(0, 1, 40, i -> {
                for (LivingEntity x : Fx.near(c.l(), c.p(), t, 10)) {
                    x.setDeltaMovement(x.getDeltaMovement().add(0, -0.8, 0));
                    x.hurtMarked = true;
                    x.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 4));
                    if (i % 5 == 0) Fx.hurt(c.l(), c.p(), x, 3f);
                }
                Fx.ring(c.l(), a, t.add(0, Math.max(0.2, 6 - i * 0.15), 0), 10, 30);
                Fx.ring(c.l(), b, t.add(0, 0.3, 0), 10 - i * 0.2, 20);
            }, () -> boom(c, t, 6, 10f, 3));
        });

        Skill s3 = new Skill("Horizonte de Eventos", 280, c -> {
            Vec3 vt = c.aim(AIM).add(0, 3, 0); Vfx.orb(c.l(), vt, 0xFF8A3A, 3.0, 0, 80, 2);
            Vec3 t = c.aim(AIM).add(0, 3, 0);
            Fx.snd(c.l(), t, SoundEvents.ENDER_DRAGON_GROWL, 5f, 0.4f);
            Tasks.repeat(0, 1, 80, i -> {
                Fx.ring(c.l(), b, t, 14, 60);
                Fx.ring(c.l(), a, t, Math.max(1, 14 - i * 0.12), 40);
                Fx.pull(c.l(), c.p(), t, 14, 0.2);
                if (i % 10 == 0) {
                    for (LivingEntity x : Fx.near(c.l(), c.p(), t, 14)) Fx.hurt(c.l(), c.p(), x, 4f);
                }
            }, () -> boom(c, t, 14, 50f, 7));
        });

        Skill s4 = new Skill("Singularidade Absoluta", 900, c -> {
            Vec3 vt = c.aim(AIM).add(0, 4, 0); Vfx.orb(c.l(), vt, 0xFFB070, 1, 6, 140, 2); Vfx.funnel(c.l(), vt.add(0, 18, 0), 0x4DA8FF, 34, 140);
            Vec3 t = c.aim(AIM).add(0, 4, 0);
            Fx.snd(c.l(), t, SoundEvents.WITHER_SPAWN, 10f, 0.4f);
            Tasks.repeat(0, 1, 140, i -> {
                Fx.pull(c.l(), c.p(), t, 40, 0.25);
                Fx.shell(c.l(), a, t, 2 + i * 0.05, 30);
                Fx.shell(c.l(), b, t, 1 + i * 0.03, 10);
                if (i % 14 == 0) Tasks.carve(c.l(), BlockPos.containing(t), 2 + i / 14);
                if (i % 10 == 0) {
                    for (LivingEntity x : Fx.near(c.l(), c.p(), t, 40)) Fx.hurt(c.l(), c.p(), x, 6f);
                }
            }, () -> boom(c, t, 30, 100f, 14));
        });

        return new Power("Black Hole", Tier.DIVINO, col, s1, s2, s3, s4);
    }

    // ------------------------------------------------------------ 4. SUPERNOVA

    private static Power supernova() {
        int col = 0xFFAA33;
        ParticleOptions a = Fx.dust(0xFF7A1A, 1.8f);
        ParticleOptions b = Fx.dust(0xFFE9A0, 1.4f);

        Skill s1 = new Skill("Raio Estelar", 40, c -> {
            Vec3 from = c.eye().add(c.look().scale(1.5)).add(0, -0.3, 0);
            Vec3 to = c.aim(128);
            Fx.snd(c.l(), from, SoundEvents.WARDEN_SONIC_BOOM, 3f, 1.3f);
            Fx.beam(c.l(), c.p(), from, to, ParticleTypes.END_ROD, a, 1.2, 20f, 2, 3);
        });

        Skill s2 = new Skill("Núcleo Explosivo", 100, c -> {
            Vec3 vt = c.aim(AIM).add(0, 2, 0); Vfx.orb(c.l(), vt, col, 3.2, 0.3, 20, 0);
            Vec3 t = c.aim(AIM);
            Tasks.repeat(0, 1, 20, i -> {
                Fx.shell(c.l(), a, t.add(0, 2, 0), Math.max(0.3, 3 - i * 0.12), 30);
                Fx.fx(c.l(), ParticleTypes.END_ROD, t.add(0, 2, 0), 4, 0.3, 0.05);
            }, () -> {
                boom(c, t, 9, 30f, 5);
                for (LivingEntity x : Fx.near(c.l(), c.p(), t, 9)) x.setSecondsOnFire(8);
            });
        });

        Skill s3 = new Skill("Supernova Burst", 260, c -> {
            Vec3 vt = c.aim(AIM); Vfx.orb(c.l(), vt.add(0, 1, 0), 0xFFB05A, 1, 30, 30, 8); for (int vw = 1; vw <= 5; vw++) { final int vq = vw; Tasks.later(vw * 6, () -> Vfx.shock(c.l(), vt.add(0, 0.3, 0), vq % 2 == 0 ? 0xFFE9A0 : col, 6 * vq, 14)); }
            Vec3 t = c.aim(AIM);
            for (int w = 1; w <= 5; w++) {
                final int wave = w;
                Tasks.later(w * 6, () -> {
                    double rad = 6 * wave;
                    Fx.ring(c.l(), ParticleTypes.FLAME, t.add(0, 1, 0), rad, (int) (rad * 10));
                    Fx.shell(c.l(), b, t, rad, (int) (rad * 8));
                    Fx.snd(c.l(), t, SoundEvents.GENERIC_EXPLODE, 6f, 0.8f);
                    Fx.blast(c.l(), c.p(), t, rad, 20f, 2);
                    Tasks.carve(c.l(), BlockPos.containing(t), 2 + 2 * wave);
                });
            }
        });

        Skill s4 = new Skill("Morte de uma Estrela", 900, c -> {
            Vec3 t = c.aim(AIM).add(0, 3, 0);
            Fx.snd(c.l(), t, SoundEvents.BEACON_ACTIVATE, 8f, 0.4f);
            vortex(c, t, 50, 30, 0.3, 0f, a, b, () -> {
                boom(c, t, 36, 120f, 16);
                Tasks.later(10, () -> boom(c, t, 24, 60f, 10));
            });
        });

        return new Power("Supernova", Tier.DIVINO, col, s1, s2, s3, s4);
    }

    // ------------------------------------------------------------ 5. CONSTELLATION

    private static final double[][] ORION = {{-4, -10}, {4, -10}, {-4, 0}, {0, 0}, {4, 0}, {-7, 12}, {7, 12}};
    private static final int[][] ORION_LINES = {{0, 2}, {1, 4}, {2, 3}, {3, 4}, {2, 5}, {4, 6}};

    private static Power constellation() {
        int col = 0x9FD8FF;
        ParticleOptions a = Fx.dust(0xCFEFFF, 1.5f);
        ParticleOptions b = Fx.dust(0xFFFFFF, 1.2f);

        Skill s1 = new Skill("Flecha Estelar", 30, c -> {
            Vec3 from = c.eye().add(c.look());
            Vec3 to = c.aim(AIM + 40);
            Fx.snd(c.l(), from, SoundEvents.FIREWORK_ROCKET_BLAST, 3f, 1.5f);
            Fx.beam(c.l(), c.p(), from, to, ParticleTypes.END_ROD, b, 0.8, 14f, 1, 4);
        });

        Skill s2 = new Skill("Correntes Celestiais", 120, c -> {
            Vec3 t = c.aim(AIM);
            List<LivingEntity> found = new ArrayList<>(Fx.near(c.l(), c.p(), t, 20));
            found.sort(Comparator.comparingDouble(x -> x.distanceToSqr(t)));
            final List<LivingEntity> chain = new ArrayList<>(found.subList(0, Math.min(6, found.size())));
            Tasks.repeat(0, 5, 12, i -> {
                Vec3 prev = c.p().position().add(0, 1, 0);
                for (LivingEntity x : chain) {
                    if (!x.isAlive()) continue;
                    Vec3 pt = x.position().add(0, x.getBbHeight() / 2, 0);
                    Fx.line(c.l(), a, prev, pt);
                    Vfx.beam(c.l(), prev, pt, col, 0.5, 6, 4);
                    Vfx.star(c.l(), pt, 0xFFFFFF, 1.1, 6);
                    prev = pt;
                    x.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 6));
                    Fx.hurt(c.l(), c.p(), x, 3f);
                }
            }, null);
        });

        Skill s3 = new Skill("Constelação Viva", 260, c -> {
            Vec3 t = c.aim(AIM);
            Vec3[] st = new Vec3[7];
            for (int k = 0; k < 7; k++) st[k] = t.add(ORION[k][0] * 1.6, 30, ORION[k][1] * 1.6);
            Fx.snd(c.l(), t, SoundEvents.AMETHYST_BLOCK_CHIME, 6f, 0.5f);
            for (Vec3 vsp : st) Vfx.star(c.l(), vsp, 0xFFFFFF, 3.2, 30);
            for (int[] vln : ORION_LINES) Vfx.beam(c.l(), st[vln[0]], st[vln[1]], col, 0.25, 30, 0);
            Tasks.repeat(0, 2, 15, i -> {
                for (Vec3 sp : st) Fx.fx(c.l(), ParticleTypes.END_ROD, sp, 4, 0.4, 0.02);
                for (int[] ln : ORION_LINES) Fx.line(c.l(), a, st[ln[0]], st[ln[1]]);
            }, () -> {
                for (int k = 0; k < 7; k++) {
                    final int idx = k;
                    Tasks.later(k * 8, () -> {
                        Vec3 g = Fx.ground(c.l(), st[idx].x, st[idx].z, t.y);
                        skyBeam(c, g, st[idx].y - g.y + 5, ParticleTypes.END_ROD, b, 1.4, 25f, 3, 6);
                    });
                }
            });
        });

        Skill s4 = new Skill("Céu dos Mil Deuses", 900, c -> {
            Vec3 vt = c.aim(AIM); Vfx.orb(c.l(), vt.add(0, 45, 0), col, 5, 0, 120, 4);
            Vec3 t = c.aim(AIM);
            Fx.snd(c.l(), t, SoundEvents.END_PORTAL_SPAWN, 8f, 1.2f);
            Tasks.repeat(0, 2, 60, i -> {
                Vec3 g = Fx.groundNear(c.l(), t, 30);
                skyBeam(c, g, 60, ParticleTypes.END_ROD, a, 1.0, 22f, 2, 5);
                Fx.fx(c.l(), b, Fx.rnd(c.l(), t, 30).add(0, 40, 0), 20, 3, 0.02);
            }, () -> boom(c, t, 10, 40f, 5));
        });

        return new Power("Constellation", Tier.MITICO, col, s1, s2, s3, s4);
    }

    // ------------------------------------------------------------ 6. DIMENSION

    private static Power dimension() {
        int col = 0x7A3CFF;
        ParticleOptions a = Fx.dust(col, 1.6f);
        ParticleOptions b = Fx.dust(0x2BE0C8, 1.2f);

        Skill s1 = new Skill("Corte Dimensional", 60, c -> {
            Vec3 vf = c.flat(); Vec3 vo = c.p().position().add(0, 1.2, 0); Vfx.slash(c.l(), vo.add(vf.scale(4)), vo.add(vf.scale(48)), col, 16, Math.toRadians(c.p().getYRot()), 12);
            Vec3 flat = c.flat();
            Vec3 right = new Vec3(-flat.z, 0, flat.x);
            Vec3 origin = c.p().position();
            Fx.snd(c.l(), origin, SoundEvents.WARDEN_SONIC_BOOM, 3f, 1.8f);
            Tasks.repeat(0, 1, 12, i -> {
                Vec3 ctr = origin.add(flat.scale(4 + i * 4)).add(0, 1.2, 0);
                Fx.beam(c.l(), c.p(), ctr.add(right.scale(-8)), ctr.add(right.scale(8)),
                        ParticleTypes.REVERSE_PORTAL, b, 1.5, 18f, 0, 1);
                Fx.fx(c.l(), a, ctr, 10, 4, 0.01);
                for (int sd = -1; sd <= 1; sd++) {
                    Tasks.carve(c.l(), BlockPos.containing(ctr.add(right.scale(sd * 6))), 2);
                }
            }, null);
        });

        Skill s2 = new Skill("Portal Cósmico", 100, c -> {
            Vec3 vp0 = c.p().position().add(0, 1, 0); Vec3 vp1 = c.aim(80).subtract(c.look()).add(0, 1.0, 0); double vyaw = Math.toRadians(c.p().getYRot()); Vfx.portal(c.l(), vp0, col, 1.6, vyaw, 24); Vfx.portal(c.l(), vp1, col, 1.6, vyaw, 24);
            Vec3 from = c.p().position();
            Vec3 to = c.aim(80).subtract(c.look()).add(0, 0.2, 0);
            Fx.fx(c.l(), ParticleTypes.REVERSE_PORTAL, from.add(0, 1, 0), 60, 0.6, 0.2);
            Fx.blast(c.l(), c.p(), from, 5, 15f, 1.5);
            Fx.snd(c.l(), from, SoundEvents.ENDERMAN_TELEPORT, 3f, 0.6f);
            c.p().connection.teleport(to.x, to.y, to.z, c.p().getYRot(), c.p().getXRot());
            c.p().fallDistance = 0;
            Fx.fx(c.l(), ParticleTypes.REVERSE_PORTAL, to.add(0, 1, 0), 60, 0.6, 0.2);
            Fx.blast(c.l(), c.p(), to, 5, 15f, 1.5);
            Fx.snd(c.l(), to, SoundEvents.ENDERMAN_TELEPORT, 3f, 0.6f);
        });

        Skill s3 = new Skill("Prisão Dimensional", 240, c -> {
            Vec3 vt = c.aim(AIM); Vfx.orb(c.l(), vt.add(0, 3, 0), 0x66F0FF, 6.5, 0, 100, 6);
            Vec3 t = c.aim(AIM);
            final List<LivingEntity> inside = new ArrayList<>(Fx.near(c.l(), c.p(), t.add(0, 2, 0), 6));
            Fx.snd(c.l(), t, SoundEvents.END_PORTAL_SPAWN, 4f, 1.5f);
            Tasks.repeat(0, 2, 50, i -> {
                Fx.ring(c.l(), a, t, 6, 40);
                Fx.ring(c.l(), a, t.add(0, 8, 0), 6, 40);
                for (int k = 0; k < 12; k++) {
                    double ang = k * Math.PI / 6;
                    for (int y = 0; y <= 8; y++) {
                        Fx.fx(c.l(), b, t.add(Math.cos(ang) * 6, y, Math.sin(ang) * 6), 1, 0, 0);
                    }
                }
                for (LivingEntity x : inside) {
                    if (!x.isAlive()) continue;
                    x.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 6));
                    x.setDeltaMovement(0, x.getDeltaMovement().y, 0);
                    x.hurtMarked = true;
                    if (i % 5 == 0) Fx.hurt(c.l(), c.p(), x, 3f);
                }
            }, null);
        });

        Skill s4 = new Skill("Ruptura do Multiverso", 900, c -> {
            Vec3 vt = c.aim(AIM); Vfx.rift(c.l(), vt, col, 40, 4.5, 100); Vec3 vha = vt.add(-11, 18, 0); Vec3 vhb = vt.add(11, 14, 0); Vfx.orb(c.l(), vha, 0xFF6A1A, 0.4, 2.6, 100, 2); Vfx.orb(c.l(), vhb, 0x3A7BFF, 0.4, 2.6, 100, 2); Vfx.beam(c.l(), vha, vhb, 0xFFFFFF, 1.1, 100, 4);
            Vec3 t = c.aim(AIM);
            Fx.snd(c.l(), t, SoundEvents.ENDER_DRAGON_GROWL, 8f, 0.5f);
            Tasks.repeat(0, 1, 100, i -> {
                double h = Math.min(40, i * 0.8);
                for (double y = 0; y <= h; y += 1) {
                    double w = Math.sin(y * 0.5 + i * 0.4) * 0.6 + 0.8 + i * 0.02;
                    Fx.fx(c.l(), ParticleTypes.REVERSE_PORTAL, t.add(0, y, 0), 3, w, 0.05);
                    if (((int) y) % 4 == 0) Fx.fx(c.l(), b, t.add(w, y, 0), 1, 0.3, 0);
                }
                Fx.pull(c.l(), c.p(), t.add(0, 5, 0), 28, 0.2);
                if (i % 20 == 0) Fx.snd(c.l(), t, SoundEvents.LIGHTNING_BOLT_THUNDER, 6f, 0.6f);
                if (i % 10 == 0) Tasks.carve(c.l(), BlockPos.containing(t), 3 + i / 12);
            }, () -> boom(c, t, 26, 90f, 12));
        });

        return new Power("Dimension", Tier.DIVINO, col, s1, s2, s3, s4);
    }

    // ------------------------------------------------------------ 7. DARK MATTER

    private static Power darkMatter() {
        int col = 0x3A1066;
        ParticleOptions a = Fx.dust(0x120022, 2.0f);
        ParticleOptions b = Fx.dust(0x7A2CFF, 1.2f);

        Skill s1 = new Skill("Esfera Sombria", 60, c -> {
            Vec3 vs = c.eye().add(c.look()); Vec3 ve = c.aim(90); Vfx.moving(c.l(), vs, ve, 0xB070FF, 1.3, 1.0, (int) Math.max(2, vs.distanceTo(ve) / 2.0), 2);
            Vec3 dir = c.look().scale(2.0);
            Vec3[] pos = {c.eye().add(c.look())};
            Fx.snd(c.l(), pos[0], SoundEvents.WITHER_SPAWN, 2f, 1.5f);
            Tasks.until(45, i -> {
                Vec3 np = pos[0].add(dir);
                pos[0] = np;
                Fx.fx(c.l(), a, np, 10, 0.4, 0.01);
                Fx.fx(c.l(), ParticleTypes.SCULK_SOUL, np, 2, 0.3, 0.01);
                Fx.fx(c.l(), b, np, 3, 0.25, 0);
                BlockPos bp = BlockPos.containing(np);
                if (!c.l().hasChunkAt(bp)) return true;
                return !c.l().getBlockState(bp).getCollisionShape(c.l(), bp).isEmpty()
                        || !Fx.near(c.l(), c.p(), np, 2.0).isEmpty();
            }, () -> {
                Vec3 np = pos[0];
                Fx.fx(c.l(), ParticleTypes.SCULK_SOUL, np, 80, 4, 0.2);
                boom(c, np, 8, 30f, 4);
            });
        });

        Skill s2 = new Skill("Lâmina de Matéria Negra", 80, c -> {
            Vfx.blade(c.l(), c.eye().add(0, -0.4, 0), 0xA050FF, 9, Math.toRadians(c.p().getYRot()), 8);
            Vec3 flat = c.flat();
            double yaw = Math.toRadians(c.p().getYRot());
            Vec3 base = c.eye().add(0, -0.4, 0);
            Fx.snd(c.l(), base, SoundEvents.WARDEN_SONIC_BOOM, 2f, 1.6f);
            Tasks.repeat(0, 1, 8, i -> {
                double th = yaw + Math.toRadians(-70 + i * 20);
                Vec3 dir = new Vec3(-Math.sin(th), 0, Math.cos(th));
                for (int d = 1; d <= 9; d++) {
                    Vec3 pt = base.add(dir.scale(d));
                    Fx.fx(c.l(), a, pt, 3, 0.12, 0);
                    Fx.fx(c.l(), b, pt, 1, 0.05, 0);
                }
            }, () -> {
                for (LivingEntity x : Fx.near(c.l(), c.p(), c.p().position(), 9)) {
                    Vec3 to = x.position().subtract(c.p().position());
                    Vec3 h = new Vec3(to.x, 0, to.z);
                    if (h.lengthSqr() < 1e-4 || h.normalize().dot(flat) >= 0.5) Fx.hurt(c.l(), c.p(), x, 35f);
                }
                Tasks.carve(c.l(), BlockPos.containing(base.add(flat.scale(4))), 2);
            });
        });

        Skill s3 = new Skill("Devorador Cósmico", 260, c -> {
            Vec3 vt = c.aim(AIM); Vfx.orb(c.l(), vt.add(0, 3, 0), 0xB070FF, 1, 5, 100, 2);
            Vec3 t = c.aim(AIM);
            Fx.snd(c.l(), t, SoundEvents.ENDER_DRAGON_GROWL, 6f, 0.4f);
            Tasks.repeat(0, 1, 100, i -> {
                Fx.pull(c.l(), c.p(), t, 16, 0.2);
                double r = 1 + i * 0.06;
                Fx.shell(c.l(), a, t, r * 1.3, 40);
                Fx.shell(c.l(), b, t, r, 20);
                Fx.fx(c.l(), ParticleTypes.SQUID_INK, t, 6, r, 0.05);
                if (i % 10 == 0) {
                    Tasks.carve(c.l(), BlockPos.containing(t), 1 + i / 12);
                    for (LivingEntity x : Fx.near(c.l(), c.p(), t, 8)) Fx.hurt(c.l(), c.p(), x, 6f);
                }
            }, () -> boom(c, t, 10, 40f, 0));
        });

        Skill s4 = new Skill("Apagão Universal", 900, c -> {
            Vfx.screen(c.l(), c.p().position(), 48, 1, 0x000000, 120); Vfx.orb(c.l(), c.p().position().add(0, 12, 0), 0xB070FF, 4, 24, 120, 2);
            Vec3 t = c.p().position();
            Fx.snd(c.l(), t, SoundEvents.WITHER_SPAWN, 10f, 0.5f);
            Tasks.repeat(0, 2, 60, i -> {
                for (int k = 0; k < 40; k++) {
                    Vec3 pt = Fx.rnd(c.l(), t, 40).add(0, c.l().random.nextDouble() * 15, 0);
                    Fx.fx(c.l(), k % 2 == 0 ? a : ParticleTypes.SQUID_INK, pt, 2, 1, 0);
                }
                for (LivingEntity x : Fx.near(c.l(), c.p(), t, 48)) {
                    x.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
                    x.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
                    x.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 2));
                    if (i % 5 == 0) Fx.hurt(c.l(), c.p(), x, 25f);
                }
            }, () -> Fx.fx(c.l(), ParticleTypes.FLASH, t.add(0, 3, 0), 1, 0, 0));
        });

        return new Power("Dark Matter", Tier.DIVINO, col, s1, s2, s3, s4);
    }

    // ------------------------------------------------------------ 8. COSMIC LIGHT

    private static Power cosmicLight() {
        int col = 0xFFF3A0;
        ParticleOptions a = Fx.dust(col, 1.6f);
        ParticleOptions b = Fx.dust(0xFFFFFF, 1.3f);

        Skill s1 = new Skill("Laser Celestial", 40, c -> {
            Vec3 t = c.aim(AIM);
            Vec3 f = c.flat();
            Fx.snd(c.l(), t, SoundEvents.BEACON_ACTIVATE, 4f, 1.6f);
            Tasks.repeat(0, 1, 25, i -> {
                Vec3 gp = Fx.ground(c.l(), t.x + f.x * i * 1.5, t.z + f.z * i * 1.5, t.y);
                skyBeam(c, gp, 60, ParticleTypes.END_ROD, a, 1.5, 30f, 2, 4);
            }, null);
        });

        Skill s2 = new Skill("Asas de Luz", 200, c -> {
            Vfx.wings(c.l(), c.p(), 0xFFF3A0, 160);
            ServerPlayer pl = c.p();
            pl.setDeltaMovement(c.look().scale(1.5).add(0, 0.8, 0));
            pl.hurtMarked = true;
            Fx.snd(c.l(), pl.position(), SoundEvents.BEACON_ACTIVATE, 3f, 1.8f);
            // Segure Shift para voar na direcao que voce olha.
            Tasks.until(160, i -> {
                if (!pl.isAlive() || pl.isRemoved()) return true;
                pl.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 30, 0, false, false));
                pl.fallDistance = 0;
                if (pl.isShiftKeyDown()) {
                    pl.setDeltaMovement(pl.getLookAngle().scale(1.1));
                    pl.hurtMarked = true;
                }
                Vec3 fl = Fx.flat(pl);
                Vec3 right = new Vec3(-fl.z, 0, fl.x);
                Vec3 base = pl.position().add(0, 1.3, 0).subtract(fl.scale(0.35));
                for (int k = 0; k < 12; k++) {
                    double out = 0.4 + k * 0.28;
                    double up = Math.sin(k * 0.35) * 1.1 - k * 0.04;
                    for (int sd = -1; sd <= 1; sd += 2) {
                        Vec3 pt = base.add(right.scale(sd * out)).add(0, up, 0).subtract(fl.scale(k * 0.04));
                        Fx.fx(c.l(), k % 2 == 0 ? a : b, pt, 1, 0.03, 0);
                    }
                }
                return false;
            }, null);
        });

        Skill s3 = new Skill("Chuva de Luz Estelar", 260, c -> {
            Vec3 t = c.aim(AIM);
            for (Player pl : c.l().players()) {
                if (pl.distanceTo(c.p()) <= 24) pl.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
            }
            Tasks.repeat(0, 2, 40, i -> {
                Vec3 g = Fx.groundNear(c.l(), t, 16);
                skyBeam(c, g, 50, ParticleTypes.END_ROD, b, 0.6, 18f, 1, 3);
            }, null);
        });

        Skill s4 = new Skill("Iluminação Universal", 900, c -> {
            Vfx.screen(c.l(), c.p().position(), 64, 0, 0xFFF3A0, 50); Vfx.orb(c.l(), c.p().position().add(0, 40, 0), col, 3, 14, 80, 4);
            Vec3 t = c.p().position();
            Fx.snd(c.l(), t, SoundEvents.BEACON_ACTIVATE, 10f, 0.8f);
            Tasks.repeat(0, 2, 40, i -> {
                Vec3 g = Fx.groundNear(c.l(), t, 40);
                skyBeam(c, g, 70, ParticleTypes.END_ROD, a, 2.0, 40f, 0, 0);
            }, () -> {
                Fx.fx(c.l(), ParticleTypes.FLASH, t.add(0, 3, 0), 3, 2, 0);
                Fx.shell(c.l(), a, t.add(0, 2, 0), 40, 300);
                for (LivingEntity x : Fx.near(c.l(), c.p(), t, 64)) {
                    if (x instanceof Enemy) {
                        Fx.hurt(c.l(), c.p(), x, 150f);
                        x.setSecondsOnFire(10);
                    }
                }
                for (Player pl : c.l().players()) {
                    if (pl.distanceTo(c.p()) <= 40) {
                        pl.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 2));
                        pl.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600, 2));
                        pl.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 600, 1));
                    }
                }
            });
        });

        return new Power("Cosmic Light", Tier.LENDARIO, col, s1, s2, s3, s4);
    }

    // ------------------------------------------------------------ 9. OMNIVERSE

    private static Power omniverse() {
        int col = 0xFF2D95;

        Skill s1 = new Skill("Destruição Universal", 120, c -> {
            Vec3 vt = c.aim(AIM); Vfx.orb(c.l(), vt, 0x66F0FF, 1, 26, 20, 6); Vfx.orb(c.l(), vt, col, 1, 20, 20, 3); Vfx.shock(c.l(), vt.add(0, 0.3, 0), 0xFFFFFF, 28, 24);
            Vec3 t = c.aim(AIM);
            Fx.snd(c.l(), t, SoundEvents.WITHER_SPAWN, 10f, 0.5f);
            Tasks.repeat(0, 1, 20, i -> {
                double r = i * 1.3;
                Fx.shell(c.l(), rainbow(i / 20f, 2f), t, r, (int) (40 + r * 6));
                Fx.ring(c.l(), ParticleTypes.END_ROD, t.add(0, 0.5, 0), r, (int) (r * 6));
            }, () -> boom(c, t, 26, 200f, 20));
        });

        Skill s2 = new Skill("Manipulação Cósmica", 160, c -> {
            Vfx.discOn(c.l(), c.p(), 1.0, 0x66F0FF, 9, 100, 8); Vfx.discOn(c.l(), c.p(), 1.4, 0xFF66CC, 6, 100, 74);
            Fx.snd(c.l(), c.p().position(), SoundEvents.END_PORTAL_SPAWN, 8f, 0.5f);
            Tasks.repeat(0, 1, 100, i -> {
                Vec3 ctr = c.p().position();
                for (LivingEntity x : Fx.near(c.l(), c.p(), ctr, 30)) {
                    Vec3 rel = x.position().subtract(ctr);
                    Vec3 tan = new Vec3(-rel.z, 0, rel.x).normalize().scale(0.35);
                    x.setDeltaMovement(tan.x, 0.12, tan.z);
                    x.hurtMarked = true;
                    x.fallDistance = 0;
                    if (i % 10 == 0) Fx.hurt(c.l(), c.p(), x, 8f);
                }
                for (int k = 0; k < 8; k++) {
                    double ang = i * 0.3 + k * Math.PI / 4;
                    double r = 4 + (i % 25);
                    Fx.fx(c.l(), rainbow((i + k * 5) / 40f, 1.8f),
                            ctr.add(Math.cos(ang) * r, 1 + k * 0.6, Math.sin(ang) * r), 2, 0.1, 0);
                }
            }, null);
        });

        Skill s3 = new Skill("Colapso do Multiverso", 300, c -> {
            Vec3 vt = c.aim(AIM); Vec3 vf = c.flat(); for (int vk = 0; vk < 6; vk++) { final int vi = vk; Tasks.later(vk * 15, () -> { Vec3 vp = vt.add(vf.scale(vi * 14)).add(0, 3, 0); Vfx.orb(c.l(), vp, 0x66F0FF, 1, 12, 14, 6); Vfx.orb(c.l(), vp, 0xFFFFFF, 0.4, 1.8, 14, 2); }); }
            Vec3 t = c.aim(AIM);
            Vec3 f = c.flat();
            for (int k = 0; k < 6; k++) {
                final int idx = k;
                Tasks.later(k * 15, () -> {
                    Vec3 p0 = Fx.ground(c.l(), t.x + f.x * idx * 14, t.z + f.z * idx * 14, t.y);
                    Fx.ring(c.l(), rainbow(idx / 6f, 2f), p0.add(0, 1, 0), 14, 80);
                    Fx.fx(c.l(), ParticleTypes.REVERSE_PORTAL, p0.add(0, 3, 0), 120, 6, 0.3);
                    boom(c, p0, 14, 120f, 10);
                });
            }
        });

        Skill s4 = new Skill("O Fim de Toda Existência", 1800, c -> {
            Vec3 vt = c.aim(AIM); Vfx.orb(c.l(), vt.add(0, 20, 0), col, 1, 14, 80, 3); Vfx.disc(c.l(), vt.add(0, 20, 0), col, 50, 80, 1); Vfx.screen(c.l(), vt, 80, 2, 0xFFFFFF, 90);
            Vec3 t = c.aim(AIM);
            Fx.snd(c.l(), t, SoundEvents.WITHER_SPAWN, 10f, 0.4f);
            Tasks.repeat(0, 1, 80, i -> {
                double r = 60 - i * 0.7;
                Fx.shell(c.l(), rainbow(i / 80f, 2.5f), t.add(0, 10, 0), r * 0.6, 60);
                Fx.fx(c.l(), ParticleTypes.SQUID_INK, Fx.rnd(c.l(), t, 50).add(0, 20, 0), 10, 2, 0.1);
                Fx.pull(c.l(), c.p(), t.add(0, 5, 0), 64, 0.1);
                if (i == 40) Fx.snd(c.l(), t, SoundEvents.ENDER_DRAGON_GROWL, 10f, 0.4f);
            }, () -> {
                Fx.fx(c.l(), ParticleTypes.FLASH, t.add(0, 5, 0), 10, 8, 0);
                for (LivingEntity x : Fx.near(c.l(), c.p(), t, 64)) {
                    x.hurt(c.l().damageSources().genericKill(), Float.MAX_VALUE);
                }
                boom(c, t, 40, 500f, 32);
            });
        });

        return new Power("Omniverse", Tier.SUPREMO, col, s1, s2, s3, s4);
    }
}
