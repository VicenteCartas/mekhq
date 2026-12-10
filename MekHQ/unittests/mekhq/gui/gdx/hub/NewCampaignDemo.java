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

import java.io.File;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.units.UnitType;
import mekhq.CampaignPreset;
import mekhq.campaign.Campaign;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.setup.FirstContract;
import mekhq.campaign.setup.NewCampaignBuilder;
import mekhq.campaign.setup.NewCampaignPlan;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.Systems;
import mekhq.gui.model.view.Borders;
import mekhq.gui.model.view.StarMap;

/**
 * A developer's look at the new-campaign flow without building a campaign: opens it over the shipped systems in a
 * window, where BEGIN only prints the plan. With the argument {@code capture} it instead writes a shot of each year in
 * {@link #YEARS} to build/new-campaign and exits; with {@code build}, it builds the campaign BEGIN would, without a
 * window, and prints it. With {@code loop}, it goes to the drop step in a window and begins the game over and over,
 * the drop playing through each time, to watch it. Run through the newCampaignDemo task.
 */
public final class NewCampaignDemo {
    private static final int WIDTH = 1440;
    private static final int HEIGHT = 896;
    /** The first shot, taken before the universe is handed over, of the curtain over the page. */
    private static final String LOADING = "loading";
    /** The shots taken: a year shown on the era step, or with a faction (null for the mercenaries) on a later page. */
    private record Shot(String name, int year, int page, String faction, String world) {
        Shot(String name, int year, int page, String faction) {
            this(name, year, page, faction, null);
        }
    }

    private static final int ERA = 0;
    private static final int ALLEGIANCE = 1;
    private static final int HOME = 2;
    private static final int COMPANY = 3;
    /** Building an insignia, and the parts after its first shown, a page each. */
    private static final int INSIGNIA = 4;
    /** The rules step, with the rule set named by the shot's world chosen. */
    private static final int RULES = 10;
    /** The rules step with the rule set chosen tuned, as if the player changed it in the campaign options. */
    private static final int TUNED = 11;
    /** The force step, its table zoomed in by the page past this. */
    private static final int FORCE = 12;
    /** The force step with a second formation added to the one rolled on the way in. */
    private static final int ADDED = 30;
    /** The force step with the largest Mek, Mek and aerospace formations added, as a player building a whole army. */
    private static final int HUGE = 31;
    /** The support step, once the force rolled on the way in settles. */
    private static final int SUPPORT = 40;
    /** The support step with its second page of spare parts turned to. */
    private static final int SUPPORT_MORE = 41;
    /** The drop step, once its offers come; the page past it chooses the next offer, the one past that lands free. */
    private static final int DROP = 50;
    /** The rules step with the window's close asked, under the quit prompt. */
    private static final int QUIT = 60;
    /**
     * The game begun from the drop step, the drop from the home world caught at each of {@link #LAUNCH_AT} seconds in;
     * last, as the page stays building after it.
     */
    private static final int LAUNCH = 70;
    private static final float[] LAUNCH_AT = { 2.6f, 4.0f, 5.8f, 7.4f, 9.4f, 11.5f, 14.0f, 16.2f, 17.0f, 17.6f, 18.2f,
                                                   18.9f, 20.1f, 20.8f, 21.5f, 22.2f, 23.0f, 25.5f, 27.6f, 29.3f, 30.5f };
    private static final List<Shot> SHOTS = List.of(new Shot(LOADING, 3025, ERA, null),
          new Shot("era-3025", 3025, ERA, null),
          new Shot("era-2750", 2750, ERA, null), new Shot("era-3052", 3052, ERA, null),
          new Shot("era-3151", 3151, ERA, null), new Shot("allegiance-3052", 3052, ALLEGIANCE, "CW"),
          new Shot("allegiance-3025", 3025, ALLEGIANCE, null), new Shot("allegiance-3052-fc", 3052, ALLEGIANCE, "FC"),
          new Shot("home-3052", 3052, HOME, null), new Shot("home-3052-dc", 3052, HOME, "DC"),
          new Shot("home-3052-far", 3052, HOME, null, "Tharkad"), new Shot("company-3052", 3052, COMPANY, null),
          new Shot("company-3052-cw", 3052, COMPANY, "CW"), new Shot("company-3025-fs", 3025, COMPANY, "FS"),
          new Shot("company-3052-build", 3052, INSIGNIA, "LA"), new Shot("company-3052-field", 3052, INSIGNIA + 1, "LA"),
          new Shot("company-3052-emblem", 3052, INSIGNIA + 2, "LA"),
          new Shot("company-3052-border", 3052, INSIGNIA + 3, "LA"),
          new Shot("rules-3052", 3052, RULES, null),
          new Shot("rules-3052-myndo", 3052, RULES, "LA", "3 - Myndo Madness"),
          new Shot("rules-3052-tuned", 3052, TUNED, null, "2 - Veteran Experience"),
          new Shot("force-3052", 3052, FORCE, null), new Shot("force-3052-fc", 3052, FORCE, "FC"),
          new Shot("force-3052-zoom", 3052, FORCE + 1, null), new Shot("force-3025-cc", 3025, FORCE, "CC"),
          new Shot("force-3052-added", 3052, ADDED, null), new Shot("force-3052-cw", 3052, FORCE, "CW"),
          new Shot("force-3052-huge", 3052, HUGE, "FS"), new Shot("support-3052", 3052, SUPPORT, null),
          new Shot("support-3025-fs", 3025, SUPPORT, "FS"), new Shot("support-3052-more", 3052, SUPPORT_MORE, null),
          new Shot("drop-3052", 3052, DROP, null), new Shot("drop-3052-next", 3052, DROP + 1, "FS"),
          new Shot("drop-3052-free", 3052, DROP + 2, null), new Shot("drop-3052-new", 3052, DROP + 3, null),
          new Shot("drop-3025-dc", 3025, DROP, "DC"),
          new Shot("quit-3052", 3052, QUIT, null), new Shot("launch-3052", 3052, LAUNCH, null));
    /** Frames to let the pictures, the borders and the crossfades settle once the year is shown. */
    private static final int SETTLE = 50;
    /** In the loop, seconds from the end of the drop to the drop step coming back, and from there to the next begin. */
    private static final float LOOP_AFTER = 1;
    private static final float LOOP_HOLD = 1.5f;
    private static final int TIMEOUT = 2400;

    private NewCampaignDemo() {
    }

    public static void main(String[] args) throws Exception {
        if (List.of(args).contains("build")) {
            build();
            return;
        }
        // play runs the shots live, in a window at the screen's pace, saving nothing: how smoothly they play
        boolean loop = List.of(args).contains("loop");
        if (loop) {
            System.setProperty("mekhq.shots", "launch-3052");
        }
        boolean play = loop || List.of(args).contains("play");
        boolean capture = play || List.of(args).contains("capture");
        File out = new File(System.getProperty("mekhq.snapshots", "build/new-campaign"));
        out.mkdirs();
        // The company step offers the camouflage and icons, names and 'Meks the campaign is built from
        NewCampaignBuilder.loadReferenceData();
        MekSummaryCache.getInstance();
        List<PlanetarySystem> systems = List.copyOf(Systems.getInstance().getSystems().values());
        Borders.Realms realms = new Borders.Realms();
        BorderHistory history = new BorderHistory(date -> Borders.of(systems, realms, date));
        LocalDate first = NewCampaignScreen.date(EraStep.DEFAULT_YEAR);
        StarMap starMap = new StarMap(first, Borders.of(systems, realms, first).stars(), null, List.of(), null,
              Map.of());

        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("New campaign");
        configuration.setWindowedMode(WIDTH, HEIGHT);
        configuration.setInitialVisible(!capture || play);
        configuration.setResizable(!capture);
        configuration.useVsync(!capture || play);
        configuration.setForegroundFPS(play ? 0 : 60);
        configuration.setMaximized(play);
        configuration.setIdleFPS(60);
        configuration.setBackBufferConfig(8, 8, 8, 8, 24, 8, 0);
        configuration.disableAudio(true);
        configuration.setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 4, 3);
        new Lwjgl3Application(new ApplicationAdapter() {
            private NewCampaignScreen screen;
            private int shot;
            private int frames;
            private int settled;
            private boolean zoomed;
            private boolean dropped;
            private boolean moved;
            /** Seconds since the game began on a launch shot, -1 before; and the next of its moments to catch. */
            private float launchedFor = -1;
            private int caught;
            /** In the loop, seconds the drop step has waited since it came back; -1 while the drop plays. */
            private float held = -1;

            @Override
            public void create() {
                screen = new NewCampaignScreen(1, new NewCampaignScreen.Flow() {
                    @Override
                    public void back() {
                        Gdx.app.exit();
                    }

                    @Override
                    public void quit() {
                        Gdx.app.exit();
                    }

                    /** The campaign last built for the drop step, and the offers made to it. */
                    private volatile Campaign built;
                    private volatile List<AbstractContract> made = List.of();

                    @Override
                    public void prepare(NewCampaignPlan plan, Consumer<DropStep.Briefing> offered) {
                        roll(offered, () -> NewCampaignBuilder.build(plan));
                    }

                    @Override
                    public void reroll(Consumer<DropStep.Briefing> offered) {
                        roll(offered, () -> {
                            FirstContract.withdraw(built, made);
                            return built;
                        });
                    }

                    private void roll(Consumer<DropStep.Briefing> offered, Callable<Campaign> campaignFor) {
                        Thread thread = new Thread(() -> {
                            DropStep.Briefing briefing = null;
                            try {
                                Campaign campaign = campaignFor.call();
                                List<AbstractContract> offers = FirstContract.offers(campaign, DropStep.SLOTS - 1);
                                built = campaign;
                                made = offers;
                                briefing = NewCampaignFlow.briefing(campaign, offers);
                            } catch (Exception exception) {
                                exception.printStackTrace();
                            }
                            DropStep.Briefing rolled = briefing;
                            Gdx.app.postRunnable(() -> offered.accept(rolled));
                        }, "Demo builder");
                        thread.setDaemon(true);
                        thread.start();
                    }

                    @Override
                    public void begin(NewCampaignPlan plan, int offer, boolean setCourse) {
                        System.out.println("Begin " + plan + " with offer " + offer + (setCourse ? ", course set" : ""));
                        // A launch shot holds the drop where it waits for the campaign
                        if (launchedFor < 0) {
                            Gdx.app.postRunnable(() -> screen.failed("The demo opens no campaign."));
                        }
                    }

                    @Override
                    public void fineTune(NewCampaignPlan plan, Consumer<CampaignPreset> tuned) {
                        tuned.accept(new CampaignPreset());
                    }
                });
                screen.create();
                if (!capture) {
                    screen.universe(history, starMap);
                }
            }

            @Override
            public void resize(int width, int height) {
                screen.resize(width, height);
            }

            @Override
            public void render() {
                if (!capture) {
                    screen.render();
                    return;
                }
                if (shot >= SHOTS.size()) {
                    Gdx.app.exit();
                    return;
                }
                Shot taken = SHOTS.get(shot);
                if (!wanted(taken.name())) {
                    shot++;
                    return;
                }
                if (taken.name().equals(LOADING)) {
                    screen.render();
                    if (++frames >= SETTLE) {
                        capture(new File(out, taken.name() + ".png"));
                        System.out.println("Snapshot " + taken.name());
                        screen.universe(history, starMap);
                        shot++;
                        frames = 0;
                    }
                    return;
                }
                if (frames == 0) {
                    screen.showYear(taken.year());
                }
                if (taken.page() == ALLEGIANCE && frames >= 2) {
                    screen.showAllegiance(taken.faction());
                } else if (taken.page() == HOME && frames >= 2) {
                    screen.showHome(taken.faction());
                    if (taken.world() != null && settled > 0) {
                        screen.pointHome(taken.world());
                    }
                } else if (taken.page() == QUIT && frames >= 2) {
                    screen.showHome(taken.faction());
                    screen.showCompany();
                    screen.showRules(null);
                    if (frames == 3) {
                        screen.closeRequested();
                    }
                } else if (taken.page() >= FORCE && frames >= 2) {
                    screen.showHome(taken.faction());
                    screen.showCompany();
                    screen.showRules(null);
                    screen.showForce();
                    if (taken.page() >= SUPPORT && settled > 0 && !zoomed) {
                        zoomed = true;
                        settled = 0;
                        screen.showSupport();
                        if (taken.page() < DROP) {
                            screen.showSparesPage(taken.page() - SUPPORT);
                        }
                    } else if (taken.page() >= DROP && settled > 0 && zoomed && !dropped) {
                        dropped = true;
                        settled = 0;
                        screen.showDrop();
                    } else if (taken.page() == LAUNCH && settled > 0 && dropped && launchedFor < 0) {
                        launchedFor = 0;
                        screen.landInPlace();
                        screen.beginGame();
                    } else if (taken.page() > DROP && taken.page() < QUIT && settled > 0 && dropped && !moved) {
                        moved = true;
                        settled = 0;
                        if (taken.page() == DROP + 3) {
                            screen.rerollDrop();
                        } else {
                            screen.moveDrop(taken.page() == DROP + 1 ? 1 : -1);
                        }
                    } else if (taken.page() > FORCE && settled > 0 && !zoomed) {
                        zoomed = true;
                        settled = 0;
                        if (taken.page() == ADDED) {
                            screen.addForce();
                        } else if (taken.page() == HUGE) {
                            screen.rollLargestForces(List.of(String.valueOf(UnitType.MEK), String.valueOf(UnitType.MEK),
                                  String.valueOf(UnitType.AEROSPACE_FIGHTER)));
                        } else {
                            screen.zoomForce(taken.page() - FORCE);
                        }
                    }
                } else if (taken.page() >= RULES && frames >= 2) {
                    screen.showHome(taken.faction());
                    screen.showCompany();
                    screen.showRules(taken.world());
                    if (taken.page() == TUNED && frames == 3) {
                        screen.tuneRules();
                    }
                } else if (taken.page() >= COMPANY && frames >= 2) {
                    screen.showHome(taken.faction());
                    screen.showCompany();
                    if (taken.page() >= INSIGNIA && frames == 2) {
                        screen.buildInsignia(taken.page() - INSIGNIA);
                    }
                }
                screen.render();
                frames++;
                if (screen.settled()) {
                    settled++;
                }
                if (launchedFor >= 0) {
                    launchedFor += Math.min(Gdx.graphics.getDeltaTime(), 0.1f);
                    if (loop) {
                        if (held < 0 && launchedFor >= LAUNCH_AT[LAUNCH_AT.length - 1] + 0.5f + LOOP_AFTER) {
                            screen.resetLaunch();
                            held = 0;
                        } else if (held >= 0 && (held += Gdx.graphics.getDeltaTime()) >= LOOP_HOLD) {
                            held = -1;
                            launchedFor = 0;
                            screen.beginGame();
                        }
                        return;
                    }
                    if (play) {
                        caught = launchedFor >= LAUNCH_AT[LAUNCH_AT.length - 1] + 2 ? LAUNCH_AT.length : 0;
                    } else if (launchedFor >= LAUNCH_AT[caught]) {
                        String name = taken.name() + "-" + (caught + 1);
                        capture(new File(out, name + ".png"));
                        System.out.println("Snapshot " + name + " at " + launchedFor + " s");
                        caught++;
                    }
                    if (caught < LAUNCH_AT.length) {
                        return;
                    }
                    shot = SHOTS.size();
                    return;
                }
                if (settled >= SETTLE || frames >= TIMEOUT) {
                    capture(new File(out, taken.name() + ".png"));
                    System.out.println("Snapshot " + taken.name() + (settled >= SETTLE ? "" : " (timed out)"));
                    shot++;
                    frames = 0;
                    settled = 0;
                    zoomed = false;
                    dropped = false;
                    moved = false;
                }
            }

            @Override
            public void dispose() {
                screen.dispose();
                history.close();
            }
        }, configuration);
        System.exit(0);
    }

    /** Whether the shot {@code name} is taken: the loading one always, the rest when -Dmekhq.shots names them. */
    private static boolean wanted(String name) {
        String shots = System.getProperty("mekhq.shots", "");
        if (shots.isBlank() || name.equals(LOADING)) {
            return true;
        }
        return List.of(shots.split(",")).stream().anyMatch(name::startsWith);
    }

    /** Builds the campaign BEGIN would in the default year, without a window, and prints what it came to. */
    private static void build() throws Exception {
        long started = System.nanoTime();
        NewCampaignBuilder.loadReferenceData();
        Campaign campaign = NewCampaignBuilder.build(NewCampaignPlan.startingOn(NewCampaignScreen.date(EraStep
              .DEFAULT_YEAR)));
        System.out.println("Built " + campaign.getPlayerForce().getName() + " on " + campaign.getLocalDate()
              + ", started " + campaign.getCampaignStartDate() + ", faction "
              + campaign.getPlayerForce().getFaction().getShortName() + ", in "
              + (System.nanoTime() - started) / 1_000_000 + " ms");
        System.exit(0);
    }

    private static void capture(File file) {
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
        for (int i = 3; i < pixels.length; i += 4) {
            pixels[i] = (byte) 255;
        }
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        BufferUtils.copy(pixels, 0, pixmap.getPixels(), pixels.length);
        PixmapIO.writePNG(new FileHandle(file), pixmap);
        pixmap.dispose();
    }
}
