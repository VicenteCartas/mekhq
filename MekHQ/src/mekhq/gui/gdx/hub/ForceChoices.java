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
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import jakarta.annotation.Nullable;
import megamek.client.ratgenerator.AbstractUnitRecord;
import megamek.client.ratgenerator.FactionRecord;
import megamek.client.ratgenerator.ForceDescriptor;
import megamek.client.ratgenerator.ForceNode;
import megamek.client.ratgenerator.ModelRecord;
import megamek.client.ratgenerator.RATGenerator;
import megamek.client.ratgenerator.Ruleset;
import megamek.client.ratgenerator.ShipReroller;
import megamek.client.ratgenerator.TOCNode;
import megamek.client.ratgenerator.UnitReroller;
import megamek.client.ratgenerator.UnitTable;
import megamek.client.ratgenerator.ValueNode;
import megamek.client.ui.Messages;
import megamek.common.units.UnitType;
import megamek.logging.MMLogger;
import mekhq.campaign.universe.commandGeneration.ratgen.RulesetEngineBootstrap;

/**
 * What the force step offers and does, without any screen: the kinds of unit, the sizes and the equipment a faction
 * fields in a year, a force rolled to that order by MegaMek's force generator, and the changes the player makes to it
 * before it is committed. The rolled force is a {@link ForceDescriptor} tree these change in place; read it as a
 * {@link ForceRoster} to show it. Reading the rulesets and rolling take a while: call these off the GPU thread, and
 * from one thread at a time.
 */
final class ForceChoices {
    private static final MMLogger LOGGER = MMLogger.create(ForceChoices.class);

    /** The crews' experience, as the generator reads it. */
    static final int GREEN = 0;
    static final int REGULAR = 1;
    static final int VETERAN = 2;
    static final int ELITE = 3;

    /** The faction rolled for when the force serves one the generator does not know. */
    private static final String MERCENARY = "MERC";

    /** The largest formation on offer: a regiment, a Clan cluster, or the air arm's size short of a regiment. */
    static final int LARGEST = 6;

    /**
     * One choice on offer: {@code token} is what the generator reads, {@code name} what the player reads, and {@code
     * description} what a hint over it says, or null for none.
     */
    record Option(String token, String name, @Nullable String description) {}

    /**
     * What a faction fields in a year, and what is chosen of it: the kinds of unit, the sizes of force and the
     * equipment ratings, each in order from the least to the most. {@code ratings} is empty where the faction's
     * rulesets rate nothing. {@code mostSizes} is the most sizes any kind on offer comes in, and {@code attaches}
     * whether a force of the kind and size chosen takes detachments along when asked.
     */
    record Menu(String faction, int year, List<Option> unitTypes, String unitType, List<Option> sizes, String size,
          List<Option> ratings, @Nullable String rating, int mostSizes, boolean attaches) {}

    /**
     * A formation to roll: its kind, size and rating tokens from a {@link Menu}, the weight class it leans to (null
     * for any), its crews' experience, and whether it takes detachments along.
     */
    record Order(String unitType, String size, @Nullable String rating, @Nullable Integer weight, int experience,
          boolean attachments) {}

    private ForceChoices() {
    }

    /**
     * The key the generator knows the faction coded {@code code} by in {@code year}: the code itself, else the
     * nearest it is a part of ({@code FS.DMM} is {@code FS}'s), else the mercenaries'.
     */
    static String faction(@Nullable String code, int year) {
        RulesetEngineBootstrap.ensureLoaded(year);
        String candidate = code;
        while (candidate != null && !candidate.isBlank()) {
            if (RATGenerator.getInstance().getFaction(candidate) != null
                  && Ruleset.findRuleset(candidate) != null) {
                return candidate;
            }
            int dot = candidate.lastIndexOf('.');
            candidate = dot < 0 ? null : candidate.substring(0, dot);
        }
        return MERCENARY;
    }

    /**
     * What {@code faction} (a key from {@link #faction}) fields in {@code year}, keeping the kind, size and rating
     * asked for where they are still on offer and taking the generator's defaults for the rest. Null asks for the
     * default.
     */
    static Menu menu(String faction, int year, @Nullable String unitType, @Nullable String size,
          @Nullable String rating) {
        RulesetEngineBootstrap.ensureLoaded(year);
        ForceDescriptor probe = probe(faction, year);
        Ruleset ruleset = Ruleset.findRuleset(probe);
        TOCNode toc = Ruleset.findTOCNode(ruleset);

        List<Option> types = unitTypes(toc, ruleset, probe);
        int mostSizes = 0;
        for (Option option : types) {
            probe.setUnitType(unitType(option.token()));
            mostSizes = Math.max(mostSizes, sizes(toc, ruleset, probe).size());
        }
        probe.setUnitType(null);
        String type = pick(types, unitType, ruleset == null ? null : token(ruleset.getDefaultUnitType(probe)));
        probe.setUnitType(unitType(type));

        List<Option> sizes = sizes(toc, ruleset, probe);
        String chosenSize = sizes.isEmpty() ? "" : pick(sizes, size,
              ruleset == null ? null : ruleset.getDefaultEschelon(probe));
        size(probe, chosenSize);

        List<Option> ratings = ratings(toc, probe);
        String chosenRating = ratings.isEmpty() ? null : pick(ratings, rating,
              ruleset == null ? null : ruleset.getDefaultRating(probe));
        if (chosenRating != null) {
            probe.setRating(chosenRating);
        }
        boolean attaches = attaches(ruleset, probe, chosenSize);
        return new Menu(faction, year, types, type, sizes, chosenSize, ratings, chosenRating, mostSizes, attaches);
    }

    /** Rolls a force for {@code faction} in {@code year} to {@code order}: the root of its descriptor tree. */
    static ForceDescriptor roll(String faction, int year, Order order) {
        RulesetEngineBootstrap.ensureLoaded(year);
        ForceDescriptor root = probe(faction, year);
        root.setUnitType(unitType(order.unitType()));
        size(root, order.size());
        if (order.rating() != null) {
            root.setRating(order.rating());
        }
        root.setWeightClass(order.weight());
        root.setExperience(order.experience());
        root.setAttachments(order.attachments());
        root.setDropshipPct(0);
        long started = System.nanoTime();
        Ruleset.findRuleset(root).processRoot(root, null);
        LOGGER.info("[NewCampaign][Force] rolled {} {} {} {} in {} ms", faction, year, order.unitType(), order.size(),
              (System.nanoTime() - started) / 1_000_000);
        return root;
    }

    /**
     * Draws again what {@code node} holds: a unit in its place, a ship with what it carries, or every unit of a
     * formation in turn. Each keeps its pilot and comes back into the force. The number of units that changed: 0 when
     * nothing else fits.
     */
    static int reroll(ForceDescriptor node) {
        int changed = 0;
        if (node.getEntity() != null) {
            if (ShipReroller.isShip(node)) {
                // What it carries comes with the ship drawn
                if (ShipReroller.reroll(node) == null) {
                    return 0;
                }
                include(node, true);
                return 1;
            }
            if (UnitReroller.whyNotRerollable(node) == null && UnitReroller.reroll(node) != null) {
                include(node, true);
                changed++;
            }
        }
        for (ForceDescriptor child : children(node)) {
            changed += reroll(child);
        }
        return changed;
    }

    /**
     * Leaves {@code node} and everything under it behind, or takes it along again: a formation left with nothing
     * along is left behind with it, and one with anything taken along again is taken. The number of nodes changed.
     */
    static int include(ForceDescriptor node, boolean included) {
        node.setIncludedRecursively(included);
        int changed = 1;
        for (ForceDescriptor parent = node.getParent(); parent != null; parent = parent.getParent()) {
            if (parent.getEntity() != null) {
                // A carrier stays as it is: what it carries going or staying does not move it
                break;
            }
            boolean any = children(parent).stream().anyMatch(ForceDescriptor::isIncluded);
            if (parent.isIncluded() == any) {
                break;
            }
            parent.setIncluded(any);
            changed++;
        }
        return changed;
    }

    /**
     * The weight classes a formation of the kind {@code unitType} (a token) can lean to, lightest first: none for
     * kinds the generator does not pick by weight, conventional infantry among them.
     */
    static List<Integer> weights(String unitType) {
        Integer type = unitType(unitType);
        if (type != null && type == UnitType.INFANTRY) {
            return List.of();
        }
        return ForceDescriptor.weightClassesFor(type);
    }

    /**
     * The force made of {@code formations}, each rolled on its own: the one formation itself, or a force over them
     * all, a size larger than the largest, that the campaign merges into its company as it would one formation.
     */
    static ForceDescriptor gather(List<ForceDescriptor> formations) {
        if (formations.size() == 1) {
            ForceDescriptor only = formations.get(0);
            only.setParent(null);
            return only;
        }
        ForceDescriptor first = formations.get(0);
        ForceDescriptor force = probe(first.getFaction(), first.getYear());
        force.setRating(first.getRating());
        force.setExperience(first.getExperience());
        int largest = 0;
        boolean any = false;
        for (ForceDescriptor formation : formations) {
            largest = Math.max(largest, formation.getEchelon() == null ? 0 : formation.getEchelon());
            any |= formation.isIncluded();
            force.addSubForce(formation);
        }
        force.setEchelon(largest + 1);
        force.setIncluded(any);
        return force;
    }

    /** What {@code node} holds, its formations and then what is attached to it, in the order the generator made them. */
    static List<ForceDescriptor> children(ForceDescriptor node) {
        List<ForceDescriptor> result = new ArrayList<>(node.getSubForces());
        result.addAll(node.getAttached());
        return result;
    }

    // region Menu

    private static ForceDescriptor probe(String faction, int year) {
        ForceDescriptor probe = new ForceDescriptor();
        probe.setTopLevel(true);
        probe.setYear(year);
        probe.setFaction(faction);
        return probe;
    }

    /**
     * The kinds of unit on offer that come in a size up to {@link #LARGEST}: an Inner Sphere house fields combined
     * arms only as a division.
     */
    private static List<Option> unitTypes(@Nullable TOCNode toc, @Nullable Ruleset ruleset, ForceDescriptor probe) {
        List<Option> all = allUnitTypes(toc, probe);
        List<Option> sized = new ArrayList<>();
        for (Option option : all) {
            probe.setUnitType(unitType(option.token()));
            if (!sizes(toc, ruleset, probe).isEmpty()) {
                sized.add(option);
            }
        }
        probe.setUnitType(null);
        return sized.isEmpty() ? all : sized;
    }

    private static List<Option> allUnitTypes(@Nullable TOCNode toc, ForceDescriptor probe) {
        ValueNode node = toc == null ? null : toc.findUnitTypes(probe);
        if (node == null || node.getContent() == null) {
            return List.of(new Option(token(null), Messages.getString("ForceGeneratorDialog.combined"), null));
        }
        FactionRecord record = RATGenerator.getInstance().getFaction(probe.getFaction());
        List<Option> offered = new ArrayList<>();
        List<Option> stocked = new ArrayList<>();
        for (String entry : node.getContent().split(",")) {
            String name = entry.trim();
            Integer type = name.equals("null") ? null : AbstractUnitRecord.parseUnitType(name);
            Option option = new Option(token(type), type == null ? Messages.getString("ForceGeneratorDialog.combined")
                  : UnitType.getTypeDisplayableName(type), null);
            offered.add(option);
            if (record == null || hasUnits(record, type == null ? UnitType.MEK : type, probe.getYear())) {
                stocked.add(option);
            }
        }
        return stocked.isEmpty() ? offered : stocked;
    }

    private static boolean hasUnits(FactionRecord record, int unitType, int year) {
        return UnitTable.findTable(record, unitType, year, null, new ArrayList<>(), ModelRecord.NETWORK_NONE,
              new ArrayList<>(), new ArrayList<>(), 0).getNumEntries() > 0;
    }

    /** The sizes on offer up to {@link #LARGEST}, from the smallest. */
    private static List<Option> sizes(@Nullable TOCNode toc, @Nullable Ruleset ruleset, ForceDescriptor probe) {
        ValueNode node = toc == null ? null : toc.findEchelons(probe);
        if (node == null || node.getContent() == null || ruleset == null) {
            return List.of();
        }
        List<Option> result = new ArrayList<>();
        for (String entry : node.getContent().split(",")) {
            String token = entry.trim();
            if (echelon(token) > LARGEST) {
                continue;
            }
            String name = echelonName(ruleset, probe, token);
            if (name != null) {
                result.add(new Option(token, name, null));
            }
        }
        Collections.reverse(result);
        return result;
    }

    /** The name of the size {@code token} reads as ("5^", "4+"), or null where no ruleset names it. */
    private static @Nullable String echelonName(Ruleset ruleset, ForceDescriptor probe, String token) {
        int echelon = echelon(token);
        boolean augmented = token.contains("^");
        String name = null;
        for (Ruleset at = ruleset; at != null && name == null; at = at.getParent() == null ? null
              : Ruleset.findRuleset(at.getParent())) {
            ForceNode node = at.findForceNode(probe, echelon, augmented);
            name = node == null ? null : node.getEchelonName();
        }
        if (name == null) {
            return null;
        }
        if (token.endsWith("+")) {
            return Messages.getString("ForceGeneratorDialog.reinforced", name);
        }
        return token.endsWith("-") ? Messages.getString("ForceGeneratorDialog.understrength", name) : name;
    }

    /**
     * Whether a force {@code probe} describes, of size {@code size}, would take detachments along: whether the
     * rulesets attach any at its size or at a size within it.
     */
    private static boolean attaches(@Nullable Ruleset ruleset, ForceDescriptor probe, String size) {
        if (ruleset == null || size.isEmpty()) {
            return false;
        }
        int top = echelon(size);
        boolean augmented = size.contains("^");
        try {
            for (int echelon = top; echelon > 0; echelon--) {
                probe.setEchelon(echelon);
                for (Ruleset at = ruleset; at != null; at = at.getParent() == null ? null
                      : Ruleset.findRuleset(at.getParent())) {
                    ForceNode node = at.findForceNode(probe, echelon, echelon == top && augmented);
                    if (node != null) {
                        if (node.attaches(probe)) {
                            return true;
                        }
                        break;
                    }
                }
            }
            return false;
        } finally {
            size(probe, size);
        }
    }

    /** The equipment ratings on offer, from the worst. */
    private static List<Option> ratings(@Nullable TOCNode toc, ForceDescriptor probe) {
        ValueNode node = toc == null ? null : toc.findRatings(probe);
        if (node == null || node.getContent() == null || node.getContent().isBlank()) {
            return List.of();
        }
        List<Option> result = new ArrayList<>();
        for (String entry : node.getContent().split(",")) {
            String[] parts = entry.trim().split(":", 2);
            String description = parts.length > 1 ? parts[1] : Messages.getString(
                  "ForceGeneratorDialog.rating." + parts[0]);
            if (description.startsWith("!")) {
                description = null;
            }
            result.add(new Option(parts[0], parts[0], description));
        }
        Collections.reverse(result);
        return result;
    }

    private static String pick(List<Option> options, @Nullable String asked, @Nullable String fallback) {
        for (String wanted : new String[] { asked, fallback }) {
            if (wanted != null && options.stream().anyMatch(option -> option.token().equals(wanted))) {
                return wanted;
            }
        }
        return options.isEmpty() ? "" : options.get(0).token();
    }

    // endregion Menu

    // region Tokens

    /** The token of unit type {@code unitType}, null for combined arms. */
    static String token(@Nullable Integer unitType) {
        return Objects.toString(unitType, "null");
    }

    /** The unit type token {@code token} names, null for combined arms. */
    static @Nullable Integer unitType(String token) {
        return token == null || token.equals("null") || token.isBlank() ? null : Integer.valueOf(token);
    }

    /** The echelon size token {@code token} ("5^", "4+") reads as. */
    static int echelon(String token) {
        String digits = token.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? 0 : Integer.parseInt(digits);
    }

    private static void size(ForceDescriptor descriptor, String token) {
        if (token.isEmpty()) {
            return;
        }
        descriptor.setEchelon(echelon(token));
        descriptor.setAugmented(token.contains("^"));
        descriptor.setSizeMod(token.endsWith("+") ? 1 : token.endsWith("-") ? -1 : 0);
    }

    // endregion Tokens
}
