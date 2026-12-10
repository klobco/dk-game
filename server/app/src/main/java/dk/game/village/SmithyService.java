package dk.game.village;

import dk.game.common.GameException;
import dk.game.rules.BuildingType;
import dk.game.rules.GameConfig;
import dk.game.rules.Resources;
import dk.game.rules.UnitType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Smithy research and unit upgrades. One research runs at a time per village; it is paid when ordered and
 * a cancel refunds it in full. Finished research is applied by {@link VillageService#lockAndSettle}.
 */
@Service
public class SmithyService {

    private final VillageService villageService;
    private final ResearchOrderRepository researchOrders;

    public SmithyService(VillageService villageService, ResearchOrderRepository researchOrders) {
        this.villageService = villageService;
        this.researchOrders = researchOrders;
    }

    /**
     * One unit on the Smithy screen. {@code next*} describe the next tech level (null when maxed);
     * {@code blockedBy} says why it can't be ordered now.
     */
    public record UnitTech(String unit, int level, int maxLevel, Integer nextLevel, Resources nextCost,
                           Long nextSeconds, Integer smithyLevelNeeded, String blockedBy) {
    }

    public record Active(long id, String unit, int targetLevel, Instant startsAt, Instant finishesAt) {
    }

    /** {@code bonusPercent}: attack and defense added per tech level above 1. */
    public record SmithyView(int smithyLevel, double bonusPercent, Active active, List<UnitTech> units) {
    }

    @Transactional
    public SmithyView view(long accountId, long villageId) {
        return toView(villageService.lockOwn(accountId, villageId));
    }

    @Transactional
    public SmithyView research(long accountId, long villageId, UnitType type) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        UnitTech tech = tech(s, type);
        if (tech.blockedBy() != null) {
            throw GameException.conflict(tech.blockedBy());
        }
        Village village = s.village();
        village.setResources(village.getResources().minus(tech.nextCost()), s.now());
        s.researchQueue().add(researchOrders.save(new ResearchOrder(villageId, type, tech.nextLevel(),
                tech.nextCost(), s.now(), s.now().plusSeconds(tech.nextSeconds()))));
        return toView(s);
    }

    @Transactional
    public SmithyView cancel(long accountId, long villageId, long orderId) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        ResearchOrder order = s.researchQueue().stream().filter(o -> o.getId().equals(orderId)).findFirst()
                .orElseThrow(() -> GameException.notFound("research_not_found"));
        Village village = s.village();
        village.setResources(village.getResources().plus(order.getCost()), s.now());
        s.researchQueue().remove(order);
        researchOrders.delete(order);
        return toView(s);
    }

    private SmithyView toView(VillageService.Settled s) {
        ResearchOrder running = s.researchQueue().isEmpty() ? null : s.researchQueue().getFirst();
        Active active = running == null ? null : new Active(running.getId(), running.getUnit().key(),
                running.getTargetLevel(), running.getStartsAt(), running.getFinishesAt());
        List<UnitTech> units = new ArrayList<>();
        for (UnitType type : UnitType.values()) {
            if (s.config().maxTechLevel(type) > s.config().baseTechLevel(type)) {
                units.add(tech(s, type));
            }
        }
        return new SmithyView(s.village().level(BuildingType.SMITHY), 100 * s.config().smithy().bonusPerLevel(),
                active, units);
    }

    private static UnitTech tech(VillageService.Settled s, UnitType type) {
        GameConfig config = s.config();
        Village village = s.village();
        int level = config.techLevel(type, village.getTechs());
        int max = config.maxTechLevel(type);
        if (level >= max) {
            return new UnitTech(type.key(), level, max, null, null, null, null, "tech_maxed");
        }
        int next = level + 1;
        int smithy = village.level(BuildingType.SMITHY);
        int needed = config.smithyLevelFor(type, next);
        Resources cost = config.researchCost(type, next);
        long seconds = config.researchSeconds(type, next, smithy, s.world().researchPace());
        String blockedBy = null;
        if (!s.researchQueue().isEmpty()) {
            blockedBy = "research_busy";
        } else if (smithy < needed) {
            blockedBy = "smithy_too_low";
        } else if (!village.getResources().covers(cost)) {
            blockedBy = "not_enough_resources";
        }
        return new UnitTech(type.key(), level, max, next, cost, seconds, needed, blockedBy);
    }
}
