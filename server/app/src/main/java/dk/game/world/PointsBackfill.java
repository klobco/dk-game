package dk.game.world;

import dk.game.config.BalanceConfigs;
import dk.game.village.Village;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Fills in ranking points for villages created before points existed (migration V5). Cheap when nothing is missing. */
@Component
public class PointsBackfill implements ApplicationRunner {

    private final EntityManager em;
    private final WorldRepository worlds;
    private final BalanceConfigs balance;
    private final TransactionTemplate tx;

    public PointsBackfill(EntityManager em, WorldRepository worlds, BalanceConfigs balance, TransactionTemplate tx) {
        this.em = em;
        this.worlds = worlds;
        this.balance = balance;
        this.tx = tx;
    }

    @Override
    public void run(ApplicationArguments args) {
        tx.executeWithoutResult(status -> {
            List<Village> missing = em.createQuery("select v from Village v where v.points = 0", Village.class)
                    .getResultList();
            for (Village village : missing) {
                World world = worlds.findById(village.getWorldId()).orElseThrow();
                village.setPoints(balance.get(world.getConfigVersion()).villagePoints(village.getBuildings()));
            }
        });
    }
}
