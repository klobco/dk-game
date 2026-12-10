package dk.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dk.game.rules.BuildingType;
import dk.game.rules.UnitType;
import dk.game.village.Village;
import dk.game.village.VillageRepository;
import dk.game.world.PointsBackfill;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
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
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class WorldFlowTest {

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

    @Autowired
    PointsBackfill backfill;

    record P(MockHttpSession session, long villageId, int x, int y, long playerId) {
    }

    @Test
    void joiningPlacesAbandonedVillagesNearby() throws Exception {
        long before = abandonedCount();
        P p = player("Settler");
        assertThat(abandonedCount()).isEqualTo(before + 2);

        List<Map<String, Object>> near = jdbc.queryForList("""
                select x, y, name, points from villages where player_id is null and world_id = 1
                and abs(x - ?) <= 8 and abs(y - ?) <= 8""", p.x(), p.y());
        assertThat(near).hasSizeGreaterThanOrEqualTo(2);
        assertThat(near.getFirst().get("name")).isEqualTo("");
        assertThat(((Number) near.getFirst().get("points")).longValue()).isPositive();

        mvc.perform(get("/api/worlds/1/map").param("x", "" + p.x()).param("y", "" + p.y()).param("radius", "8")
                        .session(p.session()))
                .andExpect(jsonPath("$.villages[?(@.abandoned == true)].name").value(org.hamcrest.Matchers.hasItem("")))
                .andExpect(jsonPath("$.villages[?(@.own == true)].protectedPlayer").value(true));
    }

    @Test
    void abandonedVillagesCanBeRaided() throws Exception {
        P p = player("Farmer");
        jdbc.update("update players set protected_until = null where id = ?", p.playerId());
        Map<String, Object> target = jdbc.queryForMap("""
                select id, x, y from villages where player_id is null and world_id = 1
                order by (x - ?) * (x - ?) + (y - ?) * (y - ?) limit 1""", p.x(), p.x(), p.y(), p.y());
        tx.executeWithoutResult(s -> villages.findById(p.villageId()).orElseThrow().addUnits(UnitType.MARAUDER, 20L));

        MvcResult sent = mvc.perform(post("/api/villages/" + p.villageId() + "/commands").session(p.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"attack\",\"x\":" + target.get("x") + ",\"y\":" + target.get("y")
                                + ",\"units\":{\"marauder\":20}}"))
                .andExpect(status().isOk()).andReturn();
        String body = sent.getResponse().getContentAsString();
        Duration travel = Duration.between(Instant.parse(JsonPath.read(body, "$.serverTime")),
                Instant.parse(JsonPath.read(body, "$.movements[0].arrivesAt")));
        clock.advance(travel);

        // Nobody owns the target, so the worker resolves the battle when it is due.
        assertThat(resolve(((Number) target.get("id")).longValue())).isTrue();

        mvc.perform(get("/api/worlds/1/reports").session(p.session()))
                .andExpect(jsonPath("$[0].kind").value("attack_won"))
                .andExpect(jsonPath("$[0].data.defender.playerName").doesNotExist())
                .andExpect(jsonPath("$[0].data.loot.timber").value(org.hamcrest.Matchers.greaterThan(0.0)));
    }

    @Test
    void rankingOrdersPlayersByPoints() throws Exception {
        P low = player("Lowly");
        P high = player("Mighty");
        // 6 buildings at level 1 = 60 points.
        village(low).andExpect(jsonPath("$.points").value(60))
                .andExpect(jsonPath("$.protectedUntil").exists());
        tx.executeWithoutResult(s -> {
            Village v = villages.findById(high.villageId()).orElseThrow();
            v.setLevel(BuildingType.KEEP, 30);
            v.setPoints(1_000_000);
        });

        MvcResult result = mvc.perform(get("/api/worlds/1/ranking").session(low.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.players[0].playerId").value(high.playerId()))
                .andExpect(jsonPath("$.players[0].rank").value(1))
                .andExpect(jsonPath("$.players[0].points").value(1_000_000))
                .andExpect(jsonPath("$.me.playerId").value(low.playerId()))
                .andExpect(jsonPath("$.me.points").value(60))
                .andReturn();
        long myRank = ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.me.rank")).longValue();
        List<Number> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.players[*].playerId");
        int index = ids.stream().map(Number::longValue).toList().indexOf(low.playerId());
        if (index >= 0) {
            assertThat(myRank).isEqualTo(index + 1);
        }
        assertThat(myRank).isGreaterThan(1);
    }

    @Test
    void backfillComputesMissingPoints() throws Exception {
        P p = player("Old");
        jdbc.update("update villages set points = 0 where id = ?", p.villageId());
        backfill.run(null);
        Long points = jdbc.queryForObject("select points from villages where id = ?", Long.class, p.villageId());
        assertThat(points).isEqualTo(60);
    }

    @Autowired
    dk.game.event.GameWorker worker;

    private boolean resolve(long villageId) {
        while (worker.runOnce() > 0) {
            // apply everything that is due
        }
        Long attacks = jdbc.queryForObject("select count(*) from movements where to_village_id = ? and kind = 'ATTACK'",
                Long.class, villageId);
        return attacks == 0;
    }

    private long abandonedCount() {
        return jdbc.queryForObject("select count(*) from villages where player_id is null and world_id = 1", Long.class);
    }

    private org.springframework.test.web.servlet.ResultActions village(P p) throws Exception {
        return mvc.perform(get("/api/villages/" + p.villageId()).session(p.session())).andExpect(status().isOk());
    }

    private P player(String prefix) throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"w" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"" + prefix + " " + (System.nanoTime() % 100000) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String body = joined.getResponse().getContentAsString();
        return new P(session, ((Number) JsonPath.read(body, "$.villages[0].id")).longValue(),
                JsonPath.read(body, "$.villages[0].x"), JsonPath.read(body, "$.villages[0].y"),
                ((Number) JsonPath.read(body, "$.playerId")).longValue());
    }
}
