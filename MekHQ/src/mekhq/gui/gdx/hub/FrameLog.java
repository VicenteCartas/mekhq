/*
 * Copyright (C) 2026 The MegaMek Team. All Rights Reserved.
 *
 * This file is part of MekHQ.
 *
 * MekHQ is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version,
 * as published by the Free Software Foundation.
 *
 * MekHQ is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * A copy of the GPL should have been included with this project;
 * if not, see <https://www.gnu.org/licenses/>.
 *
 * NOTICE: The MegaMek organization is a non-profit group of volunteers
 * creating free software for the BattleTech community.
 *
 * MechWarrior, BattleMech, `Mech and AeroTech are registered trademarks
 * of The Topps Company, Inc. All Rights Reserved.
 *
 * Catalyst Game Labs and the Catalyst Game Labs logo are trademarks of
 * InMediaRes Productions, LLC.
 *
 * MechWarrior Copyright Microsoft Corporation. MekHQ was created under
 * Microsoft's "Game Content Usage Rules"
 * <https://www.xbox.com/en-US/developers/rules> and it is not endorsed by or
 * affiliated with Microsoft.
 */
package mekhq.gui.gdx.hub;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;

/**
 * How smoothly an animation played: its frames, the slow ones with the moment they came at and how long its own drawing
 * took on the CPU in them, and the garbage collector's pauses meanwhile; summed up for the log once it ends.
 */
final class FrameLog {
    /** A frame slower than this, in seconds, is a hitch. */
    private static final float HITCH = 1 / 40f;
    /** The most hitches listed. */
    private static final int LISTED = 30;
    /** The animation's seconds whose frame rates are listed. */
    private static final int SECONDS = 32;

    private final StringBuilder hitches = new StringBuilder();
    private final int[] secondFrames = new int[SECONDS];
    private final float[] secondTime = new float[SECONDS];
    private int frames;
    private int slow;
    private float seconds;
    private float slowest;
    private long pausesBefore;
    private long drawStarted;
    private long drawNanos;

    /** Starts over. */
    void start() {
        hitches.setLength(0);
        frames = 0;
        slow = 0;
        seconds = 0;
        slowest = 0;
        drawNanos = 0;
        pausesBefore = pauses();
        Arrays.fill(secondFrames, 0);
        Arrays.fill(secondTime, 0);
    }

    /** A frame came {@code delta} seconds after the last, at {@code moment} in the animation. */
    void frame(float delta, float moment) {
        frames++;
        seconds += delta;
        slowest = Math.max(slowest, delta);
        int second = (int) moment;
        if (second >= 0 && second < SECONDS) {
            secondFrames[second]++;
            secondTime[second] += delta;
        }
        if (delta > HITCH) {
            slow++;
            if (slow <= LISTED) {
                hitches.append(String.format(Locale.ROOT, " %.2fs:%dms(draw %.1fms)", moment,
                      Math.round(delta * 1000), drawNanos / 1e6));
            }
        }
    }

    void drawStarts() {
        drawStarted = System.nanoTime();
    }

    void drawEnds() {
        drawNanos = System.nanoTime() - drawStarted;
    }

    /** What it came to, for the log. */
    String summary() {
        StringBuilder rates = new StringBuilder();
        for (int second = 0; second < SECONDS; second++) {
            if (secondFrames[second] > 0) {
                rates.append(String.format(Locale.ROOT, " %d:%.0f", second, secondFrames[second]
                      / Math.max(secondTime[second], 1e-3f)));
            }
        }
        return String.format(Locale.ROOT, "%d frames in %.2f s (%.0f fps), slowest %d ms, %d over %d ms, %d ms of GC "
              + "pauses;%s; fps each second:%s", frames, seconds, frames / Math.max(seconds, 1e-3f),
              Math.round(slowest * 1000), slow, Math.round(HITCH * 1000), pauses() - pausesBefore,
              hitches.isEmpty() ? " no hitches" : hitches, rates);
    }

    /** The collectors' pauses so far in ms: ZGC's pause beans where it runs, every collector's time otherwise. */
    private static long pauses() {
        long all = 0;
        long paused = 0;
        boolean pauseBeans = false;
        for (GarbageCollectorMXBean collector : ManagementFactory.getGarbageCollectorMXBeans()) {
            long time = Math.max(0, collector.getCollectionTime());
            all += time;
            if (collector.getName().contains("Pauses")) {
                pauseBeans = true;
                paused += time;
            }
        }
        return pauseBeans ? paused : all;
    }
}
