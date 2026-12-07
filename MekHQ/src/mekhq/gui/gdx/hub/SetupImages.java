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

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.Disposable;
import jakarta.annotation.Nullable;
import megamek.common.util.ImageUtil;
import megamek.logging.MMLogger;

/**
 * Pictures for the new-campaign flow, decoded and fitted on a thread of their own, as the art is large, and made into
 * textures on the GPU thread each frame ({@link #upload}). The textures are the loader's, freed with it.
 */
final class SetupImages implements Disposable {
    private static final MMLogger LOGGER = MMLogger.create(SetupImages.class);

    /** How much larger than its emblem an emblem's glow is on each side, as a share of the emblem's size. */
    static final float GLOW_PAD = 1 / 3f;

    private record Upload(Pixmap pixmap, boolean mipmapped, Consumer<Texture> loaded) { }

    private final ExecutorService worker = Executors.newSingleThreadExecutor(work -> {
        Thread thread = new Thread(work, "New campaign pictures");
        thread.setDaemon(true);
        return thread;
    });
    private final Queue<Upload> uploads = new ConcurrentLinkedQueue<>();
    // GPU thread only
    private final List<Texture> textures = new ArrayList<>();
    private volatile boolean disposed;
    /** Pictures asked for and not yet decoded. */
    private final AtomicInteger decoding = new AtomicInteger();

    /**
     * Any thread: decodes pictures with {@code decode} on the loader's thread and hands their textures to
     * {@code loaded}, one each and in order, on the GPU thread; mipmapped to draw small without shimmer. Nothing when
     * they cannot be read.
     */
    void load(Supplier<List<Pixmap>> decode, boolean mipmapped, List<Consumer<Texture>> loaded) {
        decoding.incrementAndGet();
        worker.execute(() -> {
            if (disposed) {
                return;
            }
            try {
                List<Pixmap> pixmaps = decode.get();
                for (int i = 0; i < pixmaps.size(); i++) {
                    uploads.add(new Upload(pixmaps.get(i), mipmapped, loaded.get(i)));
                }
            } catch (RuntimeException e) {
                LOGGER.warn("A new campaign picture could not be read: {}", e.getMessage());
            } finally {
                decoding.decrementAndGet();
            }
        });
    }

    /** GPU thread: whether every picture asked for is shown, or could not be read. */
    boolean idle() {
        return decoding.get() == 0 && uploads.isEmpty();
    }

    /** GPU thread, every frame: makes the pictures decoded since into textures. */
    void upload() {
        for (Upload upload = uploads.poll(); upload != null; upload = uploads.poll()) {
            Texture texture = new Texture(upload.pixmap(), upload.mipmapped());
            texture.setFilter(upload.mipmapped() ? Texture.TextureFilter.MipMapLinearLinear
                  : Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            upload.pixmap().dispose();
            textures.add(texture);
            upload.loaded().accept(texture);
        }
    }

    /** GPU thread: lets go of {@code texture}, one this made that is no longer drawn. */
    void release(Texture texture) {
        if (textures.remove(texture)) {
            texture.dispose();
        }
    }

    @Override
    public void dispose() {
        disposed = true;
        worker.shutdownNow();
        for (Upload upload = uploads.poll(); upload != null; upload = uploads.poll()) {
            upload.pixmap().dispose();
        }
        textures.forEach(Texture::dispose);
        textures.clear();
    }

    /**
     * The part {@code box} (left, top, right, bottom texels) of the picture in {@code file}, cut to fill
     * {@code width} by {@code height} texels about {@code focus} (0 to 1 across and down the box, the point kept in
     * view) and scaled down to it; one copy for each of {@code grades}, a pair of its color's saturation and its
     * brightness.
     */
    static Supplier<List<Pixmap>> cover(File file, int[] box, float focusX, float focusY, int width, int height,
          float[]... grades) {
        return () -> {
            Pixmap source = new Pixmap(new FileHandle(file));
            Pixmap fitted;
            try {
                int left = Math.max(0, box[0]);
                int top = Math.max(0, box[1]);
                int boxWidth = Math.min(source.getWidth(), box[2]) - left;
                int boxHeight = Math.min(source.getHeight(), box[3]) - top;
                float scale = Math.max(width / (float) boxWidth, height / (float) boxHeight);
                float cutWidth = width / scale;
                float cutHeight = height / scale;
                int x = Math.round(left + (boxWidth - cutWidth) * focusX);
                int y = Math.round(top + (boxHeight - cutHeight) * focusY);
                fitted = shrink(source, x, y, Math.round(cutWidth), Math.round(cutHeight), width, height);
            } finally {
                source.dispose();
            }
            List<Pixmap> graded = new ArrayList<>();
            for (float[] grade : grades) {
                Pixmap copy = new Pixmap(width, height, Pixmap.Format.RGBA8888);
                copy.setBlending(Pixmap.Blending.None);
                copy.drawPixmap(fitted, 0, 0);
                grade(copy, grade[0], grade[1]);
                graded.add(copy);
            }
            fitted.dispose();
            return graded;
        };
    }

    /**
     * The pictures {@code read} draws with AWT, one each and in order: cut to fill {@code width} by {@code height}
     * texels about their middle when {@code cover}, else scaled to fit within it. One that cannot be read is a clear
     * texel, so each still has its own.
     */
    static Supplier<List<Pixmap>> drawn(List<Supplier<java.awt.Image>> read, int width, int height,
          boolean cover) {
        return () -> {
            List<Pixmap> pictures = new ArrayList<>();
            for (Supplier<java.awt.Image> each : read) {
                java.awt.Image image = null;
                try {
                    image = each.get();
                } catch (RuntimeException e) {
                    LOGGER.warn("A new campaign picture could not be drawn: {}", e.getMessage());
                }
                Pixmap source = image == null ? null : pixmap(image);
                if (source == null) {
                    Pixmap clear = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
                    clear.setBlending(Pixmap.Blending.None);
                    clear.drawPixel(0, 0, 0);
                    pictures.add(clear);
                    continue;
                }
                try {
                    int sourceWidth = source.getWidth();
                    int sourceHeight = source.getHeight();
                    if (cover) {
                        float scale = Math.max(width / (float) sourceWidth, height / (float) sourceHeight);
                        int cutWidth = Math.min(sourceWidth, Math.round(width / scale));
                        int cutHeight = Math.min(sourceHeight, Math.round(height / scale));
                        pictures.add(shrink(source, (sourceWidth - cutWidth) / 2, (sourceHeight - cutHeight) / 2,
                              cutWidth, cutHeight, width, height));
                    } else {
                        float scale = Math.min(width / (float) sourceWidth, height / (float) sourceHeight);
                        pictures.add(shrink(source, 0, 0, sourceWidth, sourceHeight,
                              Math.max(1, Math.round(sourceWidth * scale)),
                              Math.max(1, Math.round(sourceHeight * scale))));
                    }
                } finally {
                    source.dispose();
                }
            }
            return pictures;
        };
    }

    /** The texels of an AWT {@code image}, or null when it has no size yet. */
    private static @Nullable Pixmap pixmap(java.awt.Image image) {
        java.awt.image.BufferedImage buffered = ImageUtil.convertToBufferedImage(image);
        if (buffered == null || buffered.getWidth() <= 0 || buffered.getHeight() <= 0) {
            return null;
        }
        int width = buffered.getWidth();
        int height = buffered.getHeight();
        int[] argb = buffered.getRGB(0, 0, width, height, null, 0, width);
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        pixmap.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int pixel = argb[y * width + x];
                pixmap.drawPixel(x, y, (pixel << 8) | (pixel >>> 24));
            }
        }
        return pixmap;
    }

    /**
     * The parts {@code boxes} (left, top, width, height texels each) of the picture in {@code file}, as they are; a
     * part running past the picture is cut at its edge.
     */
    static Supplier<List<Pixmap>> crops(File file, List<int[]> boxes) {
        return () -> {
            Pixmap source = new Pixmap(new FileHandle(file));
            try {
                List<Pixmap> parts = new ArrayList<>();
                for (int[] box : boxes) {
                    Pixmap part = new Pixmap(Math.max(1, box[2]), Math.max(1, box[3]), Pixmap.Format.RGBA8888);
                    part.setBlending(Pixmap.Blending.None);
                    part.drawPixmap(source, 0, 0, box[0], box[1], box[2], box[3]);
                    parts.add(part);
                }
                return parts;
            } finally {
                source.dispose();
            }
        };
    }

    /**
     * The emblem in {@code file} in white, its own alpha kept, at {@code size} texels; and the soft light around it,
     * its alpha blurred over a canvas {@link #GLOW_PAD} of its size larger on each side, to draw under it.
     */
    static Supplier<List<Pixmap>> emblem(File file, int size) {
        return () -> {
            Pixmap source = new Pixmap(new FileHandle(file));
            Pixmap mark;
            try {
                mark = shrink(source, 0, 0, source.getWidth(), source.getHeight(), size, size);
            } finally {
                source.dispose();
            }
            int pad = Math.round(size * GLOW_PAD);
            int canvas = size + 2 * pad;
            float[] alpha = new float[canvas * canvas];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    alpha[(y + pad) * canvas + x + pad] = (mark.getPixel(x, y) & 0xFF) / 255f;
                }
            }
            whiten(mark);
            // Three box blurs about as wide as a Gaussian with a ninth of the emblem's size as its deviation
            int radius = Math.max(1, Math.round(size / 9f));
            for (int pass = 0; pass < 3; pass++) {
                alpha = blur(alpha, canvas, radius, true);
                alpha = blur(alpha, canvas, radius, false);
            }
            Pixmap halo = new Pixmap(canvas, canvas, Pixmap.Format.RGBA8888);
            halo.setBlending(Pixmap.Blending.None);
            for (int y = 0; y < canvas; y++) {
                for (int x = 0; x < canvas; x++) {
                    halo.drawPixel(x, y, Color.rgba8888(1, 1, 1, Math.min(1, alpha[y * canvas + x] * 1.6f)));
                }
            }
            return List.of(mark, halo);
        };
    }

    /**
     * The pictures in {@code layers} drawn over each other in white, their bottoms and left edges lined up, as
     * MekHQ's formation icons stack a formation's mark over its kind of unit; scaled to {@code width} texels across,
     * their shape kept.
     */
    static Supplier<List<Pixmap>> stacked(List<File> layers, int width) {
        return () -> {
            List<Pixmap> read = new ArrayList<>();
            try {
                int canvasWidth = 1;
                int canvasHeight = 1;
                for (File layer : layers) {
                    Pixmap pixmap = new Pixmap(new FileHandle(layer));
                    read.add(pixmap);
                    canvasWidth = Math.max(canvasWidth, pixmap.getWidth());
                    canvasHeight = Math.max(canvasHeight, pixmap.getHeight());
                }
                Pixmap canvas = new Pixmap(canvasWidth, canvasHeight, Pixmap.Format.RGBA8888);
                try {
                    canvas.setBlending(Pixmap.Blending.None);
                    canvas.setColor(0, 0, 0, 0);
                    canvas.fill();
                    canvas.setBlending(Pixmap.Blending.SourceOver);
                    for (Pixmap pixmap : read) {
                        canvas.drawPixmap(pixmap, 0, canvasHeight - pixmap.getHeight());
                    }
                    int height = Math.max(1, Math.round(width * canvasHeight / (float) canvasWidth));
                    Pixmap mark = shrink(canvas, 0, 0, canvasWidth, canvasHeight, width, height);
                    whiten(mark);
                    return List.of(mark);
                } finally {
                    canvas.dispose();
                }
            } finally {
                read.forEach(Pixmap::dispose);
            }
        };
    }

    /** A moving average {@code radius} texels either way across each row, or down each column. */
    private static float[] blur(float[] values, int size, int radius, boolean across) {
        float[] blurred = new float[values.length];
        float width = 2 * radius + 1;
        for (int line = 0; line < size; line++) {
            float sum = 0;
            for (int i = -radius; i <= radius; i++) {
                sum += sample(values, size, line, i, across);
            }
            for (int i = 0; i < size; i++) {
                blurred[across ? line * size + i : i * size + line] = sum / width;
                sum += sample(values, size, line, i + radius + 1, across) - sample(values, size, line, i - radius,
                      across);
            }
        }
        return blurred;
    }

    private static float sample(float[] values, int size, int line, int i, boolean across) {
        if (i < 0 || i >= size) {
            return 0;
        }
        return values[across ? line * size + i : i * size + line];
    }

    /**
     * The part of {@code source} at ({@code x}, {@code y}), {@code width} by {@code height} texels, scaled to
     * {@code toWidth} by {@code toHeight}, halving at most at a time so every texel of the source counts.
     */
    private static Pixmap shrink(Pixmap source, int x, int y, int width, int height, int toWidth, int toHeight) {
        Pixmap current = null;
        int cutX = x;
        int cutY = y;
        int currentWidth = width;
        int currentHeight = height;
        Pixmap from = source;
        while (currentWidth > toWidth * 2 || currentHeight > toHeight * 2) {
            int nextWidth = Math.max(toWidth, currentWidth / 2);
            int nextHeight = Math.max(toHeight, currentHeight / 2);
            Pixmap next = scaled(from, cutX, cutY, currentWidth, currentHeight, nextWidth, nextHeight);
            if (current != null) {
                current.dispose();
            }
            current = next;
            from = next;
            cutX = 0;
            cutY = 0;
            currentWidth = nextWidth;
            currentHeight = nextHeight;
        }
        Pixmap fitted = scaled(from, cutX, cutY, currentWidth, currentHeight, toWidth, toHeight);
        if (current != null) {
            current.dispose();
        }
        return fitted;
    }

    private static Pixmap scaled(Pixmap from, int x, int y, int width, int height, int toWidth, int toHeight) {
        Pixmap to = new Pixmap(toWidth, toHeight, Pixmap.Format.RGBA8888);
        to.setBlending(Pixmap.Blending.None);
        to.setFilter(Pixmap.Filter.BiLinear);
        to.drawPixmap(from, x, y, width, height, 0, 0, toWidth, toHeight);
        return to;
    }

    /** Takes the color of {@code pixmap} towards grey to {@code saturation} and scales its light by {@code light}. */
    private static void grade(Pixmap pixmap, float saturation, float light) {
        for (int y = 0; y < pixmap.getHeight(); y++) {
            for (int x = 0; x < pixmap.getWidth(); x++) {
                int pixel = pixmap.getPixel(x, y);
                float red = (pixel >>> 24) / 255f;
                float green = ((pixel >>> 16) & 0xFF) / 255f;
                float blue = ((pixel >>> 8) & 0xFF) / 255f;
                float grey = 0.299f * red + 0.587f * green + 0.114f * blue;
                pixmap.drawPixel(x, y, Color.rgba8888(channel(grey, red, saturation, light),
                      channel(grey, green, saturation, light), channel(grey, blue, saturation, light), 1));
            }
        }
    }

    private static float channel(float grey, float value, float saturation, float light) {
        return Math.max(0, Math.min(1, (grey + (value - grey) * saturation) * light));
    }

    /** Makes every texel of {@code pixmap} white, keeping its alpha. */
    private static void whiten(Pixmap pixmap) {
        pixmap.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < pixmap.getHeight(); y++) {
            for (int x = 0; x < pixmap.getWidth(); x++) {
                pixmap.drawPixel(x, y, Color.rgba8888(1, 1, 1, (pixmap.getPixel(x, y) & 0xFF) / 255f));
            }
        }
    }
}
