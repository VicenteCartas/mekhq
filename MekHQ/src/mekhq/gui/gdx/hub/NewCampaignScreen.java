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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import jakarta.annotation.Nullable;
import megamek.client.ui.design.DesignTokens.Presentation;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;
import megamek.common.Configuration;
import mekhq.campaign.setup.NewCampaignPlan;
import mekhq.campaign.universe.Factions;
import mekhq.gui.gdx.hub.AllegianceChoices.Choice;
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

        /** The player finished the flow with {@code plan}. */
        void begin(NewCampaignPlan plan);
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
    private static final int ERA = 0;
    private static final int ALLEGIANCE = 1;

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
    private SetupStrip strip;
    private EraStep era;
    private AllegianceStep allegiance;
    /** The step being taken: {@link #ERA} or {@link #ALLEGIANCE}. */
    private int step = ERA;
    /** Where the camera is, and the realm it frames once pointed at long enough. */
    private double cameraX = MAP_X;
    private double cameraY = MAP_Y;
    private float cameraHeight = MAP_HEIGHT;
    private @Nullable Choice framed;
    private @Nullable Choice pointed;
    private float pointedFor;
    /** The map fades in once it has something to show. */
    private float mapFade;
    /** Covers the page until the map and the cards are ready to show. */
    private Curtain curtain;
    private boolean building;
    private boolean disposed;
    /** A failure told before the page was made, told once it is. */
    private @Nullable String early;

    NewCampaignScreen(float scale, Flow flow) {
        this.scale = scale;
        this.flow = flow;
    }

    @Override
    public void create() {
        map = new StarMapView(new StarMapView.Listener() {
            @Override
            public void hovered(@Nullable StarMap.Star star) {
            }

            @Override
            public void chosen(@Nullable StarMap.Star star) {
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

            @Override
            public void begin(int year) {
                go(ALLEGIANCE);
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
                start(choice);
            }
        });
        allegiance.setVisible(false);
        allegiance.setTouchable(Touchable.disabled);
        stage.addActor(allegiance);
        back = new SetupBack(ui, paint, this::back);
        stage.addActor(back);
        strip = new SetupStrip(ui, paint, this::go);
        stage.addActor(strip);
        curtain = new Curtain(ui);
        stage.addActor(curtain);
        Gdx.input.setInputProcessor(new InputMultiplexer(stage, new InputAdapter() {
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
                    default -> {
                        return false;
                    }
                }
                return true;
            }
        }));
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        if (early != null) {
            era.failed(early);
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
        if (era == null) {
            early = reason;
        } else if (!disposed) {
            if (step == ALLEGIANCE) {
                allegiance.failed(reason);
            } else {
                era.failed(reason);
            }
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

    /** Whether the backdrop, the page's pictures and the camera are all settled. */
    boolean settled() {
        LocalDate shown = map.shownDate();
        boolean offered = step != ALLEGIANCE || allegiance.year() == era.year();
        return curtain.lifted() && images.idle() && mapFade >= 1 && shown != null && shown.getYear() == era.year() && offered
              && !era.hasActions() && !allegiance.hasActions() && Objects.equals(framed, pointed)
              && Math.abs(cameraHeight - target(framed)[2]) < 1;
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
        if (step == ALLEGIANCE) {
            switch (keycode) {
                case Input.Keys.ESCAPE -> go(ERA);
                case Input.Keys.LEFT -> allegiance.page(-1);
                case Input.Keys.RIGHT -> allegiance.page(1);
                case Input.Keys.TAB -> allegiance.tab(Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                      || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT) ? -1 : 1);
                case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> start(allegiance.chosen());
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
        if (building || next == step || next < ERA || next > ALLEGIANCE) {
            return;
        }
        Group leaving = page(step);
        Group coming = page(next);
        step = next;
        leaving.setTouchable(Touchable.disabled);
        leaving.clearActions();
        leaving.addAction(Actions.sequence(Actions.fadeOut(CROSSFADE), Actions.visible(false)));
        coming.clearActions();
        coming.setVisible(true);
        coming.setTouchable(Touchable.enabled);
        coming.getColor().a = 0;
        coming.addAction(Actions.fadeIn(CROSSFADE));
        if (next == ERA) {
            map.spotlightRealm(null);
        }
        back.label(getText(step == ERA ? "NewCampaign.back" : "NewCampaign.step." + SetupStrip.STEPS.get(step - 1)));
        strip();
    }

    private Group page(int index) {
        return index == ALLEGIANCE ? allegiance : era;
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
        back.place(40, stage.getHeight() - SetupStrip.MIDDLE_Y);
        strip.show(step, chosen, 40 + back.getWidth() + 24, stage.getHeight());
    }

    private void start(@Nullable Choice choice) {
        if (building) {
            return;
        }
        building = true;
        allegiance.busy(true);
        flow.begin(new NewCampaignPlan(date(era.year()), choice == null ? null : choice.code(), null, null));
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
        ((ScreenViewport) stage.getViewport()).setUnitsPerPixel(1 / scale);
        stage.getViewport().update(width, height, true);
        float stageWidth = stage.getWidth();
        float stageHeight = stage.getHeight();
        curtain.setBounds(0, 0, stageWidth, stageHeight);
        era.layout(stageWidth, stageHeight);
        allegiance.layout(stageWidth, stageHeight);
        strip();
    }

    @Override
    public void render() {
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 0.1f);
        images.upload();
        if (map.loaded()) {
            offer();
            aim(delta);
            map.look(cameraX, cameraY, cameraHeight, 90, 0);
            map.render(mapFade, true);
            mapFade = map.shownDate() == null ? 0 : Math.min(1, mapFade + delta * 1.5f);
            if (mapFade >= 1 && images.idle()) {
                curtain.lift();
            }
        } else {
            Gdx.gl.glClearColor(SetupColors.BASE.r, SetupColors.BASE.g, SetupColors.BASE.b, 1);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        }
        stage.getViewport().apply(true);
        if (mapFade > 0) {
            if (step == ALLEGIANCE) {
                allegiance.keepOut(keepOut);
            } else {
                era.keepOut(keepOut);
            }
            keepOut.addAll(0, stage.getHeight() - STRIP_HEIGHT, stage.getWidth(), stage.getHeight());
            labels.draw(map, stage, keepOut);
        }
        stage.act(delta);
        stage.draw();
    }

    @Override
    public void dispose() {
        disposed = true;
        map.dispose();
        labels.dispose();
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
            paint.rect(batch, SetupColors.BASE, 1 - MAP_LIGHT, 0, 0, width, height);
            paint.fade(batch, SetupColors.BASE, 0.94f, 0, height - TOP_FADE, width, TOP_FADE, false);
            paint.fade(batch, SetupColors.BASE, 0.96f, 0, 0, width, BOTTOM_FADE, true);
        }
    }
}
