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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.annotation.Nullable;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Planet;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.SourceableValue;
import mekhq.campaign.universe.StarUtil;
import mekhq.campaign.universe.Systems;
import mekhq.campaign.universe.enums.HiringHallLevel;
import mekhq.gui.model.view.StarMap;

/**
 * The worlds a new campaign can start on, as the home world page shows them: what the page tells of each, and the
 * few it suggests. A mercenary company is offered the hiring halls the map shows, those the sources name first, then
 * the greatest; a faction's force its realm's capital, then its regions' capitals and the hiring halls in its
 * territory.
 */
final class HomeWorldChoices {
    /** The most worlds suggested. */
    static final int MOST = 8;
    private static final Pattern ICON = Pattern.compile("(.+)\\((\\d+),(\\d+)-(\\d+),(\\d+)\\)");

    /**
     * A planet's picture: the part of an atlas it sits in.
     *
     * @param file the atlas
     * @param box  its left, top, width and height in texels
     */
    record Icon(File file, int[] box) {
        /** The key it is kept under once read. */
        String key() {
            return file.getPath() + box[0] + ',' + box[1];
        }
    }

    /**
     * A world the force can start on.
     *
     * @param id          its system's id
     * @param name        its name on the date
     * @param owner       its owners' names on the date, or blank when no one holds it
     * @param rgb         its owner's colour on the map, 0xRRGGBB
     * @param x           light years spinward of Terra
     * @param y           light years coreward of Terra
     * @param hall        its hiring hall: 0 none, 1 questionable, 2 minor, 3 standard, 4 great
     * @param capital     whose capital it is: 0 no one's, 1 a district's, 2 a region's, 3 a realm's
     * @param people      how many live there
     * @param gravity     its gravity in g, or null when unknown
     * @param water       how much of its surface is water, in percent, or null when unknown
     * @param star        its star's spectral class, or blank when unknown
     * @param description what the sources tell of it, or blank
     * @param icon        its picture, or null when it has none
     */
    record World(String id, String name, String owner, int rgb, double x, double y, int hall, int capital,
          long people, @Nullable Double gravity, @Nullable Integer water, String star, String description,
          @Nullable Icon icon) {
    }

    private HomeWorldChoices() {
    }

    /**
     * The worlds suggested to a force serving {@code faction}, or a mercenary company for null, on {@code date},
     * among the map's {@code stars}; at most {@link #MOST}. Hiring halls the sources name come before those only
     * reckoned likely, the greatest first. A faction holding no capital or hall is offered the mercenaries' halls.
     */
    static List<World> suggested(@Nullable Faction faction, List<StarMap.Star> stars, LocalDate date) {
        Map<String, StarMap.Star> picked = new LinkedHashMap<>();
        Map<String, Integer> halls = new LinkedHashMap<>();
        Set<String> named = new HashSet<>();
        for (StarMap.Star star : stars) {
            PlanetarySystem system = Systems.getInstance().getSystemById(star.id());
            int hall = system == null ? 0 : hall(system.getHiringHallLevel(date));
            if (hall > 0) {
                halls.put(star.id(), hall);
                if (named(system, date)) {
                    named.add(star.id());
                }
            }
        }
        Comparator<StarMap.Star> byHall = Comparator.<StarMap.Star, Boolean>comparing(star -> !named.contains(star.id()))
              .thenComparingInt(star -> -halls.get(star.id()))
              .thenComparingDouble(star -> Math.hypot(star.x(), star.y()));
        if (faction != null) {
            String code = faction.getShortName();
            List<StarMap.Star> own = stars.stream().filter(star -> star.code().equals(code)).toList();
            String start = faction.getStartingPlanet(date);
            own.stream().filter(star -> star.id().equals(start)).findFirst()
                  .ifPresent(star -> picked.put(star.id(), star));
            own.stream().filter(star -> star.capital() == 3)
                  .sorted(Comparator.comparingLong(star -> -star.people()))
                  .forEach(star -> picked.putIfAbsent(star.id(), star));
            own.stream().filter(star -> star.capital() == 2)
                  .sorted(Comparator.comparingLong(star -> -star.people()))
                  .forEach(star -> picked.putIfAbsent(star.id(), star));
            own.stream().filter(star -> halls.containsKey(star.id())).sorted(byHall)
                  .forEach(star -> picked.putIfAbsent(star.id(), star));
        }
        if (picked.isEmpty()) {
            stars.stream().filter(star -> halls.containsKey(star.id())).sorted(byHall)
                  .forEach(star -> picked.put(star.id(), star));
        }
        List<World> worlds = new ArrayList<>();
        for (StarMap.Star star : picked.values()) {
            if (worlds.size() >= MOST) {
                break;
            }
            World world = world(star, date);
            if (world != null) {
                worlds.add(world);
            }
        }
        return worlds;
    }

    /** What the page tells of the map's {@code star} on {@code date}, or null when there is no such system. */
    static @Nullable World world(StarMap.Star star, LocalDate date) {
        PlanetarySystem system = Systems.getInstance().getSystemById(star.id());
        if (system == null) {
            return null;
        }
        Planet planet = system.getPrimaryPlanet();
        int hall = hall(system.getHiringHallLevel(date));
        Double gravity = planet == null ? null : planet.getGravity();
        SourceableValue<Integer> water = planet == null ? null : planet.getSourcedPercentWater(date);
        String description = planet == null || planet.getDescription() == null ? ""
              : planet.getDescription().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        return new World(star.id(), star.name(), star.owner(), star.rgb(), star.x(), star.y(), hall,
              star.settled() ? star.capital() : 0, system.getPopulation(date), gravity,
              water == null ? null : water.getValue(), system.getStar() == null ? "" : system.getStar().toString(),
              description, planet == null ? null : icon(StarUtil.getIconImage(planet)));
    }

    /** The picture {@code spec} names, as planet_icons.txt writes it, or null when it names none. */
    static @Nullable Icon icon(@Nullable String spec) {
        if (spec == null) {
            return null;
        }
        Matcher matcher = ICON.matcher(spec.trim());
        if (!matcher.matches()) {
            return null;
        }
        return new Icon(new File("data", matcher.group(1)), new int[] { Integer.parseInt(matcher.group(2)),
                                                                        Integer.parseInt(matcher.group(3)),
                                                                        Integer.parseInt(matcher.group(4)),
                                                                        Integer.parseInt(matcher.group(5)) });
    }

    /** Whether the sources name a hiring hall in {@code system} on {@code date}. */
    private static boolean named(PlanetarySystem system, LocalDate date) {
        for (Planet planet : system.getPlanets()) {
            SourceableValue<HiringHallLevel> hall = planet.getSourcedHiringHallLevel(date);
            if (hall != null && hall.getValue() != null && !hall.getValue().isNone()) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code level} as {@link World#hall}. It is the level the map shows: the one the sources name, or else the one
     * the world's HPG and industry make likely.
     */
    private static int hall(HiringHallLevel level) {
        return switch (level) {
            case QUESTIONABLE -> 1;
            case MINOR -> 2;
            case STANDARD -> 3;
            case GREAT -> 4;
            default -> 0;
        };
    }
}
