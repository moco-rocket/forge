#!/usr/bin/env bash
set -euo pipefail
jar=$(realpath "${1:?release JAR}")
out=$(realpath -m "${2:?output directory}")
cd "$(dirname "$0")/../.."
mkdir -p "$out"
javac -cp "$jar" -d "$out" forge-game/src/main/java/forge/game/{GameRules,GameAction}.java forge-gui-desktop/src/main/java/forge/view/SimulateMatch.java forge-ai/src/main/java/forge/ai/ability/DamageDealAi.java forge-ai/src/main/java/forge/ai/{AIOption,AiController}.java forge-ai/src/main/java/forge/ai/simulation/SelectiveLethalSearch.java
