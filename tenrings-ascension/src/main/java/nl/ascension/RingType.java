package nl.ascension;

import net.minecraft.world.BossEvent.BossBarColor;

/** De tien ringen. De volgorde is ook de volgorde waarin je de bewakers verslaat. */
public enum RingType {
    //         kleur A   kleur B   hp   dmg  schaal  skill duur straal cd  impact-ticks
    STORM     (0x59D9FF, 0xE8FBFF, 160,  7, 1.25F,   40, 130,  9, 18, BossBarColor.BLUE,   78, 86, 94, 104),
    FLAME     (0xFF5A14, 0xFFD36B, 210,  8, 1.30F,   48, 140, 10, 20, BossBarColor.RED,    88, 96, 104),
    TIDE      (0x1FA8E0, 0xB8FFF4, 270,  9, 1.35F,   54, 140, 11, 22, BossBarColor.BLUE,   80, 90, 104),
    FROST     (0x8FD8FF, 0xFFFFFF, 340, 10, 1.30F,   62, 130, 12, 24, BossBarColor.WHITE,  52, 100),
    STONE     (0xC98A3C, 0xFFE0A0, 430, 12, 1.70F,   72, 130, 12, 26, BossBarColor.YELLOW, 84),
    WIND      (0x6CF2A8, 0xF0FFF4, 520, 11, 1.35F,   78, 140, 11, 28, BossBarColor.GREEN,  60, 72, 84, 112),
    SUN       (0xFFB321, 0xFFF6D0, 620, 13, 1.40F,   88, 140, 10, 30, BossBarColor.YELLOW, 82, 89, 96, 103, 110),
    SHADOW    (0x8A3DFF, 0xFF4D88, 740, 14, 1.35F,   98, 130, 12, 32, BossBarColor.PURPLE, 50, 56, 62, 68, 74, 100),
    VOID      (0xC22BFF, 0xFF9A4D, 880, 15, 1.50F,  110, 150, 13, 36, BossBarColor.PINK,   112),
    ETERNITY  (0xFFC94A, 0xFFFFFF, 1024,17, 1.55F,  130, 170, 14, 45, BossBarColor.YELLOW, 104, 110, 116, 122, 128, 146);

    public static final RingType[] ALL = values();

    public final int colorA, colorB, health, damage, skillDamage, duration, radius, cooldown;
    public final float scale;
    public final BossBarColor bar;
    public final int[] impacts;

    RingType(int colorA, int colorB, int health, int damage, float scale, int skillDamage, int duration, int radius,
             int cooldown, BossBarColor bar, int... impacts) {
        this.colorA = colorA;
        this.colorB = colorB;
        this.health = health;
        this.damage = damage;
        this.scale = scale;
        this.skillDamage = skillDamage;
        this.duration = duration;
        this.radius = radius;
        this.cooldown = cooldown;
        this.bar = bar;
        this.impacts = impacts;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static RingType of(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }

    /** De laatste klap is de zwaarste: die telt voor drie delen mee, de rest voor één. */
    public float share(int impact) {
        float total = impacts.length + 2;
        return impact == impacts.length - 1 ? 3 / total : 1 / total;
    }
}
