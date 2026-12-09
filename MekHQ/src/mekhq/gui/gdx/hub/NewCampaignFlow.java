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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

import com.badlogic.gdx.ApplicationListener;
import jakarta.annotation.Nullable;
import megamek.client.ratgenerator.RATGenerator;
import megamek.client.ui.clientGUI.GUIPreferences;
import megamek.client.ui.clientGUI.boardview.gpu.GpuHost;
import megamek.client.ui.clientGUI.boardview.gpu.GpuSceneDialogs;
import megamek.client.ui.gdx.DisplayScale;
import megamek.common.Configuration;
import megamek.common.icons.Portrait;
import megamek.logging.MMLogger;
import mekhq.CampaignPreset;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.contract.contractData.ObfuscatableIntel;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.setup.FirstContract;
import mekhq.campaign.setup.NewCampaignBuilder;
import mekhq.campaign.setup.NewCampaignPlan;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.Systems;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogSimple;
import mekhq.gui.campaignOptions.CampaignOptionsDialog;
import mekhq.gui.dialog.markets.contractMarket.ContractContactStatement;
import mekhq.gui.dialog.markets.contractMarket.ContractMarketFormatting;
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
    /**
     * Builds the campaign for the drop step, one at a time and in turn, so the campaign the player drops with is the
     * one built last.
     */
    private final ExecutorService builder = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "New campaign builder");
        thread.setDaemon(true);
        return thread;
    });
    /** Counts the times the drop step asked for a campaign, so one built for an earlier ask is let go. */
    private final AtomicInteger preparing = new AtomicInteger();
    private volatile @Nullable Prepared prepared;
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

    /** A campaign built for the drop step's ask {@code generation}, and the offers made to it. */
    private record Prepared(int generation, Campaign campaign, List<AbstractContract> offers,
          DropStep.Briefing briefing) {
    }

    /** The date a contract's market name starts with. */
    private static final Pattern DATED = Pattern.compile("^\\d{4}-\\d{2}-\\d{2} - ");
    /** The word a codename opens with, which the drop step's cards already show above the name. */
    private static final Pattern OPERATION = Pattern.compile("^(?i)operation\\s+");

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
    public void prepare(NewCampaignPlan plan, Consumer<DropStep.Briefing> offered) {
        int generation = preparing.incrementAndGet();
        prepared = null;
        ready.thenApplyAsync(universe -> {
            Campaign campaign = build(plan);
            List<AbstractContract> offers = FirstContract.offers(campaign, DropStep.SLOTS - 1);
            return new Prepared(generation, campaign, offers, briefing(campaign, offers));
        }, builder).whenComplete((made, failure) -> {
            if (failure != null) {
                LOGGER.error(failure, "The new campaign could not be built for its first contract");
            } else if (generation == preparing.get()) {
                prepared = made;
            }
            GpuHost.post(() -> offered.accept(made == null ? null : made.briefing()));
        });
    }

    @Override
    public void reroll(Consumer<DropStep.Briefing> offered) {
        int generation = preparing.get();
        CompletableFuture.supplyAsync(() -> {
            Prepared made = prepared;
            if (made == null || made.generation() != generation) {
                return null;
            }
            Campaign campaign = made.campaign();
            FirstContract.withdraw(campaign, made.offers());
            List<AbstractContract> offers = FirstContract.offers(campaign, DropStep.SLOTS - 1);
            return new Prepared(generation, campaign, offers, briefing(campaign, offers));
        }, builder).whenComplete((made, failure) -> {
            if (failure != null) {
                LOGGER.error(failure, "New first contracts could not be rolled");
            } else if (made != null && generation == preparing.get()) {
                prepared = made;
            }
            GpuHost.post(() -> offered.accept(made == null ? null : made.briefing()));
        });
    }

    @Override
    public void begin(NewCampaignPlan plan, int offer, boolean setCourse) {
        building = true;
        int generation = preparing.get();
        AbstractContract[] taken = new AbstractContract[1];
        CompletableFuture.supplyAsync(() -> {
            Prepared made = prepared;
            if (made == null || made.generation() != generation) {
                return build(plan);
            }
            if (offer >= 0 && offer < made.offers().size()) {
                taken[0] = made.offers().get(offer);
                FirstContract.accept(made.campaign(), taken[0], setCourse);
            }
            return made.campaign();
        }, builder).whenComplete((campaign, failure) -> {
            if (failure != null) {
                building = false;
                LOGGER.error(failure, "The new campaign could not be built");
                GpuHost.post(() -> screen.failed(getText("NewCampaign.era.failed")));
            } else {
                Runnable opened = () -> {
                    if (taken[0] != null) {
                        welcome(campaign, taken[0], setCourse);
                    }
                    NewCampaignBuilder.announce(campaign);
                };
                GpuHost.post(() -> screen.launched(arrival -> SwingUtilities.invokeLater(
                      () -> CampaignHub.open(app, campaign, anchor, arrival, opened))));
            }
        });
    }

    /**
     * EDT: the employer's liaison greets the force as it lands, its contract signed: where it is bound, and the course
     * there when {@code setCourse} plotted one.
     */
    private static void welcome(Campaign campaign, AbstractContract contract, boolean setCourse) {
        Person liaison = contract.getEmployerLiaison();
        Person speaker = liaison != null ? liaison : contract.getEmployerNegotiator();
        String where = ContractMarketFormatting.destination(contract, campaign.getLocalDate());
        FirstContract.Course course = setCourse ? FirstContract.course(campaign, contract) : null;
        String message;
        if (course != null && course.jumps() > 0) {
            message = getFormattedText("NewCampaign.welcome.course", where, course.jumps(), course.days());
        } else if (setCourse) {
            message = getFormattedText("NewCampaign.welcome.here", where);
        } else {
            message = getFormattedText("NewCampaign.welcome.expected", where,
                  MekHQ.getMHQOptions().getDisplayFormattedDate(contract.getStartDate()));
        }
        new ImmersiveDialogSimple(campaign, speaker, message, null, null);
    }

    /** The offers made to {@code campaign}'s force, as the drop step shows them. */
    static DropStep.Briefing briefing(Campaign campaign, List<AbstractContract> offers) {
        CampaignOptions options = campaign.getCampaignOptions();
        boolean hideType = options.get(CampaignOption.HIDE_CONTRACT_TYPE)
                                 && options.get(CampaignOption.USE_OPERATION_CODENAMES);
        LocalDate date = campaign.getLocalDate();
        int year = date.getYear();
        List<DropStep.Offer> shown = new ArrayList<>();
        for (AbstractContract contract : offers) {
            Faction employer = contract.getEmployerFaction();
            String code = contract.getEmployerFactionCode();
            PlanetarySystem target = contract.getTargetSystem();
            FirstContract.Course course = FirstContract.course(campaign, contract);
            Person negotiator = contract.getEmployerNegotiator();
            String employerName = contract.getEmployerMarketDisplayName();
            int difficulty = ContractMarketFormatting.assessmentDifficulty(contract);
            shown.add(new DropStep.Offer(
                  OPERATION.matcher(DATED.matcher(ContractMarketFormatting.marketName(contract)).replaceFirst(""))
                        .replaceFirst(""),
                  ContractMarketFormatting.objective(contract, hideType),
                  employerName,
                  employer == null ? 0x808080 : employer.getColor().getRGB() & 0xFFFFFF,
                  RATGenerator.getFactionLogoFile(year, code),
                  contract.isIntelObfuscated(ObfuscatableIntel.OPPOSITION) ? getText("NewCampaign.drop.enemyUnknown")
                        : getFormattedText("NewCampaign.drop.against",
                        contract.getEnemyDisplayNameIncludingFaction(year)),
                  target == null ? "" : target.getId(),
                  ContractMarketFormatting.destination(contract, date),
                  contract.getLengthInMonths(),
                  ContractMarketFormatting.compactMoney(contract.getMonthlyPayOut()),
                  ContractMarketFormatting.asPercent(contract.getSupportMultiplier()),
                  ContractMarketFormatting.asPercent(contract.getTransportMultiplier()),
                  contract.isSalvageExchange() ? 0
                        : ContractMarketFormatting.asPercent(contract.getSalvageRightsMultiplier()),
                  ContractMarketFormatting.salvage(contract),
                  contract.getCommandRights().ordinal() + 1,
                  contract.getCommandRights().toString(),
                  difficulty,
                  ContractMarketFormatting.assessmentLabel(contract),
                  ContractMarketFormatting.threat(contract),
                  negotiator == null ? employerName : negotiator.getFullTitle(),
                  negotiator == null ? "" : employerName,
                  negotiator == null ? null : portrait(negotiator),
                  ContractContactStatement.ask(campaign, contract),
                  course == null ? List.of() : course.systemIds(),
                  course == null ? 0 : course.jumps(),
                  course == null ? 0 : course.days()));
        }
        return new DropStep.Briefing(shown, campaign.getUnits().size(),
              campaign.getPlayerForce().getHumanResources().getActivePersonnel(false, false).size());
    }

    /** The file {@code person}'s portrait is drawn from, or null when they have none of their own. */
    private static @Nullable File portrait(Person person) {
        Portrait portrait = person.getPortrait();
        if (portrait == null || portrait.hasDefaultFilename()) {
            return null;
        }
        File folder = portrait.hasDefaultCategory() ? Configuration.portraitImagesDir()
              : new File(Configuration.portraitImagesDir(), portrait.getCategory());
        File file = new File(folder, portrait.getFilename());
        return file.isFile() ? file : null;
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
            } else {
                GpuHost.post(screen::closeRequested);
            }
        });
    }

    @Override
    public void quit() {
        // Nothing is saved yet: the campaign is only built once the flow ends
        SwingUtilities.invokeLater(() -> app.exit(false));
    }

    @Override
    public void ended(@Nullable Throwable failure) {
        if (failure != null) {
            LOGGER.error(failure, "The new campaign flow failed");
        }
        ending = true;
        builder.shutdown();
        SwingUtilities.invokeLater(dialogs::uninstall);
        ready.thenAccept(universe -> universe.history().close());
    }
}
