package dk.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.jayway.jsonpath.JsonPath;
import dk.game.rules.BuildingType;
import dk.game.rules.Resources;
import dk.game.village.Village;
import dk.game.village.VillageRepository;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.List;
import org.hamcrest.Matchers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class MarketFlowTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    TestSupport.MutableClock clock;

    @Autowired
    VillageRepository villages;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JdbcTemplate jdbc;

    record P(MockHttpSession session, long villageId, int x, int y) {
    }

    @Test
    void merchantsDeliverResourcesAndComeBack() throws Exception {
        P a = player("Trader", 5, Resources.of(10_000, 10_000, 10_000));
        P b = player("Friend", 0, Resources.of(0, 0, 0));

        // Market level 5: round(5 x 1.06^4) = 6 merchants, 1000 each.
        market(a).andExpect(jsonPath("$.merchants").value(6)).andExpect(jsonPath("$.merchantsFree").value(6));
        send(a, b, 2500, 0, 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchantsFree").value(3))
                .andExpect(jsonPath("$.trips[0].kind").value("trade"))
                .andExpect(jsonPath("$.trips[0].goods.timber").value(2500));
        send(a, b, 0, 4000, 0).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("not_enough_merchants"));
        send(a, b, 0, 0, 0).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("nothing_to_send"));
        send(a, a, 10, 0, 0).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("cannot_target_self"));

        MvcResult view = village(a)
                .andExpect(jsonPath("$.resources.timber").value(Matchers.lessThan(7600.0)))
                .andExpect(jsonPath("$.movements[0].kind").value("trade"))
                .andExpect(jsonPath("$.movements[0].loot.timber").value(2500))
                .andReturn();
        Duration trip = travel(view);
        village(b).andExpect(jsonPath("$.movements[0].kind").value("trade"))
                .andExpect(jsonPath("$.movements[0].direction").value("incoming"));

        clock.advance(trip);
        village(b).andExpect(jsonPath("$.resources.timber").value(Matchers.greaterThanOrEqualTo(2500.0)));
        mvc.perform(get("/api/worlds/1/reports").session(b.session()))
                .andExpect(jsonPath("$[0].kind").value("trade_received"))
                .andExpect(jsonPath("$[0].data.goods.timber").value(2500))
                .andExpect(jsonPath("$[0].data.lost.timber").value(0));
        mvc.perform(get("/api/worlds/1/reports").session(a.session()))
                .andExpect(jsonPath("$[0].kind").value("trade_delivered"));
        market(a).andExpect(jsonPath("$.trips[0].kind").value("trade_return"))
                .andExpect(jsonPath("$.merchantsFree").value(3));
        clock.advance(trip);
        market(a).andExpect(jsonPath("$.trips.length()").value(0)).andExpect(jsonPath("$.merchantsFree").value(6));
    }

    @Test
    void offersAreReservedAcceptedAndCancelled() throws Exception {
        P a = player("Seller", 5, Resources.of(10_000, 0, 0));
        P b = player("Buyer", 5, Resources.of(0, 10_000, 0));

        offer(a, "timber", 1000, "stone", 1500, 3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchantsFree").value(3))
                .andExpect(jsonPath("$.ownOffers[0].lots").value(3));
        village(a).andExpect(jsonPath("$.resources.timber").value(Matchers.lessThan(7100.0)));
        long offerId = ((Number) JsonPath.read(market(a).andReturn().getResponse().getContentAsString(),
                "$.ownOffers[0].id")).longValue();

        String offers = market(b).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(offers, "$.offers[*].id");
        assertThat(ids.stream().map(Number::longValue).toList()).contains(offerId);
        List<Number> maxLots = JsonPath.read(offers, "$.offers[?(@.id == " + offerId + ")].maxLots");
        assertThat(maxLots.get(0).intValue()).isEqualTo(3);

        accept(a, offerId, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("cannot_accept_own"));
        accept(b, offerId, 4).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("offer_too_small"));
        // Two lots: B pays 3000 stone with 3 merchants, A's 2000 timber travel with 2 of its reserved merchants.
        accept(b, offerId, 2).andExpect(status().isOk()).andExpect(jsonPath("$.merchantsFree").value(3));
        market(a).andExpect(jsonPath("$.ownOffers[0].lots").value(1))
                .andExpect(jsonPath("$.merchantsFree").value(3));

        MvcResult view = village(b)
                .andExpect(jsonPath("$.resources.stone").value(Matchers.lessThan(7100.0)))
                .andReturn();
        clock.advance(travel(view));
        village(b).andExpect(jsonPath("$.resources.timber").value(Matchers.greaterThanOrEqualTo(2000.0)));
        village(a).andExpect(jsonPath("$.resources.stone").value(Matchers.greaterThanOrEqualTo(3000.0)));

        double timberBefore = timber(a);
        mvc.perform(delete("/api/villages/" + a.villageId() + "/market/offers/" + offerId).session(a.session())
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownOffers.length()").value(0));
        assertThat(timber(a)).isGreaterThanOrEqualTo(timberBefore + 1000);
        accept(b, offerId, 1).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("offer_not_found"));
    }

    @Test
    void offerRulesAreEnforced() throws Exception {
        P a = player("Strict", 5, Resources.of(5_000, 0, 0));
        P poor = player("NoMarket", 0, Resources.of(5_000, 0, 0));

        offer(a, "timber", 1000, "stone", 3001, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ratio_out_of_range"));
        offer(a, "timber", 1000, "timber", 1000, 1).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("same_resource"));
        offer(a, "timber", 1000, "gold", 1000, 1).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unknown_resource"));
        offer(a, "timber", 1000, "stone", 1000, 7).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("not_enough_merchants"));
        offer(a, "timber", 1000, "stone", 1000, 6).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("not_enough_resources"));
        offer(poor, "timber", 1000, "stone", 1000, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("market_required"));
    }

    // --- helpers ---

    private P player(String prefix, int marketLevel, Resources resources) throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mkt" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"" + prefix + " " + (System.nanoTime() % 100000) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String body = joined.getResponse().getContentAsString();
        long villageId = ((Number) JsonPath.read(body, "$.villages[0].id")).longValue();
        tx.executeWithoutResult(s -> {
            Village v = villages.findById(villageId).orElseThrow();
            v.setLevel(BuildingType.MARKET, marketLevel);
            v.setLevel(BuildingType.STOREHOUSE, 25);
            v.setResources(resources, clock.instant());
        });
        return new P(session, villageId, JsonPath.read(body, "$.villages[0].x"), JsonPath.read(body, "$.villages[0].y"));
    }

    private ResultActions market(P p) throws Exception {
        return mvc.perform(get("/api/villages/" + p.villageId() + "/market").session(p.session()))
                .andExpect(status().isOk());
    }

    private ResultActions send(P from, P to, int timber, int stone, int ore) throws Exception {
        return mvc.perform(post("/api/villages/" + from.villageId() + "/market/send").session(from.session())
                .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"x\":" + to.x() + ",\"y\":" + to.y() + ",\"timber\":" + timber + ",\"stone\":" + stone
                        + ",\"ore\":" + ore + "}"));
    }

    private ResultActions offer(P p, String sell, int sellAmount, String buy, int buyAmount, int lots)
            throws Exception {
        return mvc.perform(post("/api/villages/" + p.villageId() + "/market/offers").session(p.session())
                .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sell\":\"" + sell + "\",\"sellAmount\":" + sellAmount + ",\"buy\":\"" + buy
                        + "\",\"buyAmount\":" + buyAmount + ",\"lots\":" + lots + "}"));
    }

    private ResultActions accept(P p, long offerId, int lots) throws Exception {
        return mvc.perform(post("/api/villages/" + p.villageId() + "/market/offers/" + offerId + "/accept")
                .session(p.session()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lots\":" + lots + "}"));
    }

    private ResultActions village(P p) throws Exception {
        return mvc.perform(get("/api/villages/" + p.villageId()).session(p.session())).andExpect(status().isOk());
    }

    private double timber(P p) throws Exception {
        return ((Number) JsonPath.read(village(p).andReturn().getResponse().getContentAsString(),
                "$.resources.timber")).doubleValue();
    }

    /** Time from the response's server time until its first movement arrives. */
    private static Duration travel(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        List<String> arrivals = JsonPath.read(body, "$.movements[*].arrivesAt");
        Instant now = Instant.parse(JsonPath.read(body, "$.serverTime"));
        return Duration.between(now, Instant.parse(arrivals.get(0)));
    }
}
