/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/** Alchemy 2.0 performance counters (shown in the Layers window). */
public final class AlcPerf {

    private static long renders, renderNanos, paints, windowStart = System.currentTimeMillis();
    private static volatile float rendersPerSec, msPerRender, paintsPerSec;

    private AlcPerf() {
    }

    static void render(long nanos) {
        renders++;
        renderNanos += nanos;
        roll();
    }

    static void paint() {
        paints++;
        roll();
    }

    private static void roll() {
        long now = System.currentTimeMillis();
        long dt = now - windowStart;
        if (dt >= 1000) {
            rendersPerSec = renders * 1000f / dt;
            msPerRender = renders == 0 ? 0 : renderNanos / 1e6f / renders;
            paintsPerSec = paints * 1000f / dt;
            renders = renderNanos = paints = 0;
            windowStart = now;
            if (System.getProperty("alchemy.perf") != null) {
                System.out.println(String.format("perf: %.0f full renders/s, %.1f ms each, %.0f repaints/s, %d shapes, %d cached",
                        rendersPerSec, msPerRender, paintsPerSec, Alchemy.canvas == null ? 0 : Alchemy.canvas.shapes.size(),
                        Alchemy.canvas == null ? 0 : Alchemy.canvas.getCachedCount()));
            }
        }
    }

    public static float getRendersPerSecond() {
        return rendersPerSec;
    }

    public static float getMsPerRender() {
        return msPerRender;
    }

    public static float getRepaintsPerSecond() {
        return paintsPerSec;
    }
}
