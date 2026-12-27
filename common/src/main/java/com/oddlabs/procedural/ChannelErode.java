package com.oddlabs.procedural;

import org.jspecify.annotations.NonNull;

import java.util.concurrent.atomic.AtomicIntegerArray;

/**
 * A faster, bit-identical version of {@link Channel#erode} / {@link Channel#erodeThermal}.
 * <p>
 * The original loops update the height field in place, row by row, so the iterations can't simply run side by side.
 * They can be pipelined, though: a cell update reads and writes only its own row and the rows next to it, so
 * iteration k may work on row y as soon as iteration k-1 has finished every row up to y+2. Each cell then sees exactly
 * the values the one-thread loop would give it, and the result is the same bit for bit (the same float operations in
 * the same order per cell). The inner loop also reads the rows directly instead of through bounds-checked
 * getPixel/putPixel calls, which already makes the one-thread case several times faster.
 * <p>
 * Large islands (2048 x 2048, hundreds of iterations) go from tens of seconds to a few on a multi-core machine.
 */
final class ChannelErode {
    private ChannelErode() {
    }

    static void erode(float @NonNull [] @NonNull [] p, int width, int height, float talus, int iterations,
            boolean thermal) {
        if (iterations <= 0 || width < 3 || height < 3)
            return;
        int cores = Runtime.getRuntime().availableProcessors();
        // leave a core for the rest of the game (the window keeps drawing the loading screen)
        int threads = Math.min(cores - 1, 8);
        // small maps: one thread is quicker than starting threads and handing rows between them
        if ((long) width * height < 512L * 512L)
            threads = 1;
        erode(p, width, height, talus, iterations, thermal, threads);
    }

    /** As above with a given number of threads (1 = the plain loop). */
    static void erode(float @NonNull [] @NonNull [] p, int width, int height, float talus, int iterations,
            boolean thermal, int threads) {
        if (iterations <= 0 || width < 3 || height < 3)
            return;
        threads = Math.min(threads, iterations);
        if (threads <= 1) {
            for (int k = 0; k < iterations; k++)
                pass(p, width, height, talus, thermal, null, -1);
            return;
        }
        AtomicIntegerArray progress = new AtomicIntegerArray(iterations); // last row done by each iteration
        Thread[] workers = new Thread[threads];
        Throwable[] error = new Throwable[1];
        for (int t = 0; t < threads; t++) {
            int first = t;
            int n = threads;
            workers[t] = new Thread(null, () -> {
                try {
                    for (int k = first; k < iterations; k += n) {
                        pass(p, width, height, talus, thermal, progress, k);
                        progress.set(k, Integer.MAX_VALUE);
                    }
                } catch (Throwable e) {
                    synchronized (error) {
                        error[0] = e;
                    }
                    for (int k = 0; k < iterations; k++)
                        progress.set(k, Integer.MAX_VALUE); // release everyone waiting
                }
            }, "Erode " + t, 1 << 20);
            workers[t].setDaemon(true);
            workers[t].start();
        }
        for (Thread w : workers) {
            try {
                w.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("erosion interrupted", e);
            }
        }
        if (error[0] != null)
            throw new IllegalStateException("erosion failed", error[0]);
    }

    private static void pass(float @NonNull [] @NonNull [] p, int width, int height, float talus, boolean thermal,
            AtomicIntegerArray progress, int k) {
        for (int y = 1; y < height - 1; y++) {
            if (progress != null && k > 0) {
                int need = Math.min(y + 2, height - 2);
                // the previous iteration is a few rows ahead at most: spin, then yield
                for (int spins = 0; progress.get(k - 1) < need; spins++) {
                    if (spins < 1000)
                        Thread.onSpinWait();
                    else
                        Thread.yield();
                }
            }
            float[] row = p[y], up = p[y + 1], down = p[y - 1];
            for (int x = 1; x < width - 1; x++) {
                float h = row[x];
                float d1 = h - up[x];
                float d2 = h - row[x - 1];
                float d3 = h - row[x + 1];
                float d4 = h - down[x];
                int i = 0;
                int j = 0;
                float max_d = 0f;
                if (d1 > max_d) {
                    max_d = d1;
                    j = 1;
                }
                if (d2 > max_d) {
                    max_d = d2;
                    i = -1;
                    j = 0;
                }
                if (d3 > max_d) {
                    max_d = d3;
                    i = 1;
                    j = 0;
                }
                if (d4 > max_d) {
                    max_d = d4;
                    i = 0;
                    j = -1;
                }
                if (thermal ? max_d < talus : max_d > talus)
                    continue;
                max_d *= 0.5f;
                row[x] = row[x] - max_d;
                float[] r2 = j == 0 ? row : j > 0 ? up : down;
                r2[x + i] = r2[x + i] + max_d;
            }
            if (progress != null)
                progress.set(k, y);
        }
    }
}
