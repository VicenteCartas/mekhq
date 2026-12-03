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
package mekhq;

import static megamek.MMConstants.LOCALHOST_IP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static testUtilities.MHQTestUtilities.getEntityForUnitTesting;
import static testUtilities.MHQTestUtilities.mockCampaign;

import java.io.ObjectInputFilter;
import java.net.ServerSocket;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Vector;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import megamek.client.AbstractClient;
import megamek.client.Client;
import megamek.client.IClient;
import megamek.client.bot.princess.Princess;
import megamek.client.ui.clientGUI.IClientGUI;
import megamek.client.ui.clientGUI.ILocalBots;
import megamek.client.ui.util.MegaMekController;
import megamek.common.board.Board;
import megamek.common.enums.GamePhase;
import megamek.common.equipment.EquipmentType;
import megamek.common.event.GameListenerAdapter;
import megamek.common.event.GamePhaseChangeEvent;
import megamek.common.event.GameVictoryEvent;
import megamek.common.event.PostGameResolution;
import megamek.common.icons.Camouflage;
import megamek.common.net.marshalling.SanityInputFilter;
import megamek.common.options.GameOptions;
import megamek.common.planetaryConditions.PlanetaryConditions;
import megamek.common.units.Entity;
import megamek.logging.MMLogger;
import megamek.server.Server;
import megamek.server.totalWarfare.TWGameManager;
import mekhq.campaign.Campaign;
import mekhq.campaign.ResolveScenarioTracker;
import mekhq.campaign.ResolveScenarioTracker.UnitStatus;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.force.Formation;
import mekhq.campaign.mission.scenarios.BotForce;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Plays a MekHQ scenario in MegaMek from start to finish, with bots on both sides: MekHQ's {@link GameThread} sets the
 * game up on a real server as it does for the player, the player's side asks for victory, and the finished game goes
 * through the {@link ResolveScenarioTracker} that feeds MekHQ's resolve wizard. The player's units are played by
 * Princess in place of the player, and MegaMek's game window is replaced by one that records whether MekHQ closed it.
 */
class MegaMekGameEndToEndTest {

    private static final long WAIT_SECONDS = 180;

    private final List<String> phases = new CopyOnWriteArrayList<>();
    private Server server;
    private PlayerBot player;
    private TestGameThread gameThread;

    @BeforeAll
    static void beforeAll() {
        EquipmentType.initializeTypes();
        if (ObjectInputFilter.Config.getSerialFilter() == null) {
            ObjectInputFilter.Config.setSerialFilter(new SanityInputFilter());
        }
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        if (gameThread != null) {
            gameThread.requestStop();
            gameThread.join(TimeUnit.SECONDS.toMillis(10));
        }
        if (player != null) {
            player.release();
            player.die();
        }
        if (server != null) {
            server.die();
        }
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.MINUTES)
    void aScenarioPlayedInMegaMekResolvesInMekHQ() throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        server = new Server("", port, new TWGameManager(), false, "");

        // The player's lance, as MekHQ units
        Campaign campaign = mockCampaign();
        when(campaign.getLocalDate()).thenReturn(LocalDate.of(3067, 1, 1));
        when(campaign.getCampaignOptions()).thenReturn(new CampaignOptions());
        when(campaign.getGameOptions()).thenReturn(new GameOptions());
        when(campaign.getGameOptionsVector()).thenReturn(new Vector<>());
        when(campaign.getCurrentPlanetaryConditions(any())).thenReturn(new PlanetaryConditions());
        when(campaign.getPlayerForce().getCamouflage()).thenReturn(new Camouflage());
        when(campaign.getPlayerForce().getFaction()).thenReturn(null);
        when(campaign.getPlayerForce().getInitiativeBonus()).thenReturn(0);
        Formation lance = mock(Formation.class);
        when(lance.getFullMMName()).thenReturn("Test Lance|1");
        when(campaign.getPlayerForce().getFormationFor(any(Unit.class))).thenReturn(lance);

        List<Unit> units = new ArrayList<>();
        Map<UUID, Entity> originalEntities = new HashMap<>();
        for (String name : List.of("Wolverine WVR-6R", "Griffin GRF-1N")) {
            Unit unit = playerUnit(name, campaign);
            units.add(unit);
            originalEntities.put(unit.getId(), unit.getEntity());
        }
        Vector<UUID> unitIds = new Vector<>(originalEntities.keySet());
        Formation deployed = mock(Formation.class);
        when(deployed.getAllUnits(anyBoolean())).thenReturn(unitIds);

        // The enemy, as a MekHQ bot force
        List<Entity> enemies = new ArrayList<>();
        for (String name : List.of("Locust LCT-1V", "Locust LCT-1E")) {
            Entity enemy = getEntityForUnitTesting(name, false);
            assertNotNull(enemy, name);
            enemy.setExternalIdAsString(UUID.randomUUID().toString());
            enemies.add(enemy);
        }
        BotForce enemyForce = new BotForce("Enemy Lance", 2, Board.START_N, enemies);

        Scenario scenario = mock(Scenario.class);
        when(scenario.getMapSizeX()).thenReturn(16);
        when(scenario.getMapSizeY()).thenReturn(17);
        when(scenario.getMap()).thenReturn("Map Set 2/16x17 BattleTech");
        when(scenario.isUsingFixedMap()).thenReturn(true);
        when(scenario.getBoardType()).thenReturn(Scenario.T_GROUND);
        when(scenario.getStartingPos()).thenReturn(Board.START_S);
        when(scenario.getNumBots()).thenReturn(1);
        when(scenario.getBotForce(0)).thenReturn(enemyForce);
        when(scenario.getForces(any())).thenReturn(deployed);
        when(scenario.getTraitorUnits(any())).thenReturn(Collections.emptyList());
        when(scenario.getLoot()).thenReturn(List.of());

        MekHQ app = mock(MekHQ.class);
        when(app.getCampaign()).thenReturn(campaign);

        player = new PlayerBot("Player", port);
        player.startPrecognition();
        AtomicReference<GameVictoryEvent> victory = new AtomicReference<>();
        player.getGame().addGameListener(new GameListenerAdapter() {
            @Override
            public void gamePhaseChange(GamePhaseChangeEvent event) {
                phases.add(player.getGame().getCurrentRound() + ":" + event.getNewPhase());
            }

            @Override
            public void gameVictory(PostGameResolution event) {
                victory.compareAndSet(null, (GameVictoryEvent) event);
            }
        });

        gameThread = new TestGameThread(player, app, units, scenario);
        gameThread.start();

        // MekHQ puts its units and its bots in the lobby; the player starts the game
        awaitThat("the units in the lobby", () -> player.getGame().getEntitiesVector().size() == 4);
        assertEquals(1, gameThread.window.initialized.get(), "MekHQ opens the game's window");
        assertEquals(1, gameThread.window.bots.size(), "MekHQ hands its bot to the game's window");
        for (AbstractClient bot : gameThread.window.bots.values()) {
            ((Client) bot).sendDone(true);
        }
        player.sendDone(true);

        // Once the units are on the board, the player asks for victory and the game ends with that round
        awaitThat("the first movement", () -> player.getGame().getPhase().isMovement());
        player.sendChat("/victory");
        awaitThat("the victory", () -> victory.get() != null);
        assertEquals(0, gameThread.window.closed.get(), "the window stays open while the game plays");

        // What MekHQ does on victory: close the game's window, then end the game
        player.release();
        gameThread.closeGameWindow();
        gameThread.requestStop();
        gameThread.join(TimeUnit.SECONDS.toMillis(30));
        assertFalse(gameThread.isAlive(), "the game thread ends");
        // The window closes on the event dispatch thread
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals(1, gameThread.window.closed.get(), "MekHQ closes the game's window once");
        verify(app).stopHost();

        // The resolve wizard's tracker finds MekHQ's units in the finished game
        ResolveScenarioTracker tracker = new ResolveScenarioTracker(scenario, campaign, true);
        tracker.setClient(player);
        tracker.setEvent(victory.get());
        tracker.processGame();

        assertEquals(units.size(), tracker.getUnitsStatus().size());
        for (Map.Entry<UUID, Entity> original : originalEntities.entrySet()) {
            UnitStatus status = tracker.getUnitsStatus().get(original.getKey());
            assertNotNull(status, "a status for " + original.getValue().getShortName());
            assertNotSame(original.getValue(), status.getEntity(),
                  original.getValue().getShortName() + " comes back from the game");
            assertEquals(original.getKey().toString(), status.getEntity().getExternalIdAsString());
        }
        assertTrue(phases.stream().anyMatch(phase -> phase.endsWith(GamePhase.VICTORY.name())),
              "the game reached its victory; the player saw " + phases);
    }

    @Test
    @Timeout(value = 1, unit = TimeUnit.MINUTES)
    void aGameThatCannotReachItsServerEndsAndSaysSo() throws Exception {
        int port = freePort();
        Campaign campaign = mockCampaign();
        MekHQ app = mock(MekHQ.class);
        when(app.getCampaign()).thenReturn(campaign);
        List<String> errors = new CopyOnWriteArrayList<>();
        MMLogger.setErrorPresenter((title, message, report) -> errors.add(title + ": " + message));
        try {
            gameThread = new TestGameThread(new Client("Player", LOCALHOST_IP, port), app, List.of(),
                  mock(Scenario.class));
            gameThread.start();
            gameThread.join(TimeUnit.SECONDS.toMillis(30));
            assertFalse(gameThread.isAlive(), "the game thread gives up");
            // The window closes, and MekHQ hears of it, on the event dispatch thread
            SwingUtilities.invokeAndWait(() -> { });
        } finally {
            MMLogger.setErrorPresenter(null);
        }
        assertEquals(1, gameThread.window.closed.get(), "MekHQ closes the game's window");
        verify(app).stopHost();
        assertEquals(1, errors.size(), "the player hears why: " + errors);
        assertTrue(errors.get(0).contains(LOCALHOST_IP + ":" + port), errors.get(0));
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void aSavedGamesBotsRejoinIt() throws Exception {
        int port = freePort();
        server = new Server("", port, new TWGameManager(), false, "");
        Campaign campaign = mockCampaign();
        MekHQ app = mock(MekHQ.class);
        when(app.getCampaign()).thenReturn(campaign);
        player = new PlayerBot("Player", port);
        gameThread = new TestGameThread(player, app, List.of(), mock(Scenario.class));
        gameThread.localBots = gameThread.window;
        gameThread.setSavedBots(List.of("Returning Bot"));

        gameThread.rejoinSavedBots();

        assertEquals(Set.of("Returning Bot"), gameThread.window.bots.keySet(), "the host's client owns the bot");
        awaitThat("the bot in the game", () -> server.getGame().getPlayersList().stream()
              .anyMatch(gamePlayer -> gamePlayer.getName().equals("Returning Bot")));
        gameThread.window.die();
    }

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static Unit playerUnit(String name, Campaign campaign) {
        Entity entity = getEntityForUnitTesting(name, false);
        assertNotNull(entity, name);
        UUID id = UUID.randomUUID();
        Unit unit = mock(Unit.class);
        when(unit.getId()).thenReturn(id);
        when(unit.getEntity()).thenReturn(entity);
        when(unit.getName()).thenReturn(entity.getShortName());
        when(unit.getActiveCrew()).thenReturn(new ArrayList<>());
        when(campaign.getUnit(id)).thenReturn(unit);
        return unit;
    }

    private void awaitThat(String what, BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Timed out waiting for " + what + "; the player saw " + phases);
            }
            Thread.sleep(50);
        }
    }

    /**
     * Princess, playing the player's units. A bot leaves the game as it ends; the player stays to hear the result, as
     * MekHQ's client does, until MekHQ is done with the game.
     */
    private static final class PlayerBot extends Princess {
        private volatile boolean released;

        PlayerBot(String name, int port) {
            super(name, LOCALHOST_IP, port);
        }

        void release() {
            released = true;
        }

        @Override
        public synchronized void die() {
            if (released) {
                super.die();
            }
        }
    }

    /** MekHQ's game thread, with a game window that only counts how MekHQ uses it. */
    private static final class TestGameThread extends GameThread {
        private final RecordingWindow window = new RecordingWindow();

        TestGameThread(Client player, MekHQ app, List<Unit> units, Scenario scenario) {
            super("Player", "", player, app, units, scenario, true);
        }

        @Override
        public void createController() {
            controller = mock(MegaMekController.class);
        }

        @Override
        protected IClientGUI createGui() {
            window.client = client;
            return window;
        }

        @Override
        public void requestStop() {
            // The real one saves the player's preferences and weapon orders
            stop = true;
        }
    }

    private static final class RecordingWindow implements IClientGUI, ILocalBots {
        private final AtomicInteger initialized = new AtomicInteger();
        private final AtomicInteger closed = new AtomicInteger();
        private final Map<String, AbstractClient> bots = new HashMap<>();
        private IClient client;

        @Override
        public Map<String, AbstractClient> getLocalBots() {
            return bots;
        }

        @Override
        public JFrame getFrame() {
            return null;
        }

        @Override
        public boolean shouldIgnoreHotKeys() {
            return true;
        }

        @Override
        public void initialize() {
            initialized.incrementAndGet();
        }

        @Override
        public void die() {
            closed.incrementAndGet();
            bots.values().forEach(AbstractClient::die);
        }

        @Override
        public IClient getClient() {
            return client;
        }

        @Override
        public JComponent turnTimerComponent() {
            return null;
        }

        @Override
        public void setChatBoxActive(boolean active) {
        }

        @Override
        public void clearChatBox() {
        }
    }
}
