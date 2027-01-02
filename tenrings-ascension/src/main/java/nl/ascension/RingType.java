package nl.ascension;

import net.minecraft.world.BossEvent.BossBarColor;

/** Alle krachten: eerst de tien ringen (in de volgorde van de bewakers), dan de vijf fusies van twee ringen en de Eerste Drager. */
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
    ETERNITY  (0xFFC94A, 0xFFFFFF, 1024,17, 1.55F,  130, 170, 14, 45, BossBarColor.YELLOW, 104, 110, 116, 122, 128, 146),
    //         ring + ring        kleur A   kleur B   skill duur straal  impact-ticks
    DELUGE    (STORM, TIDE,       0x35BFFF, 0xDCFFFF, 150, 176, 15,  96, 104, 112, 120, 128, 150),
    FIRESTORM (FLAME, WIND,       0xFF6A1E, 0xFFE28A, 190, 182, 14,  70, 84, 98, 112, 126, 148),
    GLACIER   (FROST, STONE,      0x7CC8FF, 0xFFF0CF, 215, 172, 16, 102, 112, 142),
    ECLIPSE   (SUN, SHADOW,       0xFFB63A, 0xC9A2FF, 290, 186, 16,  98, 104, 110, 116, 122, 128, 154),
    ENDTIME   (VOID, ETERNITY,    0xD46BFF, 0xFFE9B0, 390, 206, 18, 154, 162, 170, 182),
    /** De geheime elfde bewaker. Per fase zijn al zijn levens terug. */
    FIRST     (0xFFE2A0, 0xFFFFFF, 700, 18, 1.60F,  160, 220, 15, 60, BossBarColor.WHITE,  196);

    private static final RingType[] EVERY = values();
    /** Alleen de tien ringen. */
    public static final RingType[] ALL = java.util.Arrays.copyOf(EVERY, 10);
    /** De tien bewakers en de Eerste Drager. */
    public static final RingType[] BOSSES = java.util.Arrays.copyOf(EVERY, 11);

    static {
        BOSSES[10] = FIRST;
    }

    public final int colorA, colorB, health, damage, skillDamage, duration, radius, cooldown;
    public final float scale;
    public final BossBarColor bar;
    public final int[] impacts;
    /** De twee ringen waaruit een fusie bestaat; anders null. */
    public final RingType left, right;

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
        this.left = this.right = null;
    }

    RingType(RingType left, RingType right, int colorA, int colorB, int skillDamage, int duration, int radius, int... impacts) {
        this.colorA = colorA;
        this.colorB = colorB;
        this.health = this.damage = this.cooldown = 0;
        this.scale = 1;
        this.skillDamage = skillDamage;
        this.duration = duration;
        this.radius = radius;
        this.bar = BossBarColor.WHITE;
        this.impacts = impacts;
        this.left = left;
        this.right = right;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static RingType of(int i) {
        return EVERY[Math.floorMod(i, EVERY.length)];
    }

    public boolean fused() {
        return left != null;
    }

    /** Plaats in BOSSES en in de lijst met bewakers. */
    public int boss() {
        return this == FIRST ? 10 : ordinal();
    }

    /** De fusie waar deze ring in zit; elke ring heeft er precies één. */
    public RingType fusion() {
        for (RingType r : EVERY) if (r.fused() && (r.left == this || r.right == this)) return r;
        return null;
    }

    /** De ring die met deze ring samensmelt. */
    public RingType partner() {
        RingType f = fusion();
        return f == null ? null : f.left == this ? f.right : f.left;
    }

    /** De laatste klap is de zwaarste: die telt voor drie delen mee, de rest voor één. */
    public float share(int impact) {
        float total = impacts.length + 2;
        return impact == impacts.length - 1 ? 3 / total : 1 / total;
    }
}
