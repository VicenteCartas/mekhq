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

import java.io.File;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

import com.badlogic.gdx.ApplicationListener;
import jakarta.annotation.Nullable;
import megamek.client.ui.clientGUI.GUIPreferences;
import megamek.client.ui.clientGUI.boardview.gpu.GpuHost;
import megamek.client.ui.clientGUI.boardview.gpu.GpuSceneDialogs;
import megamek.client.ui.design.swing.TokenOptionPane;
import megamek.client.ui.gdx.DisplayScale;
import megamek.logging.MMLogger;
import mekhq.CampaignPreset;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.setup.NewCampaignBuilder;
import mekhq.campaign.setup.NewCampaignPlan;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.Systems;
import mekhq.gui.campaignOptions.CampaignOptionsDialog;
import mekhq.gui.model.view.Borders;
import mekhq.gui.model.view.StarMap;

/**
 * The new-campaign flow in the GPU window, opened from the start screen's menu: the player picks the campaign's
 * beginnings step by step, then the campaign is built off every UI thread and opens in the command post. Back on the
 * first step returns to the start screen.
 */
public final class NewCampaignFlow implements GpuHost.Scene, NewCampaignScreen.Flow {
    private static final MMLogger LOGGER = MMLogger.create(NewCampaignFlow.class);

    private final MekHQ app;
    private final JFrame anchor;
    private final NewCampaignScreen screen;
    /** The universe read off the UI threads: the borders through the years, and the stars the backdrop starts on. */
    private final CompletableFuture<Universe> ready;
    private volatile boolean building;
    private volatile boolean ending;
    /** The dialogs the flow opens over the window: the picture an insignia is taken from, and the rules. */
    private final GpuSceneDialogs dialogs = new GpuSceneDialogs(new GpuSceneDialogs.Host() {
        @Override
        public @Nullable JFrame frame() {
            return anchor;
        }

        @Override
        public void inputBlocked(boolean blocked) {
            screen.blocked(blocked);
        }

        @Override
        public boolean closing() {
            return ending;
        }
    });

    /** The backdrop's borders through the years, and its stars on the first year shown. */
    private record Universe(BorderHistory history, StarMap starMap) {
    }

    /** EDT: the flow over the start screen; {@code anchor} is the start screen's hidden owner. */
    public NewCampaignFlow(MekHQ app, JFrame anchor) {
        this.app = app;
        this.anchor = anchor;
        float scale = DisplayScale.read(GUIPreferences.getInstance().getGUIScale(), CampaignHub.contentScale());
        screen = new NewCampaignScreen(scale, this);
        dialogs.install();
        ready = CompletableFuture.supplyAsync(NewCampaignFlow::universe);
        ready.whenComplete((universe, failure) -> {
            if (failure != null) {
                LOGGER.error(failure, "The new campaign flow could not read the universe");
                GpuHost.post(() -> screen.failed(getText("NewCampaign.era.loading")));
            }
        });
    }

    /** Reads the reference data a campaign needs, and the borders the backdrop shows through the years. */
    private static Universe universe() {
        try {
            NewCampaignBuilder.loadReferenceData();
        } catch (Exception exception) {
            throw new CompletionException(exception);
        }
        List<PlanetarySystem> systems = List.copyOf(Systems.getInstance().getSystems().values());
        Borders.Realms realms = new Borders.Realms();
        LocalDate first = NewCampaignScreen.date(EraStep.DEFAULT_YEAR);
        StarMap starMap = new StarMap(first, Borders.of(systems, realms, first).stars(), null, List.of(), null,
              Map.of());
        return new Universe(new BorderHistory(date -> Borders.of(systems, realms, date)), starMap);
    }

    @Override
    public ApplicationListener listener() {
        ready.thenAccept(universe -> GpuHost.post(() -> screen.universe(universe.history(), universe.starMap())));
        return screen;
    }

    @Override
    public String title() {
        return getText("NewCampaign.windowTitle");
    }

    @Override
    public void started(long windowHandle) {
        dialogs.started(windowHandle);
        SwingUtilities.invokeLater(dialogs::presented);
    }

    @Override
    public void focusGained() {
        if (dialogs.blocked()) {
            SwingUtilities.invokeLater(dialogs::frontModal);
        }
    }

    @Override
    public void choosePicture(Consumer<File> chosen) {
        dialogs.openFile(null, getText("NewCampaign.company.pictureTitle"),
              new FileNameExtensionFilter(getText("NewCampaign.company.pictures"), "png", "jpg", "jpeg", "gif"),
              file -> GpuHost.post(() -> chosen.accept(file)));
    }

    @Override
    public void fineTune(NewCampaignPlan plan, Consumer<CampaignPreset> tuned) {
        ready.thenApplyAsync(universe -> sketch(plan)).whenComplete((sketch, failure) -> {
            if (failure != null) {
                LOGGER.error(failure, "The rules could not be opened");
                GpuHost.post(() -> tuned.accept(null));
                return;
            }
            SwingUtilities.invokeLater(() -> {
                CampaignPreset rules = ending ? null : NewCampaignBuilder.editableRules(plan, sketch);
                if (rules == null) {
                    GpuHost.post(() -> tuned.accept(null));
                    return;
                }
                CampaignOptionsDialog dialog = CampaignOptionsDialog.forPreset(dialogs.parent(), sketch, rules);
                dialog.setVisible(true);
                boolean applied = !dialog.wasCanceled();
                GpuHost.post(() -> tuned.accept(applied ? rules : null));
            });
        });
    }

    private static Campaign sketch(NewCampaignPlan plan) {
        try {
            return NewCampaignBuilder.sketch(plan);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new CompletionException(exception);
        }
    }

    @Override
    public void loadRules(Consumer<CampaignPreset> loaded) {
        File folder = CampaignPreset.getUserCampaignPresetDirectory();
        dialogs.openFile(folder.isDirectory() ? folder : null, getText("NewCampaign.rules.fileTitle"),
              new FileNameExtensionFilter(getText("NewCampaign.rules.files"), "xml"), file -> {
                  CampaignPreset rules = file == null ? null : readRules(file);
                  GpuHost.post(() -> loaded.accept(rules));
              });
    }

    /** The rules saved in {@code file}, or null when it holds none MekHQ can read. */
    private static @Nullable CampaignPreset readRules(File file) {
        try {
            CampaignPreset rules = CampaignPreset.parseFromFile(file);
            if (rules != null) {
                return rules;
            }
        } catch (RuntimeException exception) {
            LOGGER.warn(exception, "No rules could be read from {}", file);
            return null;
        }
        LOGGER.warn("No rules could be read from {}", file);
        return null;
    }

    @Override
    public void disposed() {
        dialogs.released();
    }

    @Override
    public void back() {
        if (!building) {
            GpuHost.end(this);
        }
    }

    @Override
    public void begin(NewCampaignPlan plan) {
        building = true;
        ready.thenApplyAsync(universe -> build(plan)).whenComplete((campaign, failure) -> {
            if (failure != null) {
                building = false;
                LOGGER.error(failure, "The new campaign could not be built");
                GpuHost.post(() -> screen.failed(getText("NewCampaign.era.failed")));
            } else {
                SwingUtilities.invokeLater(() -> CampaignHub.open(app, campaign, anchor));
            }
        });
    }

    private static Campaign build(NewCampaignPlan plan) {
        try {
            return NewCampaignBuilder.build(plan);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new CompletionException(exception);
        }
    }

    @Override
    public void closeRequested() {
        SwingUtilities.invokeLater(() -> {
            if (dialogs.blocked()) {
                dialogs.frontModal();
            } else if (!building && TokenOptionPane.showConfirmDialog(anchor, getText("NewCampaign.quit"),
                  getText("NewCampaign.quitTitle"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                // Nothing is saved yet: the campaign is only built once the flow ends
                app.exit(false);
            }
        });
    }

    @Override
    public void ended(@Nullable Throwable failure) {
        if (failure != null) {
            LOGGER.error(failure, "The new campaign flow failed");
        }
        ending = true;
        SwingUtilities.invokeLater(dialogs::uninstall);
        ready.thenAccept(universe -> universe.history().close());
    }
}
