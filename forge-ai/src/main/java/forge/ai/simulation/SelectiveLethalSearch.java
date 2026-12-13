package forge.ai.simulation;

import forge.ai.AIOption;
import forge.ai.PlayerControllerAi;
import forge.ai.ComputerUtilMana;
import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.cost.CostPartMana;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.AITimeoutTracker;
import forge.util.MyRandom;
import java.util.Random;

/** Opt-in, bounded search on a copy; only adopt a simple face-damage action from a winning plan. */
public final class SelectiveLethalSearch {
    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> false);
    private SelectiveLethalSearch() {}

    private static boolean simpleBurn(SpellAbility sa) {
        return sa.isSpell() && sa.getApi() == ApiType.DealDamage
                && sa.getSubAbility() == null && sa.getParent() == null
                && sa.usesTargeting() && !sa.isDividedAsYouChoose()
                && sa.getTargetRestrictions().canTgtPlayer()
                && !sa.getTargetRestrictions().isRandomTarget()
                && sa.getMinTargets() == 1 && sa.getMaxTargets() == 1
                && sa.getPayCosts().hasOnlySpecificCostType(CostPartMana.class)
                && sa.getParamOrDefault("NumDmg", "").matches("[1-9][0-9]*")
                && sa.getParamOrDefault("AILogic", "").isEmpty()
                && !sa.hasParam("TargetingPlayer") && !sa.hasParam("DamageSource");
    }

    public static boolean eligible(Player ai) {
        Game game = ai.getGame();
        if (ACTIVE.get() || game.isGameOver() || game.getPlayers().size() != 2
                || !game.getStack().isEmpty() || !game.getPhaseHandler().isPlayerTurn(ai)) {
            return false;
        }
        PhaseType phase = game.getPhaseHandler().getPhase();
        Player opponent = ai.getWeakestOpponent();
        if (opponent == null || opponent.getLife() <= 0
                || opponent.cantLoseForZeroOrLessLife() || !opponent.canLoseLife()
                || !(phase == PhaseType.MAIN1 || phase == PhaseType.MAIN2
                     || phase == PhaseType.COMBAT_DECLARE_BLOCKERS)
                || ai.getCardsIn(ZoneType.Hand).size() > 5) {
            return false;
        }
        return estimatedReach(ai, opponent, phase) >= opponent.getLife();
    }

    // Cheap optimistic ranking of simple burn plus combat; not a proof or an
    // upper bound for arbitrary Magic effects. Color requirements, blocks and
    // trigger interactions are checked later by the actual search.
    static int estimatedReach(Player ai, Player opponent, PhaseType phase) {
        int combatPower = 0;
        if (phase == PhaseType.MAIN1) {
            for (Card creature : ai.getCreaturesInPlay()) {
                if (CombatUtil.canAttack(creature, opponent)) {
                    combatPower += Math.max(0, creature.getNetPower())
                            * (creature.hasKeyword(Keyword.DOUBLE_STRIKE) ? 2 : 1);
                }
            }
        } else if (phase == PhaseType.COMBAT_DECLARE_BLOCKERS) {
            Combat combat = ai.getGame().getCombat();
            if (combat != null) {
                for (Card creature : combat.getAttackersOf(opponent)) {
                    if (!combat.isBlocked(creature) || creature.hasKeyword(Keyword.TRAMPLE)) {
                        combatPower += Math.max(0, creature.getNetPower())
                                * (creature.hasKeyword(Keyword.DOUBLE_STRIKE) ? 2 : 1);
                    }
                }
            }
        }

        int mana = Math.max(0, Math.min(40, ComputerUtilMana.getAvailableManaEstimate(ai)));
        int[] best = new int[mana + 1];
        boolean hasBurn = false;
        for (Card card : ai.getCardsIn(ZoneType.Hand)) {
            int[] next = best.clone();
            for (SpellAbility sa : card.getSpellAbilities()) {
                if (!simpleBurn(sa) || card.hasKeyword(Keyword.INFECT)) continue;
                int cost = sa.getPayCosts().getTotalMana().getCMC();
                if (cost > mana) continue;
                hasBurn = true;
                int damage = Integer.parseInt(sa.getParam("NumDmg"));
                // Small allowance for potential spell-triggered combat buffs.
                // Intentionally only a heuristic, not a guaranteed damage total.
                if (combatPower > 0) damage += 2;
                for (int m = cost; m <= mana; m++) {
                    next[m] = Math.max(next[m], best[m - cost] + damage);
                }
            }
            best = next; // One casting mode per physical card.
        }
        return hasBurn ? combatPower + best[mana] : 0;
    }

    public static SpellAbility choose(Player ai) {
        if (!eligible(ai)) return null;
        long start = System.nanoTime();
        Object limit = AITimeoutTracker.arm(start + 500_000_000L, false);
        Random originalRandom = MyRandom.getRandom();
        ACTIVE.set(true);
        String outcome = "no-winning-action";
        try {
            MyRandom.setRandom(new Random(0));
            GameSimulator copy = new GameSimulator(ai.getGame(), ai);
            GameSimulator.playByHeuristics(copy.getSimulatedGameState());
            Player copied = copy.getSimulatedAiPlayer();
            ((PlayerControllerAi) copied.getController()).getAi().setUseSimulation(AIOption.USE_FULL_SIMULATION);
            SpellAbilityPicker picker = new SpellAbilityPicker(copied);
            if (picker.getCandidateSpellsAndAbilities().size() > 5) {
                outcome = "candidate-limit";
                return null;
            }
            SpellAbility chosen = picker.chooseSpellAbilityToPlay(null);
            AITimeoutTracker.check();
            if (chosen == null || picker.getPlan() == null
                    || !GameStateEvaluator.isWinning(picker.getPlan().getFinalScore().value)
                    || !simpleBurn(chosen)
                    || !copied.getWeakestOpponent().equals(chosen.getTargets().getFirstTargetedPlayer())) {
                return null;
            }
            Player opponent = ai.getWeakestOpponent();
            for (Card card : ai.getCardsIn(ZoneType.Hand)) {
                if (card.getId() != chosen.getHostCard().getId()) continue;
                for (SpellAbility sa : card.getSpellAbilities()) {
                    if (!simpleBurn(sa) || !sa.toString().equals(chosen.toString())
                            || !sa.getPayCosts().toString().equals(chosen.getPayCosts().toString())) continue;
                    sa.setActivatingPlayer(ai);
                    if (!sa.canPlay() || !sa.canTarget(opponent)
                            || !ComputerUtilMana.canPayManaCost(sa, ai, 0, false)) continue;
                    sa.resetTargets();
                    sa.getTargets().add(opponent);
                    outcome = "adopted";
                    return sa;
                }
            }
            return null;
        } catch (AITimeoutTracker.Expired e) {
            outcome = "timeout";
            return null;
        } finally {
            MyRandom.setRandom(originalRandom);
            ACTIVE.remove();
            AITimeoutTracker.disarm(limit);
            System.out.printf("Selective Search: %s %s %d ms%n", ai.getName(), outcome,
                    (System.nanoTime() - start) / 1_000_000L);
        }
    }
}
