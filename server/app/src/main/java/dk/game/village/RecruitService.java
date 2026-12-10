package dk.game.village;

import dk.game.common.GameException;
import dk.game.manor.ManorService;
import dk.game.rules.GameConfig;
import dk.game.rules.Resources;
import dk.game.rules.UnitDef;
import dk.game.rules.UnitType;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ordering and cancelling unit training. Each building (Barracks, Stables) trains its batches one after
 * another; inside a batch units finish one at a time and are usable at once. The whole batch is paid when
 * ordering; a cancel refunds the units that have not finished yet.
 */
@Service
public class RecruitService {

    /** Upper bound for one batch, so a typo can't lock a building for years. */
    public static final int MAX_BATCH = 10_000;

    private final VillageService villageService;
    private final RecruitOrderRepository recruitOrders;
    private final ManorService manor;

    public RecruitService(VillageService villageService, RecruitOrderRepository recruitOrders, ManorService manor) {
        this.villageService = villageService;
        this.recruitOrders = recruitOrders;
        this.manor = manor;
    }

    @Transactional
    public VillageView order(long accountId, long villageId, UnitType type, int count) {
        if (count < 1 || count > MAX_BATCH) {
            throw GameException.badRequest("invalid_count");
        }
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        Village village = s.village();
        GameConfig config = s.config();
        UnitDef def = config.unit(type);

        int buildingLevel = village.level(def.building());
        if (buildingLevel < def.requiredLevel()) {
            throw GameException.conflict("building_too_low");
        }
        if (config.techLevel(type, village.getTechs()) == 0) {
            throw GameException.conflict("not_researched");
        }
        long populationAfter = VillageService.populationUsed(s) + (long) def.population() * count;
        if (populationAfter > config.populationCap(village.getBuildings(), village.bonusDef(config))) {
            throw GameException.conflict("not_enough_population");
        }
        // Envoys also need gold crowns: the Nth envoy of the player locks N of them.
        manor.checkEnvoys(s, type, count);
        Resources total = def.cost().times(count);
        if (!village.getResources().covers(total)) {
            throw GameException.conflict("not_enough_resources");
        }

        List<RecruitOrder> queue = s.recruitQueue();
        Instant startsAt = queue.stream()
                .filter(o -> o.getBuilding() == def.building())
                .map(RecruitOrder::getFinishesAt)
                .max(Instant::compareTo)
                .filter(last -> last.isAfter(s.now()))
                .orElse(s.now());
        long perUnit = config.recruitMillisPerUnit(type, buildingLevel, s.world().recruitPace(), village.bonusDef(config));

        village.setResources(village.getResources().minus(total), s.now());
        queue.add(recruitOrders.save(
                new RecruitOrder(villageId, def.building(), type, count, perUnit, def.cost(), startsAt, s.now())));
        return VillageService.toView(s);
    }

    /** Only the last batch of a building can be cancelled, so no other batch's times change. */
    @Transactional
    public VillageView cancel(long accountId, long villageId, long orderId) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        List<RecruitOrder> queue = s.recruitQueue();
        RecruitOrder order = queue.stream().filter(o -> o.getId().equals(orderId)).findFirst()
                .orElseThrow(() -> GameException.notFound("recruit_order_not_found"));
        boolean isLast = queue.stream()
                .filter(o -> o.getBuilding() == order.getBuilding())
                .noneMatch(o -> o.getFinishesAt().isAfter(order.getFinishesAt()));
        if (!isLast) {
            throw GameException.conflict("can_only_cancel_last");
        }
        Village village = s.village();
        village.setResources(village.getResources().plus(order.getUnitCost().times(order.remaining())), s.now());
        queue.remove(order);
        recruitOrders.delete(order);
        return VillageService.toView(s);
    }
}
