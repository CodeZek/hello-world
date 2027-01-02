package nl.ascension;

/** Ringlevels 1 tot en met 5. Ervaring komt van skills die je gebruikt en van bewakers die je opnieuw verslaat. */
public final class Levels {
    public static final int MAX = 5;
    /** Ervaring die je voor elk level nodig hebt. */
    private static final int[] NEED = {0, 10, 30, 60, 100};
    static final int CAST = 1, HIT = 2, FUSION = 3, RING = 15, HEART = 20;

    private Levels() {}

    public static int of(int xp) {
        int level = 1;
        while (level < MAX && xp >= NEED[level]) level++;
        return level;
    }

    /** Ervaring waarop dit level begint. */
    public static int start(int level) {
        return NEED[Math.max(1, Math.min(MAX, level)) - 1];
    }

    public static float damage(int level) {
        return 1 + .15F * (level - 1);
    }

    public static float cooldown(int level) {
        return 1 - .10F * (level - 1);
    }
}
