package forge.ai.ability;

import java.util.ArrayList;
import java.util.List;

import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import forge.ai.AITest;
import forge.ai.SpellAbilityAi;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.GameEntity;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;

public class DamageDealAiTest extends AITest {
    @Test
    public void testChooseSingleEntityPrefersOpponentPlayer() {
        // Test for Comet, Stellar Pup fix: AI should target opponent player
        // instead of its own creatures when dealing damage
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);

        // Setup: AI has a creature, opponent has none
        Card aiCreature = addCard("Elvish Mystic", ai);

        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        // Create a mock SpellAbility for damage dealing
        Card dummySource = addCard("Mountain", ai);
        SpellAbility damageSa = new SpellAbility.EmptySa(ApiType.DealDamage, dummySource, ai);
        damageSa.putParam("NumDmg", "5");

        // Create options: opponent player + AI's creature
        List<GameEntity> options = new ArrayList<>();
        options.add(opponent);
        options.add(aiCreature);

        // Get the DamageDealAi and test chooseSingleEntity
        SpellAbilityAi damageAi = SpellApiToAi.Converter.get(ApiType.DealDamage);
        GameEntity chosen = damageAi.chooseSingleEntity(ai, damageSa, options, false, null, null);

        // AI should choose opponent player, not its own creature
        AssertJUnit.assertEquals("AI should target opponent player when dealing damage", opponent, chosen);
    }

    @Test
    public void testChooseSingleEntityPrefersKillableOpponentCreature() {
        // When opponent has creatures, AI should prefer killing the one it can kill
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);

        // Setup: Opponent has two creatures - one killable (2 toughness), one not (3 toughness)
        Card killableCreature = addCard("Grizzly Bears", opponent);  // 2/2
        Card toughCreature = addCard("Centaur Courser", opponent);   // 3/3

        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        // Create a mock SpellAbility for damage dealing (enough to kill the 2/2 but not the 3/3)
        Card dummySource = addCard("Mountain", ai);
        SpellAbility damageSa = new SpellAbility.EmptySa(ApiType.DealDamage, dummySource, ai);
        damageSa.putParam("NumDmg", "2");

        // Create options: both creatures (tough one first to ensure AI picks correctly)
        List<GameEntity> options = new ArrayList<>();
        options.add(toughCreature);
        options.add(killableCreature);

        // Get the DamageDealAi and test chooseSingleEntity
        SpellAbilityAi damageAi = SpellApiToAi.Converter.get(ApiType.DealDamage);
        GameEntity chosen = damageAi.chooseSingleEntity(ai, damageSa, options, false, null, null);

        // AI should choose the creature it can kill (Grizzly Bears)
        AssertJUnit.assertEquals("AI should target opponent creature it can kill", killableCreature, chosen);
    }

    @Test
    public void testChooseSingleEntityMandatoryTargetsOwnWorst() {
        // When mandatory and only own stuff available, target worst creature
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);

        // Setup: AI has two creatures of different value
        Card weakCreature = addCard("Elvish Mystic", ai);  // 1/1
        Card strongCreature = addCard("Serra Angel", ai);  // 4/4 flying vigilance

        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        // Create a mock SpellAbility for damage dealing
        Card dummySource = addCard("Mountain", ai);
        SpellAbility damageSa = new SpellAbility.EmptySa(ApiType.DealDamage, dummySource, ai);
        damageSa.putParam("NumDmg", "2");

        // Create options: only AI's creatures (mandatory, no opponents)
        List<GameEntity> options = new ArrayList<>();
        options.add(weakCreature);
        options.add(strongCreature);

        // Get the DamageDealAi and test chooseSingleEntity (not optional = mandatory)
        SpellAbilityAi damageAi = SpellApiToAi.Converter.get(ApiType.DealDamage);
        GameEntity chosen = damageAi.chooseSingleEntity(ai, damageSa, options, false, null, null);

        // AI should choose its worst creature (Elvish Mystic)
        AssertJUnit.assertEquals("AI should target its worst creature when mandatory", weakCreature, chosen);
    }

    @Test
    public void testChooseSingleEntityMandatoryPrefersTeammateOverOwn() {
        // When mandatory, AI should target teammate's creature before its own
        Game game = initAndCreateThreePlayerGame();
        Player ai = game.getPlayers().get(1);
        Player ally = game.getPlayers().get(2);
        Player opponent = game.getPlayers().get(0);

        // Set up teams: AI and ally on team 0, opponent on team 1
        ai.setTeam(0);
        ally.setTeam(0);
        opponent.setTeam(1);

        // Setup: AI and ally both have creatures
        Card aiCreature = addCard("Serra Angel", ai);      // 4/4 - stronger
        Card allyCreature = addCard("Elvish Mystic", ally); // 1/1 - weaker

        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        // Create a mock SpellAbility for damage dealing
        Card dummySource = addCard("Mountain", ai);
        SpellAbility damageSa = new SpellAbility.EmptySa(ApiType.DealDamage, dummySource, ai);
        damageSa.putParam("NumDmg", "2");

        // Create options: only AI's and ally's creatures (no opponent targets - mandatory scenario)
        List<GameEntity> options = new ArrayList<>();
        options.add(aiCreature);
        options.add(allyCreature);

        // Get the DamageDealAi and test chooseSingleEntity
        SpellAbilityAi damageAi = SpellApiToAi.Converter.get(ApiType.DealDamage);
        GameEntity chosen = damageAi.chooseSingleEntity(ai, damageSa, options, false, null, null);

        // AI should choose ally's worst creature before its own
        AssertJUnit.assertEquals("AI should target ally's creature before its own when mandatory", allyCreature, chosen);
    }
    // Comet-like damage effects choose an entity during resolution, not at cast time.
    private GameEntity chooseWithLethalOpponent(String protection, boolean noPrevention) {
        return chooseDamageEntity(protection, noPrevention, "Mountain", 3);
    }

    private GameEntity chooseDamageEntity(String protection, boolean noPrevention, String sourceName, int life) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        opponent.setLife(life, null);
        Card bear = addCard("Grizzly Bears", opponent);
        if (protection != null) {
            addCard(protection, opponent);
        }
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);

        Card source = addCard(sourceName, ai);
        SpellAbility damageSa = new SpellAbility.EmptySa(ApiType.DealDamage, source, ai);
        damageSa.putParam("NumDmg", "3");
        if (noPrevention) {
            damageSa.putParam("NoPrevention", "True");
        }
        List<GameEntity> options = new ArrayList<>();
        options.add(bear);
        options.add(opponent);
        return SpellApiToAi.Converter.get(ApiType.DealDamage)
                .chooseSingleEntity(ai, damageSa, options, false, null, null);
    }

    @Test
    public void testChooseSingleEntityPrefersLethalOpponentOverCreature() {
        AssertJUnit.assertTrue("Lethal damage to the only opponent should beat creature removal",
                chooseWithLethalOpponent(null, false) instanceof Player);
    }

    @Test
    public void testChooseSingleEntityRespectsCannotLose() {
        AssertJUnit.assertTrue("Platinum Angel prevents a life-total win",
                chooseWithLethalOpponent("Platinum Angel", false) instanceof Card);
    }

    @Test
    public void testChooseSingleEntityRespectsDamagePrevention() {
        AssertJUnit.assertTrue("Glacial Chasm prevents damage to the player",
                chooseWithLethalOpponent("Glacial Chasm", false) instanceof Card);
    }

    @Test
    public void testChooseSingleEntityUnpreventableLethal() {
        AssertJUnit.assertTrue("Unpreventable lethal damage should beat creature removal",
                chooseWithLethalOpponent("Glacial Chasm", true) instanceof Player);
    }
    @Test
    public void testChooseSingleEntityNonlethalDamagePrefersRemoval() {
        AssertJUnit.assertTrue("Three damage against four life is not lethal",
                chooseDamageEntity(null, false, "Mountain", 4) instanceof Card);
    }

    @Test
    public void testChooseSingleEntityInfectIsNotLifeLoss() {
        AssertJUnit.assertTrue("Infect damage does not reduce opponent life",
                chooseDamageEntity(null, false, "Ichorclaw Myr", 3) instanceof Card);
    }
    private boolean canChainDamage(String first, String second, int lands) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        opponent.setLife(4, null);
        addCards("Mountain", lands, ai);
        addCard("Grizzly Bears", opponent);
        SpellAbility sa = addCardToZone(first, ai, forge.game.zone.ZoneType.Hand).getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        if (second != null) {
            addCardToZone(second, ai, forge.game.zone.ZoneType.Hand);
        }
        game.getAction().checkStateEffects(true);
        // Chaining is randomized in the existing heuristic. Try a fixed seed set.
        for (int seed = 0; seed < 32; seed++) {
            forge.util.MyRandom.setRandom(new java.util.Random(seed));
            if (DamageDealAi.getDamagingSAToChain(ai, sa, sa.getParam("NumDmg")) != null) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void testChainTwoShocks() {
        AssertJUnit.assertTrue("Two affordable Shocks can be chained",
                canChainDamage("Shock", "Shock", 2));
    }

    @Test
    public void testChainRejectsCreatureOnlyDamageForAnyTarget() {
        AssertJUnit.assertFalse("Flame Slash cannot contribute to face damage from Shock",
                canChainDamage("Shock", "Flame Slash", 2));
    }

    @Test
    public void testChainRejectsUnaffordablePair() {
        AssertJUnit.assertFalse("One Mountain cannot pay for two Shocks",
                canChainDamage("Shock", "Shock", 1));
    }

    @Test
    public void testChainDoesNotCountSameCardTwice() {
        AssertJUnit.assertFalse("A single Shock cannot be cast twice",
                canChainDamage("Shock", null, 2));
    }
    @Test
    public void testLethalPairDoesNotDependOnRandomGate() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        opponent.setLife(6, null);
        addCards("Mountain", 2, ai);
        addCard("Grizzly Bears", opponent);
        SpellAbility first = addCardToZone("Lightning Bolt", ai, forge.game.zone.ZoneType.Hand).getFirstSpellAbility();
        first.setActivatingPlayer(ai);
        addCardToZone("Lightning Bolt", ai, forge.game.zone.ZoneType.Hand);
        game.getAction().checkStateEffects(true);
        for (int seed = 0; seed < 32; seed++) {
            forge.util.MyRandom.setRandom(new java.util.Random(seed));
            AssertJUnit.assertNotNull("Lethal pair must be considered for seed " + seed,
                    DamageDealAi.getDamagingSAToChain(ai, first, "3"));
        }
    }
    private void checkSimpleLethalPair(String protection, int lands, int life, boolean expected) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opponent = game.getPlayers().get(0);
        opponent.setLife(life, null);
        addCards("Mountain", lands, ai);
        addCard("Grizzly Bears", opponent);
        if (protection != null) {
            addCard(protection, opponent);
        }
        SpellAbility first = addCardToZone("Lightning Bolt", ai, forge.game.zone.ZoneType.Hand).getFirstSpellAbility();
        first.setActivatingPlayer(ai);
        addCardToZone("Lightning Bolt", ai, forge.game.zone.ZoneType.Hand);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertEquals(expected, DamageDealAi.findSimpleLethalPair(ai, first, "3") != null);
        if (expected) {
            forge.util.MyRandom.setRandom(new java.util.Random(1));
            AssertJUnit.assertTrue(new DamageDealAi().canPlay(ai, first).willingToPlay());
            AssertJUnit.assertTrue("First spell should target the opponent", first.getTargets().contains(opponent));
        }
    }

    @Test
    public void testLethalPairTargetsOpponent() {
        checkSimpleLethalPair(null, 2, 6, true);
    }

    @Test
    public void testLethalPairRejectsInsufficientMana() {
        checkSimpleLethalPair(null, 1, 6, false);
    }

    @Test
    public void testLethalPairRejectsInsufficientDamage() {
        checkSimpleLethalPair(null, 2, 7, false);
    }

    @Test
    public void testLethalPairRejectsPrevention() {
        checkSimpleLethalPair("Glacial Chasm", 2, 6, false);
    }

    @Test
    public void testLethalPairRejectsCannotLose() {
        checkSimpleLethalPair("Platinum Angel", 2, 6, false);
    }
}
