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

import java.time.LocalDate;
import java.util.Objects;

import jakarta.annotation.Nullable;
import megamek.client.ratgenerator.ForceDescriptor;
import megamek.common.icons.Camouflage;
import mekhq.CampaignPreset;
import mekhq.campaign.icons.StandardFormationIcon;

/**
 * What the player chose in the command post's new-campaign flow, step by step: the day the campaign starts on and,
 * as the later steps arrive, who the force serves, where it starts and how it plays. A choice left null takes MekHQ's
 * default for a new campaign.
 *
 * @param start       the campaign's first day
 * @param factionCode the code of the faction the force serves, or null for the default (mercenaries)
 * @param systemId    the id of the system the force starts in, or null for the default (the mercenary capital)
 * @param name        the force's name, or null for the default
 * @param presetTitle the title of the campaign preset whose rules the campaign plays by, or null for the first shipped
 * @param camouflage  the colours the force paints its units in, or null for the default
 * @param unitIcon    the icon the force flies, or null for the default
 * @param rules       the rules themselves when the player changed them or read them from a file, played in place of
 *                    the preset titled {@code presetTitle}; null to play that preset as it is
 * @param force       the force rolled for the campaign, what it leaves behind marked so, or null to start with none
 * @param support     the staff, spares, money, lift and leadership the force starts with, or null for the default
 */
public record NewCampaignPlan(LocalDate start, @Nullable String factionCode, @Nullable String systemId,
      @Nullable String name, @Nullable String presetTitle, @Nullable Camouflage camouflage,
      @Nullable StandardFormationIcon unitIcon, @Nullable CampaignPreset rules, @Nullable ForceDescriptor force,
      @Nullable SupportPlan support) {
    public NewCampaignPlan {
        Objects.requireNonNull(start);
    }

    /** A plan that starts on {@code start} and takes the defaults for everything else. */
    public static NewCampaignPlan startingOn(LocalDate start) {
        return new NewCampaignPlan(start, null, null, null, null, null, null, null, null, null);
    }
}
