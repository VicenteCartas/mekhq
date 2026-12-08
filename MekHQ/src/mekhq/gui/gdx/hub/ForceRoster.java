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
import java.util.Map;

import jakarta.annotation.Nullable;
import megamek.client.ratgenerator.CrewDescriptor;
import megamek.client.ratgenerator.FactionRecord;
import megamek.client.ratgenerator.ForceDescriptor;
import megamek.client.ratgenerator.RATGenerator;
import megamek.client.ratgenerator.ShipReroller;
import megamek.client.ratgenerator.UnitReroller;
import megamek.common.compute.Compute;
import megamek.common.units.Entity;
import megamek.common.units.UnitType;
import mekhq.campaign.universe.commandGeneration.CommandGenerationOptions;
import mekhq.campaign.universe.commandGeneration.ratgen.ForceDescriptorWalker;
import mekhq.campaign.universe.commandGeneration.ratgen.FormationNamer;
import mekhq.campaign.universe.enums.ForceNamingMethod;

/**
 * A rolled force as the force step shows it, read once from its {@link ForceDescriptor} tree after each change: its
 * formations by the names the campaign will give them, its units and their pilots, and what is taken along. Read on
 * the thread that changes the tree; shown on any, as nothing here changes after.
 */
final class ForceRoster {
    /** How much of a formation, or of a unit and what it carries, goes along. */
    enum Along {
        ALL, SOME, NONE
    }

    /**
     * A unit: its design, its battle value and weight, how many crew it needs, its kind, its weight class, and its
     * pilot with their skills; {@code combat} is false for the ships that carry the force.
     */
    record Unit(String chassis, String model, int bv, double tons, int crew, int unitType, int weightClass,
          @Nullable String pilot, int gunnery, int piloting, boolean combat, boolean rerollable, Entity entity) {
        /** Chassis and model, as the force lists it. */
        String design() {
            return model == null || model.isBlank() ? chassis : chassis + " " + model;
        }
    }

    /** A formation, or a unit, in the force. */
    static final class Node {
        /** The descriptor this was read from: a key, to be read or changed only where the tree is. */
        final ForceDescriptor descriptor;
        final String name;
        final @Nullable String echelonName;
        final @Nullable Integer unitType;
        final int echelon;
        final boolean augmented;
        final @Nullable Unit unit;
        final @Nullable String commander;
        /** The commander's rank, as their faction calls it, or null when they have none. */
        final @Nullable String title;
        final List<Node> children = new ArrayList<>();
        @Nullable Node parent;
        final int depth;
        /** Whether it is attached to its parent, as an air wing or a carrier is, rather than one of its parts. */
        final boolean attached;
        Along along;
        /** The units in it, itself included, and how many go along and their battle value. */
        int units;
        int unitsAlong;
        int bvAlong;

        private Node(ForceDescriptor descriptor, String name, int depth, boolean attached, @Nullable Unit unit,
              boolean gathered) {
            this.descriptor = descriptor;
            this.name = name;
            this.depth = depth;
            this.attached = attached;
            this.unit = unit;
            // A force gathered over formations rolled apart has no size of its own in the faction's tables
            echelonName = gathered ? null : descriptor.findEschelonName();
            unitType = descriptor.getUnitType();
            echelon = descriptor.getEchelon() == null ? 0 : descriptor.getEchelon();
            augmented = descriptor.isAugmented();
            CrewDescriptor co = descriptor.getCo();
            commander = co == null || co.getName() == null || co.getName().isBlank() ? null : co.getName();
            String rank = co == null ? null : co.getTitle();
            title = rank == null || rank.isBlank() ? null : rank;
        }

        boolean isUnit() {
            return unit != null;
        }

        /** The units in it, itself first if it is one, in the order of the tree. */
        List<Node> units() {
            List<Node> result = new ArrayList<>();
            collect(this, result);
            return result;
        }

        private static void collect(Node node, List<Node> into) {
            if (node.isUnit()) {
                into.add(node);
            }
            node.children.forEach(child -> collect(child, into));
        }
    }

    final Node root;
    final boolean clan;
    /** Whether the root gathers formations rolled apart, rather than being one formation rolled whole. */
    final boolean gathered;
    final int combatUnits;
    final int combatBv;
    final int people;
    private final List<Node> units;

    private ForceRoster(Node root, boolean clan, boolean gathered) {
        this.root = root;
        this.clan = clan;
        this.gathered = gathered;
        units = Collections.unmodifiableList(root.units());
        int count = 0;
        int bv = 0;
        int crew = 0;
        for (Node node : units) {
            if (node.along == Along.NONE || !node.descriptor.isIncluded()) {
                continue;
            }
            crew += node.unit.crew();
            if (node.unit.combat()) {
                count++;
                bv += node.unit.bv();
            }
        }
        combatUnits = count;
        combatBv = bv;
        people = crew;
    }

    /** Every unit, in the order of the tree. */
    List<Node> units() {
        return units;
    }

    /**
     * Reads the force rolled under {@code root}, its top formation named {@code name} as the campaign will name it
     * after the company. {@code battleValues} keeps each unit's battle value between reads, as working it out takes a
     * while.
     */
    static ForceRoster read(ForceDescriptor root, String name, Map<Entity, Integer> battleValues) {
        return read(root, name, battleValues, false);
    }

    /**
     * Reads the force as {@link #read(ForceDescriptor, String, Map)} does; {@code gathered} when {@code root} gathers
     * formations rolled apart, as {@link ForceChoices#gather} makes.
     */
    static ForceRoster read(ForceDescriptor root, String name, Map<Entity, Integer> battleValues, boolean gathered) {
        return read(root, name, battleValues, gathered, new CommandGenerationOptions().getForceNamingMethod());
    }

    /**
     * Reads the force as {@link #read(ForceDescriptor, String, Map, boolean)} does, its formations named by
     * {@code naming}.
     */
    static ForceRoster read(ForceDescriptor root, String name, Map<Entity, Integer> battleValues, boolean gathered,
          ForceNamingMethod naming) {
        CommandGenerationOptions options = new CommandGenerationOptions();
        FormationNamer namer = new FormationNamer(naming, List.of());
        namer.setAlwaysNumberRegiments(options.isAlwaysNumberRegiments());
        Map<ForceDescriptor, String> names = ForceDescriptorWalker.previewNames(root, namer);
        Node top = node(root, null, 0, names, name, battleValues, gathered);
        FactionRecord faction = RATGenerator.getInstance().getFaction(root.getFaction());
        return new ForceRoster(top, faction != null && faction.isClan(), gathered);
    }

    private static Node node(ForceDescriptor descriptor, @Nullable Node parent, int depth,
          Map<ForceDescriptor, String> names, @Nullable String rootName, Map<Entity, Integer> battleValues,
          boolean gathered) {
        Unit unit = descriptor.getEntity() == null ? null : unit(descriptor, battleValues);
        String name = rootName != null && !rootName.isBlank() ? rootName : names.get(descriptor);
        if (name == null || name.isBlank()) {
            name = unit != null ? unit.design() : descriptor.parseName();
        }
        if (name == null || name.isBlank()) {
            name = descriptor.findEschelonName() == null ? "" : descriptor.findEschelonName();
        }
        boolean attached = descriptor.getParent() != null && descriptor.getParent().getAttached().contains(descriptor);
        Node node = new Node(descriptor, name, depth, attached, unit, gathered);
        node.parent = parent;
        for (ForceDescriptor child : ForceChoices.children(descriptor)) {
            node.children.add(node(child, node, depth + 1, names, null, battleValues, false));
        }
        int units = unit == null ? 0 : 1;
        int along = unit != null && descriptor.isIncluded() ? 1 : 0;
        int bv = along == 1 ? unit.bv() : 0;
        for (Node child : node.children) {
            units += child.units;
            along += child.unitsAlong;
            bv += child.bvAlong;
        }
        node.units = units;
        node.unitsAlong = along;
        node.bvAlong = bv;
        node.along = along == 0 ? Along.NONE : along == units ? Along.ALL : Along.SOME;
        return node;
    }

    private static Unit unit(ForceDescriptor descriptor, Map<Entity, Integer> battleValues) {
        Entity entity = descriptor.getEntity();
        int bv = battleValues.computeIfAbsent(entity, Entity::calculateBattleValue);
        CrewDescriptor co = descriptor.getCo();
        int type = entity.getUnitType();
        boolean combat = type != UnitType.DROPSHIP && type != UnitType.JUMPSHIP && type != UnitType.WARSHIP
              && type != UnitType.SPACE_STATION;
        return new Unit(entity.getChassis(), entity.getModel(), bv, entity.getWeight(), Compute.getFullCrewSize(entity),
              type, entity.getWeightClass(), co == null ? null : co.getName(), co == null ? -1 : co.getGunnery(),
              co == null ? -1 : co.getPiloting(), combat,
              UnitReroller.whyNotRerollable(descriptor) == null || ShipReroller.isShip(descriptor),
              entity);
    }
}
