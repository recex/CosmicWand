package com.cosmicwand;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/** Agenda efeitos ao longo dos ticks e processa crateras gradualmente (sem travar o servidor). */
@Mod.EventBusSubscriber(modid = CosmicWand.MODID)
public final class Tasks {
    /** Posicoes verificadas por tick pela fila de crateras. */
    private static final int BUDGET = 8000;

    private static final List<Task> TASKS = new ArrayList<>();
    private static final ArrayDeque<Carve> CARVES = new ArrayDeque<>();

    /** Ajustes da varinha (sliders) valendo para a skill em execucao. */
    public record Settings(float dmg, float size, float speed) {
        public static final Settings DEFAULT = new Settings(1f, 1f, 1f);
    }

    /** Ajustes atuais; tarefas agendadas guardam e restauram o valor de quando foram criadas. */
    public static Settings ctx = Settings.DEFAULT;

    private Tasks() {}

    /** Executa step a cada "period" ticks, "times" vezes; done roda depois do ultimo. */
    public static void repeat(int delay, int period, int times, IntConsumer step, Runnable done) {
        TASKS.add(new Task(delay, period, times, i -> {
            step.accept(i);
            return false;
        }, done));
    }

    /** Igual ao repeat, mas o step pode devolver true para parar antes. done sempre roda no fim. */
    public static void until(int times, IntPredicate step, Runnable done) {
        TASKS.add(new Task(0, 1, times, step, done));
    }

    public static void later(int delay, Runnable r) {
        TASKS.add(new Task(delay, 1, 1, i -> false, r));
    }

    public static void carve(ServerLevel l, BlockPos c, int r) {
        carve(l, c, r, null);
    }

    public static void carve(ServerLevel l, BlockPos c, int r, Runnable done) {
        if (!Config.GRIEF.get() || r <= 0) return;
        int rr = Math.min(Math.round(r * ctx.size()), Config.MAX_RADIUS.get());
        if (rr > 0) CARVES.add(new Carve(l, c, rr, done));
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        for (Task t : new ArrayList<>(TASKS)) {
            if (t.tick()) TASKS.remove(t);
        }
        int budget = BUDGET;
        while (budget > 0 && !CARVES.isEmpty()) {
            Carve c = CARVES.peek();
            budget -= c.run(budget);
            if (c.done()) {
                CARVES.poll();
                c.finish();
            }
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        TASKS.clear();
        CARVES.clear();
    }

    private static final class Task {
        int delay;
        final int period;
        int left;
        int idx = 0;
        int wait = 0;
        final IntPredicate step;
        final Runnable done;
        final Settings scope = ctx;

        Task(int delay, int period, int times, IntPredicate step, Runnable done) {
            this.delay = delay;
            this.period = Math.max(1, period);
            this.left = Math.max(1, times);
            this.step = step;
            this.done = done;
        }

        /** @return true quando a tarefa terminou. */
        boolean tick() {
            Settings prev = ctx;
            ctx = scope;
            try {
                return tick0();
            } finally {
                ctx = prev;
            }
        }

        boolean tick0() {
            if (delay > 0) {
                delay--;
                return false;
            }
            if (wait > 0) {
                wait--;
                return false;
            }
            boolean stop;
            try {
                stop = step.test(idx++);
            } catch (Exception ex) {
                ex.printStackTrace();
                return true;
            }
            wait = period - 1;
            if (stop || --left <= 0) {
                if (done != null) {
                    try {
                        done.run();
                    } catch (Exception ex) {
                        ex.printStackTrace();
                    }
                }
                return true;
            }
            return false;
        }
    }

    private static final class Carve {
        final ServerLevel level;
        final BlockPos c;
        final int r;
        final int r2;
        final Runnable onDone;
        int x, y, z;

        Carve(ServerLevel level, BlockPos c, int r, Runnable onDone) {
            this.level = level;
            this.c = c;
            this.r = r;
            this.r2 = r * r;
            this.onDone = onDone;
            this.x = -r;
            this.y = -r;
            this.z = -r;
        }

        boolean done() {
            return x > r;
        }

        void finish() {
            if (onDone != null) {
                try {
                    onDone.run();
                } catch (Exception ex) {
                    ex.printStackTrace();
                }
            }
        }

        int run(int budget) {
            int used = 0;
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            while (used < budget && x <= r) {
                used++;
                if (x * x + y * y + z * z <= r2) {
                    m.set(c.getX() + x, c.getY() + y, c.getZ() + z);
                    if (level.isInWorldBounds(m) && level.hasChunkAt(m)) {
                        BlockState s = level.getBlockState(m);
                        if (!s.isAir() && s.getDestroySpeed(level, m) >= 0f) {
                            // flags 2 | 16 | 32: envia ao cliente, sem reacao de vizinhos, sem drops
                            level.setBlock(m, Blocks.AIR.defaultBlockState(), 50);
                        }
                    }
                }
                if (++z > r) {
                    z = -r;
                    if (++y > r) {
                        y = -r;
                        x++;
                    }
                }
            }
            return used;
        }
    }
}
