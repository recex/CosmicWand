package com.cosmicwand.client;

import com.cosmicwand.CosmicWand;
import com.cosmicwand.CosmicWandItem;
import com.cosmicwand.Net;
import com.cosmicwand.Powers;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public final class ClientSetup {
    private ClientSetup() {}

    public static final String CAT = "key.categories.cosmicwand";

    // Q e E sao teclas do Minecraft (soltar item / inventario), entao os padroes sao Z/X/C/V.
    // Dá para trocar em Opcoes > Controles.
    public static final KeyMapping[] SKILL = {
            new KeyMapping("key.cosmicwand.slot_q", GLFW.GLFW_KEY_Z, CAT),
            new KeyMapping("key.cosmicwand.slot_e", GLFW.GLFW_KEY_X, CAT),
            new KeyMapping("key.cosmicwand.slot_r", GLFW.GLFW_KEY_C, CAT),
            new KeyMapping("key.cosmicwand.slot_f", GLFW.GLFW_KEY_V, CAT)
    };
    public static final KeyMapping MENU = new KeyMapping("key.cosmicwand.menu", GLFW.GLFW_KEY_H, CAT);

    public static void openMenu() {
        Minecraft.getInstance().setScreen(new PowerScreen());
    }

    private static boolean holdingWand(Player p) {
        return p.getMainHandItem().getItem() instanceof CosmicWandItem
                || p.getOffhandItem().getItem() instanceof CosmicWandItem;
    }

    @Mod.EventBusSubscriber(modid = CosmicWand.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(MENU);
            for (KeyMapping k : SKILL) e.register(k);
        }
    }

    @Mod.EventBusSubscriber(modid = CosmicWand.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) return;
            boolean wand = holdingWand(mc.player);
            while (MENU.consumeClick()) {
                if (wand) openMenu();
            }
            for (int i = 0; i < SKILL.length; i++) {
                while (SKILL[i].consumeClick()) {
                    if (wand) Net.CH.sendToServer(new Net.SkillMsg(i));
                }
            }
        }
    }

    /** Menu 3x3 de poderes + sliders de dano/poder/velocidade. Passe o mouse para ver as 4 skills. */
    public static final class PowerScreen extends Screen {
        private final Button[] buttons = new Button[Powers.ALL.size()];
        private Setting dmg;
        private Setting size;
        private Setting speed;

        public PowerScreen() {
            super(Component.literal("Cosmic Wand"));
        }

        private static ItemStack wand() {
            Player p = Minecraft.getInstance().player;
            if (p == null) return ItemStack.EMPTY;
            if (p.getMainHandItem().getItem() instanceof CosmicWandItem) return p.getMainHandItem();
            return p.getOffhandItem().getItem() instanceof CosmicWandItem ? p.getOffhandItem() : ItemStack.EMPTY;
        }

        private void sendSettings() {
            Net.CH.sendToServer(new Net.SettingsMsg(dmg.val(), size.val(), speed.val()));
        }

        @Override
        protected void init() {
            int w = 110, h = 20, gap = 6, cols = 3;
            int x0 = width / 2 - (cols * w + (cols - 1) * gap) / 2;
            int y0 = height / 2 - 40;
            ItemStack st = wand();
            float d = st.isEmpty() ? 1f : CosmicWandItem.dmg(st);
            float z = st.isEmpty() ? 1f : CosmicWandItem.size(st);
            float v = st.isEmpty() ? 1f : CosmicWandItem.speed(st);
            dmg = addRenderableWidget(new Setting(x0, y0 - 30, w, h, "Dano", 0.25f, 3f, d, this::sendSettings));
            size = addRenderableWidget(new Setting(x0 + w + gap, y0 - 30, w, h, "Poder", 0.5f, 2f, z, this::sendSettings));
            speed = addRenderableWidget(new Setting(x0 + 2 * (w + gap), y0 - 30, w, h, "Velocidade", 0.5f, 2f, v, this::sendSettings));
            for (int i = 0; i < Powers.ALL.size(); i++) {
                final int idx = i;
                Powers.Power p = Powers.ALL.get(i);
                buttons[i] = Button.builder(Component.literal(p.name()).withStyle(p.tier().color), b -> {
                            Net.CH.sendToServer(new Net.SelectMsg(idx));
                            onClose();
                        })
                        .bounds(x0 + (i % cols) * (w + gap), y0 + (i / cols) * (h + gap), w, h)
                        .build();
                addRenderableWidget(buttons[i]);
            }
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            super.render(g, mx, my, pt);
            g.drawCenteredString(font, title, width / 2, height / 2 - 75, 0xFFFFFF);
            for (int i = 0; i < buttons.length; i++) {
                if (buttons[i] != null && buttons[i].isHoveredOrFocused()) {
                    Powers.Power p = Powers.ALL.get(i);
                    String[] keys = {"Q", "E", "R", "F"};
                    int y = height / 2 + 46;
                    g.drawCenteredString(font, Component.literal(p.tier().label).withStyle(p.tier().color),
                            width / 2, y, 0xFFFFFF);
                    for (int k = 0; k < 4; k++) {
                        g.drawCenteredString(font,
                                Component.literal(keys[k] + "  " + p.skill(k).name()).withStyle(ChatFormatting.GRAY),
                                width / 2, y + 12 + k * 11, 0xFFFFFF);
                    }
                }
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        /** Slider com rotulo; envia os valores ao servidor ao soltar o mouse. */
        private static final class Setting extends AbstractSliderButton {
            private final String label;
            private final float min;
            private final float max;
            private final Runnable released;

            Setting(int x, int y, int w, int h, String label, float min, float max, float val, Runnable released) {
                super(x, y, w, h, Component.empty(), (Mth.clamp(val, min, max) - min) / (max - min));
                this.label = label;
                this.min = min;
                this.max = max;
                this.released = released;
                updateMessage();
            }

            float val() {
                return min + (float) value * (max - min);
            }

            @Override
            protected void updateMessage() {
                setMessage(Component.literal(label + ": " + String.format("%.2fx", val())));
            }

            @Override
            protected void applyValue() {
            }

            @Override
            public void onRelease(double mx, double my) {
                super.onRelease(mx, my);
                released.run();
            }
        }
    }
}
