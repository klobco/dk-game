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
import dk.game.rules.UnitType;
import dk.game.village.Village;
import dk.game.village.VillageRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class ConquestFlowTest {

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

    record P(MockHttpSession session, long villageId, int x, int y, long playerId) {
    }

    @Test
    void oneEnvoyLowersAllegianceAndItComesBackOverTime() throws Exception {
        P a = player("Envoy", 1);
        P b = player("Loyal", 0);
        give(a, UnitType.ENVOY, 1);
        give(a, UnitType.MARAUDER, 200);
        arrive(attack(a, b, "{\"envoy\":1,\"marauder\":200}"));
        village(b).andExpect(jsonPath("$.allegiance").value(org.hamcrest.Matchers.allOf(
                org.hamcrest.Matchers.greaterThanOrEqualTo(65), org.hamcrest.Matchers.lessThanOrEqualTo(80))));
        int now = JsonPath.read(village(b).andReturn().getResponse().getContentAsString(), "$.allegiance");
        clock.advance(java.time.Duration.ofHours(10));
        village(b).andExpect(jsonPath("$.allegiance").value(Math.min(100, now + 10)));
        mvc.perform(get("/api/worlds/1/reports").session(a.session()))
                .andExpect(jsonPath("$[0].data.conquest.conquered").value(false))
                .andExpect(jsonPath("$[0].data.conquest.allegianceBefore").value(100));
    }

    @Test
    void envoysTakeOverAVillageAtZeroAllegiance() throws Exception {
        P a = player("Conqueror", 1);
        P b = player("Fallen", 0);
        give(a, UnitType.ENVOY, 5);
        give(a, UnitType.MARAUDER, 200);
        jdbc.update("update players set crowns_minted = 15 where id = ?", a.playerId());
        tx.executeWithoutResult(s -> villages.findById(b.villageId()).orElseThrow().addUnits(UnitType.SHIELDBEARER, 5));
        // Buildings that need more people than its Granary feeds (as barbarian villages used to grow).
        tx.executeWithoutResult(s -> {
            Village v = villages.findById(b.villageId()).orElseThrow();
            v.setLevel(BuildingType.GRANARY, 1);
            v.setLevel(BuildingType.SAWMILL, 20);
            v.setLevel(BuildingType.QUARRY, 20);
            v.setLevel(BuildingType.MINE, 20);
        });
        jdbc.update("insert into market_offers (world_id, village_id, sell_resource, sell_amount, buy_resource, "
                + "buy_amount, lots, merchants_each) values (1, ?, 'TIMBER', 1000, 'STONE', 1000, 2, 1)", b.villageId());

        arrive(attack(a, b, "{\"envoy\":5,\"marauder\":200}"));
        // A village without a name (as unowned villages are) takes the new owner's name.
        jdbc.update("update villages set name = '' where id = ?", b.villageId());
        // Settling the battle (the old owner can't open the village any more, so the new owner does).
        mvc.perform(get("/api/villages/" + b.villageId()).session(a.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(
                        jdbc.queryForObject("select name from players where id = ?", String.class, a.playerId())));
        // 5 envoys take at least 100: B now belongs to A with allegiance 25, one envoy stayed behind.
        assertThat(jdbc.queryForObject("select player_id from villages where id = ?", Long.class, b.villageId()))
                .isEqualTo(a.playerId());
        mvc.perform(get("/api/villages/" + b.villageId()).session(a.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allegiance").value(25));
        // The Granary was raised so the new owner starts within the population cap.
        String taken = village(a, b.villageId());
        assertThat(((Number) JsonPath.read(taken, "$.population.used")).longValue())
                .isLessThanOrEqualTo(((Number) JsonPath.read(taken, "$.population.cap")).longValue());
        mvc.perform(get("/api/villages/" + b.villageId()).session(b.session())).andExpect(status().isNotFound());
        // B lost its only village: opening the world founds a new one.
        String me = mvc.perform(get("/api/worlds/1/me").session(b.session())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Number> fresh = JsonPath.read(me, "$.villages[*].id");
        assertThat(fresh).hasSize(1);
        assertThat(fresh.get(0).longValue()).isNotEqualTo(b.villageId());
        assertThat(jdbc.queryForObject("select count(*) from market_offers where village_id = ?", Long.class,
                b.villageId())).isZero();
        // Claims: 4 envoys on the way home + 1 extra village = 5.
        mvc.perform(get("/api/villages/" + a.villageId() + "/manor").session(a.session()))
                .andExpect(jsonPath("$.claims").value(5));
        mvc.perform(get("/api/worlds/1/reports").session(a.session()))
                .andExpect(jsonPath("$[0].data.conquest.conquered").value(true));
        mvc.perform(get("/api/worlds/1/reports").session(b.session()))
                .andExpect(jsonPath("$[0].kind").value("defense_lost"))
                .andExpect(jsonPath("$[0].data.conquest.conquered").value(true));
    }

    @Test
    void envoysCannotGoTooFar() throws Exception {
        P a = player("Faraway", 1);
        P b = player("Remote", 0);
        give(a, UnitType.ENVOY, 1);
        // Put B 71..90 tiles east of A on a free tile (envoys reach 70 tiles).
        int x = a.x() + 71;
        while (jdbc.queryForObject("select count(*) from villages where world_id = 1 and x = ? and y = ?",
                Integer.class, x, a.y()) > 0) {
            x++;
        }
        jdbc.update("update villages set x = ?, y = ? where id = ?", x, a.y(), b.villageId());
        mvc.perform(post("/api/villages/" + a.villageId() + "/commands").session(a.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"attack\",\"x\":" + x + ",\"y\":" + a.y() + ",\"units\":{\"envoy\":1}}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("envoy_too_far"));
    }

    private String village(P owner, long villageId) throws Exception {
        return mvc.perform(get("/api/villages/" + villageId).session(owner.session())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private void give(P p, UnitType type, long count) {
        tx.executeWithoutResult(s -> villages.findById(p.villageId()).orElseThrow().addUnits(type, count));
    }

    private MvcResult attack(P from, P to, String units) throws Exception {
        return mvc.perform(post("/api/villages/" + from.villageId() + "/commands").session(from.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"attack\",\"x\":" + to.x() + ",\"y\":" + to.y() + ",\"units\":" + units + "}"))
                .andExpect(status().isOk()).andReturn();
    }

    private void arrive(MvcResult sent) throws Exception {
        String body = sent.getResponse().getContentAsString();
        clock.advance(java.time.Duration.between(Instant.parse(JsonPath.read(body, "$.serverTime")),
                Instant.parse(JsonPath.<List<String>>read(body, "$.movements[*].arrivesAt").get(0))));
    }

    // --- helpers ---

    private P player(String prefix, int manorLevel) throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cnq" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"" + prefix + " " + (System.nanoTime() % 100000) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String body = joined.getResponse().getContentAsString();
        long villageId = ((Number) JsonPath.read(body, "$.villages[0].id")).longValue();
        long playerId = ((Number) JsonPath.read(body, "$.playerId")).longValue();
        jdbc.update("update players set protected_until = null where id = ?", playerId);
        tx.executeWithoutResult(s -> {
            Village v = villages.findById(villageId).orElseThrow();
            v.setLevel(BuildingType.MANOR, manorLevel);
            v.setLevel(BuildingType.STOREHOUSE, 30);
            v.setLevel(BuildingType.GRANARY, 30);
            v.setResources(Resources.of(100_000, 100_000, 100_000), clock.instant());
        });
        return new P(session, villageId, JsonPath.read(body, "$.villages[0].x"), JsonPath.read(body, "$.villages[0].y"),
                playerId);
    }

    private ResultActions manor(P p) throws Exception {
        return mvc.perform(get("/api/villages/" + p.villageId() + "/manor").session(p.session()))
                .andExpect(status().isOk());
    }

    private ResultActions mint(P p, int count) throws Exception {
        return mvc.perform(post("/api/villages/" + p.villageId() + "/manor/mint").session(p.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"count\":" + count + "}"));
    }

    private ResultActions recruit(P p, int count) throws Exception {
        return mvc.perform(post("/api/villages/" + p.villageId() + "/recruit").session(p.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"unit\":\"envoy\",\"count\":" + count + "}"));
    }

    private ResultActions village(P p) throws Exception {
        return mvc.perform(get("/api/villages/" + p.villageId()).session(p.session())).andExpect(status().isOk());
    }
}
