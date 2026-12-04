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

import static org.junit.jupiter.api.Assertions.assertEquals;

import megamek.client.ui.design.swing.TokenChips.Tone;
import megamek.common.units.Entity;
import mekhq.campaign.mission.contract.contractData.MissionStatus;
import mekhq.campaign.mission.scenarios.ScenarioStatus;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.unit.enums.CrewAssignmentState;
import org.junit.jupiter.api.Test;

class StatusChipsTest {
    @Test
    void missionTones() {
        assertEquals(Tone.INFO, StatusChips.tone(MissionStatus.ACTIVE));
        assertEquals(Tone.SUCCESS, StatusChips.tone(MissionStatus.SUCCESS));
        assertEquals(Tone.WARNING, StatusChips.tone(MissionStatus.PARTIAL));
        assertEquals(Tone.DANGER, StatusChips.tone(MissionStatus.FAILED));
        assertEquals(Tone.DANGER, StatusChips.tone(MissionStatus.BREACH));
    }

    @Test
    void scenarioTones() {
        assertEquals(Tone.INFO, StatusChips.tone(ScenarioStatus.CURRENT));
        assertEquals(Tone.SUCCESS, StatusChips.tone(ScenarioStatus.DECISIVE_VICTORY));
        assertEquals(Tone.WARNING, StatusChips.tone(ScenarioStatus.PYRRHIC_VICTORY));
        assertEquals(Tone.WARNING, StatusChips.tone(ScenarioStatus.DRAW));
        assertEquals(Tone.DANGER, StatusChips.tone(ScenarioStatus.MARGINAL_DEFEAT));
        assertEquals(Tone.NEUTRAL, StatusChips.tone(ScenarioStatus.FLEET_IN_BEING));
    }

    @Test
    void personnelTones() {
        assertEquals(Tone.SUCCESS, StatusChips.tone(PersonnelStatus.ACTIVE));
        assertEquals(Tone.DANGER, StatusChips.tone(PersonnelStatus.KIA));
        assertEquals(Tone.WARNING, StatusChips.tone(PersonnelStatus.MIA));
        assertEquals(Tone.WARNING, StatusChips.tone(PersonnelStatus.POW));
        assertEquals(Tone.INFO, StatusChips.tone(PersonnelStatus.ON_LEAVE));
        assertEquals(Tone.NEUTRAL, StatusChips.tone(PersonnelStatus.RETIRED));
    }

    @Test
    void unitConditionTones() {
        assertEquals(Tone.SUCCESS, StatusChips.conditionTone(true, true, Entity.DMG_NONE));
        assertEquals(Tone.WARNING, StatusChips.conditionTone(true, true, Entity.DMG_LIGHT));
        assertEquals(Tone.WARNING, StatusChips.conditionTone(true, true, Entity.DMG_MODERATE));
        assertEquals(Tone.DANGER, StatusChips.conditionTone(true, true, Entity.DMG_HEAVY));
        assertEquals(Tone.DANGER, StatusChips.conditionTone(true, true, Entity.DMG_CRIPPLED));
        assertEquals(Tone.DANGER, StatusChips.conditionTone(true, false, Entity.DMG_NONE));
        assertEquals(Tone.DANGER, StatusChips.conditionTone(false, true, Entity.DMG_NONE));
    }

    @Test
    void crewStateTones() {
        assertEquals(Tone.SUCCESS, StatusChips.tone(CrewAssignmentState.FULLY_CREWED));
        assertEquals(Tone.WARNING, StatusChips.tone(CrewAssignmentState.PARTIALLY_CREWED));
        assertEquals(Tone.WARNING, StatusChips.tone(CrewAssignmentState.UNMAINTAINED));
        assertEquals(Tone.NEUTRAL, StatusChips.tone(CrewAssignmentState.UNCREWED));
        assertEquals(Tone.NEUTRAL, StatusChips.tone(CrewAssignmentState.UNSUPPORTED));
    }
}
