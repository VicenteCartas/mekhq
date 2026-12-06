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

import java.time.LocalDate;
import java.util.List;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import jakarta.annotation.Nullable;
import megamek.client.ui.design.DesignTokens.Presentation;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;
import megamek.common.Configuration;
import mekhq.campaign.setup.NewCampaignPlan;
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
    private static final float BOTTOM_FADE = 420;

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
    /** The map fades in once it has something to show. */
    private float mapFade;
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
            }

            @Override
            public void begin(int year) {
                start(year);
            }
        });
        stage.addActor(era);
        back = new SetupBack(ui, paint, this::back);
        stage.addActor(back);
        strip = new SetupStrip(ui, paint, step -> { });
        stage.addActor(strip);
        Gdx.input.setInputProcessor(new InputMultiplexer(stage, new InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                return key(keycode);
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
            era.failed(reason);
        }
    }

    /** The year the player has chosen so far. */
    int year() {
        return era.year();
    }

    /** Shows the era of year {@code year}, for the snapshots. */
    void showYear(int year) {
        era.year(year);
    }

    /** Whether the backdrop and the page's pictures are all shown. */
    boolean settled() {
        return images.idle() && mapFade >= 1 && map.shownDate() != null
              && map.shownDate().getYear() == era.year();
    }

    private boolean key(int keycode) {
        if (building) {
            return false;
        }
        switch (keycode) {
            case Input.Keys.ESCAPE -> back();
            case Input.Keys.LEFT -> era.hold(-1);
            case Input.Keys.RIGHT -> era.hold(1);
            case Input.Keys.UP -> era.step(-1);
            case Input.Keys.DOWN -> era.step(1);
            case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> start(era.year());
            default -> {
                return false;
            }
        }
        return true;
    }

    private void back() {
        if (!building) {
            flow.back();
        }
    }

    private void start(int year) {
        if (building) {
            return;
        }
        building = true;
        era.busy(true);
        flow.begin(NewCampaignPlan.startingOn(date(year)));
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
        era.layout(stageWidth, stageHeight);
        back.place(40, stageHeight - SetupStrip.DOT_Y);
        strip.show(0, List.of(), 40 + back.getWidth() + 24, stageHeight);
    }

    @Override
    public void render() {
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 0.1f);
        images.upload();
        if (map.loaded()) {
            map.look(MAP_X, MAP_Y, MAP_HEIGHT, 90, 0);
            map.render(mapFade, true);
            mapFade = map.shownDate() == null ? 0 : Math.min(1, mapFade + delta * 1.5f);
        } else {
            Gdx.gl.glClearColor(SetupColors.BASE.r, SetupColors.BASE.g, SetupColors.BASE.b, 1);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        }
        stage.getViewport().apply(true);
        if (mapFade > 0) {
            era.keepOut(keepOut);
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
