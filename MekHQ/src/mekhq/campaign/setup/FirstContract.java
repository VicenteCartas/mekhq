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

import static mekhq.campaign.mission.contract.contractGeneration.ChaosContractMarketAvailability.generateOffers;
import static mekhq.campaign.mission.contract.contractGeneration.ChaosContractMarketAvailability.generateProvingGroundOffer;
import static mekhq.campaign.mission.contract.contractGeneration.ChaosContractMarketAvailability.primarySearchType;

import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.Nullable;
import mekhq.campaign.AbstractLocation;
import mekhq.campaign.Campaign;
import mekhq.campaign.ForceHumanResources;
import mekhq.campaign.JumpPath;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractGeneration.ContractSearchType;
import mekhq.campaign.mission.contract.utilities.ContractAcceptance;
import mekhq.campaign.mission.utilities.ContractUtilities;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.universe.PlanetarySystem;

/**
 * A new campaign's first contract: the offers waiting for the force where it lands, and the one the player takes up.
 * The offers come from the contract market a running campaign draws from, in the force's own line of work, and are
 * taken as they come, without the negotiation a later contract goes through. Runs without any windows, off the Swing
 * and GPU threads, on a campaign {@link NewCampaignBuilder} built.
 */
public final class FirstContract {
    /** A course to an offer's target: the systems it passes through, first to last, its jumps and its days. */
    public record Course(List<String> systemIds, int jumps, int days) {
        public Course {
            systemIds = List.copyOf(systemIds);
        }
    }

    /** Rolls past the few the market cannot place before the offers come up short. */
    private static final int TRIES = 3;


    private FirstContract() {
    }

    /**
     * Rolls up to {@code count} offers for {@code campaign}'s force where it stands and puts them on its contract
     * market, so a later look at the market still shows the ones the player passed over. A force with no contracts
     * behind it is owed the market's pity, so while the campaign's options grant any, the first offer is a Proving
     * Ground: a veteran employer against a green enemy. Fewer come back when the market cannot place them, none when
     * it can place none.
     */
    public static List<AbstractContract> offers(Campaign campaign, int count) {
        ContractSearchType type = primarySearchType(campaign);
        List<AbstractContract> offers = new ArrayList<>();
        if (count > 0 && campaign.getCampaignOptions().get(CampaignOption.PITY_CONTRACTS) > 0) {
            for (int tries = 0; tries < TRIES && offers.isEmpty(); tries++) {
                AbstractContract provingGround = generateProvingGroundOffer(campaign, type);
                if (provingGround != null) {
                    offers.add(provingGround);
                }
            }
        }
        for (int tries = 0; tries < TRIES && offers.size() < count; tries++) {
            offers.addAll(generateOffers(campaign, count - offers.size(), false, type));
        }
        offers.forEach(offer -> campaign.getPlayerForce().getContractMarket().addContract(type, offer));
        // Each offer is made by its employer's negotiator in person, and its liaison greets the force that takes it up;
        // both are given faces to do it with
        ForceHumanResources humanResources = campaign.getPlayerForce().getHumanResources();
        for (AbstractContract offer : offers) {
            for (Person contact : new Person[] { offer.getEmployerNegotiator(), offer.getEmployerLiaison() }) {
                if (contact != null && contact.getPortrait().hasDefaultFilename()) {
                    humanResources.assignRandomPortraitFor(campaign.getCampaignOptions(), contact);
                }
            }
        }
        return offers;
    }

    /** Takes {@code offers}, made by {@link #offers} and passed over, back off {@code campaign}'s contract market. */
    public static void withdraw(Campaign campaign, List<AbstractContract> offers) {
        ContractSearchType type = primarySearchType(campaign);
        offers.forEach(offer -> campaign.getPlayerForce().getContractMarket().removeContract(type, offer));
    }


    /** The course from where {@code campaign}'s force stands to {@code offer}'s target, or null when it has none. */
    public static @Nullable Course course(Campaign campaign, AbstractContract offer) {
        AbstractLocation location = campaign.getPlayerForce().getForceDetachment().getCurrentLocation();
        JumpPath path = ContractUtilities.getJumpPath(campaign, offer, location);
        if (path == null || path.isEmpty()) {
            return null;
        }
        List<String> ids = path.getSystems().stream().map(PlanetarySystem::getId).toList();
        int days = ContractUtilities.getTravelDays(campaign, offer, location,
              campaign.getPlayerForce().isOverridingCommandCircuitRequirements(),
              campaign.getPlayerForce().getFactionStandings());
        return new Course(ids, path.getJumps(), days);
    }

    /**
     * Takes up {@code offer}, one of {@link #offers}, as the market does once the player confirms it: the contract
     * starts the day the force should arrive, and when {@code setCourse} is set, the jump there is plotted and paid
     * for.
     */
    public static void accept(Campaign campaign, AbstractContract offer, boolean setCourse) {
        ContractAcceptance.commit(campaign, offer, primarySearchType(campaign), true, false, setCourse);
    }
}
