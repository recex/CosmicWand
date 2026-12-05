package com.cosmicwand.client;

import com.cosmicwand.CosmicWand;
import com.cosmicwand.CosmicWandItem;
import com.cosmicwand.Powers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Mostra as skills do poder atual com a tecla de cada uma e a barra de recarga. */
@Mod.EventBusSubscriber(modid = CosmicWand.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CdHud {
    private CdHud() {}

    private static final long[] END = new long[Powers.ALL.size() * 4];
    private static final int[] DUR = new int[Powers.ALL.size() * 4];

    /** Chamado quando o servidor avisa que uma skill entrou em recarga. */
    public static void set(int power, int slot, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || power < 0 || power >= Powers.ALL.size() || slot < 0 || slot > 3) return;
        int id = power * 4 + slot;
        END[id] = mc.level.getGameTime() + ticks;
        DUR[id] = Math.max(1, ticks);
    }

    private static ItemStack wand(Player p) {
        if (p.getMainHandItem().getItem() instanceof CosmicWandItem) return p.getMainHandItem();
        return p.getOffhandItem().getItem() instanceof CosmicWandItem ? p.getOffhandItem() : ItemStack.EMPTY;
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post ev) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null) return;
        ItemStack st = wand(mc.player);
        if (st.isEmpty()) return;
        int pw = CosmicWandItem.power(st);
        Powers.Power p = Powers.ALL.get(pw);
        GuiGraphics g = ev.getGuiGraphics();
        int w = g.guiWidth();
        int h = g.guiHeight();
        int bw = 76;
        int bh = 20;
        int gap = 4;
        int x0 = (w - (4 * bw + 3 * gap)) / 2;
        int y = h - 64;
        long now = mc.level.getGameTime();
        for (int i = 0; i < 4; i++) {
            int x = x0 + i * (bw + gap);
            int id = pw * 4 + i;
            long left = END[id] - now;
            g.fill(x, y, x + bw, y + bh, 0x90000000);
            if (left > 0) {
                float f = Math.min(1f, left / (float) DUR[id]);
                g.fill(x, y, x + (int) (bw * f), y + bh, 0xA0505050);
            } else {
                g.fill(x, y + bh - 2, x + bw, y + bh, 0xFF000000 | p.color());
            }
            String key = ClientSetup.SKILL[i].getTranslatedKeyMessage().getString();
            int room = bw - 8 - mc.font.width(key);
            String name = mc.font.plainSubstrByWidth(p.skill(i).name(), Math.max(8, room));
            g.drawString(mc.font, key + " " + name, x + 3, y + 6, left > 0 ? 0xFFAAAAAA : 0xFFFFFFFF, true);
        }
    }
}
