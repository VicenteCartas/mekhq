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
package mekhq.gui.view;

import megamek.client.ui.design.swing.TokenChips;
import megamek.client.ui.design.swing.TokenChips.StatusChip;
import megamek.client.ui.design.swing.TokenChips.Tone;
import megamek.common.units.Entity;
import mekhq.campaign.mission.contract.contractData.MissionStatus;
import mekhq.campaign.mission.scenarios.ScenarioStatus;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.unit.enums.CrewAssignmentState;

/**
 * Status chips for the mission, scenario, person and unit views under a MegaMek theme: the status text with the tone that
 * says whether it is going well. Classic themes keep the plain status labels.
 */
final class StatusChips {
    private StatusChips() {
    }

    static StatusChip chip(String text, Tone tone, String toolTip) {
        StatusChip chip = TokenChips.status(text, tone);
        chip.setToolTipText(toolTip);
        return chip;
    }

    static Tone tone(MissionStatus status) {
        return switch (status) {
            case ACTIVE -> Tone.INFO;
            case SUCCESS -> Tone.SUCCESS;
            case PARTIAL -> Tone.WARNING;
            case FAILED, BREACH -> Tone.DANGER;
        };
    }

    static Tone tone(ScenarioStatus status) {
        return switch (status) {
            case CURRENT -> Tone.INFO;
            case DECISIVE_VICTORY, VICTORY, MARGINAL_VICTORY -> Tone.SUCCESS;
            case PYRRHIC_VICTORY, DRAW, REFUSED_ENGAGEMENT -> Tone.WARNING;
            case MARGINAL_DEFEAT, DEFEAT, DECISIVE_DEFEAT -> Tone.DANGER;
            case FLEET_IN_BEING -> Tone.NEUTRAL;
        };
    }

    static Tone tone(PersonnelStatus status) {
        if (status.isActive()) {
            return Tone.SUCCESS;
        } else if (status.isDead()) {
            return Tone.DANGER;
        } else if (status.isMIA() || status.isPoW() || status.isAwol() || status.isMissing()
                         || status.isImprisoned() || status.isEnemyBondsman()) {
            return Tone.WARNING;
        } else if (status.isOnLeave() || status.isOnMaternityLeave() || status.isStudent()
                         || status.isAwayFromMainForce()) {
            return Tone.INFO;
        }
        return Tone.NEUTRAL;
    }

    /** The tone of {@link Unit#getStatus()}: neutral while stored or away, info while busy, else its condition's. */
    static Tone statusTone(Unit unit) {
        if (unit.isMothballing() || unit.isMothballed() || !unit.isPresent()) {
            return Tone.NEUTRAL;
        } else if (unit.isDeployed() || unit.isRefitting()) {
            return Tone.INFO;
        }
        return conditionTone(unit.isRepairable(), unit.isFunctional(), unit.getDamageState());
    }

    /** The tone of {@link Unit#getCondition()}, from the same facts it is written from. */
    static Tone conditionTone(boolean repairable, boolean functional, int damageState) {
        if (!repairable || !functional) {
            return Tone.DANGER;
        }
        return switch (damageState) {
            case Entity.DMG_NONE -> Tone.SUCCESS;
            case Entity.DMG_LIGHT, Entity.DMG_MODERATE -> Tone.WARNING;
            case Entity.DMG_HEAVY, Entity.DMG_CRIPPLED -> Tone.DANGER;
            default -> Tone.NEUTRAL;
        };
    }

    static Tone tone(CrewAssignmentState state) {
        return switch (state) {
            case FULLY_CREWED -> Tone.SUCCESS;
            case PARTIALLY_CREWED, UNMAINTAINED -> Tone.WARNING;
            case UNCREWED, UNSUPPORTED -> Tone.NEUTRAL;
        };
    }
}
