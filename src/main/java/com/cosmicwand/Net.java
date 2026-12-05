package com.cosmicwand;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public final class Net {
    private static final String VERSION = "1";

    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CosmicWand.MODID, "main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private Net() {}

    public static void init() {
        int id = 0;
        CH.registerMessage(id++, SkillMsg.class, SkillMsg::enc, SkillMsg::dec, SkillMsg::handle);
        CH.registerMessage(id++, SelectMsg.class, SelectMsg::enc, SelectMsg::dec, SelectMsg::handle);
        CH.registerMessage(id++, VfxMsg.class, VfxMsg::enc, VfxMsg::dec, VfxMsg::handle);
        CH.registerMessage(id++, SettingsMsg.class, SettingsMsg::enc, SettingsMsg::dec, SettingsMsg::handle);
        CH.registerMessage(id++, CdMsg.class, CdMsg::enc, CdMsg::dec, CdMsg::handle);
    }

    static ItemStack held(ServerPlayer p) {
        ItemStack a = p.getMainHandItem();
        if (a.getItem() instanceof CosmicWandItem) return a;
        ItemStack b = p.getOffhandItem();
        return b.getItem() instanceof CosmicWandItem ? b : ItemStack.EMPTY;
    }

    /** Cliente -> servidor: usar a skill do slot (0=Q, 1=E, 2=R, 3=F). */
    public record SkillMsg(int slot) {
        static void enc(SkillMsg m, FriendlyByteBuf b) {
            b.writeByte(m.slot);
        }

        static SkillMsg dec(FriendlyByteBuf b) {
            return new SkillMsg(b.readByte());
        }

        static void handle(SkillMsg m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p == null) return;
                ItemStack st = held(p);
                if (st.isEmpty()) return;
                Powers.cast(p, CosmicWandItem.power(st), m.slot, CosmicWandItem.settings(st));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Cliente -> servidor: trocar o poder da varinha na mao. */
    public record SelectMsg(int power) {
        static void enc(SelectMsg m, FriendlyByteBuf b) {
            b.writeByte(m.power);
        }

        static SelectMsg dec(FriendlyByteBuf b) {
            return new SelectMsg(b.readByte());
        }

        static void handle(SelectMsg m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p == null) return;
                ItemStack st = held(p);
                if (st.isEmpty()) return;
                CosmicWandItem.setPower(st, m.power);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Servidor -> cliente: efeito visual 3D. */
    public record VfxMsg(int kind, int mode, float x, float y, float z, float x2, float y2, float z2,
                         int rgb, float p1, float p2, int ticks, int entityId) {
        static void enc(VfxMsg m, FriendlyByteBuf b) {
            b.writeByte(m.kind);
            b.writeByte(m.mode);
            b.writeFloat(m.x);
            b.writeFloat(m.y);
            b.writeFloat(m.z);
            b.writeFloat(m.x2);
            b.writeFloat(m.y2);
            b.writeFloat(m.z2);
            b.writeInt(m.rgb);
            b.writeFloat(m.p1);
            b.writeFloat(m.p2);
            b.writeShort(m.ticks);
            b.writeInt(m.entityId);
        }

        static VfxMsg dec(FriendlyByteBuf b) {
            return new VfxMsg(b.readByte(), b.readByte(), b.readFloat(), b.readFloat(), b.readFloat(),
                    b.readFloat(), b.readFloat(), b.readFloat(), b.readInt(), b.readFloat(), b.readFloat(),
                    b.readShort(), b.readInt());
        }

        static void handle(VfxMsg m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.cosmicwand.client.VfxManager.add(m)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Cliente -> servidor: sliders de dano, poder (tamanho) e velocidade (recarga). */
    public record SettingsMsg(float dmg, float size, float speed) {
        static void enc(SettingsMsg m, FriendlyByteBuf b) {
            b.writeFloat(m.dmg);
            b.writeFloat(m.size);
            b.writeFloat(m.speed);
        }

        static SettingsMsg dec(FriendlyByteBuf b) {
            return new SettingsMsg(b.readFloat(), b.readFloat(), b.readFloat());
        }

        static void handle(SettingsMsg m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p == null) return;
                ItemStack st = held(p);
                if (st.isEmpty()) return;
                CosmicWandItem.setSettings(st, m.dmg, m.size, m.speed);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Servidor -> cliente: uma skill entrou em recarga (para o HUD). */
    public record CdMsg(int power, int slot, int ticks) {
        static void enc(CdMsg m, FriendlyByteBuf b) {
            b.writeByte(m.power);
            b.writeByte(m.slot);
            b.writeInt(m.ticks);
        }

        static CdMsg dec(FriendlyByteBuf b) {
            return new CdMsg(b.readByte(), b.readByte(), b.readInt());
        }

        static void handle(CdMsg m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.cosmicwand.client.CdHud.set(m.power, m.slot, m.ticks)));
            ctx.get().setPacketHandled(true);
        }
    }
}
