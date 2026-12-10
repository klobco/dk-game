package dk.game.market;

import dk.game.army.ArmyLoader;
import dk.game.army.Movement;
import dk.game.army.MovementRepository;
import dk.game.army.VillageRef;
import dk.game.common.GameException;
import dk.game.event.GameEvent;
import dk.game.event.GameEventRepository;
import dk.game.rules.BuildingType;
import dk.game.rules.GameConfig;
import dk.game.rules.MapRules;
import dk.game.rules.Resource;
import dk.game.rules.Resources;
import dk.game.village.Village;
import dk.game.village.VillageRepository;
import dk.game.village.VillageService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Market: merchants carry resources to other villages, and players trade through offers.
 *
 * <p>A village has {@code config.merchants(marketLevel)} merchants. Merchants are busy while they travel
 * (TRADE out, TRADE_RETURN home) and while they are reserved by the village's open offers. Posting an offer
 * pays its goods at once; cancelling refunds what is left. Accepting locks the acceptor's village, then the
 * offer row, and sends two deliveries: the seller's goods to the acceptor and the acceptor's payment back.
 */
@Service
public class MarketService {

    static final int MAX_LOTS = 100;
    static final int MAX_AMOUNT = 1_000_000;
    private static final int OFFERS_SCANNED = 300;
    private static final int OFFERS_SHOWN = 50;

    private final VillageService villageService;
    private final VillageRepository villages;
    private final MovementRepository movements;
    private final GameEventRepository events;
    private final MarketOfferRepository offers;
    private final ArmyLoader loader;

    public MarketService(VillageService villageService, VillageRepository villages, MovementRepository movements,
                         GameEventRepository events, MarketOfferRepository offers, ArmyLoader loader) {
        this.villageService = villageService;
        this.villages = villages;
        this.movements = movements;
        this.events = events;
        this.offers = offers;
        this.loader = loader;
    }

    /** One of the village's own open offers. */
    public record OwnOffer(long id, String sell, int sellAmount, String buy, int buyAmount, int lots,
                           int merchants, Instant createdAt) {
    }

    /**
     * Another village's offer. {@code merchantsNeeded} is for one lot; {@code maxLots} is how many lots this
     * village could take right now (0 when {@code blockedBy} says why not).
     */
    public record Offer(long id, VillageRef seller, String sell, int sellAmount, String buy, int buyAmount,
                        int lots, double distance, long travelSeconds, int merchantsNeeded, int maxLots,
                        String blockedBy) {
    }

    /** Merchants on the road from this village and where they go. */
    public record Trip(long id, String kind, VillageRef from, VillageRef to, int merchants, Resources goods,
                       Instant departsAt, Instant arrivesAt) {
    }

    /** {@code secondsPerTile}: merchant travel time per tile in this world (for showing estimates). */
    public record MarketView(int marketLevel, int merchants, int merchantsFree, int carryPerMerchant,
                             double maxRatio, double secondsPerTile, List<OwnOffer> ownOffers, List<Offer> offers, List<Trip> trips) {
    }

    public record SendRequest(int x, int y, Integer timber, Integer stone, Integer ore) {
    }

    public record OfferRequest(String sell, Integer sellAmount, String buy, Integer buyAmount, Integer lots) {
    }

    @Transactional
    public MarketView view(long accountId, long villageId) {
        return toView(villageService.lockOwn(accountId, villageId));
    }

    @Transactional
    public MarketView send(long accountId, long villageId, SendRequest body) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        Village origin = s.village();
        requireMarket(origin);
        Resources goods = new Resources(amount(body.timber()), amount(body.stone()), amount(body.ore()));
        double total = goods.timber() + goods.stone() + goods.ore();
        if (total <= 0) {
            throw GameException.badRequest("nothing_to_send");
        }
        Village target = villages.findByWorldIdAndXAndY(origin.getWorldId(), body.x(), body.y())
                .orElseThrow(() -> GameException.notFound("target_not_found"));
        if (target.getId().equals(origin.getId())) {
            throw GameException.conflict("cannot_target_self");
        }
        if (!origin.getResources().covers(goods)) {
            throw GameException.conflict("not_enough_resources");
        }
        int merchants = s.config().merchantsFor(total);
        if (merchants > freeMerchants(s)) {
            throw GameException.conflict("not_enough_merchants");
        }
        origin.setResources(origin.getResources().minus(goods), s.now());
        dispatch(s, origin, target, goods, merchants);
        return toView(villageService.reloadArmy(s));
    }

    @Transactional
    public MarketView createOffer(long accountId, long villageId, OfferRequest body) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        Village village = s.village();
        requireMarket(village);
        Resource sell = resource(body.sell());
        Resource buy = resource(body.buy());
        int sellAmount = positive(body.sellAmount());
        int buyAmount = positive(body.buyAmount());
        int lots = body.lots() == null ? 1 : body.lots();
        if (lots < 1 || lots > MAX_LOTS) {
            throw GameException.badRequest("invalid_count");
        }
        if (sell == buy) {
            throw GameException.badRequest("same_resource");
        }
        double maxRatio = s.config().market().maxRatio();
        double ratio = (double) buyAmount / sellAmount;
        if (ratio > maxRatio || ratio < 1 / maxRatio) {
            throw GameException.conflict("ratio_out_of_range");
        }
        int merchantsEach = s.config().merchantsFor(sellAmount);
        if ((long) merchantsEach * lots > freeMerchants(s)) {
            throw GameException.conflict("not_enough_merchants");
        }
        Resources goods = MarketOffer.only(sell, (double) sellAmount * lots);
        if (!village.getResources().covers(goods)) {
            throw GameException.conflict("not_enough_resources");
        }
        village.setResources(village.getResources().minus(goods), s.now());
        offers.save(new MarketOffer(village.getWorldId(), village.getId(), sell, sellAmount, buy, buyAmount, lots,
                merchantsEach, s.now()));
        return toView(s);
    }

    @Transactional
    public MarketView cancelOffer(long accountId, long villageId, long offerId) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        MarketOffer offer = offers.findByIdForUpdate(offerId)
                .filter(o -> o.getVillageId() == villageId)
                .orElseThrow(() -> GameException.notFound("offer_not_found"));
        Village village = s.village();
        village.setResources(village.getResources().plus(offer.sold(offer.getLots())), s.now());
        offers.delete(offer);
        offers.flush();
        return toView(s);
    }

    @Transactional
    public MarketView acceptOffer(long accountId, long villageId, long offerId, Integer lotsWanted) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        Village buyer = s.village();
        requireMarket(buyer);
        MarketOffer offer = offers.findByIdForUpdate(offerId)
                .filter(o -> o.getWorldId() == buyer.getWorldId())
                .orElseThrow(() -> GameException.notFound("offer_not_found"));
        Village seller = villages.findById(offer.getVillageId())
                .orElseThrow(() -> GameException.notFound("offer_not_found"));
        if (seller.getId().equals(buyer.getId()) || Objects.equals(seller.getPlayerId(), buyer.getPlayerId())) {
            throw GameException.conflict("cannot_accept_own");
        }
        int lots = lotsWanted == null ? 1 : lotsWanted;
        if (lots < 1) {
            throw GameException.badRequest("invalid_count");
        }
        if (lots > offer.getLots()) {
            throw GameException.conflict("offer_too_small");
        }
        Resources payment = offer.bought(lots);
        if (!buyer.getResources().covers(payment)) {
            throw GameException.conflict("not_enough_resources");
        }
        int merchants = s.config().merchantsFor((double) offer.getBuyAmount() * lots);
        if (merchants > freeMerchants(s)) {
            throw GameException.conflict("not_enough_merchants");
        }
        buyer.setResources(buyer.getResources().minus(payment), s.now());
        // The seller's goods and merchants were reserved when the offer was posted.
        dispatch(s, seller, buyer, offer.sold(lots), offer.getMerchantsEach() * lots);
        dispatch(s, buyer, seller, payment, merchants);
        offer.take(lots);
        if (offer.getLots() == 0) {
            offers.delete(offer);
        }
        offers.flush();
        return toView(villageService.reloadArmy(s));
    }

    /** Sends merchants with {@code goods} from {@code from} (their home) to {@code to}. */
    private void dispatch(VillageService.Settled s, Village from, Village to, Resources goods, int merchants) {
        double distance = MapRules.distance(from.getX(), from.getY(), to.getX(), to.getY());
        Instant arrives = s.now().plusSeconds(s.config().tradeSeconds(distance, s.world().traderPace()));
        Movement trip = new Movement(from.getWorldId(), Movement.Kind.TRADE, from.getId(), from.getId(), to.getId(),
                Map.of(), goods, s.now(), arrives);
        trip.setMerchants(merchants);
        movements.save(trip);
        events.save(new GameEvent(from.getWorldId(), GameEvent.Type.MOVEMENT_ARRIVED, to.getId(), arrives, s.now()));
    }

    private static void requireMarket(Village village) {
        if (village.level(BuildingType.MARKET) < 1) {
            throw GameException.conflict("market_required");
        }
    }

    private int busyMerchants(VillageService.Settled s) {
        int travelling = s.army().own().stream().filter(m -> m.getKind().isTrade())
                .mapToInt(Movement::getMerchants).sum();
        int reserved = offers.findByVillageIdOrderByIdAsc(s.village().getId()).stream()
                .mapToInt(MarketOffer::reservedMerchants).sum();
        return travelling + reserved;
    }

    private int freeMerchants(VillageService.Settled s) {
        int total = s.config().merchants(s.village().level(BuildingType.MARKET));
        return Math.max(0, total - busyMerchants(s));
    }

    private MarketView toView(VillageService.Settled s) {
        Village village = s.village();
        GameConfig config = s.config();
        int level = village.level(BuildingType.MARKET);
        int total = config.merchants(level);
        int free = freeMerchants(s);

        List<OwnOffer> own = offers.findByVillageIdOrderByIdAsc(village.getId()).stream()
                .map(o -> new OwnOffer(o.getId(), key(o.getSellResource()), o.getSellAmount(),
                        key(o.getBuyResource()), o.getBuyAmount(), o.getLots(), o.reservedMerchants(),
                        o.getCreatedAt()))
                .toList();

        List<MarketOffer> found = offers.findByWorldIdAndVillageIdNotOrderByIdDesc(village.getWorldId(),
                village.getId(), PageRequest.of(0, OFFERS_SCANNED));
        Set<Long> ids = new HashSet<>();
        found.forEach(o -> ids.add(o.getVillageId()));
        Map<Long, Village> sellers = new HashMap<>();
        villages.findAllById(ids).forEach(v -> sellers.put(v.getId(), v));
        Map<Long, VillageRef> refs = loader.refs(ids);
        List<Offer> others = new ArrayList<>();
        for (MarketOffer o : found) {
            Village seller = sellers.get(o.getVillageId());
            if (seller == null || Objects.equals(seller.getPlayerId(), village.getPlayerId())) {
                continue;
            }
            double distance = MapRules.distance(village.getX(), village.getY(), seller.getX(), seller.getY());
            int merchantsNeeded = config.merchantsFor(o.getBuyAmount());
            int byResources = (int) Math.min(o.getLots(),
                    Math.floor(village.getResources().get(o.getBuyResource()) / o.getBuyAmount()));
            int byMerchants = o.getLots();
            while (byMerchants > 0 && config.merchantsFor((double) o.getBuyAmount() * byMerchants) > free) {
                byMerchants--;
            }
            String blockedBy = level < 1 ? "market_required"
                    : byResources < 1 ? "not_enough_resources"
                    : byMerchants < 1 ? "not_enough_merchants" : null;
            others.add(new Offer(o.getId(), refs.get(o.getVillageId()), key(o.getSellResource()), o.getSellAmount(),
                    key(o.getBuyResource()), o.getBuyAmount(), o.getLots(), Math.round(distance * 10) / 10.0,
                    config.tradeSeconds(distance, s.world().traderPace()), merchantsNeeded,
                    blockedBy == null ? Math.min(byResources, byMerchants) : 0, blockedBy));
        }
        others.sort(Comparator.comparingDouble(Offer::distance).thenComparing(Offer::id));
        if (others.size() > OFFERS_SHOWN) {
            others = new ArrayList<>(others.subList(0, OFFERS_SHOWN));
        }

        List<Movement> tripsOut = s.army().own().stream().filter(m -> m.getKind().isTrade()).toList();
        List<Trip> trips = tripsOut.stream()
                .map(m -> new Trip(m.getId(), m.getKind().name().toLowerCase(Locale.ROOT),
                        s.army().refs().get(m.getFromVillageId()), s.army().refs().get(m.getToVillageId()),
                        m.getMerchants(), m.getLoot().floor(), m.getDepartsAt(), m.getArrivesAt()))
                .toList();

        return new MarketView(level, total, free, config.market().carryPerMerchant(), config.market().maxRatio(),
                config.market().minutesPerTile() * 60 / s.world().traderPace(), own, others, trips);
    }

    private static String key(Resource resource) {
        return resource.name().toLowerCase(Locale.ROOT);
    }

    private static Resource resource(String key) {
        if (key == null) {
            throw GameException.badRequest("unknown_resource");
        }
        try {
            return Resource.valueOf(key.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("unknown_resource");
        }
    }

    private static int amount(Integer value) {
        if (value == null) {
            return 0;
        }
        if (value < 0 || value > MAX_AMOUNT) {
            throw GameException.badRequest("invalid_amount");
        }
        return value;
    }

    private static int positive(Integer value) {
        int v = amount(value);
        if (v == 0) {
            throw GameException.badRequest("invalid_amount");
        }
        return v;
    }
}
