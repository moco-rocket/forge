# MTG evaluation experiments

Baseline: forge-2.0.16 (583714b8). The existing CLI supports -s for RNG seed and -mc off/on/max for AI mode.
Use audit.py with two .dck files, explicit seeds, and fresh output directory. Raw logs and deck SHA256 hashes are retained. Repeated seeds are for reproducibility checks, not independent win-rate observations.
The signature checks winner, turn and timeout, not identical play-by-play. Seat is NOT starting player. Timeouts are not legitimate game draws for strength evaluation. CLI tests currently use Constructed, not verified Standard legality.
Next: verify actual first player from Game.getStartingPlayer; add explicit play/draw and exact two-game match modes; add decision traces and scenario tests (lethal, mulligan, combat, sequencing). Keep original rules unless a rule bug is proven.
