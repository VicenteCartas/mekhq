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

import static mekhq.utilities.MHQInternationalization.getText;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import jakarta.annotation.Nullable;
import megamek.client.ui.tileset.MMStaticDirectoryManager;
import megamek.client.ui.util.PlayerColour;
import megamek.common.icons.Camouflage;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.units.Entity;
import megamek.common.util.fileUtils.AbstractDirectory;
import mekhq.MHQConstants;
import mekhq.campaign.icons.FormationPieceIcon;
import mekhq.campaign.icons.LayeredFormationIcon;
import mekhq.campaign.icons.enums.LayeredFormationIconLayer;
import mekhq.campaign.personnel.backgrounds.BackgroundsController;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.commandGeneration.ratgen.FormationIconBuilder;

/**
 * What the company step offers: the colours a company can paint its units in, the icons it can fly, a name rolled at
 * random, and the 'Mek its colours are shown on. Off the GPU thread: these read the image folders and the units.
 */
final class CompanyChoices {
    /** The folder under the camouflage the standard patterns are in. */
    private static final String PATTERNS = "Standard Camouflage";
    /** The backgrounds a company with no faction of its own can fly its icon on. */
    private static final List<String> FIELDS = List.of("Mercenary.png", "Independent.png", "Pirate.png");
    /** The 'Meks the colours are shown on, the first one in service in the year chosen: for the Clans, then for all. */
    private static final List<String> CLAN_PREVIEWS = List.of("Mad Cat (Timber Wolf) Prime",
          "Timber Wolf (Mad Cat) Prime");
    private static final List<String> PREVIEWS = List.of("Atlas AS7-D", "Warhammer WHM-6R", "Griffin GRF-1N",
          "Mackie MSK-5S");

    /** A paint scheme: its camouflage, what it is called, and what kind it is. */
    record Swatch(Camouflage camouflage, String name, String kind) {
    }

    /** An icon the company can fly: the icon, what it is called, and what is on it. */
    record Emblem(LayeredFormationIcon icon, String name, String kind) {
    }

    private CompanyChoices() {
    }

    /** The standard camouflage patterns, a family at a time. */
    static List<Swatch> patterns() {
        AbstractDirectory root = MMStaticDirectoryManager.getCamouflage();
        AbstractDirectory patterns = root == null ? null : root.getCategory(PATTERNS + '/');
        List<Swatch> swatches = new ArrayList<>();
        if (patterns != null) {
            gather(patterns, swatches, getText("NewCampaign.company.kind.pattern"));
        }
        return swatches;
    }

    /** The plain colours. */
    static List<Swatch> solids() {
        List<Swatch> swatches = new ArrayList<>();
        String kind = getText("NewCampaign.company.kind.solid");
        for (PlayerColour colour : PlayerColour.values()) {
            swatches.add(new Swatch(Camouflage.of(colour), colour.toString(), kind));
        }
        return swatches;
    }

    /** The colours of {@code faction}'s units in {@code year}, a formation at a time; none when it has none. */
    static List<Swatch> famous(Faction faction, int year) {
        AbstractDirectory root = MMStaticDirectoryManager.getCamouflage();
        String folder = faction.getCamosFolder(year).orElse(null);
        AbstractDirectory units = root == null || folder == null ? null : root.getCategory(folder + '/');
        List<Swatch> swatches = new ArrayList<>();
        if (units != null) {
            gather(units, swatches, null);
        }
        return swatches;
    }

    /**
     * Adds the camouflage in {@code directory} and the folders under it to {@code swatches}, each named by its file
     * and of kind {@code kind}, or of its folder's for null.
     */
    private static void gather(AbstractDirectory directory, List<Swatch> swatches, @Nullable String kind) {
        String shownKind = kind == null ? directory.getRootName() : kind;
        Map<String, String> files = new TreeMap<>(NATURAL);
        for (String file : directory.getItems().keySet()) {
            files.put(file.replaceFirst("\\.[^.]+$", ""), file);
        }
        for (Map.Entry<String, String> file : files.entrySet()) {
            swatches.add(new Swatch(new Camouflage(directory.getRootPath(), file.getValue()), file.getKey(),
                  shownKind));
        }
        Map<String, AbstractDirectory> folders = new TreeMap<>(NATURAL);
        folders.putAll(directory.getCategories());
        for (AbstractDirectory child : folders.values()) {
            gather(child, swatches, kind);
        }
    }

    /**
     * The icons a company serving {@code faction} in {@code year} can fly: the faction's own crest and its 'Mek on the
     * faction's field, then the 'Mek on the fields of the free companies.
     */
    static List<Emblem> emblems(Faction faction, int year) {
        List<Emblem> emblems = new ArrayList<>();
        String name = faction.getFullName(year);
        LayeredFormationIcon crest = FormationIconBuilder.originIcon(faction, year, true);
        if (crest.getPieces().containsKey(LayeredFormationIconLayer.LOGO)) {
            add(emblems, crest, name, getText("NewCampaign.company.kind.crest"));
        }
        add(emblems, FormationIconBuilder.originIcon(faction, year, false), getText("NewCampaign.company.mek"), name);
        for (String field : FIELDS) {
            if (field.startsWith("Pirate") && !faction.isPirate()) {
                continue;
            }
            LayeredFormationIcon icon = new LayeredFormationIcon();
            icon.getPieces().put(LayeredFormationIconLayer.TYPE, new ArrayList<>(List.of(new FormationPieceIcon(
                  LayeredFormationIconLayer.TYPE, MHQConstants.LAYERED_FORCE_ICON_TYPE_STRAT_OPS_PATH,
                  MHQConstants.LAYERED_FORCE_ICON_BATTLEMEK_CENTER_FILENAME))));
            icon.getPieces().put(LayeredFormationIconLayer.BACKGROUND, new ArrayList<>(List.of(new FormationPieceIcon(
                  LayeredFormationIconLayer.BACKGROUND, "", field))));
            add(emblems, icon, getText("NewCampaign.company.mek"),
                  getText("NewCampaign.company.field." + field.replace(".png", "").toLowerCase()));
        }
        return emblems;
    }

    /** Adds {@code icon} to {@code emblems} unless it is there already, as a crest falls back to the 'Mek without one. */
    private static void add(List<Emblem> emblems, LayeredFormationIcon icon, String name, String kind) {
        for (Emblem emblem : emblems) {
            if (emblem.icon().getPieces().equals(icon.getPieces())) {
                return;
            }
        }
        emblems.add(new Emblem(icon, name, kind));
    }

    /** A company name rolled at random, a pirate band's for pirates. */
    static String randomName(Faction faction) {
        return faction.isPirate() ? BackgroundsController.randomPirateCompanyNameGenerator()
              : BackgroundsController.randomMercenaryCompanyNameGenerator(null);
    }

    /**
     * The 'Mek the company's colours are shown on: the first of a few well-known ones in service in {@code year}, a
     * Clan one for the Clans. Waits for MegaMek to read the units; null when none can be read.
     */
    static @Nullable Entity preview(boolean clan, int year) {
        List<String> names = new ArrayList<>();
        if (clan) {
            names.addAll(CLAN_PREVIEWS);
        }
        names.addAll(PREVIEWS);
        MekSummaryCache units = MekSummaryCache.getInstance();
        for (String name : names) {
            MekSummary unit = units.getMek(name);
            if (unit != null && unit.getYear() <= year) {
                Entity entity = unit.loadEntity();
                if (entity != null) {
                    return entity;
                }
            }
        }
        return null;
    }

    /** Orders names as people read them: a run of digits by its value, so "2nd" comes before "10th". */
    private static final Comparator<String> NATURAL = (first, second) -> {
        int i = 0;
        int j = 0;
        while (i < first.length() && j < second.length()) {
            char a = first.charAt(i);
            char b = second.charAt(j);
            if (Character.isDigit(a) && Character.isDigit(b)) {
                int endA = i;
                while (endA < first.length() && Character.isDigit(first.charAt(endA))) {
                    endA++;
                }
                int endB = j;
                while (endB < second.length() && Character.isDigit(second.charAt(endB))) {
                    endB++;
                }
                String numberA = first.substring(i, endA).replaceFirst("^0+(?=.)", "");
                String numberB = second.substring(j, endB).replaceFirst("^0+(?=.)", "");
                int compared = numberA.length() != numberB.length() ? numberA.length() - numberB.length()
                      : numberA.compareTo(numberB);
                if (compared != 0) {
                    return compared;
                }
                i = endA;
                j = endB;
            } else {
                int compared = Character.compare(Character.toLowerCase(a), Character.toLowerCase(b));
                if (compared != 0) {
                    return compared;
                }
                i++;
                j++;
            }
        }
        int compared = (first.length() - i) - (second.length() - j);
        return compared != 0 ? compared : first.compareTo(second);
    };
}
