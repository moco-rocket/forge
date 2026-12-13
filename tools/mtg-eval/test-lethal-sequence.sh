#!/usr/bin/env bash
# Run the Forge sequence-search regression tests against either the release or an overlay.
set -euo pipefail
release=$(realpath "${1:?release directory}")
testng=$(realpath "${2:?TestNG JAR}")
overlay=${3:-}
if [[ -n "$overlay" ]]; then overlay=$(realpath "$overlay"); fi
jar="$release/forge-gui-desktop-2.0.16-jar-with-dependencies.jar"
cp="$jar:$testng"
if [[ -n "$overlay" ]]; then cp="$overlay:$cp"; fi
cd "$(dirname "$0")/../.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cat > "$work/DamageChoiceRunner.java" <<'JAVA'
import forge.ai.simulation.LethalSequenceTest;
public class DamageChoiceRunner {
    public static void main(String[] args) throws Exception {
        LethalSequenceTest test = new LethalSequenceTest();
        test.initializeModel();
        int failures = 0;
        for (var method : LethalSequenceTest.class.getDeclaredMethods()) {
            if (!method.getName().startsWith("test")) continue;
            try {
                method.invoke(test);
                System.out.println("PASS " + method.getName());
            } catch (java.lang.reflect.InvocationTargetException e) {
                failures++;
                System.out.println("FAIL " + method.getName() + ": " + e.getCause());
                e.getCause().printStackTrace();
            }
        }
        System.out.println("Failures: " + failures);
        System.exit(failures == 0 ? 0 : 1);
    }
}
JAVA
javac -cp "$cp" -d "$work" forge-gui-desktop/src/test/java/forge/ai/AITest.java forge-gui-desktop/src/test/java/forge/ai/simulation/SimulationTest.java forge-gui-desktop/src/test/java/forge/ai/simulation/LethalSequenceTest.java "$work/DamageChoiceRunner.java"
cd "$release"
java -Xmx2500m -Djava.awt.headless=true -cp "$work:$cp" DamageChoiceRunner
