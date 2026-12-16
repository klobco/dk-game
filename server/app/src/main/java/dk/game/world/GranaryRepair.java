package dk.game.world;

import dk.game.config.BalanceConfigs;
import dk.game.rules.BuildingType;
import dk.game.rules.GameConfig;
import dk.game.rules.NpcRules;
import dk.game.village.Village;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs once: barbarian villages used to grow buildings beyond what their Granary feeds, and players who took
 * one found it over the population cap. Raises the Granary of every village whose buildings and home units
 * don't fit. Barbarian growth and conquest keep it from happening again.
 */
@Component
public class GranaryRepair implements ApplicationRunner {

    static final String KEY = "granary_fits_population";

    private final EntityManager em;
    private final WorldRepository worlds;
    private final BalanceConfigs balance;
    private final TransactionTemplate tx;

    public GranaryRepair(EntityManager em, WorldRepository worlds, BalanceConfigs balance, TransactionTemplate tx) {
        this.em = em;
        this.worlds = worlds;
        this.balance = balance;
        this.tx = tx;
    }

    @Override
    public void run(ApplicationArguments args) {
        tx.executeWithoutResult(status -> {
            boolean done = !em.createNativeQuery("select 1 from maintenance_runs where key = ?1")
                    .setParameter(1, KEY).getResultList().isEmpty();
            if (done) {
                return;
            }
            List<Village> all = em.createQuery("select v from Village v", Village.class).getResultList();
            for (Village village : all) {
                World world = worlds.findById(village.getWorldId()).orElseThrow();
                GameConfig config = balance.forWorld(world);
                int granary = NpcRules.granaryToFit(config, village.getBuildings(), village.bonusDef(config),
                        config.populationOfUnits(village.getUnits()));
                if (granary > village.level(BuildingType.GRANARY)) {
                    village.setLevel(BuildingType.GRANARY, granary);
                    village.setPoints(config.villagePoints(village.getBuildings()));
                }
            }
            em.createNativeQuery("insert into maintenance_runs (key) values (?1)").setParameter(1, KEY)
                    .executeUpdate();
        });
    }
}
