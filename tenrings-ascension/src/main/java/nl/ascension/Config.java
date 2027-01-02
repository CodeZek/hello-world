package nl.ascension;

import net.minecraftforge.common.ForgeConfigSpec;

public final class Config {
    /** Harde bovengrens voor de originele Doomsday-ultimate. */
    public static final int BLOCK_LIMIT = 100_000;

    private static final ForgeConfigSpec.Builder S = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec.IntValue MAX_BLOCKS = S
        .comment("Maximum aantal blokken dat de originele Ten Rings-ultimate per keer sloopt.").defineInRange("maxDestroyedBlocks", BLOCK_LIMIT, 0, BLOCK_LIMIT);
    public static final ForgeConfigSpec.DoubleValue SKILL_DAMAGE = S.comment("Vermenigvuldiger voor skill-schade.").defineInRange("skillDamage", 1.0, 0, 100);
    public static final ForgeConfigSpec.DoubleValue COOLDOWN = S.comment("Vermenigvuldiger voor cooldowns.").defineInRange("cooldown", 1.0, 0, 20);
    public static final ForgeConfigSpec.DoubleValue BOSS_HEALTH = S.comment("Vermenigvuldiger voor de levens van bewakers.").defineInRange("bossHealth", 1.0, 0.05, 20);
    public static final ForgeConfigSpec.DoubleValue BOSS_DAMAGE = S.comment("Vermenigvuldiger voor de schade van bewakers.").defineInRange("bossDamage", 1.0, 0, 20);
    public static final ForgeConfigSpec.DoubleValue BOSS_HIT_CAP = S
        .comment("Een bewaker verliest per klap hooguit dit deel van zijn levens (1 = geen limiet).").defineInRange("bossMaxHit", 0.10, 0.01, 1);
    public static final ForgeConfigSpec.IntValue COMBO_WINDOW = S
        .comment("Seconden na een skill waarin de partner-ring een combo geeft.").defineInRange("comboWindow", 10, 1, 60);
    public static final ForgeConfigSpec.IntValue FORM_TIME = S.comment("Hoeveel seconden de Ascended-vorm duurt.").defineInRange("ascendedSeconds", 60, 5, 3600);
    public static final ForgeConfigSpec.IntValue FORM_COOLDOWN = S.comment("Wachttijd in seconden na de Ascended-vorm.").defineInRange("ascendedCooldown", 180, 0, 3600);
    public static final ForgeConfigSpec SERVER = S.build();

    private static final ForgeConfigSpec.Builder C = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec.BooleanValue CINEMA = C.comment("Filmcamera tijdens je eigen skills.").define("cinematicCamera", true);
    public static final ForgeConfigSpec.DoubleValue FLASH = C.comment("Sterkte van lichtflitsen (verlaag bij lichtgevoeligheid).").defineInRange("flashIntensity", 0.8, 0, 1);
    public static final ForgeConfigSpec.DoubleValue SHAKE = C.comment("Sterkte van cameraschudden.").defineInRange("shakeIntensity", 1.0, 0, 2);
    public static final ForgeConfigSpec.BooleanValue BLOOM = C.comment("Gloed rond effecten.").define("bloom", true);
    public static final ForgeConfigSpec CLIENT = C.build();

    private Config() {}
}
