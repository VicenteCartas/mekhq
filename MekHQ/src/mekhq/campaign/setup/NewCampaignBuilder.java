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
package mekhq.campaign.setup;

import static java.util.Arrays.sort;
import static mekhq.campaign.enums.DailyReportType.POLITICS;
import static mekhq.campaign.universe.warriorsAlmanac.WarriorsAlmanacEntry.buildAlmanacPartsData;
import static mekhq.campaign.universe.warriorsAlmanac.WarriorsAlmanacEntry.buildAlmanacUnitsData;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.annotation.Nullable;
import megamek.client.generator.RandomCallsignGenerator;
import megamek.client.generator.RandomNameGenerator;
import megamek.client.ratgenerator.ForceDescriptor;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.options.OptionsConstants;
import megamek.logging.MMLogger;
import mekhq.CampaignPreset;
import mekhq.MHQStaticDirectoryManager;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.CampaignFactory;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.events.OptionsChangedEvent;
import mekhq.campaign.finances.CurrencyManager;
import mekhq.campaign.finances.financialInstitutions.FinancialInstitutions;
import mekhq.campaign.io.CustomUnitFileUUIDRepair;
import mekhq.campaign.mission.scenarios.atb.AtBScenarioModifier;
import mekhq.campaign.personnel.Bloodname;
import mekhq.campaign.personnel.SpecialAbility;
import mekhq.campaign.personnel.backgrounds.RandomCompanyNameGenerator;
import mekhq.campaign.personnel.medical.advancedMedical.InjuryTypes;
import mekhq.campaign.personnel.ranks.Ranks;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.reputation.camOpsReputation.ForceReputationController;
import mekhq.campaign.roleplay.RandomOracleGenerator;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.StartingLocationChoice;
import mekhq.campaign.universe.Systems;
import mekhq.campaign.universe.commandGeneration.CommandGenerationOptions;
import mekhq.campaign.universe.commandGeneration.ratgen.CommandGenerator;
import mekhq.campaign.universe.commandGeneration.ratgen.RulesetEngineBootstrap;
import mekhq.campaign.universe.enums.StartingLocationMode;
import mekhq.campaign.universe.eras.Eras;
import mekhq.campaign.universe.factionHints.WarAndPeaceProcessor;
import mekhq.campaign.universe.factionStanding.FactionStandings;

/**
 * Builds a new campaign from a {@link NewCampaignPlan} without any windows, as the command post's new-campaign flow
 * does once the player has made their choices. It does what the campaign window's loading dialog does for a new
 * campaign, with the choices the flow made in place of the dialogs that dialog opens: the preset picker, the campaign
 * options and the rare personnel offer. Runs off the Swing and GPU threads; reading the reference data and building
 * take a while.
 */
public final class NewCampaignBuilder {
    private static final MMLogger LOGGER = MMLogger.create(NewCampaignBuilder.class);

    private NewCampaignBuilder() {
    }

    /**
     * Reads the universe the flow shows its choices from, and the campaign is built in: currencies, eras, ranks,
     * skills, abilities, factions, names, systems and the portraits and camouflage directories. The units are read
     * by MegaMek's own cache, which {@link #build} waits for.
     *
     * @throws Exception when a data file cannot be read
     */
    public static void loadReferenceData() throws Exception {
        CurrencyManager.getInstance().loadCurrencies();
        Eras.initializeEras();
        FinancialInstitutions.initializeFinancialInstitutions();
        InjuryTypes.registerAll();
        Ranks.initializeRankSystems();
        SkillType.initializeTypes();
        sort(SkillType.getSkillList());
        SpecialAbility.initializeSPA(false);
        AtBScenarioModifier.initializeScenarioModifiers(false);
        Factions.setInstance(Factions.loadDefault(false));
        RandomNameGenerator.getInstance();
        RandomCallsignGenerator.getInstance();
        RandomCompanyNameGenerator.getInstance();
        RandomOracleGenerator.getInstance();
        Bloodname.loadBloodnameData();
        Systems.initializeDefaultSystems();
        MHQStaticDirectoryManager.initialize();
    }

    /**
     * Builds the campaign {@code plan} describes, once {@link #loadReferenceData} has read the universe.
     *
     * @throws InterruptedException when interrupted while MegaMek still reads the units
     */
    public static Campaign build(NewCampaignPlan plan) throws InterruptedException {
        while (!MekSummaryCache.getInstance().isInitialized()) {
            Thread.sleep(50);
        }
        CustomUnitFileUUIDRepair.repairCustomUnitFiles();

        LOGGER.info("Starting a new campaign on {} from the command post", plan.start());
        Campaign campaign = CampaignFactory.createCampaign();
        CampaignPreset preset = plan.rules() == null ? preset(plan.presetTitle())
              : CampaignPreset.createDetachedCopy(plan.rules());
        if (preset != null) {
            apply(campaign, preset);
        }

        choose(campaign, plan);
        PlanetarySystem home = plan.systemId() == null ? null
              : Systems.getInstance().getSystemById(plan.systemId());
        if (home != null && home.getPrimaryPlanet() != null) {
            campaign.setStartingSystem(home.getPrimaryPlanet());
        } else {
            campaign.setStartingSystem(campaign.getNewCampaignStartingPlanet(new StartingLocationChoice(
                  StartingLocationMode.MERCENARY_CAPITAL, null, true, false)));
            if (preset != null && preset.getPlanet() != null) {
                campaign.setStartingSystem(preset.getPlanet());
            }
        }
        if (plan.force() != null) {
            commit(campaign, plan.force(), plan.support() == null ? SupportPlan.defaults() : plan.support());
        }

        ForceReputationController reputation = new ForceReputationController();
        reputation.initializeReputation(campaign);
        campaign.getPlayerForce().setCamOpsReputation(reputation);

        CampaignOptions options = campaign.getCampaignOptions();
        if (options.get(CampaignOption.TRACK_FACTION_STANDING)) {
            FactionStandings standings = campaign.getPlayerForce().getFactionStandings();
            String report = standings.updateClimateRegard(campaign.getPlayerForce().getFaction(),
                  campaign.getLocalDate(), options.get(CampaignOption.REGARD_MULTIPLIER), true);
            campaign.addReport(POLITICS, report);
        }

        campaign.beginReport("<b>" + MekHQ.getMHQOptions().getLongDisplayFormattedDate(campaign.getLocalDate())
              + "</b>");
        campaign.getPlayerForce().getHumanResources().setMarriage(options.get(CampaignOption.RANDOM_MARRIAGE_METHOD)
              .getMethod(options));
        campaign.getPlayerForce().getHumanResources().setDivorce(options.get(CampaignOption.RANDOM_DIVORCE_METHOD)
              .getMethod(options));
        campaign.getPlayerForce().getHumanResources().setProcreation(options
              .get(CampaignOption.RANDOM_PROCREATION_METHOD).getMethod(options));
        campaign.getPlayerForce().getHumanResources().refreshApplicants(campaign, true);
        if (!options.get(CampaignOption.UNIT_MARKET_METHOD).isNone()) {
            campaign.setUnitMarket(options.get(CampaignOption.UNIT_MARKET_METHOD).getUnitMarket());
            campaign.getUnitMarket().generateUnitOffers(campaign);
        }
        campaign.reloadNews();
        campaign.readNews();
        campaign.setGMMode(preset == null || preset.isGM());
        if (options.isUseStratCon()) {
            campaign.initAtB(true);
        }
        campaign.initTurnover();

        boolean clan = campaign.getPlayerForce().isClanForce();
        campaign.setPartsAlmanac(buildAlmanacPartsData(campaign.getPartsStore(), clan));
        campaign.setUnitsAlmanac(buildAlmanacUnitsData());
        return campaign;
    }

    /**
     * Tells the player of the wars, rivalries and alliances their faction is in on the day {@code campaign} starts, as
     * a campaign loaded from a file does. Swing thread, once the campaign is shown: the notices open as dialogs, which
     * a screen hosting the campaign shows as transmissions.
     */
    public static void announce(Campaign campaign) {
        new WarAndPeaceProcessor(campaign, true);
    }

    /**
     * Puts the force rolled in the flow into {@code campaign} as the command generator builds one: its units and their
     * crews in formations, and the support staff, spares, money and lift {@code support} chose for it. What the player
     * left behind stays out.
     */
    private static void commit(Campaign campaign, ForceDescriptor force, SupportPlan support) {
        RulesetEngineBootstrap.ensureLoaded(campaign.getGameYear());
        CommandGenerationOptions options = new CommandGenerationOptions();
        Faction faction = campaign.getPlayerForce().getFaction();
        if (faction != null) {
            options.setSpecifiedFaction(faction);
        }
        support.applyTo(options);
        support.applyTo(campaign.getCampaignOptions());
        options.getForceDescriptorSnapshot().populateFromForceDescriptor(force);
        if (!support.ownShips()) {
            CommandGenerator.applyToCampaign(campaign, options, force, null, true);
            return;
        }
        // The force was rolled without its ships; owning them, it gets the DropShips for everything it fields, and
        // the cargo ships for what it carries, once all of it exists
        options.getForceDescriptorSnapshot().setDropshipPct(1.0);
        Set<UUID> before = CommandGenerator.snapshotPersonnelIds(campaign);
        CommandGenerator.applyToCampaign(campaign, options, force, null, false);
        CommandGenerator.topUpLift(campaign, options, CommandGenerator.snapshotHangarUnitIds(campaign));
        CommandGenerator.generateSupportFromToe(campaign, options, null);
        CommandGenerator.completeBuild(campaign, options, null);
        CommandGenerator.applyRosterFlags(campaign, options, CommandGenerator.personsAddedSince(campaign, before));
        CommandGenerator.processStartingCash(campaign, options);
    }

    /**
     * The campaign options of the rules the flow chose, without building a campaign: {@code rules} when the player
     * changed them or read them from a file, otherwise those of the preset titled {@code title}. Reading the presets
     * takes a while; call it off the GPU thread.
     *
     * @return the options, or null when the rules leave them out or there are no presets
     */
    public static @Nullable CampaignOptions rulesOptions(@Nullable String title, @Nullable CampaignPreset rules) {
        CampaignPreset preset = rules != null ? rules : preset(title);
        return preset == null ? null : preset.getCampaignOptions();
    }

    /** Sets {@code campaign} up with the start, the faction, the name and the colours {@code plan} chose. */
    private static void choose(Campaign campaign, NewCampaignPlan plan) {
        campaign.setLocalDate(plan.start());
        campaign.setCampaignStartDate(plan.start());
        campaign.getGameOptions().getOption(OptionsConstants.ALLOWED_YEAR).setValue(campaign.getGameYear());
        Faction faction = plan.factionCode() == null ? null : Factions.getInstance().getFaction(plan.factionCode());
        if (faction != null) {
            campaign.getPlayerForce().setFaction(faction);
        }
        if (plan.name() != null && !plan.name().isBlank()) {
            campaign.getPlayerForce().setName(plan.name());
        }
        if (plan.camouflage() != null) {
            campaign.getPlayerForce().setCamouflage(plan.camouflage());
        }
        if (plan.unitIcon() != null) {
            campaign.getPlayerForce().setUnitIcon(plan.unitIcon());
        }
        campaign.getPlayerForce().getFormations().setName(campaign.getPlayerForce().getName());
    }

    /**
     * Waits for MegaMek's units, then makes a campaign that only shows {@code plan}'s choices: the start, the faction,
     * the name and the colours. The rules' editor fills the pages a preset leaves out from it.
     *
     * @throws InterruptedException when interrupted while MegaMek still reads the units
     */
    public static Campaign sketch(NewCampaignPlan plan) throws InterruptedException {
        while (!MekSummaryCache.getInstance().isInitialized()) {
            Thread.sleep(50);
        }
        Campaign campaign = CampaignFactory.createCampaign();
        choose(campaign, plan);
        return campaign;
    }

    /**
     * A copy of the rules {@code plan} plays by for the player to change, owning all its objects: the plan's own when
     * it has them, otherwise the preset it names. The sections that preset leaves out are taken from {@code sketch},
     * the skills and the abilities from those MekHQ read.
     *
     * @return the copy, or null when there are no presets or one could not be copied
     */
    public static @Nullable CampaignPreset editableRules(NewCampaignPlan plan, Campaign sketch) {
        CampaignPreset source = plan.rules() == null ? preset(plan.presetTitle()) : plan.rules();
        CampaignPreset rules = source == null ? null : CampaignPreset.createDetachedCopy(source);
        if (rules == null) {
            return null;
        }
        CampaignPreset live = new CampaignPreset();
        live.setGameOptions(sketch.getGameOptions());
        live.setCampaignOptions(sketch.getCampaignOptions());
        live.setRandomSkillPreferences(sketch.getRandomSkillPreferences());
        live.setSkills(SkillType.getSkillHash());
        live.setSpecialAbilities(SpecialAbility.getSpecialAbilities());
        CampaignPreset defaults = CampaignPreset.createDetachedCopy(live);
        if (defaults == null) {
            return null;
        }
        if (rules.getGameOptions() == null) {
            rules.setGameOptions(defaults.getGameOptions());
        }
        if (rules.getCampaignOptions() == null) {
            rules.setCampaignOptions(defaults.getCampaignOptions());
        }
        if (rules.getRandomSkillPreferences() == null) {
            rules.setRandomSkillPreferences(defaults.getRandomSkillPreferences());
        }
        if (rules.getSkills().isEmpty()) {
            rules.setSkills(defaults.getSkills());
        }
        if (rules.getSpecialAbilities().isEmpty()) {
            rules.setSpecialAbilities(defaults.getSpecialAbilities());
        }
        return rules;
    }

    /** The shipped or saved preset titled {@code title}, or the first when null or none is; null when there are none. */
    private static @Nullable CampaignPreset preset(@Nullable String title) {
        List<CampaignPreset> presets = CampaignPreset.getCampaignPresets();
        return presets.stream().filter(preset -> preset.getTitle().equals(title)).findFirst()
              .orElse(presets.isEmpty() ? null : presets.get(0));
    }

    /** Plays {@code campaign} by {@code preset}'s rules: its options, skills and abilities. */
    private static void apply(Campaign campaign, CampaignPreset preset) {
        // A preset may leave a section out; the campaign keeps its default for it
        if (preset.getCampaignOptions() != null) {
            campaign.setCampaignOptions(preset.getCampaignOptions());
        }
        if (preset.getGameOptions() != null) {
            campaign.setGameOptions(preset.getGameOptions());
        }
        if (preset.getRandomSkillPreferences() != null) {
            campaign.setRandomSkillPreferences(preset.getRandomSkillPreferences());
        }
        campaign.getCampaignOptions().updateGameOptionsFromCampaignOptions(campaign.getGameOptions());

        Map<String, SkillType> skills = preset.getSkills();
        for (String name : SkillType.getSkillList()) {
            SkillType stored = SkillType.getType(name);
            SkillType wanted = skills.get(name);
            if (stored == null || wanted == null) {
                continue;
            }
            stored.setTarget(wanted.getTarget());
            Integer[] costs = wanted.getCosts();
            for (int level = 0; level < Math.min(stored.getCosts().length, costs.length); level++) {
                try {
                    SkillType.setCost(name, costs[level], level);
                } catch (IllegalArgumentException exception) {
                    LOGGER.info("Skipping outdated skill level: {}", name);
                }
            }
            stored.setNaturalAptitudeCost(wanted.getNaturalAptitudeCost());
            stored.setGreenLevel(wanted.getGreenLevel());
            stored.setRegularLevel(wanted.getRegularLevel());
            stored.setVeteranLevel(wanted.getVeteranLevel());
            stored.setEliteLevel(wanted.getEliteLevel());
            stored.setHeroicLevel(wanted.getHeroicLevel());
            stored.setLegendaryLevel(wanted.getLegendaryLevel());
        }
        SpecialAbility.replaceSpecialAbilities(preset.getSpecialAbilities());

        campaign.getCampaignOptions().applyGlobalSettings();
        campaign.resetRandomDeath();
        MekHQ.triggerEvent(new OptionsChangedEvent(campaign));
    }
}
