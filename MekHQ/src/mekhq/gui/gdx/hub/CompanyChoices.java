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
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import jakarta.annotation.Nullable;
import megamek.client.ui.tileset.MMStaticDirectoryManager;
import megamek.client.ui.util.PlayerColour;
import megamek.common.icons.Camouflage;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.preference.PreferenceManager;
import megamek.common.units.Entity;
import megamek.common.util.fileUtils.AbstractDirectory;
import megamek.logging.MMLogger;
import mekhq.MHQConstants;
import mekhq.MHQStaticDirectoryManager;
import mekhq.campaign.icons.FormationPieceIcon;
import mekhq.campaign.icons.LayeredFormationIcon;
import mekhq.campaign.icons.StandardFormationIcon;
import mekhq.campaign.icons.enums.LayeredFormationIconLayer;
import mekhq.campaign.personnel.backgrounds.BackgroundsController;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.commandGeneration.ratgen.FormationIconBuilder;

/**
 * What the company step offers: the colours a company can paint its units in, the insignia it can fly and the pieces
 * one is built from, a name rolled at random, and the 'Mek its colours are shown on. These read the image folders and
 * the units.
 */
final class CompanyChoices {
    private static final MMLogger LOGGER = MMLogger.create(CompanyChoices.class);

    /** The folder under the camouflage the standard patterns are in. */
    private static final String PATTERNS = "Standard Camouflage";
    /** The folder under the formation icons the units' insignia are in, and how the generated logos there begin. */
    static final String INSIGNIA = "Units/";
    private static final String LOGO_PREFIX = "logo_";
    /** The 'Meks the colours are shown on, the first one in service in the year chosen: for the Clans, then for all. */
    private static final List<String> CLAN_PREVIEWS = List.of("Mad Cat (Timber Wolf) Prime",
          "Timber Wolf (Mad Cat) Prime");
    private static final List<String> PREVIEWS = List.of("Atlas AS7-D", "Warhammer WHM-6R", "Griffin GRF-1N",
          "Mackie MSK-5S");

    /** A paint scheme: its camouflage, and what it is called. */
    record Swatch(Camouflage camouflage, String name) {
    }

    private CompanyChoices() {
    }

    /** The standard camouflage patterns, a family at a time. */
    static List<Swatch> patterns() {
        AbstractDirectory root = MMStaticDirectoryManager.getCamouflage();
        AbstractDirectory patterns = root == null ? null : root.getCategory(PATTERNS + '/');
        List<Swatch> swatches = new ArrayList<>();
        if (patterns != null) {
            gather(patterns, swatches);
        }
        return swatches;
    }

    /** The plain colours. */
    static List<Swatch> solids() {
        List<Swatch> swatches = new ArrayList<>();
        for (PlayerColour colour : PlayerColour.values()) {
            swatches.add(new Swatch(Camouflage.of(colour), colour.toString()));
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
            gather(units, swatches);
        }
        return swatches;
    }

    /** Adds the camouflage in {@code directory} and the folders under it to {@code swatches}, each named by its file. */
    private static void gather(AbstractDirectory directory, List<Swatch> swatches) {
        Map<String, String> files = new TreeMap<>(NATURAL);
        for (String file : directory.getItems().keySet()) {
            files.put(file.replaceFirst("\\.[^.]+$", ""), file);
        }
        for (Map.Entry<String, String> file : files.entrySet()) {
            swatches.add(new Swatch(new Camouflage(directory.getRootPath(), file.getValue()), file.getKey()));
        }
        Map<String, AbstractDirectory> folders = new TreeMap<>(NATURAL);
        folders.putAll(directory.getCategories());
        for (AbstractDirectory child : folders.values()) {
            gather(child, swatches);
        }
    }

    /**
     * The insignia a company serving {@code faction} in {@code year} can fly: the faction's crest when it has one, then
     * the units' insignia, the player's own among them.
     */
    static List<StandardFormationIcon> insignia(Faction faction, int year) {
        List<StandardFormationIcon> insignia = new ArrayList<>();
        LayeredFormationIcon crest = FormationIconBuilder.originIcon(faction, year, true);
        if (crest.getPieces().containsKey(LayeredFormationIconLayer.LOGO)) {
            insignia.add(crest);
        }
        AbstractDirectory root = MHQStaticDirectoryManager.getFormationIcons();
        AbstractDirectory units = root == null ? null : root.getCategory(INSIGNIA);
        if (units != null) {
            List<String> files = new ArrayList<>(units.getItems().keySet());
            files.sort(NATURAL);
            for (String file : files) {
                if (!file.toLowerCase(Locale.ROOT).startsWith(LOGO_PREFIX)) {
                    insignia.add(new StandardFormationIcon(INSIGNIA, file));
                }
            }
        }
        return insignia;
    }

    /** The pieces of {@code layer} an insignia can be built from: those at the layer's top, then each folder's. */
    static List<FormationPieceIcon> pieces(LayeredFormationIconLayer layer) {
        AbstractDirectory root = MHQStaticDirectoryManager.getFormationIcons();
        AbstractDirectory folder = root == null ? null : root.getCategory(layer.getLayerPath());
        List<FormationPieceIcon> pieces = new ArrayList<>();
        if (folder != null) {
            gather(folder, layer.getLayerPath().length(), layer, pieces);
        }
        return pieces;
    }

    private static void gather(AbstractDirectory directory, int layerPath, LayeredFormationIconLayer layer,
          List<FormationPieceIcon> pieces) {
        String category = directory.getRootPath().length() > layerPath ? directory.getRootPath().substring(layerPath)
              : "";
        List<String> files = new ArrayList<>(directory.getItems().keySet());
        files.sort(NATURAL);
        for (String file : files) {
            pieces.add(new FormationPieceIcon(layer, category, file));
        }
        Map<String, AbstractDirectory> folders = new TreeMap<>(NATURAL);
        folders.putAll(directory.getCategories());
        for (AbstractDirectory child : folders.values()) {
            gather(child, layerPath, layer, pieces);
        }
    }

    /** An insignia built of {@code pieces}, one at most to a layer; null when there are none. */
    static @Nullable LayeredFormationIcon built(List<FormationPieceIcon> pieces) {
        if (pieces.isEmpty()) {
            return null;
        }
        Map<LayeredFormationIconLayer, List<FormationPieceIcon>> layers = new TreeMap<>();
        for (FormationPieceIcon piece : pieces) {
            layers.computeIfAbsent(piece.getLayer(), layer -> new ArrayList<>()).add(piece);
        }
        return new LayeredFormationIcon(LayeredFormationIcon.LAYERED_CATEGORY,
              StandardFormationIcon.DEFAULT_ICON_FILENAME, layers);
    }

    /**
     * Off the GPU thread: copies the picture {@code file} in among the units' insignia, in the player's own folder
     * when they keep one, and returns it as an insignia; one already there is taken as it is. Null when it could not be
     * copied.
     */
    static @Nullable StandardFormationIcon adopt(File file) {
        String userDir = PreferenceManager.getClientPreferences().getUserDir();
        File icons = userDir.isBlank() ? new File(MHQConstants.FORCE_ICON_PATH)
              : new File(userDir, MHQConstants.FORCE_ICON_PATH);
        File folder = new File(icons, INSIGNIA);
        try {
            File target = new File(folder, file.getName());
            if (!target.getCanonicalFile().equals(file.getCanonicalFile())) {
                Files.createDirectories(folder.toPath());
                String name = file.getName();
                int dot = name.lastIndexOf('.');
                String stem = dot > 0 ? name.substring(0, dot) : name;
                String extension = dot > 0 ? name.substring(dot) : "";
                for (int copy = 2; target.exists(); copy++) {
                    target = new File(folder, stem + " (" + copy + ")" + extension);
                }
                Files.copy(file.toPath(), target.toPath());
            }
            MHQStaticDirectoryManager.refreshFormationIcons();
            return new StandardFormationIcon(INSIGNIA, target.getName());
        } catch (IOException | RuntimeException ex) {
            LOGGER.error(ex, "Could not take {} as an insignia", file);
            return null;
        }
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
