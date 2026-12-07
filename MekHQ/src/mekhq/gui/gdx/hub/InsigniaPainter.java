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

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

import jakarta.annotation.Nullable;
import megamek.logging.MMLogger;
import mekhq.gui.gdx.hub.InsigniaDesign.Border;
import mekhq.gui.gdx.hub.InsigniaDesign.Shape;

/** Paints an {@link InsigniaDesign} with Java2D, off the GPU thread; any thread may paint. */
final class InsigniaPainter {
    private static final MMLogger LOGGER = MMLogger.create(InsigniaPainter.class);

    /** The monogram's face, in MekHQ's fonts. */
    private static final File MONOGRAM_FONT = new File("data/fonts/Roboto/Roboto-CondensedMedium.ttf");
    /** How large the emblem is, as a share of the insignia. */
    private static final float EMBLEM = 0.56f;
    /** How many stripes a paly or barry field has, and how many squares a side a checky one. */
    private static final int STRIPES = 6;
    private static final int CHECKS = 4;

    private static final Map<String, Optional<BufferedImage>> MASKS = new ConcurrentHashMap<>();
    private static volatile @Nullable Font monogramFont;

    private InsigniaPainter() {
    }

    /** {@code design} painted {@code size} pixels square on a clear ground. */
    static BufferedImage paint(InsigniaDesign design, int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.scale(size, size);
            // Each part is filled as a shape of its own, not clipped, so its edges are smoothed as the outline's are
            // and nothing of the field shows past the border
            java.awt.Shape outline = outline(design.shape());
            float width = borderWidth(design.border());
            Area field = new Area(outline);
            if (width > 0) {
                g.setColor(colour(design.borderColour()));
                g.fill(outline);
                field.subtract(band(outline, width));
            }
            g.setColor(colour(design.field()));
            g.fill(field);
            java.awt.Shape split = division(design.division());
            if (split != null) {
                Area second = new Area(field);
                second.intersect(new Area(split));
                g.setColor(colour(design.second()));
                g.fill(second);
            }
            trim(g, design, outline);
            charge(g, design, size);
        } finally {
            g.dispose();
        }
        return image;
    }

    /** The shape's outline in a unit square, y down. */
    static java.awt.Shape outline(Shape shape) {
        return switch (shape) {
            case ROUNDEL -> new Ellipse2D.Float(0.04f, 0.04f, 0.92f, 0.92f);
            case OVAL -> new Ellipse2D.Float(0.15f, 0.03f, 0.70f, 0.94f);
            case SQUARE -> new Rectangle2D.Float(0.09f, 0.09f, 0.82f, 0.82f);
            case BANNER -> new Rectangle2D.Float(0.03f, 0.19f, 0.94f, 0.62f);
            case TRIANGLE -> polygon(0.04, 0.08, 0.96, 0.08, 0.5, 0.95);
            case SWALLOWTAIL -> polygon(0.03, 0.19, 0.97, 0.19, 0.80, 0.5, 0.97, 0.81, 0.03, 0.81);
            case KITE -> {
                Path2D.Float path = new Path2D.Float();
                path.moveTo(0.5, 0.03);
                path.quadTo(0.86, 0.05, 0.85, 0.33);
                path.quadTo(0.80, 0.66, 0.5, 0.97);
                path.quadTo(0.20, 0.66, 0.15, 0.33);
                path.quadTo(0.14, 0.05, 0.5, 0.03);
                path.closePath();
                yield path;
            }
            case SHIELD -> {
                Path2D.Float path = new Path2D.Float();
                path.moveTo(0.14, 0.05);
                path.lineTo(0.86, 0.05);
                path.lineTo(0.86, 0.50);
                path.quadTo(0.86, 0.80, 0.5, 0.96);
                path.quadTo(0.14, 0.80, 0.14, 0.50);
                path.closePath();
                yield path;
            }
            case HEX -> {
                Path2D.Float path = new Path2D.Float();
                for (int i = 0; i < 6; i++) {
                    double angle = i * Math.PI / 3;
                    double x = 0.5 + 0.47 * Math.cos(angle);
                    double y = 0.5 + 0.47 * Math.sin(angle);
                    if (i == 0) {
                        path.moveTo(x, y);
                    } else {
                        path.lineTo(x, y);
                    }
                }
                path.closePath();
                yield path;
            }
            case LOZENGE -> polygon(0.5, 0.03, 0.93, 0.5, 0.5, 0.97, 0.07, 0.5);
            case PATCH -> {
                double a = 0.07;
                double c = 0.2;
                yield polygon(a + c, a, 1 - a - c, a, 1 - a, a + c, 1 - a, 1 - a - c, 1 - a - c, 1 - a, a + c, 1 - a,
                      a, 1 - a - c, a, a + c);
            }
            case PENNANT -> polygon(0.16, 0.04, 0.84, 0.04, 0.84, 0.96, 0.5, 0.78, 0.16, 0.96);
        };
    }

    /** How far down the shape its emblem sits, as a share of it. */
    private static float middle(Shape shape) {
        return switch (shape) {
            case SHIELD -> 0.43f;
            case PENNANT -> 0.40f;
            case KITE -> 0.38f;
            case TRIANGLE -> 0.37f;
            default -> 0.5f;
        };
    }

    /** The emblem's size in the shape, the narrow ones a little smaller. */
    private static float emblemSize(Shape shape) {
        return switch (shape) {
            case LOZENGE, KITE -> 0.46f;
            case HEX, ROUNDEL, OVAL -> 0.52f;
            case BANNER, SWALLOWTAIL, TRIANGLE -> 0.42f;
            default -> EMBLEM;
        };
    }

    /** The part of the unit square the second colour covers, or null for a plain field. */
    private static @Nullable java.awt.Shape division(InsigniaDesign.Division division) {
        return switch (division) {
            case PLAIN -> null;
            case PALE -> new Rectangle2D.Float(0.5f, 0, 0.5f, 1);
            case FESS -> new Rectangle2D.Float(0, 0.5f, 1, 0.5f);
            case BEND -> polygon(0, 0, 1, 0, 1, 1);
            case QUARTERLY -> {
                Path2D.Float path = new Path2D.Float();
                path.append(new Rectangle2D.Float(0.5f, 0, 0.5f, 0.5f), false);
                path.append(new Rectangle2D.Float(0, 0.5f, 0.5f, 0.5f), false);
                yield path;
            }
            case BEND_SINISTER -> polygon(0, 0, 1, 0, 0, 1);
            case SALTIRE -> {
                Path2D.Float path = polygon(0, 0, 1, 0, 0.5, 0.5);
                path.append(polygon(0, 1, 1, 1, 0.5, 0.5), false);
                yield path;
            }
            case CHEVRON -> polygon(0, 0.78, 0.5, 0.40, 1, 0.78, 1, 1, 0, 1);
            case CHIEF -> new Rectangle2D.Float(0, 0, 1, 0.30f);
            case PALY, BARRY -> {
                Path2D.Float path = new Path2D.Float();
                for (int i = 1; i < STRIPES; i += 2) {
                    float at = (float) i / STRIPES;
                    path.append(division == InsigniaDesign.Division.PALY
                          ? new Rectangle2D.Float(at, 0, 1f / STRIPES, 1)
                          : new Rectangle2D.Float(0, at, 1, 1f / STRIPES), false);
                }
                yield path;
            }
            case CHECKY -> {
                Path2D.Float path = new Path2D.Float();
                for (int row = 0; row < CHECKS; row++) {
                    for (int column = (row + 1) % 2; column < CHECKS; column += 2) {
                        path.append(new Rectangle2D.Float((float) column / CHECKS, (float) row / CHECKS,
                              1f / CHECKS, 1f / CHECKS), false);
                    }
                }
                yield path;
            }
        };
    }

    /** How wide the border's outer band is, from the edge in; 0 for none. */
    private static float borderWidth(Border border) {
        return switch (border) {
            case NONE, INLAY -> 0;
            case HAIRLINE, TRIPLE, RIMMED -> 0.018f;
            case THIN -> 0.035f;
            case DOUBLE, STITCHED -> 0.03f;
            case THICK, TWO_TONE -> 0.07f;
            case STUDDED -> 0.08f;
            case HEAVY -> 0.11f;
        };
    }

    /** Paints what the border has inside its outer band: its inner lines, stitches or studs. */
    private static void trim(Graphics2D g, InsigniaDesign design, java.awt.Shape outline) {
        Color border = colour(design.borderColour());
        switch (design.border()) {
            case DOUBLE -> fill(g, border, ring(outline, 0.065f, 0.087f));
            case TRIPLE -> {
                fill(g, border, ring(outline, 0.038f, 0.054f));
                fill(g, border, ring(outline, 0.074f, 0.09f));
            }
            case INLAY -> fill(g, border, ring(outline, 0.04f, 0.064f));
            case RIMMED -> fill(g, border, ring(outline, 0.042f, 0.088f));
            case TWO_TONE -> fill(g, colour(accent(design)), ring(outline, 0.035f, 0.07f));
            case STITCHED -> fill(g, border, along(outline, 0.062f,
                  new BasicStroke(0.018f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, new float[] { 0.04f,
                        0.024f }, 0)));
            case STUDDED -> fill(g, colour(accent(design)), along(outline, 0.04f,
                  new BasicStroke(0.03f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10, new float[] { 0.0005f,
                        0.075f }, 0)));
            default -> {
            }
        }
    }

    /** A colour set off from the border: the emblem's, else the second, else the field's. */
    private static int accent(InsigniaDesign design) {
        if (design.emblemColour() != design.borderColour()) {
            return design.emblemColour();
        }
        return design.second() != design.borderColour() ? design.second() : design.field();
    }

    private static void fill(Graphics2D g, Color colour, Area area) {
        g.setColor(colour);
        g.fill(area);
    }

    /** The part of {@code outline} between {@code from} and {@code to} in from its edge. */
    private static Area ring(java.awt.Shape outline, float from, float to) {
        Area ring = band(outline, to);
        ring.subtract(band(outline, from));
        return ring;
    }

    /** {@code stroke} drawn along a line {@code depth} in from {@code outline}'s edge. */
    private static Area along(java.awt.Shape outline, float depth, BasicStroke stroke) {
        Area inner = new Area(outline);
        inner.subtract(band(outline, depth));
        Area drawn = new Area(stroke.createStrokedShape(inner));
        drawn.intersect(new Area(outline));
        return drawn;
    }

    /** The part of {@code outline} within {@code depth} of its edge. */
    private static Area band(java.awt.Shape outline, float depth) {
        Area band = new Area(new BasicStroke(2 * depth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
              .createStrokedShape(outline));
        band.intersect(new Area(outline));
        return band;
    }

    /** Draws the monogram, else the emblem, about the shape's middle. */
    private static void charge(Graphics2D g, InsigniaDesign design, int size) {
        float middle = middle(design.shape());
        Color colour = colour(design.emblemColour());
        if (design.lettered()) {
            Font font = monogramFont();
            String text = design.monogram();
            float height = (text.length() < InsigniaDesign.MONOGRAM_LENGTH ? 0.42f : 0.30f)
                  * Math.min(1, emblemSize(design.shape()) / 0.52f);
            GlyphVector glyphs = font.deriveFont(height * size).createGlyphVector(g.getFontRenderContext(), text);
            Rectangle2D bounds = glyphs.getVisualBounds();
            AffineTransform before = g.getTransform();
            g.scale(1.0 / size, 1.0 / size);
            g.setColor(colour);
            g.fill(glyphs.getOutline((float) (size * 0.5 - bounds.getCenterX()),
                  (float) (size * middle - bounds.getCenterY())));
            g.setTransform(before);
            return;
        }
        if (design.emblem() == null) {
            return;
        }
        BufferedImage mask = mask(design.emblem());
        if (mask == null) {
            return;
        }
        float share = emblemSize(design.shape());
        int pixels = Math.max(1, Math.round(share * size));
        BufferedImage tinted = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_ARGB);
        Graphics2D t = tinted.createGraphics();
        try {
            t.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            t.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            t.drawImage(scaled(mask, pixels), 0, 0, null);
            t.setComposite(AlphaComposite.SrcIn);
            t.setColor(colour);
            t.fillRect(0, 0, pixels, pixels);
        } finally {
            t.dispose();
        }
        AffineTransform before = g.getTransform();
        g.scale(1.0 / size, 1.0 / size);
        g.drawImage(tinted, Math.round(size * 0.5f - pixels / 2f), Math.round(size * middle - pixels / 2f), null);
        g.setTransform(before);
    }

    /** {@code mask} scaled to {@code pixels} square, halving first so it does not alias. */
    private static BufferedImage scaled(BufferedImage mask, int pixels) {
        BufferedImage current = mask;
        while (current.getWidth() / 2 >= pixels) {
            current = resized(current, current.getWidth() / 2);
        }
        return current.getWidth() == pixels ? current : resized(current, pixels);
    }

    private static BufferedImage resized(BufferedImage from, int pixels) {
        BufferedImage to = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = to.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(from, 0, 0, pixels, pixels, null);
        } finally {
            g.dispose();
        }
        return to;
    }

    /** The emblem {@code name}'s picture, white on clear; null when there is none such. */
    static @Nullable BufferedImage mask(String name) {
        return MASKS.computeIfAbsent(name, key -> {
            try (InputStream in = InsigniaPainter.class.getResourceAsStream(
                  InsigniaDesign.FOLDER + "emblems/" + key + ".png")) {
                if (in == null) {
                    return Optional.empty();
                }
                BufferedImage read = ImageIO.read(in);
                if (read == null) {
                    return Optional.empty();
                }
                BufferedImage argb = new BufferedImage(read.getWidth(), read.getHeight(),
                      BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = argb.createGraphics();
                g.drawImage(read, 0, 0, null);
                g.dispose();
                return Optional.of(argb);
            } catch (IOException ex) {
                LOGGER.warn("Could not read the emblem {}: {}", key, ex.getMessage());
                return Optional.empty();
            }
        }).orElse(null);
    }

    private static Font monogramFont() {
        Font font = monogramFont;
        if (font == null) {
            try {
                font = Font.createFont(Font.TRUETYPE_FONT, MONOGRAM_FONT);
            } catch (FontFormatException | IOException ex) {
                LOGGER.warn("Could not read the monogram font: {}", ex.getMessage());
                font = new Font(Font.SANS_SERIF, Font.BOLD, 12);
            }
            monogramFont = font;
        }
        return font;
    }

    private static Color colour(int index) {
        return new Color(InsigniaDesign.PALETTE.get(index).rgb());
    }

    private static Path2D.Float polygon(double... points) {
        Path2D.Float path = new Path2D.Float();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) {
            path.lineTo(points[i], points[i + 1]);
        }
        path.closePath();
        return path;
    }
}
