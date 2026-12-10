package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Map;
import org.junit.jupiter.api.Test;

class BonusRulesTest {

    private final GameConfig config = GameConfig.loadDefault();
    private final Map<BuildingType, Integer> levels = Map.of(BuildingType.SAWMILL, 5, BuildingType.QUARRY, 5,
            BuildingType.MINE, 5, BuildingType.STOREHOUSE, 5, BuildingType.GRANARY, 5, BuildingType.BARRACKS, 1);

    @Test
    void bonusesRaiseTheirOwnValueOnly() {
        Resources base = config.productionPerHour(levels, 1);
        Resources wood = config.productionPerHour(levels, 1, config.npc().bonus("timber"));
        assertThat(wood.timber()).isCloseTo(base.timber() * 2, within(1e-9));
        assertThat(wood.stone()).isCloseTo(base.stone(), within(1e-9));

        Resources all = config.productionPerHour(levels, 1, config.npc().bonus("resources"));
        assertThat(all.ore()).isCloseTo(base.ore() * 1.3, within(1e-9));

        assertThat(config.storageCapacity(levels, config.npc().bonus("storage")))
                .isEqualTo(Math.floor(config.storageCapacity(levels) * 1.5), within(1.0));
        assertThat(config.populationCap(levels, config.npc().bonus("population")))
                .isGreaterThan(config.populationCap(levels));
        assertThat(config.recruitMillisPerUnit(UnitType.PIKEMAN, 1, 1, config.npc().bonus("recruit")))
                .isLessThan(config.recruitMillisPerUnit(UnitType.PIKEMAN, 1, 1));
    }

    @Test
    void unknownOrMissingBonusChangesNothing() {
        assertThat(config.npc().bonus(null)).isEqualTo(BonusDef.NONE);
        assertThat(config.npc().bonus("nope")).isEqualTo(BonusDef.NONE);
        assertThat(config.productionPerHour(levels, 1, BonusDef.NONE)).isEqualTo(config.productionPerHour(levels, 1));
    }
}
