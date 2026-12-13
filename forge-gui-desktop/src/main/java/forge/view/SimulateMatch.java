package forge.view;

import java.io.File;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.commons.lang3.time.StopWatch;

import forge.LobbyPlayer;
import forge.ai.AiProfileUtil;
import forge.ai.AIOption;
import forge.gui.GuiBase;
import forge.ai.simulation.FlatMonteCarloStats;
import forge.deck.Deck;
import forge.deck.DeckGroup;
import forge.deck.io.DeckSerializer;
import forge.game.Game;
import forge.game.GameEndReason;
import forge.game.GameLogEntry;
import forge.game.GameLogEntryType;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.Match;
import forge.game.player.RegisteredPlayer;
import forge.gamemodes.tournament.system.AbstractTournament;
import forge.gamemodes.tournament.system.TournamentBracket;
import forge.gamemodes.tournament.system.TournamentPairing;
import forge.gamemodes.tournament.system.TournamentPlayer;
import forge.gamemodes.tournament.system.TournamentRoundRobin;
import forge.gamemodes.tournament.system.TournamentSwiss;
import forge.localinstance.properties.ForgeConstants;
import forge.model.FModel;
import forge.player.GamePlayerUtil;
import forge.util.Lang;
import forge.util.MyRandom;
import forge.util.TextUtil;
import forge.util.WordUtil;
import forge.util.storage.IStorage;

public class SimulateMatch {
    /** Set by -mc: null leaves the game default (off, as the GUI's preference is only applied by HostedMatch). */
    private static Boolean flatMonteCarlo = null;
    private static Boolean flatMonteCarloMax = null;

    public static void simulate(String[] args) {
        FModel.initialize(null, null);
        if (Arrays.asList(args).contains("-batch")) {
            simulateBatch(args);
        } else {
            simulateInitialized(args);
        }
    }

    // Each TSV row: seed, starting seat, deck1 filename, deck2 filename.
    // Reuse only model initialization. Each job creates fresh registrations,
    // resets the RNG and uses a fresh Match via the independent-game path.
    private static void simulateBatch(String[] args) {
        if (args.length != 5 || !"-D".equals(args[1]) || !"-batch".equals(args[3])) {
            throw new IllegalArgumentException("Use sim -D deckDirectory -batch jobs.tsv");
        }
        final List<String> rows;
        try {
            rows = java.nio.file.Files.readAllLines(java.nio.file.Path.of(args[4]));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        if (rows.isEmpty() || rows.size() > 100) {
            throw new IllegalArgumentException("Batch must contain 1-100 jobs");
        }
        final List<String[]> jobs = new ArrayList<>();
        for (String row : rows) {
            String[] cols = row.split("\t", -1);
            if (cols.length != 4 || !cols[0].matches("[0-9]+")
                    || !Set.of("1", "2").contains(cols[1])) {
                throw new IllegalArgumentException("Invalid batch row: " + row);
            }
            Long.parseLong(cols[0]);
            for (int i = 2; i < 4; i++) {
                if (!cols[i].endsWith(".dck") || cols[i].startsWith("-")
                        || !new File(cols[i]).getName().equals(cols[i])
                        || !new File(args[2], cols[i]).isFile()) {
                    throw new IllegalArgumentException("Invalid batch deck: " + cols[i]);
                }
            }
            jobs.add(cols);
        }
        for (int i = 0; i < jobs.size(); i++) {
            String[] j = jobs.get(i);
            System.out.println("Batch Begin: " + i + " " + j[0] + " " + j[1]);
            simulateInitialized(new String[]{"sim", "-D", args[2], "-d", j[2], j[3],
                    "-independent", "-n", "1", "-s", j[0], "-first", j[1],
                    "-search", "off", "-mc", "off", "-c", "45", "-q"});
            System.out.println("Batch End: " + i);
        }
    }

    private static void simulateInitialized(String[] args) {
        System.out.println("Simulation mode");
        if (args.length < 4) {
            argumentHelp();
            return;
        }

        final Map<String, List<String>> params = new HashMap<>();
        List<String> options = null;

        for (int i = 1; i < args.length; i++) {
            // "sim" is in the 0th slot
            final String a = args[i];

            if (a.charAt(0) == '-') {
                if (a.length() < 2) {
                    System.err.println("Error at argument " + a);
                    argumentHelp();
                    return;
                }

                options = new ArrayList<>();
                params.put(a.substring(1), options);
            } else if (options != null) {
                options.add(a);
            } else {
                System.err.println("Illegal parameter usage");
                return;
            }
        }

        String deckDir = null;
        if (params.containsKey("D")) {
            deckDir = params.get("D").get(0);
        }

        int nGames = 1;
        if (params.containsKey("n")) {
            // Number of games should only be a single string
            nGames = Integer.parseInt(params.get("n").get(0));
        }

        int matchSize = 0;
        if (params.containsKey("m")) {
            // Match size ("best of X games")
            matchSize = Integer.parseInt(params.get("m").get(0));
        }

        final boolean bo2 = params.containsKey("bo2");
        final boolean independent = params.containsKey("independent");
        final boolean aiSideboard = params.containsKey("sideboard");
        final int firstSeat = params.containsKey("first")
                ? Integer.parseInt(params.get("first").get(0)) : 0;
        if ((params.containsKey("first") && (firstSeat < 1 || firstSeat > 2))
                || (bo2 && (independent || params.containsKey("n") || matchSize != 0))
                || (independent && matchSize != 0)
                || ((bo2 || independent || firstSeat != 0 || aiSideboard) && params.containsKey("t"))
                || nGames < 1) {
            throw new IllegalArgumentException("Invalid evaluation options: -first 1|2, -bo2, -independent, -sideboard");
        }
        if (bo2) {
            nGames = 2;
        }

        boolean outputGamelog = !params.containsKey("q");

        // Flat Monte Carlo is a match preference that only the GUI applies (HostedMatch); without this switch a
        // simulation always runs the plain heuristic AI, whatever the preference says.
        flatMonteCarlo = null;
        flatMonteCarloMax = null;
        if (params.containsKey("mc")) {
            final List<String> mcValues = params.get("mc");
            final String mcValue = mcValues.isEmpty() ? "on" : mcValues.get(0);
            if ("on".equalsIgnoreCase(mcValue) || "true".equalsIgnoreCase(mcValue)) {
                flatMonteCarlo = Boolean.TRUE;
            } else if ("max".equalsIgnoreCase(mcValue)) {
                flatMonteCarlo = Boolean.TRUE;
                flatMonteCarloMax = Boolean.TRUE; // the strength a desktop match gets automatically
            } else if ("off".equalsIgnoreCase(mcValue) || "false".equalsIgnoreCase(mcValue)) {
                flatMonteCarlo = Boolean.FALSE;
            } else {
                System.out.println("Unknown value for -mc (use on, max or off): " + mcValue);
                return;
            }
        }
        // Opt-in native sequence-search AI, independently selectable by seat.
        final String search = params.containsKey("search")
                ? params.get("search").get(0) : "off";
        if (!Set.of("off", "1", "2", "both", "selective1", "selective2", "selectiveboth").contains(search)
                || (!search.equals("off") && (params.containsKey("t") || Boolean.TRUE.equals(flatMonteCarlo)))) {
            throw new IllegalArgumentException("-search off|1|2|both|selective1|selective2|selectiveboth requires a non-tournament run without -mc on/max");
        }
        FlatMonteCarloStats.reset();

        Long seed = null;
        if (params.containsKey("s")) {
            seed = Long.parseLong(params.get("s").get(0));
            MyRandom.setRandom(new Random(seed));
        }

        GameType type = GameType.Constructed;
        if (params.containsKey("f")) {
            type = GameType.valueOf(WordUtil.capitalize(params.get("f").get(0)));
        }

        GameRules rules = new GameRules(type);
        rules.setAppliedVariants(EnumSet.of(type));

        if (matchSize != 0) {
            rules.setGamesPerMatch(matchSize);
        }

        if (params.containsKey("t")) {
            simulateTournament(params, rules, outputGamelog);
            System.out.flush();
            return;
        }

        List<RegisteredPlayer> pp = new ArrayList<>();
        StringBuilder sb = new StringBuilder();

        int i = 1;

        // Optional AI profile per player, in the same order as the decks. Lets a run pit one set of
        // AI settings against another, which is the only way to tell from the results whether an AI
        // change actually helped.
        List<String> aiProfiles = params.get("a");
        if (aiProfiles != null) {
            for (String profile : aiProfiles) {
                if (!AiProfileUtil.getProfilesDisplayList().contains(profile)) {
                    System.out.println(TextUtil.concatNoSpace("Unknown AI profile - ", profile,
                            ". Available profiles: ", String.join(", ", AiProfileUtil.getProfilesDisplayList())));
                    return;
                }
            }
        }

        if (params.containsKey("d")) {
            for (String deck : params.get("d")) {
                Deck d = deckFromCommandLineParameter(deck, type, deckDir);
                if (d == null) {
                    System.out.println(TextUtil.concatNoSpace("Could not load deck - ", deck, ", match cannot start"));
                    return;
                }
                if (i > 1) {
                    sb.append(" vs ");
                }
                String profile = aiProfiles != null && aiProfiles.size() >= i ? aiProfiles.get(i - 1) : "";
                String name = TextUtil.concatNoSpace("Ai(", String.valueOf(i), ")-", d.getName());
                sb.append(name);
                if (!profile.isEmpty()) {
                    sb.append(" [").append(profile).append("]");
                }

                RegisteredPlayer rp;

                if (type.equals(GameType.Commander)) {
                    rp = RegisteredPlayer.forCommander(d);
                } else {
                    rp = new RegisteredPlayer(d);
                }
                final int sleeveCount = GuiBase.getInterface().getSleevesCount();
                final int sleeve = sleeveCount == 0 ? 0 : MyRandom.getRandom().nextInt(sleeveCount);
                final boolean fullSearch = search.equals("both") || search.equals(String.valueOf(i));
                final boolean selective = search.equals("selectiveboth") || search.equals("selective" + i);
                rp.setPlayer(GamePlayerUtil.createAiPlayer(name, i - 1, sleeve,
                        fullSearch ? EnumSet.of(AIOption.USE_FULL_SIMULATION)
                                : selective ? EnumSet.of(AIOption.USE_SELECTIVE_SIMULATION) : null, profile));
                System.out.println("AI Mode: " + name + " = " + (fullSearch ? "sequence-search"
                        : selective ? "selective-search" : "heuristic"));
                pp.add(rp);
                i++;
            }
        }

        if ((bo2 || independent || firstSeat != 0 || aiSideboard)
                && (type != GameType.Constructed || pp.size() != 2)) {
            throw new IllegalArgumentException("Evaluation options require two-player Constructed");
        }
        if (!search.equals("off") && (type != GameType.Constructed || pp.size() != 2)) {
            throw new IllegalArgumentException("-search requires two-player Constructed");
        }
        rules.setAISideboardingEnabled(aiSideboard);

        if (params.containsKey("c")) {
            rules.setSimTimeout(Integer.parseInt(params.get("c").get(0)));
        }

        sb.append(" - ").append(Lang.nounWithNumeral(nGames, "game")).append(" of ").append(type);
        if (seed != null) {
            sb.append(" seed ").append(seed);
        }
        if (bo2) {
            sb.append(" exact BO2");
        }
        if (independent) {
            sb.append(" independent");
        }
        if (firstSeat != 0) {
            sb.append(" initial seat ").append(firstSeat);
        }

        System.out.println(sb);

        Match mc = new Match(rules, pp, "Test");

        if (bo2) {
            rules.setSimulationStartingSeat(firstSeat);
            final Game firstGame = runSingleGame(mc, 0, outputGamelog);
            // AI always chooses itself to play. If game 1 is drawn, its chooser
            // retains the choice. Do not treat a timed-out/failed game as a real draw.
            int nextSeat = 0;
            if (firstGame.getOutcome().isDraw()) {
                if (firstGame.getStartingPlayer() == null) {
                    throw new IllegalStateException("Cannot determine chooser after drawn game");
                }
                nextSeat = pp.indexOf(firstGame.getStartingPlayer().getRegisteredPlayer()) + 1;
                if (nextSeat == 0) {
                    throw new IllegalStateException("Unknown starting player");
                }
            }
            rules.setSimulationStartingSeat(nextSeat);
            runSingleGame(mc, 1, outputGamelog);
        } else if (independent) {
            rules.setSimulationStartingSeat(firstSeat);
            for (int iGame = 0; iGame < nGames; iGame++) {
                for (RegisteredPlayer rp : pp) {
                    rp.restoreDeck();
                }
                runSingleGame(new Match(rules, pp, "Test"), iGame, outputGamelog);
            }
        } else if (matchSize != 0) {
            int iGame = 0;
            while (!mc.isMatchOver()) {
                // play games until the match ends
                rules.setSimulationStartingSeat(iGame == 0 ? firstSeat : 0);
                simulateSingleMatch(mc, iGame, outputGamelog);
                iGame++;
            }
        } else {
            for (int iGame = 0; iGame < nGames; iGame++) {
                rules.setSimulationStartingSeat(iGame == 0 ? firstSeat : 0);
                simulateSingleMatch(mc, iGame, outputGamelog);
            }
        }

        if (Boolean.TRUE.equals(flatMonteCarlo)) {
            System.out.println(FlatMonteCarloStats.summary());
        }
        System.out.flush();
    }

    private static void argumentHelp() {
        System.out.println("Syntax: forge.exe sim -d <deck1[.dck]> ... <deckX[.dck]> -D [D] -n [N] -m [M] -t [T] -p [P] -f [F] -s [S] -a [A] -mc [on|off] -q");
        System.out.println("\tsim - stands for simulation mode");
        System.out.println("\tdeck1 (or deck2,...,X) - constructed deck name or filename (has to be quoted when contains multiple words)");
        System.out.println("\tdeck is treated as file if it ends with a dot followed by three numbers or letters");
        System.out.println("\tD - absolute directory to load decks from");
        System.out.println("\tN - number of games, defaults to 1 (Ignores match setting)");
        System.out.println("\tM - Play full match of X games, typically 1,3,5 games. (Optional, overrides N)");
        System.out.println("\tT - Type of tournament to run with all provided decks (Bracket, RoundRobin, Swiss)");
        System.out.println("\tP - Amount of players per match (used only with Tournaments, defaults to 2)");
        System.out.println("\tF - format of games, defaults to constructed");
        System.out.println("\tS - RNG seed for simulation");
        System.out.println("\tA - AI profile per player, in the same order as the decks (e.g. -a Default Experimental)");
        System.out.println("\tc - Clock flag. Set the maximum time in seconds before calling the match a draw, defaults to 120.");
        System.out.println("\tmc - Flat Monte Carlo AI refinement for this run, on, max or off (default off in simulations; max = desktop strength). Prints timing statistics at the end when on.");
        System.out.println("\tsearch - Native sequence-search: 1, 2, both; selective: selective1, selective2, selectiveboth; off (default).");
        System.out.println("\tfirst - Starting seat (1 or 2) in game one; with -independent, every game.");
        System.out.println("\tbo2 - Exactly two games in one match; loser chooses next, previous chooser after draw.");
        System.out.println("\tindependent - New match for every -n game, without prior outcomes or sideboarding.");
        System.out.println("\tsideboard - Enable existing AI sideboarding between games (off by default).");
        System.out.println("\tq - Quiet flag. Output just the game result, not the entire game log.");
    }

    public static void simulateSingleMatch(final Match mc, int iGame, boolean outputGamelog) {
        runSingleGame(mc, iGame, outputGamelog);
    }

    private static Game runSingleGame(final Match mc, int iGame, boolean outputGamelog) {
        final StopWatch sw = new StopWatch();
        sw.start();

        final Game g1 = mc.createGame();
        g1.setNoGUIUser();
        if (flatMonteCarlo != null) {
            g1.AI_FLAT_MONTE_CARLO = flatMonteCarlo;
            g1.AI_FLAT_MONTE_CARLO_MAX = Boolean.TRUE.equals(flatMonteCarloMax);
        }
        // will run match in the same thread
        try {
            TimeLimitedCodeBlock.runWithTimeout(() -> {
                mc.startGame(g1);
                sw.stop();
            }, mc.getRules().getSimTimeout(), TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            System.out.println("Stopping slow match as draw");
            throw new IllegalStateException("Simulation timed out; result invalid", e);
        } catch (Exception | StackOverflowError e) {
            throw new IllegalStateException("Simulation failed; result invalid", e);
        } finally {
            if (sw.isStarted()) {
                sw.stop();
            }
            g1.setGameOver(GameEndReason.Draw);
        }

        List<GameLogEntry> log;
        if (outputGamelog) {
            log = g1.getGameLog().getLogEntries(null);
        } else {
            log = g1.getGameLog().getLogEntries(GameLogEntryType.MATCH_RESULTS);
        }
        Collections.reverse(log);
        for (GameLogEntry l : log) {
            System.out.println(l);
        }

        if (g1.getStartingPlayer() != null) {
            System.out.printf("Starting Player: %s%n", g1.getStartingPlayer().getName());
        }
        // If both players life totals to 0 in a single turn, the game should end in a draw
        if (g1.getOutcome().isDraw()) {
            System.out.printf("\nGame Result: Game %d ended in a Draw! Took %d ms.%n", 1 + iGame, sw.getTime());
        } else {
            System.out.printf("\nGame Result: Game %d ended in %d ms. %s has won!\n%n", 1 + iGame, sw.getTime(), g1.getOutcome().getWinningLobbyPlayer().getName());
        }
        return g1;
    }

    private static void simulateTournament(Map<String, List<String>> params, GameRules rules, boolean outputGamelog) {
        String tournament = params.get("t").get(0);
        AbstractTournament tourney = null;
        int matchPlayers = params.containsKey("p") ? Integer.parseInt(params.get("p").get(0)) : 2;

        DeckGroup deckGroup = new DeckGroup("SimulatedTournament");
        List<TournamentPlayer> players = new ArrayList<>();
        int numPlayers = 0;
        if (params.containsKey("d")) {
            for (String deck : params.get("d")) {
                Deck d = deckFromCommandLineParameter(deck, rules.getGameType(), null);
                if (d == null) {
                    System.out.println(TextUtil.concatNoSpace("Could not load deck - ", deck, ", match cannot start"));
                    return;
                }

                deckGroup.addAiDeck(d);
                players.add(new TournamentPlayer(GamePlayerUtil.createAiPlayer(d.getName(), 0), numPlayers));
                numPlayers++;
            }
        }

        if (params.containsKey("D")) {
            // Load decks from the specified directory
            String foldName = params.get("D").get(0);
            File folder = new File(foldName);
            if (!folder.isDirectory()) {
                System.out.println("Directory not found - " + foldName);
            } else {
                for (File deck : folder.listFiles((dir, name) -> name.endsWith(".dck"))) {
                    Deck d = DeckSerializer.fromFile(deck);
                    if (d == null) {
                        System.out.println(TextUtil.concatNoSpace("Could not load deck - ", deck.getName(), ", match cannot start"));
                        return;
                    }
                    deckGroup.addAiDeck(d);
                    players.add(new TournamentPlayer(GamePlayerUtil.createAiPlayer(d.getName(), 0), numPlayers));
                    numPlayers++;
                }
            }
        }

        if (numPlayers == 0) {
            System.out.println("No decks/Players found. Please try again.");
        }

        if ("bracket".equalsIgnoreCase(tournament)) {
            tourney = new TournamentBracket(players, matchPlayers);
        } else if ("roundrobin".equalsIgnoreCase(tournament)) {
            tourney = new TournamentRoundRobin(players, matchPlayers);
        } else if ("swiss".equalsIgnoreCase(tournament)) {
            tourney = new TournamentSwiss(players, matchPlayers);
        }
        if (tourney == null) {
            System.out.println("Failed to initialize tournament, bailing out");
            return;
        }

        tourney.initializeTournament();

        String lastWinner = "";
        int curRound = 0;
        System.out.println(TextUtil.concatNoSpace("Starting a ", tournament, " tournament with ",
                String.valueOf(numPlayers), " players over ",
                String.valueOf(tourney.getTotalRounds()), " rounds"));
        while (!tourney.isTournamentOver()) {
            if (tourney.getActiveRound() != curRound) {
                if (curRound != 0) {
                    System.out.println(TextUtil.concatNoSpace("End Round - ", String.valueOf(curRound)));
                }
                curRound = tourney.getActiveRound();
                System.out.println();
                System.out.println(TextUtil.concatNoSpace("Round ", String.valueOf(curRound), " Pairings:"));

                for (TournamentPairing pairing : tourney.getActivePairings()) {
                    System.out.println(pairing.outputHeader());
                }
                System.out.println();
            }

            TournamentPairing pairing = tourney.getNextPairing();
            List<RegisteredPlayer> regPlayers = AbstractTournament.registerTournamentPlayers(pairing, deckGroup);

            StringBuilder sb = new StringBuilder();
            sb.append("Round ").append(tourney.getActiveRound()).append(" - ");
            sb.append(pairing.outputHeader());
            System.out.println(sb.toString());

            if (!pairing.isBye()) {
                Match mc = new Match(rules, regPlayers, "TourneyMatch");

                int exceptions = 0;
                int iGame = 0;
                while (!mc.isMatchOver()) {
                    // play games until the match ends
                    try {
                        simulateSingleMatch(mc, iGame, outputGamelog);
                        iGame++;
                    } catch (Exception e) {
                        exceptions++;
                        System.out.println(e.toString());
                        if (exceptions > 5) {
                            System.out.println("Exceeded number of exceptions thrown. Abandoning match...");
                            break;
                        } else {
                            System.out.println("Game threw exception. Abandoning game and continuing...");
                        }
                    }

                }
                LobbyPlayer winner = mc.getWinner().getPlayer();
                for (TournamentPlayer tp : pairing.getPairedPlayers()) {
                    if (winner.equals(tp.getPlayer())) {
                        pairing.setWinner(tp);
                        lastWinner = winner.getName();
                        System.out.println(TextUtil.concatNoSpace("Match Winner - ", lastWinner, "!"));
                        System.out.println();
                        break;
                    }
                }
            }

            tourney.reportMatchCompletion(pairing);
        }
        tourney.outputTournamentResults();
    }

    public static Match simulateOffthreadGame(List<Deck> decks, GameType format, int games) {
        return null;
    }

    private static Deck deckFromCommandLineParameter(String deckname, GameType type, String deckDir) {
        int dotpos = deckname.lastIndexOf('.');
        if (dotpos > 0 && dotpos == deckname.length() - 4) {
            String baseDir = deckDir != null ? deckDir : (type.equals(GameType.Commander) ?
                    ForgeConstants.DECK_COMMANDER_DIR : ForgeConstants.DECK_CONSTRUCTED_DIR);

            if (!baseDir.endsWith(File.separator)) {
                baseDir += File.separator;
            }

            File f = new File(baseDir + deckname);
            if (!f.exists()) {
                System.out.println("No deck found in " + baseDir);
            }

            return DeckSerializer.fromFile(f);
        }

        IStorage<Deck> deckStore = null;

        // Add other game types here...
        if (type.equals(GameType.Commander)) {
            deckStore = FModel.getDecks().getCommander();
        } else {
            deckStore = FModel.getDecks().getConstructed();
        }

        return deckStore.get(deckname);
    }

}
