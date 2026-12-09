package dk.game.village;

import dk.game.common.GameException;
import dk.game.event.GameEvent;
import dk.game.event.GameEventRepository;
import dk.game.rules.BuildingType;
import dk.game.rules.GameConfig;
import dk.game.rules.Resources;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ordering and cancelling building upgrades. Costs are paid when ordering; a cancel refunds them in full. */
@Service
public class BuildService {

    private final VillageService villageService;
    private final BuildOrderRepository buildOrders;
    private final GameEventRepository events;

    public BuildService(VillageService villageService, BuildOrderRepository buildOrders, GameEventRepository events) {
        this.villageService = villageService;
        this.buildOrders = buildOrders;
        this.events = events;
    }

    @Transactional
    public VillageView order(long accountId, long villageId, BuildingType type) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        Village village = s.village();
        GameConfig config = s.config();
        List<BuildOrder> queue = s.queue();

        String blocked = VillageService.blockedBy(type, village, queue, config);
        if (blocked != null) {
            throw GameException.conflict(blocked);
        }
        Map<BuildingType, Integer> queued = VillageService.queuedLevels(village, queue);
        int target = queued.getOrDefault(type, 0) + 1;
        Resources cost = config.upgradeCost(type, target);
        if (!village.getResources().covers(cost)) {
            throw GameException.conflict("not_enough_resources");
        }

        Instant startsAt = queue.isEmpty() ? s.now() : queue.getLast().getFinishesAt();
        long seconds = config.buildSeconds(type, target, queued.getOrDefault(BuildingType.KEEP, 0), s.world().getSpeed());
        Instant finishesAt = startsAt.plusSeconds(seconds);

        village.setResources(village.getResources().minus(cost), s.now());
        BuildOrder order = buildOrders.save(new BuildOrder(villageId, type, target, cost, startsAt, finishesAt, s.now()));
        events.save(new GameEvent(village.getWorldId(), GameEvent.Type.BUILD_FINISHED, villageId, finishesAt, s.now()));
        queue.add(order);
        return VillageService.toView(s);
    }

    /** Only the last order in the queue can be cancelled, so no other order's times change. */
    @Transactional
    public VillageView cancel(long accountId, long villageId, long orderId) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        List<BuildOrder> queue = s.queue();
        if (queue.isEmpty() || !queue.getLast().getId().equals(orderId)) {
            throw queue.stream().anyMatch(o -> o.getId().equals(orderId))
                    ? GameException.conflict("can_only_cancel_last")
                    : GameException.notFound("build_order_not_found");
        }
        BuildOrder order = queue.removeLast();
        Village village = s.village();
        village.setResources(village.getResources().plus(order.getCost()), s.now());
        buildOrders.delete(order);
        return VillageService.toView(s);
    }
}
