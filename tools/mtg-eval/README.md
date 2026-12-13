# MTG evaluation experiments

Baseline: forge-2.0.16 (583714b8). The existing CLI supports -s for RNG seed and -mc off/on/max for AI mode.
Use audit.py with two .dck files, explicit seeds, and fresh output directory. Raw logs and deck SHA256 hashes are retained. Repeated seeds are for reproducibility checks, not independent win-rate observations.
The signature checks winner, first-turn seat, turn and timeout, not identical play-by-play. Player seat and first-turn seat are separate fields. First-turn seat is parsed from the full turn log; Java stack traces cause the audit to fail. Timeouts are not legitimate game draws for strength evaluation. CLI tests currently use Constructed, not verified Standard legality.
Next: verify actual first player from Game.getStartingPlayer; add explicit play/draw and exact two-game match modes; add decision traces and scenario tests (lethal, mulligan, combat, sequencing). Keep original rules unless a rule bug is proven.

## Evaluation modes
The patched CLI adds -first 1|2 (initial game), -bo2 (exactly two games in one match), -independent (fresh match for each -n game, initial seat applied to each), and -sideboard (opt-in existing AI sideboarding). These options are limited to two-player Constructed. Ordinary second games use the previous loser's play/draw choice; the existing AI always chooses to play. With a genuine draw in BO2 the previous starter retains the choice (for ordinary two-player games with no special starting-player effects). Timeouts and exceptions invalidate the run instead of counting as draws.
The CLI also prints Starting Player even with -q. Standard legality, sideboard strategy, true-draw scenarios and full Maven build are not validated by the smoke check.
To test the patched classes against the matching 2.0.16 desktop release JAR, run build-overlay.sh /absolute/path/to/jar /absolute/path/to/output; place the output first on the Java classpath followed by the release JAR and use its manifest Main-Class. Run from the release asset directory. check_modes.py verifies two BO2 runs and a fixed-seat independent run from actual CLI logs.

## AI regression: resolution-time lethal damage
DamageDealAi.chooseSingleEntity used to prefer killing a creature even when damage to the opponent would win. The fix prioritizes predicted lethal life damage for one-on-one games, accounting for static damage replacement, prevention, infect and cannot-lose effects. Other heuristic decisions are unchanged.
Run bash tools/mtg-eval/test-damage-choice.sh RELEASE_DIR TESTNG_JAR [OVERLAY_DIR] to compare the release with the patched classes (TestNG 7.10.2 used for validation). This tests resolution-time entity selection, not all damage spells or complete matches.

## AI regression: damage chaining target compatibility
DamageDealAi.getDamagingSAToChain mistakenly read both target restrictions from the first spell. The corrected check compares the two spells and requires the second spell's declared target categories to cover those of the first. The regression uses real Shock and Flame Slash cards, two Mountains, and a fixed set of RNG seeds. Affordable pairs of Shocks still work; an incompatible creature-only spell, an unaffordable pair, and a single spell are rejected. This is a conservative script-predicate comparison, not a complete multi-action lethal search.

## AI regression: deterministic two-spell lethal candidates
Before the random chaining gate, search for an affordable pair of simple fixed-damage, single-target burn spells from hand during the AI's main phase with an empty stack. Both must legally target the opponent; the static damage prediction must equal the printed damage individually and in aggregate, and the opponent must be able to lose from life loss. Complex costs/effects remain on the existing path. The tests reproduce the missed pair of Lightning Bolts at seed 1, verify seeds 0 through 31, verify the first spell's actual target decision, and reject insufficient mana, insufficient damage, Glacial Chasm and Platinum Angel in the deterministic search. This is a two-spell candidate search under the current board state, not a guarantee of resolution or an exhaustive lethal search; the existing heuristic and approximate mana reservation are still used for execution.

## Native sequence-search experiment

Use -search 1, -search 2, -search both, or -search off (default) with the patched CLI to select Forge's existing full simulation AI by seat. This mode is mutually exclusive with -mc on/max and restricted to two-player Constructed. It uses the existing game copier, spell choice enumeration, depth-limited planning and combat evaluation, not a new rules engine. Opponent responses and hidden information are not exhaustively searched.

Run bash tools/mtg-eval/test-lethal-sequence.sh RELEASE_DIR TESTNG_JAR OVERLAY_DIR for the three-Bolt and Slickshot Show-Off + two Shock regression scenarios. These verify a winning search score/plan, not full execution of all actions in the original game. The smoke match with seed 42, first seat 1, ended in white victory in both modes: search seat 1 took 19460 ms, heuristic took 2686 ms. A single match is not a win-rate estimate.

## Paired AI-mode benchmark
Run python3 tools/mtg-eval/benchmark.py --decks smoke-red.dck smoke-white.dck --seeds 42 43 --output /vercel/mtg/results/benchmark-01/run with the patched runner. Each seed and starting seat has three independent fresh-process games: both heuristic, seat 1 search, seat 2 search. The manifest records deck hashes, full commands, outcomes, runtimes and failures. Run summarize_benchmark.py MANIFEST to compare each search mode with its matched heuristic control. Invalid games are counted separately, not interpreted as draws. Matching seeds does not guarantee identical draws after the policies diverge. This smoke benchmark does not represent current Standard or establish statistical superiority.
