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
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import jakarta.annotation.Nullable;
import megamek.client.ui.clientGUI.GUIPreferences;
import megamek.client.ui.clientGUI.boardview.gpu.GpuMeeplePreview;
import megamek.client.ui.clientGUI.boardview.gpu.GpuMeepleTable;
import megamek.client.ui.design.DesignTokens.Presentation;
import megamek.client.ui.gdx.UiDialog;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiModal;
import megamek.client.ui.gdx.UiTheme;
import megamek.common.Configuration;
import mekhq.CampaignPreset;
import mekhq.campaign.setup.NewCampaignPlan;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.Planet;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.SourceableValue;
import mekhq.campaign.universe.Systems;
import mekhq.gui.gdx.hub.AllegianceChoices.Choice;
import mekhq.gui.gdx.hub.HomeWorldChoices.World;
import mekhq.gui.model.view.StarMap;


/**
 * The new-campaign flow on the GPU thread: the star map in the year being chosen as a dimmed backdrop, the plate back
 * to the main menu, the steps along the top, and the step being taken. It knows nothing of the campaign; it hands
 * the player's choices to its {@link Flow}.
 */
final class NewCampaignScreen extends ApplicationAdapter {
    /** What the screen asks of whoever runs it; called on the GPU thread. */
    interface Flow {
        /** The player left the flow for the main menu. */
        void back();

        /** The player closed the window and said they meant to quit MekHQ. */
        void quit();

        /**
         * Builds the campaign {@code plan} describes and rolls the first contracts offered to it; {@code offered} gets
         * them on the GPU thread, or null when the campaign could not be built. Asked again, the campaign built
         * before is let go.
         */
        void prepare(NewCampaignPlan plan, Consumer<DropStep.Briefing> offered);

        /**
         * Takes the offers last prepared off the market and rolls new ones for the same campaign; {@code offered} gets
         * them on the GPU thread, or null when there is no campaign prepared to roll them for.
         */
        void reroll(Consumer<DropStep.Briefing> offered);

        /**
         * The player finished the flow with {@code plan}, taking up the offer {@code offer} of those last prepared, or
         * none when -1; with {@code setCourse}, the force sets off for its target as it lands.
         */
        void begin(NewCampaignPlan plan, int offer, boolean setCourse);

        /**
         * Asks the player for a picture of their own to fly as the company's insignia; {@code chosen} gets it on the
         * GPU thread, or null when they cancel or there is no dialog to ask in.
         */
        default void choosePicture(Consumer<File> chosen) {
            chosen.accept(null);
        }

        /**
         * Opens the rules {@code plan} plays by for the player to change; {@code tuned} gets them changed on the GPU
         * thread, or null when they cancel or there is no dialog to change them in.
         */
        default void fineTune(NewCampaignPlan plan, Consumer<CampaignPreset> tuned) {
            tuned.accept(null);
        }

        /**
         * Asks the player for rules saved in a file; {@code loaded} gets them on the GPU thread, or null when they
         * cancel, the file holds none or there is no dialog to ask in.
         */
        default void loadRules(Consumer<CampaignPreset> loaded) {
            loaded.accept(null);
        }

        /** GPU thread: the screen is being disposed. */
        default void disposed() {
        }
    }

    /** The map's camera over the whole Inner Sphere, Terra centred in the open band between the heading and the cards. */
    private static final float MAP_HEIGHT = 1600;
    private static final double MAP_X = 0;
    private static final double MAP_Y = -110;
    /** How much of its brightness the map keeps under the scrim. */
    private static final float MAP_LIGHT = 0.64f;
    private static final float TOP_FADE = 210;
    /** The band along the top the back plate and the step strip hold, clear of the map's names. */
    private static final float STRIP_HEIGHT = 64;
    private static final float BOTTOM_FADE = 400;
    /** The open band a realm is framed in, between the page's heading and its cards, in stage units from the edges. */
    private static final float FRAME_SIDE = 40;
    private static final float FRAME_BOTTOM = 290;
    private static final float FRAME_TOP = 215;
    /** The closest the camera comes when it frames a realm, and the room it leaves around it, in light years. */
    private static final float FRAME_CLOSEST = 250;
    private static final double FRAME_ROOM = 40;
    /** How long a faction must be pointed at before the camera goes to it, in seconds. */
    private static final float FRAME_DWELL = 0.35f;
    private static final float CAMERA_EASE = 3;
    private static final float CROSSFADE = 0.25f;
    /** On the home world step: how close and how tilted the camera comes to a world, and how much lighter the map is. */
    private static final float HOME_HEIGHT = 190;
    private static final float HOME_TILT = 55;
    private static final float HOME_LIGHT = 0.82f;
    private static final float HOME_BOTTOM_FADE = 240;
    private static final int ERA = 0;
    private static final int ALLEGIANCE = 1;
    private static final int HOME = 2;
    private static final int COMPANY = 3;
    private static final int RULES = 4;
    private static final int FORCE = 5;
    private static final int SUPPORT = 6;
    private static final int DROP = 7;
    /** On the drop step: how light the map shows, and the closest the camera comes framing the courses. */
    private static final float DROP_LIGHT = 0.56f;
    private static final float DROP_HEIGHT = 260;
    private static final float DROP_CLOSEST = 150;
    /** The farthest the camera rises to frame the courses, the map's own limit, for a target across the Sphere. */
    private static final float DROP_FARTHEST = 3200;
    private static final double DROP_ROOM = 12;
    /** Seconds the page takes to fade as the campaign begins and the drop starts. */
    private static final float LAUNCH_FADE = 0.35f;
    /** How much of its brightness the map keeps behind the company step's charter and 'Mek. */
    private static final float COMPANY_LIGHT = 0.6f;
    /** How much the map keeps from the force step on, so the borders it draws stay back behind the table. */
    private static final float FORCE_LIGHT = 0.38f;
    /** The hex the company's 'Mek stands on: its top, its walls and the line around its top. */
    private static final Color HEX_GROUND = new Color(0.06f, 0.072f, 0.076f, 1);
    private static final Color HEX_SIDE = new Color(0.035f, 0.042f, 0.045f, 1);
    /** The force table's hexes, unlit: their tops, their walls and the line around a top that is not chosen. */
    private static final Color TABLE_GROUND = new Color(0.016f, 0.021f, 0.024f, 1);
    private static final Color TABLE_SIDE = new Color(0.006f, 0.008f, 0.009f, 1);
    private static final Color TABLE_RIM = new Color(0.045f, 0.15f, 0.13f, 1);
    /** On the company step: how far the camera looks down on the map, and where the world chosen sits on the page. */
    private static final float COMPANY_HEIGHT = 420;
    /** Where the world chosen shows on the screen, from -1 to 1 across and up. */
    private final Vector2 worldAt = new Vector2();
    /** The drop from the home world's star the campaign begins with, played while it builds; null before it begins. */
    private @Nullable Planetfall launch;
    /** The drop's DropShip, read in the background from the start so the launch does not stall on it. */
    private @Nullable CompletableFuture<GlbProp.Read> shipRead;
    /** Opens the built campaign once the drop has landed; null until the campaign is built. */
    private @Nullable Runnable opening;
    /** For the demo's loop: the DropShip read ahead for the next drop, as a drop takes the one it lands. */
    private @Nullable CompletableFuture<GlbProp.Read> spareShip;
    private final Vector2 launchStar = new Vector2();
    private static final float COMPANY_WORLD_RIGHT = 250;
    private static final float COMPANY_WORLD_TOP = 150;

    private final float scale;
    private final Flow flow;
    /** Where the page's text sits, for the map's names to keep out of. */
    private final FloatArray keepOut = new FloatArray();
    private UiTheme theme;
    private SetupPaint paint;
    private SetupImages images;
    private StarMapView map;
    private StarLabels labels;
    private Stage stage;
    private SetupBack back;
    private SetupForward forward;
    private SetupStrip strip;
    private EraStep era;
    private AllegianceStep allegiance;
    private HomeWorldStep home;
    private CompanyStep company;
    private RulesStep rules;
    private ForceStep force;
    private SupportStep support;
    private DropStep drop;
    private UiDialog quitDialog;
    /** The campaign the drop step was last offered, so offers made for an earlier one are let go. */
    private int dropOffered;
    private GpuMeeplePreview meeple;
    /**
     * The step being taken: {@link #ERA}, {@link #ALLEGIANCE}, {@link #HOME}, {@link #COMPANY}, {@link #RULES},
     * {@link #FORCE}, {@link #SUPPORT} or {@link #DROP}.
     */
    private int step = ERA;
    /** The year and allegiance the home worlds were offered for. */
    private @Nullable String homeOffered;
    /** How far the backdrop has eased toward the home world step's lighter one. */
    private float homeLight;
    /** How far the backdrop has eased toward the company step's darker one. */
    private float companyShade;
    private float forceShade;
    private float dropLight;
    /** Where the camera is, how it is tilted and turned, and the realm it frames once pointed at long enough. */
    private double cameraX = MAP_X;
    private double cameraY = MAP_Y;
    private float cameraHeight = MAP_HEIGHT;
    private float cameraTilt = 90;
    private float cameraTurn;
    private @Nullable Choice framed;
    private @Nullable Choice pointed;
    private float pointedFor;
    /** The map fades in once it has something to show. */
    private float mapFade;
    /** Covers the page until the map and the cards are ready to show. */
    private Curtain curtain;
    private boolean companyReadied;
    private boolean building;
    private boolean disposed;
    /** Whether a dialog over the window holds the input. */
    private volatile boolean blocked;
    /** A failure told before the page was made, told once it is. */
    private @Nullable String early;

    NewCampaignScreen(float scale, Flow flow) {
        this.scale = scale;
        this.flow = flow;
    }

    @Override
    public void create() {
        shipRead = Planetfall.readShip();
        Planetfall.warmShaders();
        map = new StarMapView(new StarMapView.Listener() {
            @Override
            public void hovered(@Nullable StarMap.Star star) {
            }

            @Override
            public void chosen(@Nullable StarMap.Star star) {
                LocalDate shown = map.shownDate();
                if (star == null || step != HOME || shown == null) {
                    return;
                }
                World world = HomeWorldChoices.world(star, shown);
                if (world != null) {
                    home.select(world);
                    strip();
                }
            }
        });
        map.create();
        map.realmsOnly(true);
        theme = new UiTheme(Configuration.fontsDir());
        UiKit ui = new UiKit(theme.skin);
        UiKit chipKit = new UiKit(theme.skin).presentation(Presentation.APP);
        labels = new StarLabels(theme);
        paint = new SetupPaint();
        images = new SetupImages();
        stage = new Stage(new ScreenViewport());
        stage.addActor(new Backdrop());
        era = new EraStep(ui, chipKit, paint, images, new EraStep.Listener() {
            @Override
            public void year(int year) {
                map.era(date(year));
                strip();
            }

        });
        stage.addActor(era);
        allegiance = new AllegianceStep(ui, paint, images, new AllegianceStep.Listener() {
            @Override
            public void chose(@Nullable Choice choice) {
                strip();
            }

            @Override
            public void proceed(@Nullable Choice choice) {
                go(HOME);
            }
        });
        allegiance.setVisible(false);
        allegiance.setTouchable(Touchable.disabled);
        stage.addActor(allegiance);
        home = new HomeWorldStep(ui, paint, images, map, new HomeWorldStep.Listener() {
            @Override
            public void find(String id) {
                StarMap.Star star = map.system(id);
                if (star != null) {
                    map.focus(star);
                }
            }

            @Override
            public List<StarMap.Star> search(String query) {
                return StarMapView.search(map.stars(), query, HomeWorldChoices.MOST);
            }

            @Override
            public void proceed(World world) {
                go(COMPANY);
            }
        });
        home.setVisible(false);
        home.setTouchable(Touchable.disabled);
        stage.addActor(home);
        meeple = new GpuMeeplePreview(HEX_GROUND, HEX_SIDE, UiTheme.MINT);
        company = new CompanyStep(ui, paint, images, meeple, new CompanyStep.Listener() {
            @Override
            public void named(String name) {
                strip();
            }

            @Override
            public void choosePicture(Consumer<File> chosen) {
                flow.choosePicture(chosen);
            }
        });
        company.setVisible(false);
        company.setTouchable(Touchable.disabled);
        stage.addActor(company);
        rules = new RulesStep(ui, paint, images, new RulesStep.Listener() {
            @Override
            public void chose() {
                strip();
            }

            @Override
            public void proceed() {
                go(FORCE);
            }

            @Override
            public void fineTune(Consumer<CampaignPreset> tuned) {
                flow.fineTune(plan(), tuned);
            }

            @Override
            public void loadRules(Consumer<CampaignPreset> loaded) {
                flow.loadRules(loaded);
            }
        });
        rules.setVisible(false);
        rules.setTouchable(Touchable.disabled);
        stage.addActor(rules);
        force = new ForceStep(ui, paint, images, new GpuMeepleTable(TABLE_GROUND, TABLE_SIDE, TABLE_RIM, UiTheme.MINT),
              this::strip);
        force.setVisible(false);
        force.setTouchable(Touchable.disabled);
        stage.addActor(force);
        support = new SupportStep(ui, paint, images, this::strip);
        support.setVisible(false);
        support.setTouchable(Touchable.disabled);
        stage.addActor(support);
        drop = new DropStep(ui, paint, images, new DropStep.Listener() {
            @Override
            public boolean locate(String id, Vector2 out) {
                if (!map.device(id, out)) {
                    return false;
                }
                out.set((out.x + 1) / 2 * stage.getWidth(), (out.y + 1) / 2 * stage.getHeight());
                return true;
            }

            @Override
            public void chose() {
                strip();
            }

            @Override
            public void reroll() {
                rerollDrop();
            }

            @Override
            public void begin() {
                start();
            }
        });
        drop.setVisible(false);
        drop.setTouchable(Touchable.disabled);
        stage.addActor(drop);
        back = new SetupBack(ui, paint, this::back);
        stage.addActor(back);
        forward = new SetupForward(ui, paint, this::forward);
        forward.label(getText("NewCampaign.step." + SetupStrip.STEPS.get(ALLEGIANCE)));
        stage.addActor(forward);
        strip = new SetupStrip(ui, paint, this::go);
        stage.addActor(strip);
        curtain = new Curtain(ui);
        stage.addActor(curtain);
        quitDialog = new UiDialog(ui, getText("NewCampaign.quitTitle"), () -> quitDialog.close()).width("dialog.sm");
        Label lost = ui.typeLabel(getText("NewCampaign.quit"), "body", "text.primary");
        lost.setWrap(true);
        quitDialog.body().add(lost).growX().minWidth(0);
        quitDialog.primary(getText("NewCampaign.quitLeave"), flow::quit);
        quitDialog.cancelButton(getText("NewCampaign.quitStay"));
        Gdx.input.setInputProcessor(new InputMultiplexer(blocker(), stage, new InputAdapter() {
            // While a dialog shows over the page, it takes the input, and nothing past the stage hears a thing
            @Override
            public boolean keyDown(int keycode) {
                return dialogShown();
            }

            @Override
            public boolean keyUp(int keycode) {
                return dialogShown();
            }

            @Override
            public boolean keyTyped(char character) {
                return dialogShown();
            }

            @Override
            public boolean touchDown(int screenX, int screenY, int pointer, int button) {
                return dialogShown();
            }

            @Override
            public boolean touchUp(int screenX, int screenY, int pointer, int button) {
                return dialogShown();
            }

            @Override
            public boolean touchDragged(int screenX, int screenY, int pointer) {
                return dialogShown();
            }

            @Override
            public boolean mouseMoved(int screenX, int screenY) {
                return dialogShown();
            }

            @Override
            public boolean scrolled(float amountX, float amountY) {
                return dialogShown();
            }
        }, new InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                return key(keycode);
            }

            @Override
            public boolean scrolled(float amountX, float amountY) {
                if (step != ALLEGIANCE || building || amountY == 0) {
                    return false;
                }
                allegiance.page(amountY > 0 ? 1 : -1);
                return true;
            }

            @Override
            public boolean keyUp(int keycode) {
                switch (keycode) {
                    case Input.Keys.LEFT -> era.release(-1);
                    case Input.Keys.RIGHT -> era.release(1);
                    case Input.Keys.SPACE -> drop.hold(false);
                    default -> {
                        return false;
                    }
                }
                return true;
            }
        }, new MapInput()));
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        if (early != null) {
            tellFailure(early);
            curtain.lift();
        }
    }

    /** The day a campaign starting in {@code year} starts on. */
    static LocalDate date(int year) {
        return LocalDate.of(year, 1, 1);
    }

    /** GPU thread: the universe has been read; the map shows {@code starMap}, its borders read from {@code history}. */
    void universe(BorderHistory history, StarMap starMap) {
        if (era == null || disposed) {
            return;
        }
        map.history(history);
        map.show(starMap);
        map.era(date(era.year()));
    }

    /** GPU thread: the campaign could not be built, for {@code reason}. */
    void failed(String reason) {
        building = false;
        opening = null;
        if (launch != null) {
            launch.dispose();
            launch = null;
            map.surface();
            stage.getRoot().clearActions();
            stage.getRoot().getColor().a = 1;
        }
        if (era == null) {
            early = reason;
        } else if (!disposed) {
            tellFailure(reason);
            curtain.lift();
        }
    }

    /** The year the player has chosen so far. */
    int year() {
        return era.year();
    }

    /** Shows the era of year {@code year} on the era step, for the snapshots. */
    void showYear(int year) {
        go(ERA);
        era.year(year);
    }

    /** Shows the allegiance step with the faction {@code code} chosen, or the mercenaries for null, for the snapshots. */
    void showAllegiance(@Nullable String code) {
        go(ALLEGIANCE);
        if (allegiance.year() == era.year()) {
            allegiance.select(code);
        }
    }

    /** Shows the home world step for the faction {@code code}, or the mercenaries for null, for the snapshots. */
    void showHome(@Nullable String code) {
        if (step >= HOME) {
            return;
        }
        showAllegiance(code);
        if (allegiance.year() == era.year()) {
            go(HOME);
        }
    }

    /** Chooses the system {@code id} on the home world step as a click on the map would, for the snapshots. */
    void pointHome(String id) {
        LocalDate shown = map.shownDate();
        StarMap.Star star = map.system(id);
        World world = step == HOME && shown != null && star != null ? HomeWorldChoices.world(star, shown) : null;
        if (world != null && (home.chosen() == null || !home.chosen().id().equals(id))) {
            home.select(world);
            strip();
        }
    }

    /** Shows the company step from the home world step, with the world chosen there, for the snapshots. */
    void showCompany() {
        if (step == HOME) {
            go(COMPANY);
        }
    }

    /** Shows the rules step from the company step, with the rule set {@code title} chosen, for the snapshots. */
    void showRules(@Nullable String title) {
        if (step == COMPANY) {
            go(RULES);
        }
        if (step == RULES && title != null) {
            rules.select(title);
        }
    }

    /** Shows the force step from the rules step, for the snapshots. */
    void showForce() {
        if (step == RULES) {
            go(FORCE);
        }
    }

    /** Shows the support step from the force step, for the snapshots. */
    void showSupport() {
        if (step == FORCE) {
            go(SUPPORT);
        }
    }

    /** Shows the drop step from the support step, for the snapshots. */
    void showDrop() {
        if (step == SUPPORT) {
            go(DROP);
        }
    }

    /** Chooses the drop step's offer {@code by} cards along, for the snapshots. */
    void moveDrop(int by) {
        if (step == DROP) {
            drop.move(by);
        }
    }

    /** Passes over the drop step's offers for new ones, as its button does; for the snapshots too. */
    void rerollDrop() {
        if (step == DROP && drop.ready()) {
            int token = drop.reoffer();
            dropOffered = token;
            flow.reroll(offersFor(token));
        }
    }

    /** Begins the game from the drop step, as holding its button does, for the snapshots. */
    void beginGame() {
        start();
    }

    /** Turns the support step's spare parts to {@code page}, for the snapshots. */
    void showSparesPage(int page) {
        support.page(page);
    }

    /** Adds a formation to the force step's force as the choices stand, for the snapshots. */
    void addForce() {
        if (step == FORCE) {
            force.roll();
        }
    }

    /** Adds the largest formation of each of {@code kinds} to the force step's force, for the snapshots. */
    void rollLargestForces(List<String> kinds) {
        if (step == FORCE) {
            force.rollLargest(kinds);
        }
    }

    /** Zooms the force step's table in a step, or out when {@code by} is negative, for the snapshots. */
    void zoomForce(int by) {
        if (step == FORCE) {
            force.zoom(by);
        }
    }

    /** Opens the rules chosen for the player to change, as the Fine-tune button does, for the snapshots. */
    void tuneRules() {
        if (step == RULES) {
            rules.fineTune();
        }
    }

    /**
     * Starts building an insignia from the first offered, as its Build button does, and shows the part {@code part}
     * tabs on, for the snapshots.
     */
    void buildInsignia(int part) {
        company.build(false);
        company.flyOffered(0);
        company.startBuild();
        for (int i = 0; i < part; i++) {
            company.cycleTab(1);
        }
    }

    /** Rolls a name for the company, as its die does, for the snapshots. */
    void rollCompany() {
        company.roll();
    }

    /** Whether the backdrop, the page's pictures and the camera are all settled. */
    boolean settled() {
        LocalDate shown = map.shownDate();
        if (step == DROP) {
            return curtain.lifted() && images.idle() && map.still() && drop.idle() && !support.hasActions();
        }
        if (step == SUPPORT) {
            return curtain.lifted() && images.idle() && map.still() && support.idle() && !support.hasActions()
                  && !force.hasActions();
        }
        if (step == FORCE) {
            return curtain.lifted() && images.idle() && map.still() && force.still() && !force.hasActions()
                  && !rules.hasActions();
        }
        if (step == RULES) {
            return curtain.lifted() && images.idle() && map.still() && !rules.hasActions() && !company.hasActions();
        }
        if (step == COMPANY) {
            return curtain.lifted() && company.ready() && map.still() && !company.hasActions()
                  && !home.hasActions();
        }
        if (step == HOME) {
            return curtain.lifted() && images.idle() && mapFade >= 1 && map.still() && home.chosen() != null
                  && !home.hasActions() && !allegiance.hasActions();
        }
        boolean offered = step != ALLEGIANCE || allegiance.year() == era.year();
        return curtain.lifted() && images.idle() && mapFade >= 1 && shown != null && shown.getYear() == era.year() && offered
              && !era.hasActions() && !allegiance.hasActions() && !home.hasActions() && Objects.equals(framed, pointed)
              && Math.abs(cameraHeight - target(framed)[2]) < 1 && 90 - cameraTilt < 0.5f;
    }

    /** Any thread: whether a dialog over the window holds the input. */
    void blocked(boolean holding) {
        blocked = holding;
    }

    /**
     * Asks whether the player means to quit MekHQ, as they closed the window; while the campaign builds the window
     * stays, as before.
     */
    void closeRequested() {
        if (!building && !quitDialog.isOpen()) {
            quitDialog.show(stage, true);
        }
    }

    /** Whether a dialog shows over the page, holding the input. */
    private boolean dialogShown() {
        return UiModal.active(stage) != null;
    }

    /**
     * Swallows every input while a dialog over the window holds it, or while the drop plays; a click, Esc, Space or
     * Enter skips the drop.
     */
    private InputAdapter blocker() {
        return new InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                if (!blocked && launch != null && (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.SPACE
                      || keycode == Input.Keys.ENTER)) {
                    launch.skip();
                }
                return blocked || launch != null;
            }

            @Override
            public boolean keyUp(int keycode) {
                return blocked || launch != null;
            }

            @Override
            public boolean keyTyped(char character) {
                return blocked || launch != null;
            }

            @Override
            public boolean touchDown(int screenX, int screenY, int pointer, int button) {
                if (!blocked && launch != null) {
                    launch.skip();
                }
                return blocked || launch != null;
            }

            @Override
            public boolean touchUp(int screenX, int screenY, int pointer, int button) {
                return blocked || launch != null;
            }

            @Override
            public boolean touchDragged(int screenX, int screenY, int pointer) {
                return blocked || launch != null;
            }

            @Override
            public boolean mouseMoved(int screenX, int screenY) {
                return blocked || launch != null;
            }

            @Override
            public boolean scrolled(float amountX, float amountY) {
                return blocked || launch != null;
            }
        };
    }

    private boolean key(int keycode) {
        if (building) {
            return false;
        }
        if (!curtain.lifted()) {
            if (keycode == Input.Keys.ESCAPE) {
                back();
            }
            return true;
        }
        if (step == COMPANY) {
            // Keys typed into the name are the name's; it lets go of Esc and Enter itself
            if (company.typing()) {
                return false;
            }
            boolean shift = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                  || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
            switch (keycode) {
                case Input.Keys.ESCAPE -> {
                    if (company.building()) {
                        company.build(false);
                    } else {
                        go(HOME);
                    }
                }
                case Input.Keys.R -> company.roll();
                case Input.Keys.LEFT -> company.move(-1);
                case Input.Keys.RIGHT -> company.move(1);
                case Input.Keys.UP -> company.move(-CompanyStep.COLOUR_COLUMNS);
                case Input.Keys.DOWN -> company.move(CompanyStep.COLOUR_COLUMNS);
                case Input.Keys.TAB -> company.cycleTab(shift ? -1 : 1);
                case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> {
                    if (company.building()) {
                        company.build(true);
                    } else {
                        go(RULES);
                    }
                }
                default -> {
                    return false;
                }
            }
            return true;
        }
        if (step == DROP) {
            switch (keycode) {
                case Input.Keys.ESCAPE -> go(SUPPORT);
                case Input.Keys.LEFT -> drop.move(-1);
                case Input.Keys.RIGHT -> drop.move(1);
                case Input.Keys.SPACE -> drop.hold(true);
                default -> {
                    return false;
                }
            }
            return true;
        }
        if (step == SUPPORT) {
            switch (keycode) {
                case Input.Keys.ESCAPE -> go(FORCE);
                case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> go(DROP);
                default -> {
                    return false;
                }
            }
            return true;
        }
        if (step == FORCE) {
            switch (keycode) {
                case Input.Keys.ESCAPE -> go(RULES);
                case Input.Keys.R -> force.roll();
                case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> go(SUPPORT);
                default -> {
                    return false;
                }
            }
            return true;
        }
        if (step == RULES) {
            switch (keycode) {
                case Input.Keys.ESCAPE -> go(COMPANY);
                case Input.Keys.LEFT -> rules.move(-1);
                case Input.Keys.RIGHT -> rules.move(1);
                case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> go(FORCE);
                default -> {
                    return false;
                }
            }
            return true;
        }
        if (step == HOME) {
            // Keys typed into the search are the search's
            if (stage.getKeyboardFocus() instanceof TextField) {
                return false;
            }
            switch (keycode) {
                case Input.Keys.ESCAPE -> go(ALLEGIANCE);
                case Input.Keys.SLASH -> home.focusSearch();
                case Input.Keys.UP -> home.cycle(-1);
                case Input.Keys.DOWN -> home.cycle(1);
                case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> go(COMPANY);
                default -> {
                    return false;
                }
            }
            return true;
        }
        if (step == ALLEGIANCE) {
            switch (keycode) {
                case Input.Keys.ESCAPE -> go(ERA);
                case Input.Keys.LEFT -> allegiance.page(-1);
                case Input.Keys.RIGHT -> allegiance.page(1);
                case Input.Keys.TAB -> allegiance.tab(Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                      || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT) ? -1 : 1);
                case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> go(HOME);
                default -> {
                    return false;
                }
            }
            return true;
        }
        switch (keycode) {
            case Input.Keys.ESCAPE -> back();
            case Input.Keys.LEFT -> era.hold(-1);
            case Input.Keys.RIGHT -> era.hold(1);
            case Input.Keys.UP -> era.step(-1);
            case Input.Keys.DOWN -> era.step(1);
            case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> go(ALLEGIANCE);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Goes on from the step taken, as the plate in the top right does. */
    private void forward() {
        switch (step) {
            case ERA -> go(ALLEGIANCE);
            case ALLEGIANCE -> go(HOME);
            case HOME -> go(COMPANY);
            case COMPANY -> go(RULES);
            case RULES -> go(FORCE);
            case FORCE -> go(SUPPORT);
            case SUPPORT -> go(DROP);
            default -> {
                // The drop step is left by holding its own button down
            }
        }
    }

    /** Whether the step taken can go on: the next step has what it is offered from. */
    private boolean canGoOn() {
        if (building) {
            return false;
        }
        return switch (step) {
            case ERA -> true;
            case ALLEGIANCE -> allegiance.year() == era.year() && map.shownDate() != null;
            case HOME -> home.chosen() != null;
            case COMPANY -> !company.name().isEmpty();
            case RULES -> true;
            // The force is the worker's while it rolls, and the campaign takes it as it lies
            case FORCE -> force.idle();
            // The spare parts start from what the rules chosen keep, read while the page shows
            case SUPPORT -> support.idle();
            default -> false;
        };
    }

    /** Says under the plate in the top right, or under the drop button, that the campaign could not be built. */
    private void tellFailure(String reason) {
        String text = getFormattedText("NewCampaign.era.failed", reason);
        if (step == DROP) {
            drop.status(text, SetupColors.DANGER);
        } else {
            forward.status(text, SetupColors.DANGER);
        }
    }

    private void back() {
        if (building) {
            return;
        }
        if (step == ERA) {
            flow.back();
        } else {
            go(step - 1);
        }
    }

    /** Takes step {@code next}, the one taken fading out as it fades in. */
    private void go(int next) {
        if (building || next == step || next < ERA || next > DROP) {
            return;
        }
        // The home worlds suggested depend on the allegiance, which needs the factions of the year offered
        if (next == HOME && (allegiance.year() != era.year() || map.shownDate() == null)) {
            return;
        }
        // The company is founded on the world chosen, and its page offered from there
        if (next == COMPANY && (step < HOME || home.chosen() == null)) {
            return;
        }
        // The rules are the company's, and come once it has a name
        if (next == RULES && (step < COMPANY || company.name().isEmpty())) {
            return;
        }
        if (next == FORCE && (step < RULES || company.name().isEmpty())) {
            return;
        }
        // The staff are sized to the force, which the worker may still be rolling
        if (next == SUPPORT && (step < FORCE || !force.idle())) {
            return;
        }
        // The campaign is built for its first contract once the support it starts with is settled
        if (next == DROP && (step != SUPPORT || !support.idle() || !force.idle())) {
            return;
        }
        if (step == DROP) {
            map.chosenRing(true);
        }
        if (step >= HOME && next < HOME) {
            leaveHome();
        }
        // Leaving with an insignia half built keeps it, as Done would; only Esc throws it away
        if (step == COMPANY && company.building()) {
            company.build(true);
        }
        forward.status("", SetupColors.MUTED);
        Group leaving = page(step);
        Group coming = page(next);
        step = next;
        leaving.setTouchable(Touchable.disabled);
        leaving.clearActions();
        leaving.addAction(Actions.sequence(Actions.fadeOut(CROSSFADE), Actions.visible(false)));
        coming.clearActions();
        coming.setVisible(true);
        coming.setTouchable(next >= HOME ? Touchable.childrenOnly : Touchable.enabled);
        coming.getColor().a = 0;
        coming.addAction(Actions.fadeIn(CROSSFADE));
        if (next == ERA) {
            map.spotlightRealm(null);
        } else if (next == HOME) {
            enterHome();
        } else if (next == COMPANY) {
            enterCompany();
        }
        if (next >= COMPANY) {
            // The force is rolled while the company and its rules are chosen, so the table is set when it shows
            offerForce();
        }
        if (next == SUPPORT) {
            Choice choice = allegiance.chosen();
            support.offer(force.chosenUnits(), Factions.getInstance().getFaction(choice == null ? "MERC"
                  : choice.code()), rules.chosenTitle(), rules.chosenName(), rules.chosenRules(),
                  force.chosenNaming(), force.chain());
        }
        if (next == DROP) {
            enterDrop();
        }
        back.label(getText(step == ERA ? "NewCampaign.back" : "NewCampaign.step." + SetupStrip.STEPS.get(step - 1)));
        forward.setVisible(step != DROP);
        if (step + 1 < SetupStrip.STEPS.size()) {
            forward.label(getText("NewCampaign.step." + SetupStrip.STEPS.get(step + 1)));
        }
        strip();
    }

    /**
     * Has the campaign built for its first contract, the camera over the world chosen until the offers come, then
     * framing the courses to their targets.
     */
    private void enterDrop() {
        World world = Objects.requireNonNull(home.chosen());
        map.chosenRing(false);
        map.realmsOnly(true);
        map.glide(world.x(), world.y(), DROP_HEIGHT, 90);
        int token = drop.offer(world, company.name());
        dropOffered = token;
        flow.prepare(plan(), offersFor(token));
    }

    /** Hands the drop step the offers made for its ask {@code token}, and frames their courses. */
    private Consumer<DropStep.Briefing> offersFor(int token) {
        return briefing -> {
            if (disposed || token != dropOffered) {
                return;
            }
            drop.offered(token, briefing);
            if (step == DROP) {
                frameDrop();
            }
        };
    }

    /** Glides the camera, straight down, to frame the starting world and every course in the drop step's band. */
    private void frameDrop() {
        List<String> ids = drop.framed();
        Rectangle band = drop.band();
        float width = stage.getWidth();
        float height = stage.getHeight();
        float yaw = map.yaw();
        float cos = MathUtils.cosDeg(yaw);
        float sin = MathUtils.sinDeg(yaw);
        double left = Double.MAX_VALUE;
        double right = -Double.MAX_VALUE;
        double bottom = Double.MAX_VALUE;
        double top = -Double.MAX_VALUE;
        for (String id : ids) {
            StarMap.Star star = map.system(id);
            if (star == null) {
                continue;
            }
            // Across and up the screen, as the camera is turned
            double across = star.x() * cos + star.y() * sin;
            double up = -star.x() * sin + star.y() * cos;
            left = Math.min(left, across);
            right = Math.max(right, across);
            bottom = Math.min(bottom, up);
            top = Math.max(top, up);
        }
        if (left > right) {
            return;
        }
        double tangent = Math.tan(Math.toRadians(HoloTableView.FIELD_OF_VIEW / 2));
        double spanX = right - left + 2 * DROP_ROOM;
        double spanY = top - bottom + 2 * DROP_ROOM;
        double fitted = Math.max(spanY * height / (2 * tangent * band.height),
              spanX * height / (2 * tangent * band.width));
        float cameraHeight = MathUtils.clamp((float) fitted, DROP_CLOSEST, DROP_FARTHEST);
        double perLightYear = (height / 2) / (cameraHeight * tangent);
        double middleAcross = (left + right) / 2 - (band.x + band.width / 2 - width / 2) / perLightYear;
        double middleUp = (bottom + top) / 2 - (band.y + band.height / 2 - height / 2) / perLightYear;
        map.glide(middleAcross * cos - middleUp * sin, middleAcross * sin + middleUp * cos, cameraHeight, 90);
    }

    /**
     * Offers the home worlds for the year and allegiance chosen, unless they were offered already, and hands the camera
     * to the map: it glides down over the world chosen, tilted, and the player moves it from there.
     */
    private void enterHome() {
        LocalDate shown = Objects.requireNonNull(map.shownDate());
        Choice choice = allegiance.chosen();
        String code = choice == null ? null : choice.code();
        String offered = shown + "/" + code;
        if (!offered.equals(homeOffered)) {
            homeOffered = offered;
            home.offer(HomeWorldChoices.suggested(code == null ? null : Factions.getInstance().getFaction(code),
                  map.stars(), shown), code == null, null);
        }
        company.prepare(Factions.getInstance().getFaction(code == null ? "MERC" : code), era.year());
        map.realmsOnly(false);
        map.chosenRing(false);
        map.spotlightRealm(null);
        World chosen = home.chosen();
        if (chosen != null) {
            map.glide(chosen.x(), chosen.y(), HOME_HEIGHT, HOME_TILT);
        }
    }

    /** Offers the company a name, colours and an icon for the force, the year and the world chosen. */
    private void enterCompany() {
        Choice choice = allegiance.chosen();
        Faction serving = Factions.getInstance().getFaction(choice == null ? "MERC" : choice.code());
        World world = Objects.requireNonNull(home.chosen());
        company.offer(serving, era.year(), world.name());
        // Straight down, so the systems' strokes lie flat, with the world beside the 'Mek rather than behind it
        float width = stage.getWidth();
        float height = stage.getHeight();
        double tangent = Math.tan(Math.toRadians(HoloTableView.FIELD_OF_VIEW / 2));
        double perLightYear = (height / 2) / (COMPANY_HEIGHT * tangent);
        double right = (width - COMPANY_WORLD_RIGHT - width / 2) / perLightYear;
        double up = (height - COMPANY_WORLD_TOP - height / 2) / perLightYear;
        map.realmsOnly(true);
        map.chosenRing(true);
        float yaw = map.yaw();
        double x = world.x() - right * MathUtils.cosDeg(yaw) + up * MathUtils.sinDeg(yaw);
        double y = world.y() - right * MathUtils.sinDeg(yaw) - up * MathUtils.cosDeg(yaw);
        map.glide(x, y, COMPANY_HEIGHT, 90);
    }

    /** Offers the force step the company's faction, year, name and colours. */
    private void offerForce() {
        Choice choice = allegiance.chosen();
        force.offer(choice == null ? null : choice.code(), era.year(), company.name(), company.camouflage());
    }

    /** Takes the camera back from the map where the player left it, for the other steps to ease it home. */
    private void leaveHome() {
        cameraX = map.focusX();
        cameraY = map.focusY();
        cameraHeight = map.distance();
        cameraTilt = map.pitch();
        cameraTurn = ((map.yaw() % 360) + 540) % 360 - 180;
        map.realmsOnly(true);
        map.chosenRing(true);
    }

    private Group page(int index) {
        return switch (index) {
            case ALLEGIANCE -> allegiance;
            case HOME -> home;
            case COMPANY -> company;
            case RULES -> rules;
            case FORCE -> force;
            case SUPPORT -> support;
            case DROP -> drop;
            default -> era;
        };
    }

    /** Shows the steps along the top, with the choices made so far and the one being made. */
    private void strip() {
        if (stage == null || back == null) {
            return;
        }
        List<String> chosen = new ArrayList<>();
        chosen.add(String.valueOf(era.year()));
        if (step >= ALLEGIANCE) {
            Choice choice = allegiance.chosen();
            chosen.add(choice == null ? getText("NewCampaign.allegiance.mercenary") : choice.name());
        }
        if (step >= HOME && home.chosen() != null) {
            chosen.add(home.chosen().name());
        }
        if (step >= COMPANY) {
            chosen.add(company.name());
        }
        if (step >= RULES) {
            chosen.add(rules.chosenName());
        }
        if (step >= FORCE) {
            chosen.add(force.name());
        }
        if (step >= SUPPORT) {
            chosen.add(support.name());
        }
        if (step >= DROP) {
            chosen.add(drop.name());
        }
        back.place(40, stage.getHeight() - SetupStrip.MIDDLE_Y);
        forward.place(stage.getWidth() - 40, stage.getHeight() - SetupStrip.MIDDLE_Y);
        strip.show(step, chosen, 40 + back.getWidth() + 24, stage.getHeight());
    }

    private void start() {
        World world = home.chosen();
        if (building || step != DROP || world == null || company.name().isEmpty() || !drop.ready()) {
            return;
        }
        building = true;
        if (!GUIPreferences.getInstance().getReduceMotion()) {
            launch(world);
        }
        flow.begin(plan(), drop.chosenOffer(), drop.setCourse());
    }

    /** Starts the planetfall from {@code world}'s star: the camera dives onto it as the page fades. */
    private void launch(World world) {
        Integer heat = null;
        PlanetarySystem system = Systems.getInstance().getSystemById(world.id());
        Planet planet = system == null ? null : system.getPrimaryPlanet();
        if (planet != null) {
            SourceableValue<Integer> sourced = planet.getSourcedTemperature(date(era.year()));
            heat = sourced == null ? null : sourced.getValue();
        }
        launch = new Planetfall(Planetfall.ground(world.name(), world.gravity(), world.water(), heat, world.people(),
              world.id()), scale, Objects.requireNonNull(shipRead));
        launch.create();
        launch.drop();
        StarMap.Star star = map.system(world.id());
        if (star != null) {
            map.dive(star);
        }
        stage.getRoot().addAction(Actions.fadeOut(LAUNCH_FADE, Interpolation.fade));
    }

    /** GPU thread: the campaign is built; {@code open} opens it once the drop has landed, or at once without a drop. */
    void launched(Runnable open) {
        if (!disposed) {
            opening = open;
            handOff();
        }
    }

    /** For captures: the planetfall plays through over this screen with no campaign to open, again for the loop. */
    void landInPlace() {
        if (spareShip == null) {
            spareShip = Planetfall.readShip();
        }
    }

    /** For the demo's loop: puts the drop step back as it was before the game began, for it to begin again. */
    void resetLaunch() {
        if (launch == null || spareShip == null) {
            return;
        }
        launch.dispose();
        launch = null;
        building = false;
        map.surface();
        stage.getRoot().clearActions();
        stage.getRoot().getColor().a = 1;
        curtain.lift();
        shipRead = spareShip;
        spareShip = Planetfall.readShip();
    }

    /**
     * Opens the campaign's screen once the campaign is built and the drop, if any, has landed; until it shows, the
     * curtain covers the page.
     */
    private void handOff() {
        Runnable open = opening;
        if (open == null || launch != null && launch.active()) {
            return;
        }
        opening = null;
        open.run();
    }

    /** Lets the drop fall on; once the ship is down, the curtain covers the page while the campaign's screen opens. */
    private void fall(float delta) {
        Planetfall falling = Objects.requireNonNull(launch);
        if (!falling.active()) {
            return;
        }
        World chosen = home.chosen();
        falling.star(chosen != null && map.device(chosen.id(), launchStar) ? launchStar : null);
        falling.advance(delta);
        if (falling.down() && !curtain.covering()) {
            stage.getRoot().clearActions();
            stage.getRoot().getColor().a = 1;
            curtain.cover();
        }
        handOff();
    }

    /** What the player chose so far, the rules chosen with any changes made to them, and the force on the table. */
    private NewCampaignPlan plan() {
        Choice choice = allegiance.chosen();
        World world = home.chosen();
        return new NewCampaignPlan(date(era.year()), choice == null ? null : choice.code(),
              world == null ? null : world.id(), company.name(), rules.chosenTitle(), company.camouflage(),
              company.icon(), rules.chosenRules(), step >= FORCE ? force.chosenForce() : null,
              step >= SUPPORT ? support.chosenPlan() : null);
    }

    /** Offers the factions of the year shown, once the map shows it: their holdings are the map's. */
    private void offer() {
        LocalDate shown = map.shownDate();
        if (shown == null || shown.getYear() != era.year() || allegiance.year() == era.year()) {
            return;
        }
        allegiance.choices(AllegianceChoices.of(Factions.getInstance().getActiveFactions(shown), map.stars(), shown),
              shown.getYear());
    }

    /**
     * Eases the camera toward the realm of the faction pointed at or chosen, once it has been for a moment, framed in
     * the open band between the page's heading and its cards; toward the whole Inner Sphere when there is none.
     */
    private void aim(float delta) {
        Choice lit = step == ALLEGIANCE ? allegiance.lit() : null;
        if (!Objects.equals(lit, pointed)) {
            pointed = lit;
            pointedFor = 0;
        } else {
            pointedFor += delta;
        }
        map.spotlightRealm(lit == null ? null : lit.code());
        if (pointedFor >= FRAME_DWELL || lit == null) {
            framed = pointed;
        }
        double[] target = target(framed);
        float ease = 1 - (float) Math.exp(-delta * CAMERA_EASE);
        cameraX += (target[0] - cameraX) * ease;
        cameraY += (target[1] - cameraY) * ease;
        cameraHeight = (float) Math.exp(Math.log(cameraHeight) + (Math.log(target[2]) - Math.log(cameraHeight))
              * ease);
        cameraTilt += (90 - cameraTilt) * ease;
        cameraTurn -= cameraTurn * ease;
    }

    /** Where the camera frames {@code choice}'s realm, x, y and height; the whole Inner Sphere for null. */
    private double[] target(@Nullable Choice choice) {
        if (choice == null || choice.bounds().length < 4 || stage == null) {
            return new double[] { MAP_X, MAP_Y, MAP_HEIGHT };
        }
        double[] bounds = choice.bounds();
        float width = stage.getWidth();
        float height = stage.getHeight();
        float bandWidth = width - 2 * FRAME_SIDE;
        float bandHeight = Math.max(100, height - FRAME_TOP - FRAME_BOTTOM);
        double spanX = bounds[2] - bounds[0] + 2 * FRAME_ROOM;
        double spanY = bounds[3] - bounds[1] + 2 * FRAME_ROOM;
        double tangent = Math.tan(Math.toRadians(HoloTableView.FIELD_OF_VIEW / 2));
        double fitted = Math.max(spanY * height / (2 * tangent * bandHeight),
              spanX * height / (2 * tangent * bandWidth));
        double cameraHeight = MathUtils.clamp((float) fitted, FRAME_CLOSEST, MAP_HEIGHT);
        double perLightYear = (height / 2) / (cameraHeight * tangent);
        double bandMiddle = FRAME_BOTTOM + bandHeight / 2;
        return new double[] { (bounds[0] + bounds[2]) / 2,
                              (bounds[1] + bounds[3]) / 2 - (bandMiddle - height / 2) / perLightYear,
                              cameraHeight };
    }

    @Override
    public void resize(int width, int height) {
        if (map == null || width <= 0 || height <= 0) {
            return;
        }
        map.resize(width, height);
        if (launch != null) {
            launch.resize(width, height);
        }
        ((ScreenViewport) stage.getViewport()).setUnitsPerPixel(1 / scale);
        stage.getViewport().update(width, height, true);
        float stageWidth = stage.getWidth();
        float stageHeight = stage.getHeight();
        curtain.setBounds(0, 0, stageWidth, stageHeight);
        era.layout(stageWidth, stageHeight);
        allegiance.layout(stageWidth, stageHeight);
        home.layout(stageWidth, stageHeight);
        company.layout(stageWidth, stageHeight);
        rules.layout(stageWidth, stageHeight);
        force.layout(stageWidth, stageHeight);
        support.layout(stageWidth, stageHeight);
        drop.layout(stageWidth, stageHeight);
        strip();
        if (step == DROP && drop.ready()) {
            frameDrop();
        }
    }

    @Override
    public void render() {
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 0.1f);
        images.upload();
        homeLight = SetupColors.ease(homeLight, step >= HOME ? 1 : 0, delta);
        companyShade = SetupColors.ease(companyShade, step >= COMPANY ? 1 : 0, delta);
        forceShade = SetupColors.ease(forceShade, step >= FORCE ? 1 : 0, delta);
        dropLight = SetupColors.ease(dropLight, step >= DROP ? 1 : 0, delta);
        if (map.loaded()) {
            offer();
            // On the home world step the player moves the camera
            if (step < HOME) {
                aim(delta);
                map.look(cameraX, cameraY, cameraHeight, cameraTilt, cameraTurn);
            }
            if (launch != null) {
                fall(delta);
            }
            map.render(mapFade * (launch == null ? 1 : launch.mapLight()), true);
            mapFade = map.shownDate() == null ? 0 : Math.min(1, mapFade + delta * 1.5f);
            if (mapFade >= 1 && images.idle()) {
                curtain.lift();
            }
        } else {
            Gdx.gl.glClearColor(SetupColors.BASE.r, SetupColors.BASE.g, SetupColors.BASE.b, 1);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        }
        if (!companyReadied && curtain.lifted() && map.shownDate() != null) {
            // The company's 'Mek is read and drawn while the player chooses the rest, for its page to show at once
            companyReadied = true;
            company.prepare(Factions.getInstance().getFaction("MERC"), era.year());
        }
        company.renderPreview(scale);
        force.renderTable(scale);
        stage.getViewport().apply(true);
        if (mapFade > 0 && launch == null) {
            if (step == COMPANY) {
                company.keepOut(keepOut);
                World chosen = home.chosen();
                if (chosen != null && map.device(chosen.id(), worldAt)) {
                    company.mark((worldAt.x + 1) / 2 * stage.getWidth(), (worldAt.y + 1) / 2 * stage.getHeight());
                } else {
                    company.mark(Float.NaN, Float.NaN);
                }
                labels.skip(chosen == null ? Set.of() : Set.of(chosen.id()));
            } else if (step == DROP) {
                drop.keepOut(keepOut);
                labels.skip(drop.marked());
            } else if (step == SUPPORT) {
                support.keepOut(keepOut);
                labels.skip(Set.of());
            } else if (step == FORCE) {
                force.keepOut(keepOut);
                labels.skip(Set.of());
            } else if (step == RULES) {
                rules.keepOut(keepOut);
                labels.skip(Set.of());
            } else if (step == HOME) {
                home.keepOut(keepOut);
                labels.skip(home.marked());
            } else if (step == ALLEGIANCE) {
                allegiance.keepOut(keepOut);
                labels.skip(Set.of());
            } else {
                era.keepOut(keepOut);
                labels.skip(Set.of());
            }
            keepOut.addAll(0, stage.getHeight() - STRIP_HEIGHT, stage.getWidth(), stage.getHeight());
            keepOut.addAll(forward.getX() - 10, forward.bottom() - 10, stage.getWidth(), stage.getHeight());
            labels.draw(map, stage, keepOut);
        }
        forward.disabled(!canGoOn());
        stage.act(delta);
        stage.draw();
        if (launch != null) {
            launch.render();
        }
    }

    @Override
    public void dispose() {
        disposed = true;
        if (shipRead != null) {
            shipRead.thenAccept(GlbProp.Read::dispose);
        }
        if (spareShip != null) {
            spareShip.thenAccept(GlbProp.Read::dispose);
        }
        if (launch != null) {
            launch.dispose();
        }
        map.dispose();
        labels.dispose();
        company.dispose();
        force.dispose();
        support.dispose();
        drop.dispose();
        flow.disposed();
        meeple.dispose();
        stage.dispose();
        images.dispose();
        paint.dispose();
        theme.dispose();
    }

    /**
     * The page shown while the universe is read: the void, a word and a bar running along a thin track, lifting once
     * the map and the cards are drawn beneath it.
     */
    private final class Curtain extends Group {
        /** How wide the track is, how wide the bar running along it is, and how long a run takes. */
        private static final float TRACK = 220;
        private static final float BAR = 64;
        private static final float RUN = 1.4f;
        /** A short hold once all is ready, so the names over the map have faded in, and how long it takes to lift. */
        private static final float HOLD = 0.3f;
        private static final float LIFT = 0.45f;

        private final Label word;
        private float time;
        private boolean lifting;

        Curtain(UiKit ui) {
            setTouchable(Touchable.enabled);
            word = ui.label(UiTheme.upper(getText("NewCampaign.loading")), "hud-caption", 12, SetupColors.SECOND);
            word.pack();
            addActor(word);
        }

        /** Lifts the curtain, after a short hold; once only. */
        void lift() {
            if (lifting) {
                return;
            }
            lifting = true;
            addAction(Actions.sequence(Actions.delay(HOLD), Actions.fadeOut(LIFT), Actions.visible(false),
                  Actions.touchable(Touchable.disabled)));
        }

        /** Whether the curtain has lifted off the page. */
        boolean lifted() {
            return lifting && !hasActions();
        }

        /** Drops the curtain back over the page, at once, in front of all on it. */
        void cover() {
            clearActions();
            lifting = false;
            setVisible(true);
            setTouchable(Touchable.enabled);
            getColor().a = 1;
            toFront();
        }

        /** Whether the curtain covers the page or is lowered over it. */
        boolean covering() {
            return !lifting;
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            time += delta;
        }

        @Override
        protected void sizeChanged() {
            word.setPosition(MathUtils.round((getWidth() - word.getWidth()) / 2), MathUtils.round(getHeight() / 2 + 10));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float alpha = parentAlpha * getColor().a;
            float width = getWidth();
            float left = MathUtils.round((width - TRACK) / 2);
            float y = MathUtils.round(getHeight() / 2 - 8);
            paint.rect(batch, SetupColors.BASE, alpha, 0, 0, width, getHeight());
            paint.rect(batch, SetupColors.SUBTLE, alpha, left, y, TRACK, 1);
            float run = Interpolation.sine.apply((time % RUN) / RUN);
            float from = left - BAR + (TRACK + BAR) * run;
            float start = Math.max(left, from);
            float end = Math.min(left + TRACK, from + BAR);
            if (end > start) {
                paint.rect(batch, UiTheme.MINT, alpha, start, y, end - start, 1);
            }
            super.draw(batch, parentAlpha);
        }
    }

    /**
     * The scrims over the map: it dims, and fades into the void under the steps along the top and under the cards
     * along the bottom.
     */
    private final class Backdrop extends Actor {
        Backdrop() {
            setTouchable(Touchable.disabled);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float width = stage.getWidth();
            float height = stage.getHeight();
            float light = MathUtils.lerp(MathUtils.lerp(MathUtils.lerp(MathUtils.lerp(MAP_LIGHT, HOME_LIGHT,
                  homeLight), COMPANY_LIGHT, companyShade), FORCE_LIGHT, forceShade), DROP_LIGHT, dropLight);
            float bottom = MathUtils.lerp(BOTTOM_FADE, HOME_BOTTOM_FADE, homeLight);
            paint.rect(batch, SetupColors.BASE, 1 - light, 0, 0, width, height);
            paint.fade(batch, SetupColors.BASE, 0.94f, 0, height - TOP_FADE, width, TOP_FADE, false);
            paint.fade(batch, SetupColors.BASE, 0.96f, 0, 0, width, bottom, true);
        }
    }

    /**
     * The map's own controls, on the home world step only: a press, a pointer moving or a scroll the page leaves alone
     * goes to the map, and the drag and release of a press it took.
     */
    private final class MapInput extends InputAdapter {
        private final Vector2 at = new Vector2();
        private boolean pressed;

        private boolean open(int screenX, int screenY) {
            if (step != HOME || building || !curtain.lifted()) {
                return false;
            }
            stage.screenToStageCoordinates(at.set(screenX, screenY));
            return stage.hit(at.x, at.y, true) == null;
        }

        @Override
        public boolean touchDown(int screenX, int screenY, int pointer, int button) {
            pressed = open(screenX, screenY);
            return pressed && map.input().touchDown(screenX, screenY, pointer, button);
        }

        @Override
        public boolean touchDragged(int screenX, int screenY, int pointer) {
            return pressed && map.input().touchDragged(screenX, screenY, pointer);
        }

        @Override
        public boolean touchUp(int screenX, int screenY, int pointer, int button) {
            if (!pressed) {
                return false;
            }
            pressed = false;
            return map.input().touchUp(screenX, screenY, pointer, button);
        }

        @Override
        public boolean mouseMoved(int screenX, int screenY) {
            if (step != HOME) {
                return false;
            }
            // Over the page, nothing on the map is pointed at
            boolean over = open(screenX, screenY);
            return map.input().mouseMoved(over ? screenX : -10_000, over ? screenY : -10_000);
        }

        @Override
        public boolean scrolled(float amountX, float amountY) {
            return open(Gdx.input.getX(), Gdx.input.getY()) && map.input().scrolled(amountX, amountY);
        }
    }
}
