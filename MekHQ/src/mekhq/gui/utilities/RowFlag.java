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

package mekhq.gui.utilities;

import java.awt.Color;
import java.util.function.Function;

import megamek.client.ui.design.swing.TokenChips.Tone;
import megamek.client.ui.design.swing.TokenLafDefaults;
import megamek.client.ui.design.swing.TokenTables;
import mekhq.MHQOptions;
import mekhq.MekHQ;

/**
 * A state that flags a row in a table or tree, such as a deployed unit or an overdue loan, with its colors.
 *
 * <p>Under the MegaMek themes a flagged row gets a faint wash of its status tone, from {@link TokenTables}. Other themes
 * keep the colors the player chose in {@link MHQOptions}, which this never changes.</p>
 */
public enum RowFlag {
    DEPLOYED(Tone.INFO, MHQOptions::getDeployedForeground, MHQOptions::getDeployedBackground),
    IN_TRANSIT(Tone.NEUTRAL, MHQOptions::getInTransitForeground, MHQOptions::getInTransitBackground),
    QUEUED_FOR_TRAVEL(Tone.INFO, MHQOptions::getQueuedForTravelForeground, MHQOptions::getQueuedForTravelBackground),
    PENDING_REFIT(Tone.INFO, MHQOptions::getPendingRefitForeground, MHQOptions::getPendingRefitBackground),
    REFITTING(Tone.INFO, MHQOptions::getRefittingForeground, MHQOptions::getRefittingBackground),
    MOTHBALLING(Tone.NEUTRAL, MHQOptions::getMothballingForeground, MHQOptions::getMothballingBackground),
    MOTHBALLED(Tone.NEUTRAL, MHQOptions::getMothballedForeground, MHQOptions::getMothballedBackground),
    UNMAINTAINED(Tone.WARNING, MHQOptions::getUnmaintainedForeground, MHQOptions::getUnmaintainedBackground),
    NOT_REPAIRABLE(Tone.DANGER, MHQOptions::getNotRepairableForeground, MHQOptions::getNotRepairableBackground),
    NON_FUNCTIONAL(Tone.DANGER, MHQOptions::getNonFunctionalForeground, MHQOptions::getNonFunctionalBackground),
    NEEDS_PARTS_FIXED(Tone.WARNING, MHQOptions::getNeedsPartsFixedForeground,
          MHQOptions::getNeedsPartsFixedBackground),
    UNCREWED(Tone.WARNING, MHQOptions::getUncrewedForeground, MHQOptions::getUncrewedBackground),
    LOAN_OVERDUE(Tone.DANGER, MHQOptions::getLoanOverdueForeground, MHQOptions::getLoanOverdueBackground),
    ABSENT(Tone.NEUTRAL, MHQOptions::getAbsentForeground, MHQOptions::getAbsentBackground),
    GONE(Tone.NEUTRAL, MHQOptions::getGoneForeground, MHQOptions::getGoneBackground),
    AWAY_FROM_MAIN_FORCE(Tone.NEUTRAL, MHQOptions::getAwayFromMainForceForeground,
          MHQOptions::getAwayFromMainForceBackground),
    INJURED(Tone.WARNING, MHQOptions::getInjuredForeground, MHQOptions::getInjuredBackground),
    PREGNANT(Tone.INFO, MHQOptions::getPregnantForeground, MHQOptions::getPregnantBackground),
    FATIGUED(Tone.WARNING, MHQOptions::getFatiguedForeground, MHQOptions::getFatiguedBackground),
    WORKING(Tone.INFO, MHQOptions::getWorkingForeground, MHQOptions::getWorkingBackground),
    HEALED_INJURIES(Tone.INFO, MHQOptions::getHealedInjuriesForeground, MHQOptions::getHealedInjuriesBackground);

    private final Tone tone;
    private final Function<MHQOptions, Color> classicForeground;
    private final Function<MHQOptions, Color> classicBackground;

    RowFlag(Tone tone, Function<MHQOptions, Color> classicForeground, Function<MHQOptions, Color> classicBackground) {
        this.tone = tone;
        this.classicForeground = classicForeground;
        this.classicBackground = classicBackground;
    }

    /**
     * @return the tone this state shows in under the MegaMek themes
     */
    public Tone tone() {
        return tone;
    }

    /**
     * @return the text color of a row in this state, for the current theme
     */
    public Color foreground() {
        return TokenLafDefaults.isActive() ? TokenTables.statusForeground(tone)
                     : classicForeground.apply(MekHQ.getMHQOptions());
    }

    /**
     * @return the background of a row in this state, for the current theme
     */
    public Color background() {
        return TokenLafDefaults.isActive() ? TokenTables.statusBackground(tone)
                     : classicBackground.apply(MekHQ.getMHQOptions());
    }

    /**
     * @return both colors of a row in this state, for the current theme
     */
    public ComponentColors colors() {
        if (!TokenLafDefaults.isActive()) {
            MHQOptions options = MekHQ.getMHQOptions();
            ComponentColors classic = switch (this) {
                case DEPLOYED -> options.getDeployedColors();
                case QUEUED_FOR_TRAVEL -> options.getQueuedForTravelColors();
                case INJURED -> options.getInjuredColors();
                case HEALED_INJURIES -> options.getHealedInjuriesColors();
                case PREGNANT -> options.getPregnantColors();
                case GONE -> options.getGoneColors();
                case ABSENT -> options.getAbsentColors();
                case FATIGUED -> options.getFatiguedColors();
                case WORKING -> options.getWorkingColors();
                case AWAY_FROM_MAIN_FORCE -> options.getAwayFromMainForceColors();
                default -> null;
            };
            if (classic != null) {
                return classic;
            }
        }
        return new ComponentColors(foreground(), background());
    }
}
