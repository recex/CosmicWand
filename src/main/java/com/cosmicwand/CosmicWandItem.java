package com.cosmicwand;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.List;

public class CosmicWandItem extends Item {
    public static final String TAG = "Power";

    public CosmicWandItem(Properties props) {
        super(props);
    }

    public static int power(ItemStack s) {
        return Mth.clamp(s.getOrCreateTag().getInt(TAG), 0, Powers.ALL.size() - 1);
    }

    public static void setPower(ItemStack s, int i) {
        s.getOrCreateTag().putInt(TAG, Mth.clamp(i, 0, Powers.ALL.size() - 1));
    }

    private static float getF(ItemStack s, String key, float min, float max) {
        CompoundTag t = s.getOrCreateTag();
        return t.contains(key) ? Mth.clamp(t.getFloat(key), min, max) : 1f;
    }

    public static float dmg(ItemStack s) { return getF(s, "Dmg", 0.25f, 3f); }

    public static float size(ItemStack s) { return getF(s, "Size", 0.5f, 2f); }

    public static float speed(ItemStack s) { return getF(s, "Speed", 0.5f, 2f); }

    public static void setSettings(ItemStack s, float dmg, float size, float speed) {
        CompoundTag t = s.getOrCreateTag();
        t.putFloat("Dmg", Mth.clamp(dmg, 0.25f, 3f));
        t.putFloat("Size", Mth.clamp(size, 0.5f, 2f));
        t.putFloat("Speed", Mth.clamp(speed, 0.5f, 2f));
    }

    public static Tasks.Settings settings(ItemStack s) {
        return new Tasks.Settings(dmg(s), size(s), speed(s));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.cosmicwand.client.ClientSetup.openMenu());
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public Component getName(ItemStack stack) {
        Powers.Power p = Powers.ALL.get(power(stack));
        return Component.translatable(getDescriptionId(stack)).append(" • " + p.name()).withStyle(p.tier().color);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tip, TooltipFlag flag) {
        Powers.Power p = Powers.ALL.get(power(stack));
        tip.add(Component.literal(p.tier().label).withStyle(p.tier().color));
        String[] keys = {"Q", "E", "R", "F"};
        for (int i = 0; i < 4; i++) {
            tip.add(Component.literal(keys[i] + "  " + p.skill(i).name()).withStyle(ChatFormatting.GRAY));
        }
        tip.add(Component.literal("Botão direito: escolher poder").withStyle(ChatFormatting.DARK_GRAY));
    }
}
