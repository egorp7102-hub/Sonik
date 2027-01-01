package dev.aura;

/** Готовые образы: вся косметика одной кнопкой. */
public final class Outfits {
    static final String[] NAMES = {"свой", "новогодний", "ангел", "демон", "огненный дракон", "король", "пчёлка", "панда", "сакура", "без всего"};
    // шляпа, крылья, нимб/аура/след, плащ, за спиной, хвост, питомец, облако
    private static final int[][] SETS = {
            {},
            {6, 7, 3, 5, 4, 0, 1, 1},
            {9, 1, 2, 0, 0, 0, 0, 0},
            {5, 2, 2, 2, 0, 1, 0, 0},
            {20, 10, 3, 0, 0, 8, 6, 0},
            {2, 13, 2, 4, 2, 0, 0, 0},
            {33, 19, 0, 0, 0, 0, 10, 0},
            {32, 0, 0, 2, 1, 0, 9, 0},
            {23, 20, 3, 0, 0, 0, 8, 0},
            {0, 0, 0, 0, 0, 0, 0, 0}};

    private Outfits() {
    }

    static int current(Config c) {
        int[] now = {c.hat, c.wings, c.cosmetic, c.cape, c.back, c.tail, c.petType, c.snowCloud ? 1 : 0};
        for (int i = 1; i < SETS.length; i++) {
            if (java.util.Arrays.equals(SETS[i], now)) return i;
        }
        return 0;
    }

    static void apply(Config c, int index) {
        int[] set = SETS[Math.max(1, Math.floorMod(index, SETS.length))];
        c.hat = set[0];
        c.wings = set[1];
        c.cosmetic = set[2];
        c.cape = set[3];
        c.back = set[4];
        c.tail = set[5];
        c.petType = set[6];
        c.snowCloud = set[7] == 1;
    }
}
