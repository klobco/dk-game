package dk.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dk.game.retention.DataRetention;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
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
class WorldEndFlowTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DataRetention retention;

    @Autowired
    TestSupport.MutableClock clock;

    @Test
    void endedWorldsLoseAllTheirGameData() throws Exception {
        MockHttpSession admin = admin();
        Instant endsAt = clock.instant().plus(Duration.ofHours(1));

        // An end time in the past is refused: it would delete the world's data at once.
        worldRequest(admin, post("/api/admin/worlds"), "Past end", clock.instant().minusSeconds(60))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("world_end_in_past"));

        String name = "Ending " + System.nanoTime() % 1_000_000;
        long worldId = ((Number) JsonPath.read(worldRequest(admin, post("/api/admin/worlds"), name, endsAt)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        MockHttpSession player = register();
        mvc.perform(post("/api/worlds/" + worldId + "/join").session(player).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerName\":\"Last one\"}"))
                .andExpect(status().isCreated());
        long playerId = jdbc.queryForObject("select id from players where world_id = ?", Long.class, worldId);
        jdbc.update("insert into reports (world_id, player_id, kind, happened_at, data, created_at, important) "
                + "values (?, ?, 'support_arrived', now(), '{}', now(), true)", worldId, playerId);
        long tribeId = jdbc.queryForObject("insert into tribes (world_id, name, tag, created_at) values (?, 'Doomed', 'DOOM', now()) "
                + "returning id", Long.class, worldId);
        jdbc.update("insert into tribe_members (player_id, tribe_id, role, joined_at) values (?, ?, 'FOUNDER', now())",
                playerId, tribeId);
        assertThat(count("villages", worldId)).isPositive();

        // Nothing happens before the end.
        retention.purgeEndedWorlds();
        assertThat(count("players", worldId)).isOne();

        clock.advance(Duration.ofHours(2));
        retention.purgeEndedWorlds();
        for (String table : List.of("players", "villages", "reports", "events", "movements", "market_offers",
                "conversations", "tribes")) {
            assertThat(count(table, worldId)).as(table).isZero();
        }
        assertThat(jdbc.queryForObject("select purged_at is not null and not open_for_join from worlds where id = ?",
                Boolean.class, worldId)).isTrue();

        // The world is gone for players, can't be joined, and admins can't change it any more.
        List<Number> listed = JsonPath.read(mvc.perform(get("/api/worlds").session(player)).andReturn()
                .getResponse().getContentAsString(), "$[*].id");
        assertThat(listed.stream().map(Number::longValue)).doesNotContain(worldId);
        mvc.perform(post("/api/worlds/" + worldId + "/join").session(register()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerName\":\"Too late\"}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/admin/worlds/" + worldId).session(admin))
                .andExpect(jsonPath("$.purgedAt").isNotEmpty());
        worldRequest(admin, put("/api/admin/worlds/" + worldId), name, endsAt.plus(Duration.ofDays(9)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("world_ended"));
    }

    private org.springframework.test.web.servlet.ResultActions worldRequest(
            MockHttpSession admin, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req,
            String name, Instant endsAt) throws Exception {
        return mvc.perform(req.session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"%s","speed":1,"unitSpeed":1,"recruitSpeed":1,"buildSpeed":1,"productionSpeed":1,
                 "traderSpeed":1,"researchSpeed":1,"allegianceSpeed":1,"crownCost":1,"buildCost":1,"unitCost":1,"storageCapacity":1,"beginnerProtectionHours":0,
                 "mapSize":100,"configVersion":"default-1","openForJoin":true,"startsAt":"2026-12-01T00:00:00Z",
                 "endsAt":"%s","barbarianDensity":0.2,"bonusDensity":0.1,"npcGrowthSpeed":1,"npcMaxPoints":2500}
                """.formatted(name, endsAt)));
    }

    private long count(String table, long worldId) {
        return jdbc.queryForObject("select count(*) from " + table + " where world_id = ?", Long.class, worldId);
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
                        .content("{\"email\":\"end" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        return (MockHttpSession) reg.getRequest().getSession(false);
    }
}
