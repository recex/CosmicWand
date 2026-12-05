package com.cosmicwand;

import net.minecraftforge.common.ForgeConfigSpec;

public final class Config {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue GRIEF;
    public static final ForgeConfigSpec.BooleanValue PVP;
    public static final ForgeConfigSpec.IntValue MAX_RADIUS;
    public static final ForgeConfigSpec.BooleanValue BLOOM;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        GRIEF = b.comment("Se as skills destroem blocos (crateras)").define("blockDamage", true);
        PVP = b.comment("Se as skills ferem outros jogadores").define("affectPlayers", false);
        MAX_RADIUS = b.comment("Raio maximo (em blocos) de qualquer cratera")
                .defineInRange("maxCraterRadius", 32, 1, 64);
        BLOOM = b.comment("Brilho (bloom) nos efeitos 3D; desligue se houver problema visual")
                .define("bloom", true);
        SPEC = b.build();
    }

    private Config() {}
}
