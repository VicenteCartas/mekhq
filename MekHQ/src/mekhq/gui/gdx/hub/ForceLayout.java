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

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import jakarta.annotation.Nullable;
import megamek.client.ratgenerator.ForceDescriptor;
import megamek.client.ui.clientGUI.boardview.gpu.GpuMeepleTable;
import megamek.common.board.Coords;

/**
 * Where the force step sets each unit of a rolled force on its table: each formation's units in a cluster, its
 * parts a hex apart, wrapped to fill a table about as wide as it is told. And which formation the table frames at each
 * zoom, and what a click on a piece picks. Arithmetic over a {@link ForceRoster}; any thread.
 */
final class ForceLayout {
    /** Most units a group lines up before it starts another row. */
    private static final int ROW = 6;
    /** What a last line left short costs a layout, over the share of the parts it lacks. */
    private static final double SHORT_LINE = .3;
    /**
     * The share of a block's depth added between its lines, past a hex, so the name under each part clears the pieces
     * standing in the line below when the block fills the table: the hexes shrink as the force grows, the names do not.
     */
    private static final double NAME_ROOM = .06;
    /** The order of battle's formations shown open, without the player opening or closing them: the top two. */
    private static final int OPEN_DEPTH = 2;

    private final Map<ForceRoster.Node, Coords> hexes = new IdentityHashMap<>();
    private final Map<ForceDescriptor, ForceRoster.Node> nodes = new IdentityHashMap<>();

    /** Lays out {@code roster} for a table {@code aspect} times wider than it is deep. */
    ForceLayout(ForceRoster roster, float aspect) {
        arrange(roster.root, aspect).cells.forEach((node, cell) -> hexes.put(node, new Coords(cell[0], cell[1])));
        index(roster.root);
    }

    private void index(ForceRoster.Node node) {
        nodes.put(node.descriptor, node);
        node.children.forEach(this::index);
    }

    /** The hex unit {@code unit} stands on; null for a formation. */
    @Nullable Coords hex(ForceRoster.Node unit) {
        return hexes.get(unit);
    }

    /** The node read from {@code descriptor} in this roster; null when it is not in it. */
    @Nullable ForceRoster.Node node(@Nullable ForceDescriptor descriptor) {
        return descriptor == null ? null : nodes.get(descriptor);
    }

    /** The world rectangle on the table's plane around the hexes of {@code node}'s units; null when it has none. */
    @Nullable Rectangle world(ForceRoster.Node node) {
        float width = GpuMeepleTable.hexWidth();
        float height = GpuMeepleTable.hexHeight();
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (ForceRoster.Node unit : node.units()) {
            Coords hex = hexes.get(unit);
            if (hex == null) {
                continue;
            }
            Vector3 center = GpuMeepleTable.center(hex);
            minX = Math.min(minX, center.x - width / 2);
            maxX = Math.max(maxX, center.x + width / 2);
            minY = Math.min(minY, center.y - height / 2);
            maxY = Math.max(maxY, center.y + height / 2);
        }
        return minX > maxX ? null : new Rectangle(minX, minY, maxX - minX, maxY - minY);
    }

    /**
     * The formations the zoom steps through with {@code selected} chosen: those it is in from the top down, the one it
     * is or is in, then each first formation within, down to one of units only.
     */
    static List<ForceRoster.Node> chain(ForceRoster.Node selected) {
        ForceRoster.Node formation = formation(selected) ? selected : selected.parent;
        List<ForceRoster.Node> chain = new ArrayList<>();
        for (ForceRoster.Node node = formation; node != null; node = node.parent) {
            chain.addFirst(node);
        }
        if (chain.isEmpty()) {
            chain.add(selected);
            return chain;
        }
        for (ForceRoster.Node node = firstFormation(formation); node != null; node = firstFormation(node)) {
            chain.add(node);
        }
        return chain;
    }

    /** The formation the table frames at zoom {@code zoom}, 0 the whole force, with {@code selected} chosen. */
    static ForceRoster.Node focus(ForceRoster.Node selected, int zoom) {
        List<ForceRoster.Node> chain = chain(selected);
        return chain.get(Math.clamp(zoom, 0, chain.size() - 1));
    }

    /**
     * What a click on unit {@code unit} chooses, {@code selected} chosen and {@code focus} framed: the next step in
     * from the choice toward the unit when the choice holds it, else the part of what is framed the unit is in, so
     * clicks go in a step at a time.
     */
    static ForceRoster.Node clicked(ForceRoster.Node selected, ForceRoster.Node focus, ForceRoster.Node unit) {
        List<ForceRoster.Node> path = new ArrayList<>();
        for (ForceRoster.Node node = unit; node != null; node = node.parent) {
            path.addFirst(node);
        }
        int at = path.indexOf(selected);
        if (at >= 0) {
            return path.get(Math.min(at + 1, path.size() - 1));
        }
        return path.get(Math.min(focus.depth + 1, path.size() - 1));
    }

    /** The zoom that frames the formation {@code selected} is or is in, as choosing it in the order of battle does. */
    static int framing(ForceRoster.Node selected) {
        ForceRoster.Node formation = formation(selected) || selected.parent == null ? selected : selected.parent;
        return Math.max(0, chain(formation).indexOf(formation));
    }

    /** Whether {@code node} has formations within, so the order of battle can open and close it. */
    static boolean folds(ForceRoster.Node node) {
        for (ForceRoster.Node child : node.children) {
            if (formation(child)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the order of battle shows the formations within {@code node}, {@code selected} chosen: as the player
     * left it in {@code opened}, else open near the top, along the way in to the choice, and for the choice itself.
     */
    static boolean open(ForceRoster.Node node, ForceRoster.Node selected, Map<ForceDescriptor, Boolean> opened) {
        Boolean left = opened.get(node.descriptor);
        if (left != null) {
            return left;
        }
        if (node.depth < OPEN_DEPTH) {
            return true;
        }
        for (ForceRoster.Node along = selected; along != null; along = along.parent) {
            if (along == node) {
                return true;
            }
        }
        return false;
    }

    /**
     * The rows of the order of battle from {@code root}, {@code selected} chosen: each formation in an open one, and
     * the units of the formation chosen or that the unit chosen is in.
     */
    static List<ForceRoster.Node> listed(ForceRoster.Node root, ForceRoster.Node selected,
          Map<ForceDescriptor, Boolean> opened) {
        ForceRoster.Node holder = formation(selected) ? selected : selected.parent;
        List<ForceRoster.Node> rows = new ArrayList<>();
        list(root, holder, selected, opened, rows);
        return rows;
    }

    private static void list(ForceRoster.Node node, @Nullable ForceRoster.Node holder, ForceRoster.Node selected,
          Map<ForceDescriptor, Boolean> opened, List<ForceRoster.Node> rows) {
        boolean part = formation(node);
        if (part || node.parent == holder) {
            rows.add(node);
        }
        boolean shut = part && !open(node, selected, opened);
        for (ForceRoster.Node child : node.children) {
            if (!shut || !formation(child)) {
                list(child, holder, selected, opened, rows);
            }
        }
    }

    /** Whether {@code node} has parts: a formation, or a unit carrying others. */
    static boolean formation(ForceRoster.Node node) {
        return !node.isUnit() || !node.children.isEmpty();
    }

    private static @Nullable ForceRoster.Node firstFormation(ForceRoster.Node node) {
        ForceRoster.Node attached = null;
        for (ForceRoster.Node child : node.children) {
            if (!child.isUnit() && !child.attached) {
                return child;
            }
            if (!child.isUnit() && attached == null) {
                attached = child;
            }
        }
        return attached;
    }

    /** Units at their cells, column and row from the top left, and the columns and rows they take with their margin. */
    private static final class Block {
        final Map<ForceRoster.Node, int[]> cells = new LinkedHashMap<>();
        int columns;
        int rows;

        void put(Block part, int column, int row) {
            part.cells.forEach((node, cell) -> cells.put(node, new int[] { cell[0] + column, cell[1] + row }));
        }
    }

    /**
     * {@code node} laid out: its own units together first, then each of its formations, those attached last, wrapped
     * into the number of columns that comes closest to {@code aspect}. Each part is laid out for its share of the room,
     * so parts in one line come out wide and parts stacked come out deep, and a last line left short costs a little.
     */
    private static Block arrange(ForceRoster.Node node, float aspect) {
        List<ForceRoster.Node> units = new ArrayList<>();
        List<ForceRoster.Node> parts = new ArrayList<>();
        List<ForceRoster.Node> attached = new ArrayList<>();
        if (node.isUnit()) {
            units.add(node);
        }
        for (ForceRoster.Node child : node.children) {
            if (child.isUnit() && child.children.isEmpty()) {
                units.add(child);
            } else if (child.attached) {
                attached.add(child);
            } else {
                parts.add(child);
            }
        }
        parts.addAll(attached);
        if (parts.isEmpty()) {
            return group(units);
        }
        int count = parts.size() + (units.isEmpty() ? 0 : 1);
        Block best = null;
        double closest = Double.MAX_VALUE;
        for (int columns = 1; columns <= count; columns++) {
            int lines = (count + columns - 1) / columns;
            float share = aspect * lines / columns;
            List<Block> blocks = new ArrayList<>();
            if (!units.isEmpty()) {
                blocks.add(group(units));
            }
            parts.forEach(part -> blocks.add(arrange(part, share)));
            Block block = wrap(blocks, columns, 1);
            int gap = 1 + (int) (block.rows * NAME_ROOM);
            if (gap > 1) {
                block = wrap(blocks, columns, gap);
            }
            double off = Math.abs(Math.log(shape(block) / aspect)) + SHORT_LINE * (lines * columns - count) / count;
            if (off < closest) {
                closest = off;
                best = block;
            }
        }
        return best;
    }

    /**
     * {@code units} in a cluster about as wide as it is deep, a few in a line and never more than {@link #ROW} across.
     * Odd columns sit half a hex lower, so a cluster more than one wide takes another row's room.
     */
    private static Block group(List<ForceRoster.Node> units) {
        int count = units.size();
        int across = count <= 3 ? count : Math.min(ROW, (int) Math.ceil(Math.sqrt(count)));
        Block block = new Block();
        for (int i = 0; i < count; i++) {
            block.cells.put(units.get(i), new int[] { i % across, i / across });
        }
        block.columns = Math.max(1, across);
        block.rows = (int) Math.ceil(count / (double) Math.max(1, across)) + (across > 1 ? 1 : 0);
        return block;
    }

    /** {@code blocks} left to right, {@code columns} to a line and top aligned, a hex apart and lines {@code gap}. */
    private static Block wrap(List<Block> blocks, int columns, int gap) {
        Block result = new Block();
        int column = 0;
        int row = 0;
        int tallest = 0;
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            if (i > 0 && i % columns == 0) {
                row += tallest + gap;
                column = 0;
                tallest = 0;
            }
            result.put(block, column, row);
            result.columns = Math.max(result.columns, column + block.columns);
            tallest = Math.max(tallest, block.rows);
            column += block.columns + 1;
        }
        result.rows = row + tallest;
        return result;
    }

    /** How many times wider than deep {@code block} is on the table. */
    private static double shape(Block block) {
        double width = (block.columns * .75 + .25) * GpuMeepleTable.hexWidth();
        double depth = Math.max(1, block.rows) * GpuMeepleTable.hexHeight();
        return width / depth;
    }
}
