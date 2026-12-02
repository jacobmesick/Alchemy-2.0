/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * Improved Perlin noise (Ken Perlin, 2002) for Alchemy 2.0 brushes:
 * smooth random values from -1 to 1 that change gently over space and time.
 */
public final class AlcNoise {

    private static final int[] P = new int[512];

    static {
        int[] perm = new int[256];
        for (int i = 0; i < 256; i++) {
            perm[i] = i;
        }
        java.util.Random r = new java.util.Random(1987);
        for (int i = 255; i > 0; i--) {
            int j = r.nextInt(i + 1);
            int t = perm[i];
            perm[i] = perm[j];
            perm[j] = t;
        }
        for (int i = 0; i < 512; i++) {
            P[i] = perm[i & 255];
        }
    }

    private AlcNoise() {
    }

    /** 3D noise, roughly -1..1 */
    public static float noise(double x, double y, double z) {
        int X = fastFloor(x) & 255, Y = fastFloor(y) & 255, Z = fastFloor(z) & 255;
        x -= Math.floor(x);
        y -= Math.floor(y);
        z -= Math.floor(z);
        double u = fade(x), v = fade(y), w = fade(z);
        int A = P[X] + Y, AA = P[A] + Z, AB = P[A + 1] + Z;
        int B = P[X + 1] + Y, BA = P[B] + Z, BB = P[B + 1] + Z;
        return (float) lerp(w,
                lerp(v, lerp(u, grad(P[AA], x, y, z), grad(P[BA], x - 1, y, z)),
                lerp(u, grad(P[AB], x, y - 1, z), grad(P[BB], x - 1, y - 1, z))),
                lerp(v, lerp(u, grad(P[AA + 1], x, y, z - 1), grad(P[BA + 1], x - 1, y, z - 1)),
                lerp(u, grad(P[AB + 1], x, y - 1, z - 1), grad(P[BB + 1], x - 1, y - 1, z - 1))));
    }

    /** Fractal noise: several octaves added together, roughly -1..1 */
    public static float fbm(double x, double y, double z, int octaves) {
        float sum = 0, amp = 1, norm = 0;
        for (int o = 0; o < octaves; o++) {
            sum += amp * noise(x, y, z);
            norm += amp;
            amp *= 0.5f;
            x *= 2;
            y *= 2;
            z *= 1.5;
        }
        return sum / norm;
    }

    private static int fastFloor(double x) {
        int i = (int) x;
        return x < i ? i - 1 : i;
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    private static double grad(int hash, double x, double y, double z) {
        int h = hash & 15;
        double u = h < 8 ? x : y, v = h < 4 ? y : h == 12 || h == 14 ? x : z;
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }
}
