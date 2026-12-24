package dev.chromastudio.core.card;

import java.util.Arrays;

final class ReedSolomon {
    private ReedSolomon() {}

    static final int LONGEST = 255;
    private static final int FIELD = 0x11D;
    private static final int[] POWER = new int[2 * LONGEST], LOG = new int[LONGEST + 1];

    static {
        for (int i = 0, v = 1; i < LONGEST; i++) {
            POWER[i] = POWER[i + LONGEST] = v;
            LOG[v] = i;
            v <<= 1;
            if (v > LONGEST) v ^= FIELD;
        }
    }

    private static int times(int a, int b) {
        return a == 0 || b == 0 ? 0 : POWER[LOG[a] + LOG[b]];
    }

    private static int over(int a, int b) {
        return a == 0 ? 0 : POWER[LOG[a] + LONGEST - LOG[b]];
    }

    static byte[] parity(byte[] data, int count) {
        int[] generator = {1};
        for (int i = 0; i < count; i++) {
            int[] next = new int[generator.length + 1];
            for (int j = 0; j < generator.length; j++) {
                next[j] ^= generator[j];
                next[j + 1] ^= times(generator[j], POWER[i]);
            }
            generator = next;
        }
        int[] rest = new int[data.length + count];
        for (int i = 0; i < data.length; i++) rest[i] = data[i] & 0xFF;
        for (int i = 0; i < data.length; i++) {
            int lead = rest[i];
            if (lead != 0) for (int j = 1; j < generator.length; j++) rest[i + j] ^= times(generator[j], lead);
        }
        byte[] out = new byte[count];
        for (int i = 0; i < count; i++) out[i] = (byte) rest[data.length + i];
        return out;
    }

    static boolean repair(byte[] word, int parity) {
        int n = word.length;
        int[] syndromes = syndromes(word, parity);
        if (Arrays.stream(syndromes).allMatch(s -> s == 0)) return true;

        int[] locator = {1}, before = {1};
        int errors = 0, since = 1, scale = 1;
        for (int i = 0; i < parity; i++) {
            int gap = syndromes[i];
            for (int j = 1; j <= errors && j < locator.length; j++) gap ^= times(locator[j], syndromes[i - j]);
            if (gap == 0) {
                since++;
                continue;
            }
            int[] next = Arrays.copyOf(locator, Math.max(locator.length, before.length + since));
            for (int j = 0; j < before.length; j++) next[j + since] ^= times(over(gap, scale), before[j]);
            if (2 * errors <= i) {
                errors = i + 1 - errors;
                before = locator;
                scale = gap;
                since = 1;
            } else {
                since++;
            }
            locator = next;
        }
        if (2 * errors > parity) return false;

        int[] evaluator = new int[parity];
        for (int i = 0; i < parity; i++)
            for (int j = 0; j <= i && j < locator.length; j++) evaluator[i] ^= times(locator[j], syndromes[i - j]);
        int found = 0;
        for (int at = 0; at < n; at++) {
            int inverse = (LONGEST - (n - 1 - at)) % LONGEST;
            if (value(locator, inverse) != 0) continue;
            int slope = 0;
            for (int j = 1; j < locator.length; j += 2) slope ^= times(locator[j], POWER[inverse * (j - 1) % LONGEST]);
            if (slope == 0) return false;
            word[at] ^= (byte) times(POWER[(n - 1 - at) % LONGEST], over(value(evaluator, inverse), slope));
            found++;
        }
        return found == errors && Arrays.stream(syndromes(word, parity)).allMatch(s -> s == 0);
    }

    private static int value(int[] polynomial, int log) {
        int sum = 0;
        for (int j = 0; j < polynomial.length; j++) sum ^= times(polynomial[j], POWER[log * j % LONGEST]);
        return sum;
    }

    private static int[] syndromes(byte[] word, int parity) {
        int[] out = new int[parity];
        for (int i = 0; i < parity; i++) {
            int sum = 0;
            for (byte b : word) sum = times(sum, POWER[i]) ^ b & 0xFF;
            out[i] = sum;
        }
        return out;
    }
}
