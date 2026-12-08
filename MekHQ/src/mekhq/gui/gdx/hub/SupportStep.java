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

import static mekhq.utilities.MHQInternationalization.getFormattedText;
import static mekhq.utilities.MHQInternationalization.getText;

import java.io.File;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.FloatArray;
import jakarta.annotation.Nullable;
import megamek.client.ui.gdx.UiButton;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiSegmented;
import megamek.client.ui.gdx.UiSelect;
import megamek.client.ui.gdx.UiStepper;
import megamek.client.ui.gdx.UiTheme;
import megamek.common.enums.SkillLevel;
import megamek.common.units.Entity;
import megamek.logging.MMLogger;
import mekhq.CampaignPreset;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.setup.NewCampaignBuilder;
import mekhq.campaign.setup.SupportPlan;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.commandGeneration.ratgen.CommandGenerator;
import mekhq.campaign.universe.commandGeneration.ratgen.SupportPersonnelCalculator;
import mekhq.campaign.universe.commandGeneration.ratgen.SupportPersonnelCalculator.SupportDemand;
import mekhq.campaign.universe.commandGeneration.ratgen.SupportPersonnelGenerator;
import mekhq.campaign.universe.enums.ForceNamingMethod;

/**
 * The new-campaign flow's seventh step: who keeps the force running and what it carries. The staff are sized to the
 * force, each support role with a card that hires more or fewer than it needs and sets how skilled they are; the
 * spare parts are kept at a level of what the force uses, from three ready levels or kind by kind; and the war chest,
 * how the force travels, and who leads it and how its formations are named sit in a column beside them.
 */
final class SupportStep extends Group {
    private static final MMLogger LOGGER = MMLogger.create(SupportStep.class);

    /** A support role the step hires for: its role, its words, its portrait and whether it always shows. */
    private enum Role {
        MEK_TECH(PersonnelRole.MEK_TECH, "mekTech", "Male/MekTech/MechTek_M_1.png", false),
        MECHANIC(PersonnelRole.MECHANIC, "mechanic", "Female/Mechanic/Mechanic_F_1.png", false),
        AERO_TEK(PersonnelRole.AERO_TEK, "aeroTek", "Male/AeroTek/AeroTek_M_1.png", false),
        BA_TECH(PersonnelRole.BA_TECH, "baTech", "Female/Battle Armor Tech/BATech_F_1.png", false),
        DOCTOR(PersonnelRole.DOCTOR, "doctor", "Female/Doctor/Doctor_F_1.png", true),
        ADMIN(PersonnelRole.ADMINISTRATOR, "admin", "Male/Administrator/Adm_Com_M_1.png", true);

        final PersonnelRole role;
        final String key;
        final String portrait;
        /** Whether the card shows when the force needs none: a doctor and an admin go with any force. */
        final boolean always;

        Role(PersonnelRole role, String key, String portrait, boolean always) {
            this.role = role;
            this.key = key;
            this.portrait = portrait;
            this.always = always;
        }

        int need(SupportDemand demand) {
            return switch (this) {
                case MEK_TECH -> demand.mekTechsNeeded();
                case MECHANIC -> demand.mechanicsNeeded();
                case AERO_TEK -> demand.aeroTeksNeeded();
                case BA_TECH -> demand.baTechsNeeded();
                case DOCTOR -> demand.doctorsNeeded();
                case ADMIN -> demand.administratorsNeeded();
            };
        }

        boolean tech() {
            return this != DOCTOR && this != ADMIN;
        }
    }

    /** A ready level of spare parts: each kind's level as a share of what the force uses. */
    private enum Preset {
        LEAN("lean"),
        STANDARD("standard"),
        STOCKED("stocked");

        final String key;

        Preset(String key) {
            this.key = key;
        }

        int level(CampaignOption<Integer> option) {
            int standard = option.defaultValue();
            return switch (this) {
                case LEAN -> option == CampaignOption.AUTO_LOGISTICS_AMMUNITION
                      || option == CampaignOption.AUTO_LOGISTICS_ARMOR ? standard : 0;
                case STANDARD -> standard;
                case STOCKED -> option == CampaignOption.AUTO_LOGISTICS_ENGINES
                      || option == CampaignOption.AUTO_LOGISTICS_GYROS ? 25 : 2 * standard;
            };
        }
    }

    /**
     * A kind of spare part with a bin of its own: the option that sets it, its name and MekHQ's repair icon; the
     * part of the icon to light, the rest dimmed, when the kind is one place on a 'Mek; and whether it has words of
     * its own to explain it. The first {@link #COMMON} are the kinds every force goes through.
     */
    private enum Bin {
        AMMUNITION(CampaignOption.AUTO_LOGISTICS_AMMUNITION, "ammunition", "ammo.png"),
        ARMOR(CampaignOption.AUTO_LOGISTICS_ARMOR, "armor", "armor.png"),
        WEAPONS(CampaignOption.AUTO_LOGISTICS_WEAPONS, "weapons", "laser.png"),
        HEAT_SINKS(CampaignOption.AUTO_LOGISTICS_HEAT_SINK, "heatSinks", "heatsink.png"),
        ACTUATORS(CampaignOption.AUTO_LOGISTICS_ACTUATORS, "actuators", "actuator.png"),
        JUMP_JETS(CampaignOption.AUTO_LOGISTICS_JUMP_JETS, "jumpJets", "missile.png"),
        ENGINES(CampaignOption.AUTO_LOGISTICS_ENGINES, "engines", "engine.png"),
        GYROS(CampaignOption.AUTO_LOGISTICS_GYROS, "gyros", "equipment.png"),
        MEK_LOCATIONS(CampaignOption.AUTO_LOGISTICS_MEK_LOCATION, "mekLocations", "location_mek.png"),
        MEK_HEADS(CampaignOption.AUTO_LOGISTICS_MEK_HEAD, "mekHeads", "location_mek.png", new int[] { 14, 2, 18, 7 },
              false),
        CENTER_TORSOS(CampaignOption.AUTO_LOGISTICS_NON_REPAIRABLE_LOCATION, "centerTorsos", "location_mek.png",
              new int[] { 17, 9, 11, 9 }, true),
        HEAD_COMPONENTS(CampaignOption.AUTO_LOGISTICS_HEAD_COMPONENTS, "headComponents", "electronics.png", null,
              true),
        EQUIPMENT_KITS(CampaignOption.AUTO_LOGISTICS_EQUIPMENT_KIT, "equipmentKits", "working.png", null, true),
        BOMBS(CampaignOption.AUTO_LOGISTICS_BOMB, "bombs", "artillery.png"),
        OTHER(CampaignOption.AUTO_LOGISTICS_OTHER, "other", "equipment.png", null, true);

        static final int COMMON = 8;

        final CampaignOption<Integer> option;
        final String key;
        final String icon;
        /** The part of the icon lit (left, top, width, height texels), or null for all of it. */
        final @Nullable int[] focus;
        final boolean explained;

        Bin(CampaignOption<Integer> option, String key, String icon) {
            this(option, key, icon, null, false);
        }

        Bin(CampaignOption<Integer> option, String key, String icon, @Nullable int[] focus, boolean explained) {
            this.option = option;
            this.key = key;
            this.icon = icon;
            this.focus = focus;
            this.explained = explained;
        }
    }

    /** A running cost the rules may charge, and the words for it. */
    private enum Cost {
        SALARIES("salaries"),
        MAINTENANCE("maintenance"),
        OVERHEAD("overhead"),
        FOOD("food"),
        HOUSING("housing"),
        HOT_SPOTS("hotSpots");

        final String key;

        Cost(String key) {
            this.key = key;
        }

        boolean charged(CampaignOptions options) {
            return switch (this) {
                case SALARIES -> options.get(CampaignOption.PAY_FOR_SALARIES);
                case MAINTENANCE -> options.isChargingMaintenance();
                case OVERHEAD -> options.isChargingOverhead();
                case FOOD -> options.get(CampaignOption.PAY_FOR_FOOD);
                case HOUSING -> options.get(CampaignOption.PAY_FOR_HOUSING);
                case HOT_SPOTS -> options.get(CampaignOption.PAY_FOR_HOT_SPOTS_UPKEEP);
            };
        }
    }

    /**
     * The options read from the rules chosen, for the {@code asked}th time they were asked for: how many patients a
     * doctor sees, the spare parts kept and the running costs charged.
     */
    private record Loaded(int asked, int maximumPatients, Map<CampaignOption<Integer>, Integer> spares,
          Set<Cost> charged) { }

    private static final String PORTRAITS = "data/images/portraits";
    private static final String REPAIR_ICONS = "data/images/misc/repair";
    private static final int ICON_WIDTH = 44;
    private static final int ICON_HEIGHT = 35;
    /** How much of a 'Mek's icon shows outside the place a bin keeps. */
    private static final float FOCUS_DIM = 0.3f;
    private static final String DROPSHIP = "data/images/force/Pieces/Types/Graphical/DropShip (Aerodyne).png";
    private static final int[] PORTRAIT_BOX = { 0, 0, 256, 320 };
    private static final float MARGIN = SetupLayout.MARGIN;
    /** Where the panels start below the stage's top. */
    private static final float CONTENT_TOP = 172;
    private static final float GAP = 16;
    private static final float PAD = 16;
    /** A panel's caption row, from its top to the first thing in it. */
    private static final float CAPTION_ROW = 40;
    private static final float CARD_GAP = 10;
    private static final float CARD_PAD = 12;
    private static final float CARD_MOST = 190;
    /** Below a role card's portrait: its sub line, its hire row and stepper, its skill row and select. */
    private static final float CARD_BELOW = 146;
    private static final float PRESET_HEIGHT = 52;
    private static final float PRESET_LEAST = 40;
    /** Below this, a bin card goes short and the ready levels shrink to give it room. */
    private static final float BIN_SHORT = 96;
    /** The least of a role card's portrait that shows when the step is short. */
    private static final float ART_LEAST = 48;
    private static final float PRESET_MOST = 220;
    private static final float CHART_WIDTH = 38;
    private static final float PIP_HEIGHT = 10;
    private static final int PIPS = 6;
    private static final int PIP_STEP = 50;
    private static final int LEVEL_STEP = 10;
    private static final int LEVEL_MOST = 500;
    private static final int COVERAGE_MOST = 300;
    private static final int HIRE_MOST = 999;
    private static final int MONTHS_MOST = 24;
    private static final long[] MINIMUMS = { 0, 1_000_000, 2_500_000, 5_000_000, 10_000_000, 25_000_000,
                                             50_000_000 };
    private static final SkillLevel[] SKILLS = { SkillLevel.NONE, SkillLevel.GREEN, SkillLevel.REGULAR,
                                                 SkillLevel.VETERAN, SkillLevel.ELITE };
    private static final String[] SKILL_KEYS = { "random", "green", "regular", "veteran", "elite" };
    private static final float ROW = 30;
    /** The war chest's sections' captions, from the top of each to the first thing in it. */
    private static final float SUB_CAPTION = 32;
    private static final float SECTION_LEAST = 14;
    private static final float SECTION_MOST = 40;
    private static final float LIFT_MOST = 120;
    private static final float LIFT_LEAST = 60;
    private static final float CHAIN_ROW = 24;
    private static final float COST_ROW = 20;
    private static final Color CARD_HOVER = new Color(28 / 255f, 36 / 255f, 38 / 255f, 0.95f);
    private static final Color ROLL_FILL = new Color(UiTheme.MINT.r, UiTheme.MINT.g, UiTheme.MINT.b, 0.1f);

    private final UiKit ui;
    private final SetupPaint paint;
    private final Runnable changed;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "New campaign support");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicReference<Loaded> published = new AtomicReference<>();
    private final AtomicInteger pending = new AtomicInteger();

    // What the player chose
    private final Map<PersonnelRole, Integer> coverage = new EnumMap<>(PersonnelRole.class);
    private final Map<PersonnelRole, SkillLevel> skills = new EnumMap<>(PersonnelRole.class);
    private final Map<CampaignOption<Integer>, Integer> spares = new LinkedHashMap<>();
    private boolean named;
    private int months;
    private int minimum;
    private boolean loan;
    private boolean ownShips;
    private boolean bestPilots;
    private boolean callsigns;
    private ForceNamingMethod naming;
    /** Which of the spare parts' pages shows: the common kinds, or the rest. */
    private int page;

    // What the choices are made for
    private List<Entity> units = List.of();
    @Nullable
    private Faction faction;
    private SupportDemand demand = new SupportDemand(0, 0, 0, 0, 0, 0);
    private int maximumPatients = CampaignOption.MAXIMUM_PATIENTS.defaultValue();
    /** The spare parts the rules chosen keep, offered as a ready level of their own. */
    private final Map<CampaignOption<Integer>, Integer> rulesSpares = new HashMap<>();
    /** Whether the spares hold the rules' own levels, or the player's changes to them. */
    private boolean sparesRead;
    @Nullable
    private String rulesTitle;
    @Nullable
    private CampaignPreset rules;
    private boolean offered;
    private int asked;
    /** Whether the page is setting its controls itself, so their changes are not the player's. */
    private boolean syncing;

    // The page
    private final Label heading;
    private final Label subtitle;
    private final Label staffCaption;
    private final Label estimate;
    private final Label sparesCaption;
    private final UiSegmented pages;
    private final Label chestCaption;
    private final Label liftCaption;
    private final Label leadershipCaption;
    private final Map<Role, RoleCard> roleCards = new EnumMap<>(Role.class);
    private final AssistantsCard assistants;
    private final List<PresetCard> presets = new ArrayList<>();
    private final List<BinCard> bins = new ArrayList<>();
    private final Label hero;
    private final Label runningCosts;
    private final CostRow costs;
    private final MonthTrack track;
    private final Label minimumLabel;
    private final UiStepper minimumSelector;
    private final Toggle loanToggle;
    private final LiftCard passage;
    private final LiftCard owned;
    private final Toggle pilotsToggle;
    private final Toggle callsignsToggle;
    /** Each officer the force was rolled with at its head and its formations': their post, and who they are. */
    private final Group chain = new Group();
    /** The chain's last row when it runs longer than there is room for: how many more lead. */
    private final Label chainMore;
    private final List<Label[]> officers = new ArrayList<>();
    private final Rectangle staffBox = new Rectangle();
    private final Rectangle sparesBox = new Rectangle();
    private final Rectangle sideBox = new Rectangle();
    @Nullable
    private Texture dropShip;

    SupportStep(UiKit ui, SetupPaint paint, SetupImages images, Runnable changed) {
        this.ui = ui;
        this.paint = paint;
        this.changed = changed;
        setTransform(false);
        SupportPlan plan = SupportPlan.defaults();
        coverage.putAll(plan.coverage());
        skills.putAll(plan.skills());
        named = plan.assistantsNamed();
        months = MathUtils.clamp(plan.cashMonths(), 1, MONTHS_MOST);
        minimum = nearest(plan.minimumCash());
        loan = plan.loan();
        ownShips = plan.ownShips();
        bestPilots = plan.bestPilots();
        callsigns = plan.callsigns();
        naming = plan.naming();
        for (CampaignOption<Integer> option : SupportPlan.SPARES) {
            spares.put(option, option.defaultValue());
            rulesSpares.put(option, option.defaultValue());
        }

        heading = label(UiTheme.upper(getText("NewCampaign.support.heading")), "hud-heading", 40, UiTheme.TEXT);
        subtitle = label("", "hud-body", 16, SetupColors.SECOND);
        staffCaption = caption("NewCampaign.support.staff");
        estimate = label("", "hud-caption", 11, SetupColors.MUTED);
        sparesCaption = caption("NewCampaign.support.spares");
        pages = ui.tokenSegmented(true, getText("NewCampaign.support.spares.common"),
              getText("NewCampaign.support.spares.more"));
        pages.select(page);
        UiKit.onChange(pages, () -> {
            page = pages.getSelectedIndex();
            placeSpares();
        });
        addActor(pages);
        chestCaption = caption("NewCampaign.support.chest");
        liftCaption = caption("NewCampaign.support.lift");
        leadershipCaption = caption("NewCampaign.support.leadership");

        for (Role role : Role.values()) {
            RoleCard card = new RoleCard(role);
            roleCards.put(role, card);
            addActor(card);
            images.load(portrait(role.portrait, 256), true, List.of(texture -> card.muted = texture,
                  texture -> card.vivid = texture));
        }
        assistants = new AssistantsCard();
        addActor(assistants);
        String[] trio = { "Male/Astech/AsTech_M_1.png", "Female/Medic/Medic_F_1.png", "Female/Astech/AsTech_F_1.png" };
        for (int i = 0; i < trio.length; i++) {
            int slice = i;
            images.load(portrait(trio[i], 128), true, List.of(texture -> assistants.muted[slice] = texture,
                  texture -> assistants.vivid[slice] = texture));
        }
        presets.add(new PresetCard(null));
        addActor(presets.get(0));
        for (Preset preset : Preset.values()) {
            PresetCard card = new PresetCard(preset);
            presets.add(card);
            addActor(card);
        }
        for (Bin bin : Bin.values()) {
            BinCard card = new BinCard(bin);
            bins.add(card);
            addActor(card);
            images.load(repairIcon(bin), false, List.of(texture -> {
                      // The icons are pixel art, drawn larger than they are
                      texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
                      card.icon = texture;
                  }));
        }

        hero = label("", "hud-heading", 40, UiTheme.TEXT);
        runningCosts = label(getText("NewCampaign.support.runningCosts"), "hud-body", 14, SetupColors.SECOND);
        costs = new CostRow();
        addActor(costs);
        track = new MonthTrack();
        addActor(track);
        minimumLabel = label(getText("NewCampaign.support.minimum"), "hud-body", 14, SetupColors.SECOND);
        List<String> amounts = new ArrayList<>();
        NumberFormat format = NumberFormat.getIntegerInstance();
        for (long amount : MINIMUMS) {
            amounts.add(getFormattedText("NewCampaign.support.cbills", format.format(amount)));
        }
        minimumSelector = ui.selector(amounts, minimum);
        UiKit.onChange(minimumSelector, () -> {
            minimum = minimumSelector.value();
            changed.run();
        });
        ui.tip(minimumLabel).getActor().setText(getText("NewCampaign.support.minimum.tip"));
        addActor(minimumSelector);
        loanToggle = new Toggle(getText("NewCampaign.support.loan"),
              getFormattedText("NewCampaign.support.loanTerms", CommandGenerator.STARTING_LOAN_RATE,
                    CommandGenerator.STARTING_LOAN_YEARS), () -> loan, () -> loan = !loan,
              getText("NewCampaign.support.loan.tip"));

        passage = new LiftCard(false);
        owned = new LiftCard(true);
        addActor(passage);
        addActor(owned);
        images.load(silhouette(new File(DROPSHIP), 289, 151), true, List.of(texture -> dropShip = texture));

        pilotsToggle = new Toggle(getText("NewCampaign.support.bestPilots"), null, () -> bestPilots,
              () -> bestPilots = !bestPilots, getText("NewCampaign.support.bestPilots.tip"));
        callsignsToggle = new Toggle(getText("NewCampaign.support.callsigns"), null, () -> callsigns,
              () -> callsigns = !callsigns, null);
        chain.setTransform(false);
        chainMore = ui.label("", "hud-body", 13, SetupColors.MUTED);
        chain.addActor(chainMore);
        ui.tip(chain).getActor().setText(getText("NewCampaign.support.chain.tip"));
        addActor(chain);
        refresh();
    }

    private Label label(String text, String font, float size, Color color) {
        Label label = ui.label(text, font, size, color);
        label.setTouchable(Touchable.disabled);
        addActor(label);
        return label;
    }

    private Label caption(String key) {
        return label(UiTheme.upper(getText(key)), "hud-caption", 11, SetupColors.MUTED);
    }

    /** A support role's portrait cut to {@code width} texels across, kept to its face, greyed and in colour. */
    private static Supplier<List<Pixmap>> portrait(String file, int width) {
        return SetupImages.cover(new File(PORTRAITS, file), PORTRAIT_BOX, 0.5f, 0.3f, width, 220,
              new float[] { 0.15f, 0.45f }, new float[] { 1, 1 });
    }

    /** The force pieces' black outline of a ship, in white, for it to be drawn in any colour. */
    private static Supplier<List<Pixmap>> silhouette(File file, int width, int height) {
        Supplier<List<Pixmap>> crops = SetupImages.crops(file, List.of(new int[] { 0, 0, width, height }));
        return () -> {
            List<Pixmap> pixmaps = crops.get();
            for (Pixmap pixmap : pixmaps) {
                pixmap.setBlending(Pixmap.Blending.None);
                for (int y = 0; y < pixmap.getHeight(); y++) {
                    for (int x = 0; x < pixmap.getWidth(); x++) {
                        pixmap.drawPixel(x, y, 0xFFFFFF00 | (pixmap.getPixel(x, y) & 0xFF));
                    }
                }
            }
            return pixmaps;
        };
    }

    /**
     * {@code bin}'s repair icon on the repair icons' grid: lit only where its focus is, the rest of the 'Mek dimmed
     * into the grid; a tool drawn in grey is turned to the grid's green, as the others are drawn.
     */
    private static Supplier<List<Pixmap>> repairIcon(Bin bin) {
        return () -> {
            Pixmap source = new Pixmap(new FileHandle(new File(REPAIR_ICONS, bin.icon)));
            Pixmap ground = new Pixmap(new FileHandle(new File(REPAIR_ICONS, "BG.png")));
            try {
                Pixmap icon = new Pixmap(ICON_WIDTH, ICON_HEIGHT, Pixmap.Format.RGBA8888);
                icon.setBlending(Pixmap.Blending.None);
                Color under = new Color();
                Color over = new Color();
                int[] focus = bin.focus;
                for (int y = 0; y < ICON_HEIGHT; y++) {
                    for (int x = 0; x < ICON_WIDTH; x++) {
                        Color.rgba8888ToColor(under, ground.getPixel(x, y));
                        Color.rgba8888ToColor(over, source.getPixel(x, y));
                        if (bin == Bin.EQUIPMENT_KITS) {
                            float light = Math.min(1, (0.3f * over.r + 0.59f * over.g + 0.11f * over.b) * 1.25f);
                            float a = over.a;
                            over.set(under).lerp(0.2f * light, light, 0.2f * light, under.a, a);
                        } else if (focus != null && (x < focus[0] || x >= focus[0] + focus[2] || y < focus[1]
                              || y >= focus[1] + focus[3])) {
                            over.set(under.r + (over.r - under.r) * FOCUS_DIM, under.g + (over.g - under.g) * FOCUS_DIM,
                                  under.b + (over.b - under.b) * FOCUS_DIM, over.a);
                        }
                        icon.drawPixel(x, y, Color.rgba8888(over));
                    }
                }
                return List.of(icon);
            } finally {
                source.dispose();
                ground.dispose();
            }
        };
    }

    private static int nearest(long amount) {
        int best = 0;
        for (int i = 1; i < MINIMUMS.length; i++) {
            if (Math.abs(MINIMUMS[i] - amount) < Math.abs(MINIMUMS[best] - amount)) {
                best = i;
            }
        }
        return best;
    }

    /**
     * Sizes the staff to {@code units}, the force that goes along, of {@code faction}; with the rules chosen read for
     * the spare parts they keep, the running costs they charge and how many patients a doctor sees, {@code rulesName}
     * being what they are called. The force's formations are named by {@code naming}, and {@code officers} lead it.
     * What the player changed stays, unless the rules changed, which set the spare parts again.
     */
    void offer(List<Entity> units, @Nullable Faction faction, String rulesTitle, String rulesName,
          @Nullable CampaignPreset rules, ForceNamingMethod naming, List<ForceStep.Officer> officers) {
        this.units = List.copyOf(units);
        this.faction = faction;
        this.naming = naming;
        officers(officers);
        presets.get(0).named(rulesName);
        if (!offered || !Objects.equals(rulesTitle, this.rulesTitle) || rules != this.rules) {
            offered = true;
            this.rulesTitle = rulesTitle;
            this.rules = rules;
            int ask = ++asked;
            pending.incrementAndGet();
            executor.execute(() -> {
                try {
                    published.set(read(ask, rulesTitle, rules));
                } finally {
                    pending.decrementAndGet();
                }
            });
        }
        estimate();
    }

    /** Worker thread: the options the rules chosen set, or MekHQ's own when they cannot be read. */
    private static Loaded read(int ask, String title, @Nullable CampaignPreset rules) {
        Map<CampaignOption<Integer>, Integer> levels = new HashMap<>();
        int patients = CampaignOption.MAXIMUM_PATIENTS.defaultValue();
        Set<Cost> charged = EnumSet.noneOf(Cost.class);
        try {
            CampaignOptions options = NewCampaignBuilder.rulesOptions(title, rules);
            if (options != null) {
                patients = options.get(CampaignOption.MAXIMUM_PATIENTS);
                for (CampaignOption<Integer> option : SupportPlan.SPARES) {
                    levels.put(option, options.get(option));
                }
            }
            CampaignOptions charging = options == null ? new CampaignOptions() : options;
            for (Cost cost : Cost.values()) {
                if (cost.charged(charging)) {
                    charged.add(cost);
                }
            }
        } catch (RuntimeException e) {
            LOGGER.error("Could not read the rules' options for the support step", e);
        }
        for (CampaignOption<Integer> option : SupportPlan.SPARES) {
            levels.putIfAbsent(option, option.defaultValue());
        }
        return new Loaded(ask, patients, levels, charged);
    }

    private void estimate() {
        demand = SupportPersonnelCalculator.estimate(units, maximumPatients, faction);
        estimate.setText(UiTheme.upper(getFormattedText("NewCampaign.support.estimate", units.size())));
        refresh();
        place();
    }

    @Override
    public void act(float delta) {
        Loaded loaded = published.getAndSet(null);
        if (loaded != null && loaded.asked() == asked) {
            maximumPatients = loaded.maximumPatients();
            spares.putAll(loaded.spares());
            rulesSpares.putAll(loaded.spares());
            sparesRead = true;
            costs.charged(loaded.charged());
            estimate();
            changed.run();
        }
        super.act(delta);
    }

    /** Turns the spare parts to {@code page}: the common kinds at 0, the rest at 1. */
    void page(int page) {
        pages.select(page);
        this.page = page;
        placeSpares();
    }

    /** Whether the rules chosen are read, so the plan is whole. */
    boolean idle() {
        return pending.get() == 0 && published.get() == null;
    }

    /** How many of {@code role} are hired: its share of what the force needs. */
    private int hired(Role role) {
        return SupportPersonnelCalculator.applyPercent(role.need(demand), coverage.getOrDefault(role.role, 100));
    }

    private int techsHired() {
        int techs = 0;
        for (Role role : Role.values()) {
            if (role.tech()) {
                techs += hired(role);
            }
        }
        return techs;
    }

    /** Hires {@code wanted} of {@code role}, or as near as a share of what the force needs comes. */
    private void hire(Role role, int wanted) {
        int need = role.need(demand);
        int share = coverage.getOrDefault(role.role, 100);
        int had = hired(role);
        if (need > 0 && wanted > had) {
            while (share < COVERAGE_MOST && SupportPersonnelCalculator.applyPercent(need, share) < wanted) {
                share++;
            }
        } else if (need > 0 && wanted < had) {
            while (share > 0 && SupportPersonnelCalculator.applyPercent(need, share) > wanted) {
                share--;
            }
        }
        coverage.put(role.role, share);
        refresh();
        changed.run();
    }

    /** The level {@code preset} keeps {@code option} at, the rules' own when it is null. */
    private int level(@Nullable Preset preset, CampaignOption<Integer> option) {
        return preset == null ? rulesSpares.get(option) : preset.level(option);
    }

    /**
     * The ready level card the spare parts match, a named level before the rules' own, or null when the player set
     * their own.
     */
    private @Nullable PresetCard matched() {
        for (int i = 1; i <= presets.size(); i++) {
            PresetCard card = presets.get(i % presets.size());
            boolean same = true;
            for (CampaignOption<Integer> option : SupportPlan.SPARES) {
                same &= spares.get(option) == level(card.preset, option);
            }
            if (same) {
                return card;
            }
        }
        return null;
    }

    private void stock(@Nullable Preset preset) {
        for (CampaignOption<Integer> option : SupportPlan.SPARES) {
            spares.put(option, level(preset, option));
        }
        sparesRead = true;
        changed.run();
    }

    private void stock(Bin bin, int level) {
        int kept = MathUtils.clamp(level, 0, LEVEL_MOST);
        if (kept != spares.get(bin.option)) {
            spares.put(bin.option, kept);
            sparesRead = true;
            changed.run();
        }
    }

    /** What the player chose, the spare parts left to the rules until they are read. */
    SupportPlan chosenPlan() {
        return new SupportPlan(coverage, skills, named, sparesRead ? new HashMap<>(spares) : null, months,
              MINIMUMS[minimum], loan, ownShips, bestPilots, callsigns, naming);
    }

    /** The step's summary for the strip: the spare parts' ready level, or that the player set their own. */
    String name() {
        PresetCard card = matched();
        if (card == null) {
            return getText("NewCampaign.support.custom");
        }
        return getText("NewCampaign.support.preset." + (card.preset == null ? "rules" : card.preset.key));
    }

    /** Sets the controls and words to the choices as they stand. */
    private void refresh() {
        syncing = true;
        for (RoleCard card : roleCards.values()) {
            card.refresh();
        }
        assistants.refresh();
        syncing = false;
        hero.setText(UiTheme.upper(getFormattedText("NewCampaign.support.months", months)));
    }

    void layout(float width, float height) {
        setSize(width, height);
        place();
    }

    private boolean showing(Role role) {
        return role.always || role.need(demand) > 0;
    }

    private void place() {
        float width = getWidth();
        float height = getHeight();
        if (width <= 0) {
            return;
        }
        SetupLayout.heading(heading, subtitle, height);
        float top = height - CONTENT_TOP;
        float bottom = MARGIN;
        float side = MathUtils.round(MathUtils.clamp(width * 0.33f, 380, 480));
        float left = width - 2 * MARGIN - GAP - side;
        // The role cards keep room for all below their portraits; the spare parts take what is left
        float staffLeast = CAPTION_ROW + PAD + CARD_BELOW + ART_LEAST;
        float staffHeight = MathUtils.round(Math.max(staffLeast, (top - bottom - GAP) * 0.47f));
        staffBox.set(MARGIN, top - staffHeight, left, staffHeight);
        sparesBox.set(MARGIN, bottom, left, top - staffHeight - GAP - bottom);
        sideBox.set(width - MARGIN - side, bottom, side, top - bottom);
        placeStaff();
        placeSpares();
        placeSide();
    }

    /** Puts {@code label} at the top left of {@code box}, as its caption. */
    private static void captionAt(Label label, Rectangle box) {
        label.pack();
        label.setPosition(box.x + PAD, MathUtils.round(box.y + box.height - PAD - label.getHeight()));
    }

    /** Puts {@code label} at the top right of {@code box}, level with its caption. */
    private static void noteAt(Label label, Rectangle box) {
        label.pack();
        label.setPosition(MathUtils.round(box.x + box.width - PAD - label.getWidth()),
              MathUtils.round(box.y + box.height - PAD - label.getHeight()));
    }

    private void placeStaff() {
        captionAt(staffCaption, staffBox);
        noteAt(estimate, staffBox);
        int shown = 1;
        for (Role role : Role.values()) {
            shown += showing(role) ? 1 : 0;
        }
        float inner = staffBox.width - 2 * PAD;
        float cardWidth = Math.min(CARD_MOST, MathUtils.floor((inner - (shown - 1) * CARD_GAP) / shown));
        float cardHeight = staffBox.height - CAPTION_ROW - PAD;
        float x = staffBox.x + PAD;
        float y = staffBox.y + PAD;
        for (Role role : Role.values()) {
            RoleCard card = roleCards.get(role);
            card.setVisible(showing(role));
            if (card.isVisible()) {
                card.place(x, y, cardWidth, cardHeight);
                x += cardWidth + CARD_GAP;
            }
        }
        assistants.place(x, y, cardWidth, cardHeight);
    }

    private void placeSpares() {
        captionAt(sparesCaption, sparesBox);
        pages.setSize(pages.getPrefWidth(), pages.getPrefHeight());
        pages.setPosition(MathUtils.round(sparesBox.x + sparesBox.width - PAD - pages.getWidth()),
              MathUtils.round(sparesCaption.getY() + (sparesCaption.getHeight() - pages.getHeight()) / 2));
        float inner = sparesBox.width - 2 * PAD;
        int columns = 4;
        int rows = MathUtils.ceil(Bin.COMMON / (float) columns);
        float captionBottom = Math.min(sparesBox.y + sparesBox.height - CAPTION_ROW, pages.getY() - 10);
        // When the bins would go short, the ready levels give up some of their height to them first
        float roomy = (captionBottom - PRESET_HEIGHT - GAP - sparesBox.y - PAD - (rows - 1) * CARD_GAP) / rows;
        float presetHeight = roomy < BIN_SHORT ? PRESET_LEAST : PRESET_HEIGHT;
        float presetWidth = Math.min(PRESET_MOST,
              MathUtils.floor((inner - (presets.size() - 1) * CARD_GAP) / presets.size()));
        // The pages' switch stands taller than the caption, so the ready levels start below it
        float presetY = captionBottom - presetHeight;
        for (int i = 0; i < presets.size(); i++) {
            presets.get(i).place(sparesBox.x + PAD + i * (presetWidth + CARD_GAP), presetY, presetWidth,
                  presetHeight);
        }
        // Both pages lay out on the same grid, so turning one keeps every card where the other's was
        float binWidth = MathUtils.floor((inner - (columns - 1) * CARD_GAP) / columns);
        float gridTop = presetY - (presetHeight < PRESET_HEIGHT ? CARD_GAP : GAP);
        float binHeight = MathUtils.floor((gridTop - sparesBox.y - PAD - (rows - 1) * CARD_GAP) / rows);
        for (int i = 0; i < bins.size(); i++) {
            BinCard card = bins.get(i);
            int slot = i < Bin.COMMON ? i : i - Bin.COMMON;
            card.setVisible((i < Bin.COMMON) == (page == 0));
            int column = slot % columns;
            int row = slot / columns;
            card.place(sparesBox.x + PAD + column * (binWidth + CARD_GAP),
                  gridTop - (row + 1) * binHeight - row * CARD_GAP, binWidth, binHeight);
        }
    }

    private void placeSide() {
        float x = sideBox.x + PAD;
        float inner = sideBox.width - 2 * PAD;
        hero.pack();
        runningCosts.pack();
        minimumLabel.pack();
        float heroHeight = hero.getHeight();
        float costsHeight = costs.place(inner);
        float chest = CAPTION_ROW + heroHeight + 4 + runningCosts.getHeight() + 8 + costsHeight + 14
              + MonthTrack.HEIGHT + 10 + 2 * ROW;
        float fixed = chest + 2 * SUB_CAPTION + 2 * ROW;
        // What the lift, the chain of command and the gaps around them share, the officers before the lift's cards
        float room = sideBox.height - 2 * PAD - fixed - 2 * SECTION_LEAST;
        int count = officers.size();
        float chainFull = count == 0 ? 0 : 6 + count * CHAIN_ROW;
        float lift = MathUtils.clamp(room - chainFull, LIFT_LEAST, LIFT_MOST);
        int rows = MathUtils.clamp(MathUtils.floor((room - lift - 6) / CHAIN_ROW), 0, count);
        float chainHeight = rows == 0 ? 0 : 6 + rows * CHAIN_ROW;
        float gap = MathUtils.clamp(SECTION_LEAST + (room - lift - chainHeight) / 2, SECTION_LEAST, SECTION_MOST);

        Rectangle section = new Rectangle(sideBox);
        float top = sideBox.y + sideBox.height;
        section.height = top - section.y;
        captionAt(chestCaption, section);
        float y = top - CAPTION_ROW;
        hero.setPosition(x, MathUtils.round(y - heroHeight));
        y -= heroHeight + 4;
        runningCosts.setPosition(x, MathUtils.round(y - runningCosts.getHeight()));
        y -= runningCosts.getHeight() + 8;
        costs.setPosition(x, MathUtils.round(y - costsHeight));
        y -= costsHeight + 14;
        track.setBounds(x, MathUtils.round(y - MonthTrack.HEIGHT), inner, MonthTrack.HEIGHT);
        y -= MonthTrack.HEIGHT + 10;
        minimumLabel.setPosition(x, MathUtils.round(y - (ROW + minimumLabel.getHeight()) / 2));
        minimumSelector.setSize(minimumSelector.getPrefWidth(), minimumSelector.getPrefHeight());
        minimumSelector.setPosition(MathUtils.round(x + inner - minimumSelector.getWidth()),
              MathUtils.round(y - (ROW + minimumSelector.getHeight()) / 2));
        y -= ROW;
        loanToggle.setBounds(x, y - ROW, inner, ROW);
        y -= ROW + gap;

        section.height = y + PAD - section.y;
        captionAt(liftCaption, section);
        y -= SUB_CAPTION;
        float liftWidth = MathUtils.floor((inner - CARD_GAP) / 2);
        passage.place(x, y - lift, liftWidth, lift);
        owned.place(x + liftWidth + CARD_GAP, y - lift, inner - liftWidth - CARD_GAP, lift);
        y -= lift + gap;

        section.height = y + PAD - section.y;
        captionAt(leadershipCaption, section);
        y -= SUB_CAPTION;
        pilotsToggle.setBounds(x, y - ROW, inner, ROW);
        y -= ROW;
        callsignsToggle.setBounds(x, y - ROW, inner, ROW);
        y -= ROW;
        placeChain(x, y - chainHeight, inner, rows);
    }

    /** Sets the officers the force was rolled with as the chain of command's rows. */
    private void officers(List<ForceStep.Officer> chain) {
        for (Label[] row : officers) {
            row[0].remove();
            row[1].remove();
        }
        officers.clear();
        for (ForceStep.Officer officer : chain) {
            Label post = label(UiTheme.upper(officer.post()), "hud-caption", 12, SetupColors.MUTED);
            Label name = label(officer.name(), "hud-body", 14, UiTheme.TEXT);
            name.setEllipsis(true);
            this.chain.addActor(post);
            this.chain.addActor(name);
            officers.add(new Label[] { post, name });
        }
    }

    /** Lays the first {@code rows} officers out under the leadership toggles, in {@code width} from x, y up. */
    private void placeChain(float x, float y, float width, int rows) {
        chain.setBounds(x, y, width, rows * CHAIN_ROW + (rows == 0 ? 0 : 6));
        chain.setVisible(rows > 0);
        // Short of room for all of them, the last row counts those left out
        boolean cut = rows < officers.size() && rows > 1;
        int named = cut ? rows - 1 : rows;
        chainMore.setVisible(cut);
        if (cut) {
            chainMore.setText(getFormattedText("NewCampaign.support.chainMore", officers.size() - named));
            chainMore.pack();
            chainMore.setPosition(0, MathUtils.round((CHAIN_ROW - chainMore.getHeight()) / 2));
        }
        float postWidth = MathUtils.round(width * 0.42f);
        for (int i = 0; i < officers.size(); i++) {
            Label[] row = officers.get(i);
            boolean shown = i < named;
            row[0].setVisible(shown);
            row[1].setVisible(shown);
            if (!shown) {
                continue;
            }
            float rowY = (rows - 1 - i) * CHAIN_ROW;
            row[0].pack();
            row[0].setEllipsis(true);
            row[0].setWidth(Math.min(row[0].getWidth(), postWidth - 8));
            row[0].setPosition(0, MathUtils.round(rowY + (CHAIN_ROW - row[0].getHeight()) / 2));
            row[1].pack();
            float nameWidth = Math.min(row[1].getPrefWidth(), width - postWidth);
            row[1].setWidth(nameWidth);
            row[1].setPosition(MathUtils.round(width - nameWidth),
                  MathUtils.round(rowY + (CHAIN_ROW - row[1].getHeight()) / 2));
        }
    }
    /** Sets {@code boxes} to what the map's names keep out of: the heading and the panels. */
    void keepOut(FloatArray boxes) {
        boxes.clear();
        float pad = 10;
        SetupLayout.keepOut(boxes, heading, subtitle);
        boxes.addAll(MARGIN - pad, MARGIN - pad, getWidth() - MARGIN + pad, getHeight() - CONTENT_TOP + pad);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float alpha = parentAlpha * getColor().a;
        SetupLayout.shade(paint, batch, alpha, heading);
        for (Rectangle box : new Rectangle[] { staffBox, sparesBox, sideBox }) {
            paint.rect(batch, SetupColors.PANEL, alpha, box.x, box.y, box.width, box.height);
            paint.frame(batch, SetupColors.SUBTLE, alpha, box.x, box.y, box.width, box.height, 1);
        }
        super.draw(batch, parentAlpha);
    }

    void dispose() {
        executor.shutdownNow();
    }

    /** Draws a switch at {@code x, y}, lit as far as {@code on}. */
    private void drawSwitch(Batch batch, float alpha, float x, float y, float on) {
        float width = 36;
        float height = 18;
        float knob = 10;
        paint.rect(batch, ROLL_FILL, alpha * on, x, y, width, height);
        paint.frame(batch, SetupColors.mix(SetupColors.CONTROL, UiTheme.MINT, on), alpha, x, y, width, height, 1);
        paint.rect(batch, SetupColors.mix(SetupColors.MUTED, UiTheme.MINT, on), alpha,
              MathUtils.round(x + 4 + (width - 8 - knob) * on), y + (height - knob) / 2, knob, knob);
    }

    /** Draws a card's ground and frame, as the rules step's cards are drawn, lit and hovered as far as given. */
    private void drawCard(Batch batch, float alpha, float x, float y, float width, float height, float lit,
          float hover) {
        paint.rect(batch, SetupColors.mix(SetupColors.PLATE, CARD_HOVER, Math.max(lit, hover)), alpha, x, y, width,
              height);
        paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, SetupColors.CONTROL, hover), alpha * (1 - lit), x, y,
              width, height, 1);
        paint.frame(batch, UiTheme.MINT, alpha * lit, x, y, width, height, 1);
    }

    /** A support role's card: its portrait, how many are hired against what the force needs, and how skilled. */
    private final class RoleCard extends Group {
        private final Role role;
        private final Label name;
        private final Label sub;
        private final Label hireCaption;
        private final Label need;
        private final Label skillCaption;
        private final UiStepper stepper;
        private final UiSelect skill;
        Texture muted;
        Texture vivid;
        private float art;
        private float hiring;

        RoleCard(Role role) {
            this.role = role;
            setTransform(false);
            name = add(UiTheme.upper(getText("NewCampaign.support.role." + role.key)), "hud-heading", 18,
                  UiTheme.TEXT);
            sub = add(getText("NewCampaign.support.role." + role.key + ".sub"), "hud-body", 12, SetupColors.MUTED);
            hireCaption = add(UiTheme.upper(getText("NewCampaign.support.hire")), "hud-caption", 10,
                  SetupColors.MUTED);
            need = add("", "hud-caption", 10, SetupColors.MUTED);
            skillCaption = add(UiTheme.upper(getText("NewCampaign.support.skill")), "hud-caption", 10,
                  SetupColors.MUTED);
            stepper = ui.stepper(0, 0, HIRE_MOST);
            UiKit.onChange(stepper, () -> {
                if (!syncing) {
                    hire(role, stepper.value());
                }
            });
            addActor(stepper);
            String[] names = new String[SKILL_KEYS.length];
            for (int i = 0; i < names.length; i++) {
                names[i] = getText("NewCampaign.support.skill." + SKILL_KEYS[i]);
            }
            skill = ui.tokenSelectInline(names);
            UiKit.onChange(skill, () -> {
                if (!syncing) {
                    skills.put(role.role, SKILLS[skill.getSelectedIndex()]);
                    changed.run();
                }
            });
            addActor(skill);
        }

        private Label add(String text, String font, float size, Color color) {
            Label label = ui.label(text, font, size, color);
            label.setTouchable(Touchable.disabled);
            addActor(label);
            return label;
        }

        void refresh() {
            int hired = hired(role);
            stepper.value(hired);
            need.setText(UiTheme.upper(getFormattedText("NewCampaign.support.need", role.need(demand))));
            SkillLevel level = skills.getOrDefault(role.role, SkillLevel.NONE);
            for (int i = 0; i < SKILLS.length; i++) {
                if (SKILLS[i] == level) {
                    skill.select(i);
                }
            }
            if (getWidth() > 0) {
                need.pack();
                need.setPosition(MathUtils.round(getWidth() - CARD_PAD - need.getWidth()), need.getY());
            }
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            art = MathUtils.clamp(height - CARD_BELOW, ART_LEAST, 140);
            float inner = width - 2 * CARD_PAD;
            name.pack();
            name.setPosition(CARD_PAD, MathUtils.round(height - art + 6));
            float top = height - art - 8;
            sub.pack();
            sub.setPosition(CARD_PAD, MathUtils.round(top - sub.getHeight()));
            top -= sub.getHeight() + 10;
            hireCaption.pack();
            hireCaption.setPosition(CARD_PAD, MathUtils.round(top - hireCaption.getHeight()));
            need.pack();
            need.setPosition(MathUtils.round(width - CARD_PAD - need.getWidth()), hireCaption.getY());
            top -= hireCaption.getHeight() + 4;
            stepper.setSize(inner, stepper.getPrefHeight());
            stepper.setPosition(CARD_PAD, MathUtils.round(top - stepper.getHeight()));
            top -= stepper.getHeight() + 10;
            skillCaption.pack();
            skillCaption.setPosition(CARD_PAD, MathUtils.round(top - skillCaption.getHeight()));
            top -= skillCaption.getHeight() + 4;
            skill.setSize(Math.min(inner, skill.getPrefWidth()), skill.getPrefHeight());
            skill.setPosition(CARD_PAD, MathUtils.round(top - skill.getHeight()));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            hiring = SetupColors.ease(hiring, hired(role) > 0 ? 1 : 0, delta);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            drawCard(batch, parentAlpha, x, y, width, height, 0, 0);
            float artY = y + height - art;
            if (muted != null && vivid != null) {
                paint.cover(batch, muted, parentAlpha, x + 1, artY, width - 2, art - 1);
                paint.cover(batch, vivid, parentAlpha * hiring, x + 1, artY, width - 2, art - 1);
            }
            paint.fade(batch, SetupColors.PLATE, parentAlpha, x + 1, artY, width - 2, art * 0.55f, true);
            super.draw(batch, parentAlpha);
        }
    }

    /** The card for the astechs and medics hired with the techs and doctors, as a pool or by name. */
    private final class AssistantsCard extends Group {
        private final Label name;
        private final Label astechs;
        private final Label medics;
        private final Label roster;
        private final UiSegmented mode;
        final Texture[] muted = new Texture[3];
        final Texture[] vivid = new Texture[3];
        private float art;
        private float hiring;

        AssistantsCard() {
            setTransform(false);
            name = add(UiTheme.upper(getText("NewCampaign.support.assistants")), "hud-heading", 18, UiTheme.TEXT);
            astechs = add("", "hud-body", 13, SetupColors.SECOND);
            medics = add("", "hud-body", 13, SetupColors.SECOND);
            roster = add("", "hud-body", 12, SetupColors.MUTED);
            mode = ui.tokenSegmented(true, getText("NewCampaign.support.pool"), getText("NewCampaign.support.named"));
            mode.select(named ? 1 : 0);
            UiKit.onChange(mode, () -> {
                if (!syncing) {
                    named = mode.getSelectedIndex() == 1;
                    refresh();
                    changed.run();
                }
            });
            addActor(mode);
            ui.tip(this).getActor().setText(getText("NewCampaign.support.assistants.tip"));
        }

        private Label add(String text, String font, float size, Color color) {
            Label label = ui.label(text, font, size, color);
            label.setTouchable(Touchable.disabled);
            addActor(label);
            return label;
        }

        void refresh() {
            astechs.setText(getFormattedText("NewCampaign.support.astechs",
                  techsHired() * SupportPersonnelGenerator.ASTECHS_PER_TECH));
            medics.setText(getFormattedText("NewCampaign.support.medics",
                  hired(Role.DOCTOR) * SupportPersonnelGenerator.MEDICS_PER_DOCTOR));
            roster.setText(getText(named ? "NewCampaign.support.onRoster" : "NewCampaign.support.offRoster"));
            mode.select(named ? 1 : 0);
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            art = MathUtils.clamp(height - CARD_BELOW, ART_LEAST, 140);
            name.pack();
            name.setPosition(CARD_PAD, MathUtils.round(height - art + 6));
            float top = height - art - 8;
            for (Label line : new Label[] { astechs, medics }) {
                line.pack();
                line.setPosition(CARD_PAD, MathUtils.round(top - line.getHeight()));
                top -= line.getHeight() + 2;
            }
            top -= 10;
            mode.setSize(mode.getPrefWidth(), mode.getPrefHeight());
            mode.setPosition(CARD_PAD, MathUtils.round(top - mode.getHeight()));
            top -= mode.getHeight() + 8;
            roster.pack();
            roster.setPosition(CARD_PAD, MathUtils.round(top - roster.getHeight()));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            hiring = SetupColors.ease(hiring, techsHired() + hired(Role.DOCTOR) > 0 ? 1 : 0, delta);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            drawCard(batch, parentAlpha, x, y, width, height, 0, 0);
            float artY = y + height - art;
            float slice = (width - 2) / 3;
            for (int i = 0; i < 3; i++) {
                if (muted[i] != null && vivid[i] != null) {
                    float sliceX = MathUtils.round(x + 1 + i * slice);
                    float sliceWidth = MathUtils.round(x + 1 + (i + 1) * slice) - sliceX;
                    paint.cover(batch, muted[i], parentAlpha, sliceX, artY, sliceWidth, art - 1);
                    paint.cover(batch, vivid[i], parentAlpha * hiring, sliceX, artY, sliceWidth, art - 1);
                }
            }
            paint.fade(batch, SetupColors.PLATE, parentAlpha, x + 1, artY, width - 2, art * 0.55f, true);
            super.draw(batch, parentAlpha);
        }
    }

    /** A ready level of spare parts, with a small chart of how much of each kind it keeps. */
    private final class PresetCard extends Group {
        @Nullable
        final Preset preset;
        private final Label name;
        private final ClickListener click;
        private float lit;
        private float hover;

        /** A card for {@code preset}, or for the rules' own levels when it is null. */
        PresetCard(@Nullable Preset preset) {
            this.preset = preset;
            setTransform(false);
            String key = preset == null ? "rules" : preset.key;
            name = ui.label(preset == null ? "" : getText("NewCampaign.support.preset." + key), "hud-body", 15,
                  SetupColors.SECOND);
            name.setTouchable(Touchable.disabled);
            addActor(name);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    stock(preset);
                }
            };
            addListener(click);
        }

        void named(String text) {
            name.setText(text);
            name.pack();
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            name.pack();
            name.setPosition(CHART_WIDTH + 2 * CARD_PAD, MathUtils.round((height - name.getHeight()) / 2));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, matched() == this ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float height = getHeight();
            drawCard(batch, parentAlpha, x, y, getWidth(), height, lit, hover);
            paint.ticks(batch, UiTheme.MINT, parentAlpha * lit, x - 4, y - 4, getWidth() + 8, height + 8, 8, 2);
            // A bar for each common kind, as tall as the level this preset keeps it at
            Bin[] kinds = Bin.values();
            float bar = (CHART_WIDTH - (Bin.COMMON - 1) * 2) / Bin.COMMON;
            float chartHeight = height - 24;
            float chartY = y + 12;
            for (int i = 0; i < Bin.COMMON; i++) {
                float level = Math.min(1, level(preset, kinds[i].option) / 200f);
                float barX = MathUtils.round(x + CARD_PAD + i * (bar + 2));
                paint.rect(batch, SetupColors.SUBTLE, parentAlpha, barX, chartY, MathUtils.round(bar), chartHeight);
                paint.rect(batch, SetupColors.mix(SetupColors.MUTED, UiTheme.MINT, Math.max(lit, hover * 0.5f)),
                      parentAlpha, barX, chartY, MathUtils.round(bar), MathUtils.round(chartHeight * level));
            }
            super.draw(batch, parentAlpha);
        }
    }

    /** A kind of spare part's bin: its icon, its level, and six bars between a minus and a plus to set it by. */
    private final class BinCard extends Group {
        private static final float ICON_MOST = 40;
        /** The pad above and below a card too short to stack its name over its level. */
        private static final float COMPACT_PAD = 8;
        private final Bin bin;
        private final Label name;
        private final Label level;
        /** The level as a short card shows it, level with the name. */
        private final Label small;
        private final Label note;
        private final UiButton less;
        private final UiButton more;
        private final ClickListener click;
        Texture icon;
        private float hover;
        private float shown = -1;
        private boolean compact;
        private float vpad = CARD_PAD;

        BinCard(Bin bin) {
            this.bin = bin;
            setTransform(false);
            name = ui.label(getText("NewCampaign.support.bin." + bin.key), "hud-body", 14, SetupColors.SECOND);
            name.setEllipsis(true);
            level = ui.label("0%", "hud-heading", 26, UiTheme.MINT);
            small = ui.label("0%", "hud-heading", 18, UiTheme.MINT);
            note = ui.label(getText("NewCampaign.support.notStocked"), "hud-body", 11, SetupColors.MUTED);
            for (Label label : new Label[] { name, level, small, note }) {
                label.setTouchable(Touchable.disabled);
                addActor(label);
            }
            less = ui.button("button-icon" + UiTheme.COMPACT, "remove", null, null);
            more = ui.button("button-icon" + UiTheme.COMPACT, "add", null, null);
            UiKit.onChange(less, () -> step(-1));
            UiKit.onChange(more, () -> step(1));
            addActor(less);
            addActor(more);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    float left = pipsLeft();
                    float right = pipsRight();
                    if (y <= less.getY() + less.getHeight() && x >= left && x < right) {
                        float width = (right - left) / PIPS;
                        int pip = MathUtils.clamp((int) ((x - left) / width), 0, PIPS - 1);
                        int now = spares.get(bin.option);
                        stock(bin, now == (pip + 1) * PIP_STEP ? pip * PIP_STEP : (pip + 1) * PIP_STEP);
                    }
                }

                @Override
                public void enter(InputEvent event, float x, float y, int pointer, @Nullable Actor fromActor) {
                    super.enter(event, x, y, pointer, fromActor);
                    Stage stage = getStage();
                    if (pointer == -1 && stage != null) {
                        stage.setScrollFocus(BinCard.this);
                    }
                }

                @Override
                public void exit(InputEvent event, float x, float y, int pointer, @Nullable Actor toActor) {
                    super.exit(event, x, y, pointer, toActor);
                    Stage stage = getStage();
                    if (pointer == -1 && stage != null && stage.getScrollFocus() == BinCard.this
                          && (toActor == null || !toActor.isDescendantOf(BinCard.this))) {
                        stage.setScrollFocus(null);
                    }
                }

                @Override
                public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                    step(-Math.round(Math.signum(amountY)));
                    return true;
                }
            };
            addListener(click);
            String tip = getText("NewCampaign.support.bin.tip");
            if (bin.explained) {
                tip = getText("NewCampaign.support.bin." + bin.key + ".tip") + "\n\n" + tip;
            }
            ui.tip(this).getActor().setText(tip);
        }

        /** Moves the level to the next step of ten up, or down, from where it stands. */
        private void step(int direction) {
            int now = spares.get(bin.option);
            if (direction > 0) {
                stock(bin, (now / LEVEL_STEP + 1) * LEVEL_STEP);
            } else if (direction < 0 && now > 0) {
                stock(bin, (now - 1) / LEVEL_STEP * LEVEL_STEP);
            }
        }

        private float pipsLeft() {
            return CARD_PAD + less.getWidth() + 8;
        }

        private float pipsRight() {
            return getWidth() - CARD_PAD - more.getWidth() - 8;
        }

        private float pad() {
            return vpad;
        }

        private float iconHeight() {
            if (compact) {
                return Math.max(name.getHeight(), small.getHeight());
            }
            return Math.min(ICON_MOST, getHeight() - less.getHeight() - 2 * pad() - 6);
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            shown = -1;
            less.setSize(less.getPrefWidth(), less.getPrefHeight());
            more.setSize(more.getPrefWidth(), more.getPrefHeight());
            name.pack();
            level.pack();
            small.pack();
            // A short card first gives up its pad, then lays its level beside its name
            float stacked = name.getHeight() + level.getHeight() + 4 + less.getHeight();
            compact = height < stacked + 2 * COMPACT_PAD;
            vpad = compact ? COMPACT_PAD : MathUtils.floor(Math.min(CARD_PAD, (height - stacked) / 2));
            float pad = pad();
            float iconWidth = MathUtils.round(iconHeight() * ICON_WIDTH / (float) ICON_HEIGHT);
            float textX = CARD_PAD + iconWidth + CARD_PAD;
            float levelRoom = compact ? small.getWidth() + 8 : 0;
            name.setWidth(Math.min(name.getPrefWidth(), width - textX - CARD_PAD - levelRoom));
            float row = compact ? Math.max(name.getHeight(), small.getHeight()) : name.getHeight();
            name.setPosition(textX, MathUtils.round(height - pad - (row + name.getHeight()) / 2));
            level.setVisible(!compact);
            small.setVisible(compact);
            less.setPosition(CARD_PAD, pad);
            more.setPosition(MathUtils.round(width - CARD_PAD - more.getWidth()), pad);
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            int now = spares.get(bin.option);
            less.setDisabled(now <= 0);
            more.setDisabled(now >= LEVEL_MOST);
            if (now != shown) {
                shown = now;
                Color color = now > 0 ? UiTheme.MINT : SetupColors.MUTED;
                for (Label label : new Label[] { level, small }) {
                    label.setText(getFormattedText("NewCampaign.support.percent", now));
                    label.setColor(color);
                    label.pack();
                }
                float textX = name.getX();
                if (compact) {
                    // The level stands at the right of the name's row, the name giving way to it
                    small.setPosition(MathUtils.round(getWidth() - CARD_PAD - small.getWidth()),
                          MathUtils.round(name.getY() + (name.getHeight() - small.getHeight()) / 2));
                    name.setWidth(Math.min(name.getPrefWidth(), small.getX() - 8 - textX));
                } else {
                    level.setPosition(textX, MathUtils.round(name.getY() - level.getHeight()));
                }
                // Beside the level, where it never meets the bars below
                note.setVisible(now == 0 && !compact);
                note.pack();
                note.setPosition(MathUtils.round(textX + level.getWidth() + 8),
                      MathUtils.round(level.getY() + (level.getHeight() - note.getHeight()) / 2));
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            int now = spares.get(bin.option);
            drawCard(batch, parentAlpha, x, y, width, height, 0, hover);
            if (icon != null) {
                float iconHeight = iconHeight();
                paint.image(batch, icon, Color.WHITE, parentAlpha * (now > 0 ? 1 : 0.35f), x + CARD_PAD,
                      MathUtils.round(y + height - pad() - iconHeight),
                      MathUtils.round(iconHeight * ICON_WIDTH / (float) ICON_HEIGHT), iconHeight);
            }
            float left = pipsLeft();
            float pip = (pipsRight() - left - (PIPS - 1) * 4) / PIPS;
            float pipY = MathUtils.round(y + less.getY() + (less.getHeight() - PIP_HEIGHT) / 2);
            for (int i = 0; i < PIPS; i++) {
                float pipX = MathUtils.round(x + left + i * (pip + 4));
                float full = MathUtils.clamp((now - i * PIP_STEP) / (float) PIP_STEP, 0, 1);
                paint.rect(batch, SetupColors.SUBTLE, parentAlpha, pipX, pipY, MathUtils.round(pip), PIP_HEIGHT);
                paint.rect(batch, UiTheme.MINT, parentAlpha * 0.85f, pipX, pipY, MathUtils.round(pip * full),
                      PIP_HEIGHT);
            }
            super.draw(batch, parentAlpha);
        }
    }
    /** The war chest's months of running costs: a cell for each month, clicked or dragged to set how many. */
    private final class MonthTrack extends Group {
        static final float HEIGHT = 54;
        private static final float CELLS_Y = 18;
        private static final float CELL_HEIGHT = 20;
        private final Label[] marks = new Label[4];

        MonthTrack() {
            setTransform(false);
            for (int i = 0; i < marks.length; i++) {
                marks[i] = ui.label(String.valueOf((i + 1) * 6), "hud-caption", 10, SetupColors.MUTED);
                marks[i].setTouchable(Touchable.disabled);
                addActor(marks[i]);
            }
            addListener(new InputListener() {
                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                    pick(x);
                    return true;
                }

                @Override
                public void touchDragged(InputEvent event, float x, float y, int pointer) {
                    pick(x);
                }
            });
        }

        private float cell() {
            return getWidth() / MONTHS_MOST;
        }

        private void pick(float x) {
            int picked = MathUtils.clamp(MathUtils.ceil(x / cell()), 1, MONTHS_MOST);
            if (picked != months) {
                months = picked;
                refresh();
                changed.run();
            }
        }

        @Override
        protected void sizeChanged() {
            for (int i = 0; i < marks.length; i++) {
                marks[i].pack();
                float right = (i + 1) * 6 * cell() - 2;
                marks[i].setPosition(MathUtils.round(right - marks[i].getWidth()), 0);
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float cell = cell();
            for (int i = 0; i < MONTHS_MOST; i++) {
                float cellX = MathUtils.round(x + i * cell);
                float cellWidth = MathUtils.round(x + (i + 1) * cell) - cellX - 2;
                paint.rect(batch, i < months ? UiTheme.MINT : SetupColors.SUBTLE, parentAlpha * (i < months ? 0.8f
                      : 1), cellX, y + CELLS_Y, cellWidth, CELL_HEIGHT);
            }
            paint.marker(batch, UiTheme.TEXT, parentAlpha, MathUtils.round(x + (months - 0.5f) * cell - 1),
                  y + CELLS_Y + CELL_HEIGHT + 3, 10, 7);
            super.draw(batch, parentAlpha);
        }
    }

    /** A yes-or-no choice in a row: its words at the left and a switch at the right, the row clicked to flip it. */
    private final class Toggle extends Group {
        private final Label name;
        @Nullable
        private final Label note;
        private final BooleanSupplier on;
        private final ClickListener click;
        private float lit;
        private float hover;

        Toggle(String text, @Nullable String noteText, BooleanSupplier on, Runnable flip, @Nullable String tip) {
            this.on = on;
            setTransform(false);
            name = ui.label(text, "hud-body", 14, SetupColors.SECOND);
            name.setTouchable(Touchable.disabled);
            addActor(name);
            note = noteText == null ? null : ui.label(noteText, "hud-body", 12, SetupColors.MUTED);
            if (note != null) {
                note.setTouchable(Touchable.disabled);
                addActor(note);
            }
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    flip.run();
                    changed.run();
                }
            };
            addListener(click);
            if (tip != null) {
                ui.tip(this).getActor().setText(tip);
            }
            lit = on.getAsBoolean() ? 1 : 0;
            SupportStep.this.addActor(this);
        }

        @Override
        protected void sizeChanged() {
            name.pack();
            name.setPosition(0, MathUtils.round((getHeight() - name.getHeight()) / 2));
            if (note != null) {
                note.pack();
                note.setPosition(MathUtils.round(Math.max(name.getWidth() + 24, getWidth() * 0.25f)),
                      MathUtils.round((getHeight() - note.getHeight()) / 2));
            }
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, on.getAsBoolean() ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, hover));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            drawSwitch(batch, parentAlpha, getX() + getWidth() - 36, MathUtils.round(getY() + (getHeight() - 18) / 2),
                  lit);
            super.draw(batch, parentAlpha);
        }
    }

    /** How the force travels: booking passage on others' DropShips, or owning the ones that carry it. */
    private final class LiftCard extends Group {
        private final boolean own;
        private final Label name;
        private final ClickListener click;
        private float lit;
        private float hover;

        LiftCard(boolean own) {
            this.own = own;
            setTransform(false);
            String key = own ? "own" : "passage";
            name = ui.label(getText("NewCampaign.support." + key), "hud-body", 16, SetupColors.SECOND);
            name.setTouchable(Touchable.disabled);
            addActor(name);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (ownShips != own) {
                        ownShips = own;
                        changed.run();
                    }
                }
            };
            addListener(click);
            ui.tip(this).getActor().setText(getText("NewCampaign.support." + key + ".tip"));
            lit = ownShips == own ? 1 : 0;
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            name.pack();
            name.setPosition(CARD_PAD, CARD_PAD);
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, ownShips == own ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            drawCard(batch, parentAlpha, x, y, width, height, lit, hover);
            paint.ticks(batch, UiTheme.MINT, parentAlpha * lit, x - 4, y - 4, width + 8, height + 8, 8, 2);
            if (own && dropShip != null) {
                // As tall as the card allows, beside the name and no wider than half the card
                float shipWidth = Math.min(Math.min(width * 0.5f, width - 3 * CARD_PAD - name.getWidth()),
                      (height - 2 * CARD_PAD) * 289 / 151f);
                float shipHeight = shipWidth * 151 / 289f;
                paint.image(batch, dropShip, SetupColors.mix(SetupColors.MUTED, UiTheme.MINT, lit), parentAlpha,
                      MathUtils.round(x + width - CARD_PAD - shipWidth), MathUtils.round(y + height - CARD_PAD
                            - shipHeight), shipWidth, shipHeight);
            }
            super.draw(batch, parentAlpha);
        }
    }

    /**
     * The running costs the rules charge, which the war chest's months are counted in: each a square and its name, a
     * filled square for those charged and an empty one for those not, wrapping to as many lines as they need.
     */
    private final class CostRow extends Group {
        private static final float SQUARE = 8;
        private static final float ITEM_GAP = 16;
        private final Map<Cost, Label> names = new EnumMap<>(Cost.class);
        private final Set<Cost> charged = EnumSet.allOf(Cost.class);

        CostRow() {
            setTransform(false);
            for (Cost cost : Cost.values()) {
                Label label = ui.label(getText("NewCampaign.support.cost." + cost.key), "hud-body", 12,
                      SetupColors.SECOND);
                label.setTouchable(Touchable.disabled);
                names.put(cost, label);
                addActor(label);
            }
            ui.tip(this).getActor().setText(getText("NewCampaign.support.costs.tip"));
            charged(charged);
        }

        void charged(Set<Cost> costs) {
            if (costs != charged) {
                charged.clear();
                charged.addAll(costs);
            }
            for (Map.Entry<Cost, Label> entry : names.entrySet()) {
                entry.getValue().setColor(charged.contains(entry.getKey()) ? SetupColors.SECOND : SetupColors.MUTED);
            }
        }

        /** Lays the names out in {@code width}, and returns how tall that makes the row. */
        float place(float width) {
            float x = 0;
            int lines = 1;
            for (Label label : names.values()) {
                label.pack();
                float item = SQUARE + 6 + label.getWidth();
                if (x > 0 && x + item > width) {
                    x = 0;
                    lines++;
                }
                x += item + ITEM_GAP;
            }
            float height = lines * COST_ROW;
            x = 0;
            int line = 0;
            for (Label label : names.values()) {
                float item = SQUARE + 6 + label.getWidth();
                if (x > 0 && x + item > width) {
                    x = 0;
                    line++;
                }
                label.setPosition(MathUtils.round(x + SQUARE + 6),
                      MathUtils.round(height - (line + 1) * COST_ROW + (COST_ROW - label.getHeight()) / 2));
                x += item + ITEM_GAP;
            }
            setSize(width, height);
            return height;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            for (Map.Entry<Cost, Label> entry : names.entrySet()) {
                Label label = entry.getValue();
                float squareX = getX() + label.getX() - 6 - SQUARE;
                float squareY = MathUtils.round(getY() + label.getY() + (label.getHeight() - SQUARE) / 2);
                if (charged.contains(entry.getKey())) {
                    paint.rect(batch, UiTheme.MINT, parentAlpha, squareX, squareY, SQUARE, SQUARE);
                } else {
                    paint.frame(batch, SetupColors.MUTED, parentAlpha, squareX, squareY, SQUARE, SQUARE, 1);
                }
            }
            super.draw(batch, parentAlpha);
        }
    }}
