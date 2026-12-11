package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class BattleRulesTest {

    private final GameConfig config = GameConfig.loadDefault();

    @Test
    void strongerAttackerWinsAndLosesLess() {
        // 100 marauders attack 4000 vs 20 shieldbearers defending 1000 (no rampart).
        var result = BattleRules.fight(config, Map.of(UnitType.MARAUDER, 100L), Map.of(UnitType.SHIELDBEARER, 20L), 0);
        assertThat(result.attackerWon()).isTrue();
        assertThat(result.attack()).isEqualTo(4000);
        assertThat(result.defense()).isEqualTo(1000);
        // (1000 / 4000) ^ 1.5 = 12.5% of 100, rounded
        assertThat(result.attackerLosses()).containsEntry(UnitType.MARAUDER, 13L);
        assertThat(result.defenderLosses()).containsEntry(UnitType.SHIELDBEARER, 20L);
    }

    @Test
    void pikemenAreStrongAgainstCavalry() {
        var vsCavalry = BattleRules.fight(config, Map.of(UnitType.OUTRIDER, 10L), Map.of(UnitType.PIKEMAN, 30L), 0);
        var vsInfantry = BattleRules.fight(config, Map.of(UnitType.MARAUDER, 12L), Map.of(UnitType.PIKEMAN, 30L), 0);
        assertThat(vsCavalry.defense()).isEqualTo(30 * 45);
        assertThat(vsInfantry.defense()).isEqualTo(30 * 15);
        assertThat(vsCavalry.attackerWon()).isFalse();
        assertThat(vsInfantry.attackerWon()).isTrue();
    }

    @Test
    void rampartStrengthensDefense() {
        var result = BattleRules.fight(config, Map.of(UnitType.MARAUDER, 10L), Map.of(UnitType.SHIELDBEARER, 10L), 10);
        // (10 * 50 + 20 * 10) * (1 + 0.05 * 10) = 1050
        assertThat(result.defense()).isEqualTo(1050);
        assertThat(result.attackerWon()).isFalse();
        assertThat(result.attackerLosses()).containsEntry(UnitType.MARAUDER, 10L);
        // (400 / 1050) ^ 1.5 = 23.5% of 10
        assertThat(result.defenderLosses()).containsEntry(UnitType.SHIELDBEARER, 2L);
    }

    @Test
    void emptyVillageFallsToAnyAttack() {
        var result = BattleRules.fight(config, Map.of(UnitType.SHIELDBEARER, 1L), Map.of(), 0);
        assertThat(result.attackerWon()).isTrue();
        assertThat(result.attackerLosses()).containsEntry(UnitType.SHIELDBEARER, 0L);
    }

    @Test
    void lootIsSharedEvenlyAndLimitedByWhatIsThere() {
        assertThat(LootRules.take(Resources.of(1000, 1000, 1000), 300)).isEqualTo(Resources.of(100, 100, 100));
        assertThat(LootRules.take(Resources.of(1000, 20, 0), 300)).isEqualTo(Resources.of(280, 20, 0));
        assertThat(LootRules.take(Resources.of(10, 10, 10.7), 300)).isEqualTo(Resources.of(10, 10, 10));
        assertThat(LootRules.take(Resources.of(500, 500, 500), 0)).isEqualTo(Resources.ZERO);
    }

    @Test
    void slowestUnitSetsTravelTime() {
        // 18 min per tile * 5 tiles = 90 min
        assertThat(config.travelSeconds(java.util.List.of(UnitType.OUTRIDER, UnitType.MARAUDER), 5, 1)).isEqualTo(5400);
        assertThat(config.travelSeconds(java.util.List.of(UnitType.SCOUT), 2, 2)).isEqualTo(540);
    }

    @Test
    void villagePointsAddUpEveryBuildingLevel() {
        // Level 1 = 10, level 2 = 12, level 3 = 14.4 -> 14
        assertThat(config.villagePoints(Map.of(BuildingType.KEEP, 3))).isEqualTo(36);
        assertThat(config.villagePoints(Map.of(BuildingType.KEEP, 1, BuildingType.SAWMILL, 1))).isEqualTo(20);
        assertThat(config.villagePoints(Map.of())).isZero();
    }
}
