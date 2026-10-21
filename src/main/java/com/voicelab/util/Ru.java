package com.voicelab.util;

/**
 * Склонение существительных по числу: 1 реплика, 2 реплики, 5 реплик, 21 реплика, 11 реплик.
 */
public final class Ru {

    private Ru() {
    }

    /** Число со словом в нужной форме: plural(4, "реплика", "реплики", "реплик") → «4 реплики». */
    public static String plural(int n, String one, String few, String many) {
        int mod100 = Math.abs(n) % 100;
        int mod10 = mod100 % 10;
        String word = mod100 >= 11 && mod100 <= 14 ? many
                : mod10 == 1 ? one
                : mod10 >= 2 && mod10 <= 4 ? few
                : many;
        return n + " " + word;
    }
}
