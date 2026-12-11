package dk.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dk.game.event.GameWorker;
import java.time.Duration;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class NpcVillageFlowTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    GameWorker worker;

    @Autowired
    TestSupport.MutableClock clock;

    @Test
    void newWorldsGetBarbarianAndBonusVillagesThatGrow() throws Exception {
        MockHttpSession admin = admin();
        String name = "Npc world " + System.nanoTime() % 1_000_000;
        String created = mvc.perform(post("/api/admin/worlds").session(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"%s","speed":1,"unitSpeed":1,"recruitSpeed":1,"buildSpeed":1,"productionSpeed":1,
                                 "traderSpeed":1,"researchSpeed":1,"allegianceSpeed":1,"crownCost":1,"buildCost":1,"unitCost":1,"storageCapacity":1,"beginnerProtectionHours":0,
                                 "mapSize":100,"configVersion":"default-1","openForJoin":true,"startsAt":"2026-12-01T00:00:00Z",
                                 "endsAt":null,"barbarianDensity":1,"bonusDensity":0.5,"npcGrowthSpeed":100,"npcMaxPoints":100000}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.stats.abandoned").value(100))
                .andExpect(jsonPath("$.stats.bonus").value(50))
                .andReturn().getResponse().getContentAsString();
        long worldId = ((Number) JsonPath.read(created, "$.id")).longValue();

        // Every bonus village has a known bonus; filling again adds nothing.
        assertThat(jdbc.queryForList("select distinct bonus from villages where world_id = ? and bonus is not null",
                String.class, worldId)).isNotEmpty()
                .allMatch(b -> b.matches("timber|stone|ore|resources|storage|population|recruit"));
        mvc.perform(post("/api/admin/worlds/" + worldId + "/npc-villages").session(admin).with(csrf()))
                .andExpect(jsonPath("$.barbarian").value(0)).andExpect(jsonPath("$.bonus").value(0));

        long pointsBefore = points(worldId);
        clock.advance(Duration.ofMinutes(150));
        while (worker.runOnce() > 0) {
            // keep going until every due growth is applied
        }
        // Each village grew at least once (4 days / 100 = under an hour per step), even with nobody looking.
        Long notGrown = jdbc.queryForObject("""
                select count(*) from villages where world_id = ? and player_id is null and grows_at <= ?
                """, Long.class, worldId, java.sql.Timestamp.from(clock.instant()));
        assertThat(notGrown).isZero();
        assertThat(points(worldId)).isGreaterThan(pointsBefore + 150);

        // A player joining the world gets the bonus of a village they own.
        MockHttpSession player = register();
        String joined = mvc.perform(post("/api/worlds/" + worldId + "/join").session(player).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerName\":\"Npc tester\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long villageId = ((Number) JsonPath.read(joined, "$.villages[0].id")).longValue();
        double wood = production(player, villageId, "timber");
        double clay = production(player, villageId, "stone");
        jdbc.update("update villages set bonus = 'timber' where id = ?", villageId);
        assertThat(production(player, villageId, "timber")).isEqualTo(wood * 2);
        assertThat(production(player, villageId, "stone")).isEqualTo(clay);
        mvc.perform(get("/api/villages/" + villageId).session(player)).andExpect(jsonPath("$.bonus").value("timber"));

        // Stop this world's growth so its events don't crowd the worker in other tests (they share the clock).
        jdbc.update("update villages set grows_at = null where world_id = ?", worldId);
        jdbc.update("delete from events where world_id = ? and status = 'pending'", worldId);
    }

    private double production(MockHttpSession s, long villageId, String resource) throws Exception {
        String body = mvc.perform(get("/api/villages/" + villageId).session(s)).andReturn().getResponse()
                .getContentAsString();
        return ((Number) JsonPath.read(body, "$.productionPerHour." + resource)).doubleValue();
    }

    private long points(long worldId) {
        return jdbc.queryForObject("select coalesce(sum(points), 0) from villages where world_id = ?", Long.class, worldId);
    }

    private MockHttpSession admin() throws Exception {
        MockHttpSession s = register();
        long id = ((Number) JsonPath.read(mvc.perform(get("/api/me").session(s)).andReturn().getResponse()
                .getContentAsString(), "$.id")).longValue();
        jdbc.update("update accounts set role = 'ADMIN' where id = ?", id);
        return s;
    }

    private MockHttpSession register() throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"npc" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        return (MockHttpSession) reg.getRequest().getSession(false);
    }
}
