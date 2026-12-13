package forge.ai.simulation;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.player.Player;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

public class LethalSequenceTest extends SimulationTest {
    @Test
    public void testThreeBoltPlan() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        ai.setTeam(0);
        opponent.setTeam(1);
        opponent.setLife(9, null);
        addCards("Mountain", 3, ai);
        for (int i = 0; i < 3; i++) {
            addCardToZone("Lightning Bolt", ai, ZoneType.Hand);
        }
        addCard("Grizzly Bears", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        SpellAbilityPicker picker = new SpellAbilityPicker(ai);
        SpellAbility chosen = picker.chooseSpellAbilityToPlay(null);
        AssertJUnit.assertNotNull(chosen);
        AssertJUnit.assertEquals(opponent, chosen.getTargets().getFirstTargetedPlayer());
        AssertJUnit.assertTrue(GameStateEvaluator.isWinning(picker.getPlan().getFinalScore().value));
        AssertJUnit.assertEquals(3, picker.getPlan().getDecisions().size());
        AssertJUnit.assertEquals(9, opponent.getLife());
        AssertJUnit.assertEquals(3, ai.getCardsIn(ZoneType.Hand).size());
        System.out.println("Three-bolt winning plan; simulations=" + picker.getNumSimulations());
    }
    @Test
    public void testSlickshotCombatPlan() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        ai.setTeam(0);
        opponent.setTeam(1);
        opponent.setLife(9, null);
        addCards("Mountain", 2, ai);
        Card attacker = addCard("Slickshot Show-Off", ai);
        attacker.setSickness(false);
        addCardToZone("Shock", ai, ZoneType.Hand);
        addCardToZone("Shock", ai, ZoneType.Hand);
        addCard("Grizzly Bears", opponent);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        SpellAbilityPicker picker = new SpellAbilityPicker(ai);
        SpellAbility chosen = picker.chooseSpellAbilityToPlay(null);
        System.out.println("Slickshot chosen=" + chosen + "; plan=" + picker.getPlan() + "; simulations=" + picker.getNumSimulations());
        // Waiting until blocks is valid if the search then finds lethal.
        if (chosen == null) {
            game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_BLOCKERS,
                    () -> GameSimulator.resolveStack(game, opponent));
            chosen = picker.chooseSpellAbilityToPlay(null);
        }
        AssertJUnit.assertNotNull(chosen);
        AssertJUnit.assertTrue(GameStateEvaluator.isWinning(picker.getPlan().getFinalScore().value));
    }
    private void checkSelective(int life, int lands, boolean expected) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        ai.setTeam(0);
        opponent.setTeam(1);
        opponent.setLife(life, null);
        addCards("Mountain", lands, ai);
        for (int i = 0; i < 3; i++) {
            addCardToZone("Lightning Bolt", ai, ZoneType.Hand);
        }
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        java.util.Random rng = forge.util.MyRandom.getRandom();
        SpellAbility chosen = SelectiveLethalSearch.choose(ai);
        AssertJUnit.assertEquals(expected, chosen != null);
        AssertJUnit.assertSame(rng, forge.util.MyRandom.getRandom());
        AssertJUnit.assertEquals(life, opponent.getLife());
        AssertJUnit.assertEquals(3, ai.getCardsIn(ZoneType.Hand).size());
        if (chosen != null) {
            AssertJUnit.assertEquals(opponent, chosen.getTargets().getFirstTargetedPlayer());
        }
    }

    @Test
    public void testSelectiveFindsLethal() {
        checkSelective(9, 3, true);
    }

    @Test
    public void testSelectiveSkipsHighLife() {
        checkSelective(20, 3, false);
    }

    @Test
    public void testSelectiveDoesNotAdoptNonlethal() {
        checkSelective(10, 3, false);
    }
    @Test
    public void testDynamicGateRejectsManaShortage() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        ai.setTeam(0);
        opponent.setTeam(1);
        opponent.setLife(9, null);
        addCards("Mountain", 2, ai);
        for (int i = 0; i < 3; i++) addCardToZone("Lightning Bolt", ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertEquals(6, SelectiveLethalSearch.estimatedReach(ai, opponent, PhaseType.MAIN2));
        AssertJUnit.assertFalse(SelectiveLethalSearch.eligible(ai));
    }

    @Test
    public void testDynamicGateAllowsHighLifeWithEnoughBurn() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        ai.setTeam(0);
        opponent.setTeam(1);
        opponent.setLife(12, null);
        addCards("Mountain", 4, ai);
        for (int i = 0; i < 4; i++) addCardToZone("Lightning Bolt", ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertTrue(SelectiveLethalSearch.eligible(ai));
    }

    @Test
    public void testDynamicGateIncludesCombat() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        ai.setTeam(0);
        opponent.setTeam(1);
        opponent.setLife(11, null);
        addCards("Mountain", 2, ai);
        Card attacker = addCard("Slickshot Show-Off", ai);
        attacker.setSickness(false);
        addCardToZone("Lightning Bolt", ai, ZoneType.Hand);
        addCardToZone("Lightning Bolt", ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertTrue(SelectiveLethalSearch.eligible(ai));
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        AssertJUnit.assertFalse(SelectiveLethalSearch.eligible(ai));
    }
}
