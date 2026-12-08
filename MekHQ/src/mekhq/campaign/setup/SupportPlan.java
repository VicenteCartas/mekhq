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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import jakarta.annotation.Nullable;
import megamek.common.enums.SkillLevel;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.universe.commandGeneration.CommandGenerationOptions;
import mekhq.campaign.universe.enums.ForceNamingMethod;

/**
 * What the new-campaign flow's support step chose: the staff hired for the force and how skilled, the spare parts in
 * its hold, the money it starts with, how it travels, and who leads it and what its formations are called.
 *
 * @param coverage        each support role's staff as a share of what the force needs, in percent
 * @param skills          each support role's skill, {@link SkillLevel#NONE} for a random one
 * @param assistantsNamed whether the astechs and medics are hired as people on the roster rather than as a pool
 * @param spares          the spare parts kept, by the campaign option that sets each kind, in percent of what the
 *                        force uses; null to keep what the rules set
 * @param cashMonths      how many months of running costs the command starts with
 * @param minimumCash     the least the command starts with, in C-bills
 * @param loan            whether the command starts with a loan as large as its cash
 * @param ownShips        whether the command owns the DropShips that carry it, rather than booking passage
 * @param bestPilots      whether the best pilots take command and the leading lances
 * @param callsigns       whether the MekWarriors are given callsigns
 * @param naming          how the formations are named
 */
public record SupportPlan(Map<PersonnelRole, Integer> coverage, Map<PersonnelRole, SkillLevel> skills,
      boolean assistantsNamed, @Nullable Map<CampaignOption<Integer>, Integer> spares, int cashMonths,
      long minimumCash, boolean loan, boolean ownShips, boolean bestPilots, boolean callsigns,
      ForceNamingMethod naming) {
    /** Every kind of spare part a campaign stocks, each set by its own campaign option. */
    public static final List<CampaignOption<Integer>> SPARES = List.of(CampaignOption.AUTO_LOGISTICS_AMMUNITION,
          CampaignOption.AUTO_LOGISTICS_ARMOR, CampaignOption.AUTO_LOGISTICS_ACTUATORS,
          CampaignOption.AUTO_LOGISTICS_HEAT_SINK, CampaignOption.AUTO_LOGISTICS_WEAPONS,
          CampaignOption.AUTO_LOGISTICS_JUMP_JETS, CampaignOption.AUTO_LOGISTICS_MEK_LOCATION,
          CampaignOption.AUTO_LOGISTICS_ENGINES, CampaignOption.AUTO_LOGISTICS_MEK_HEAD,
          CampaignOption.AUTO_LOGISTICS_NON_REPAIRABLE_LOCATION, CampaignOption.AUTO_LOGISTICS_GYROS,
          CampaignOption.AUTO_LOGISTICS_HEAD_COMPONENTS, CampaignOption.AUTO_LOGISTICS_OTHER,
          CampaignOption.AUTO_LOGISTICS_EQUIPMENT_KIT, CampaignOption.AUTO_LOGISTICS_BOMB);
    /** The support roles the step hires, in the order it shows them. */
    public static final List<PersonnelRole> ROLES = List.of(PersonnelRole.MEK_TECH, PersonnelRole.MECHANIC,
          PersonnelRole.AERO_TEK, PersonnelRole.BA_TECH, PersonnelRole.DOCTOR, PersonnelRole.ADMINISTRATOR);

    public SupportPlan {
        coverage = Map.copyOf(coverage);
        skills = Map.copyOf(skills);
        spares = spares == null ? null : Map.copyOf(spares);
        Objects.requireNonNull(naming);
    }

    /** What the command generator does when nothing is changed. */
    public static SupportPlan defaults() {
        CommandGenerationOptions options = new CommandGenerationOptions();
        Map<PersonnelRole, Integer> coverage = new HashMap<>();
        Map<PersonnelRole, SkillLevel> skills = new HashMap<>();
        for (PersonnelRole role : ROLES) {
            coverage.put(role, options.getSupportPersonnelCoveragePercents().getOrDefault(role, 100));
            skills.put(role, options.getSupportPersonnelSkillLevels().getOrDefault(role, SkillLevel.NONE));
        }
        return new SupportPlan(coverage, skills, options.isAstechsAsPersonnel(), null,
              options.getStartingCashMonths(), options.getMinimumStartingCash(), options.isStartingLoan(), false,
              options.isAssignBestCompanyCommander(), options.isAssignMekWarriorsCallSigns(),
              options.getForceNamingMethod());
    }

    /** Sets {@code options} up to generate the command as this plan has it. */
    public void applyTo(CommandGenerationOptions options) {
        options.getSupportPersonnelCoveragePercents().putAll(coverage);
        options.getSupportPersonnelSkillLevels().putAll(skills);
        options.setAstechsAsPersonnel(assistantsNamed);
        options.setMedicsAsPersonnel(assistantsNamed);
        options.setStartingCashMonths(cashMonths);
        options.setMinimumStartingCash(minimumCash);
        options.setStartingLoan(loan);
        options.setAssignBestCompanyCommander(bestPilots);
        options.setAssignBestOfficers(bestPilots);
        options.setAssignMostSkilledToPrimaryLances(bestPilots);
        options.setAssignMekWarriorsCallSigns(callsigns);
        options.setForceNamingMethod(naming);
    }

    /** Sets the spare parts the campaign stocks, unless this plan keeps what the rules set. */
    public void applyTo(CampaignOptions options) {
        if (spares != null) {
            spares.forEach(options::set);
        }
    }
}
