package dk.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.jayway.jsonpath.JsonPath;
import dk.game.retention.DataRetention;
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
class ReportShareFlowTest {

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
    DataRetention retention;

    record P(MockHttpSession session, long villageId, int x, int y, long playerId) {
    }

    @Test
    void reportsAreSharedByLinkWithHiddenParts() throws Exception {
        P a = player("Sharer", 0);
        P b = player("Shared", 0);
        P c = player("Snoop", 0);
        give(a, UnitType.MARAUDER, 50);
        arrive(attack(a, b, "{\"marauder\":50}"));
        village(b); // the battle happens when B is brought up to date
        long reportId = ownReport(b);

        String token = JsonPath.read(mvc.perform(post("/api/reports/" + reportId + "/share").session(b.session())
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hide\":[\"defenderUnits\",\"loot\"]}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.token");
        assertThat(token).hasSize(40);

        // No login needed for the link; hidden parts are gone, the rest is there.
        mvc.perform(get("/api/public/reports/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("defense_lost"))
                .andExpect(jsonPath("$.data.attackerSent.marauder").value(50))
                .andExpect(jsonPath("$.data.defenderUnits").isEmpty())
                .andExpect(jsonPath("$.data.loot").isEmpty())
                .andExpect(jsonPath("$.hidden[0]").value("defenderUnits"));
        mvc.perform(get("/api/public/reports/nope")).andExpect(status().isNotFound());

        // The same report with the same hidden parts (in any order) gets the same link; other parts a new one.
        assertThat(share(b, reportId, "[\"loot\",\"defenderUnits\"]")).isEqualTo(token);
        assertThat(share(b, reportId, "[\"loot\"]")).isNotEqualTo(token);

        // Only the owner can share; unknown parts are refused.
        mvc.perform(post("/api/reports/" + reportId + "/share").session(c.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hide\":[]}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/reports/" + reportId + "/share").session(b.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hide\":[\"everything\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unknown_report_part"));
    }

    @Test
    void reportsAreForwardedToOtherPlayers() throws Exception {
        P a = player("Forwarder", 0);
        P b = player("Receiver", 0);
        give(a, UnitType.MARAUDER, 50);
        arrive(attack(a, b, "{\"marauder\":50}"));
        village(b); // the battle happens when B is brought up to date
        long reportId = ownReport(a);
        String bName = jdbc.queryForObject("select name from players where id = ?", String.class, b.playerId());
        String aName = jdbc.queryForObject("select name from players where id = ?", String.class, a.playerId());

        forward(a, reportId, bName.toUpperCase(), "[\"attackerLosses\"]").andExpect(status().isOk());
        mvc.perform(get("/api/worlds/1/reports").session(b.session()))
                .andExpect(jsonPath("$[0].forwardedBy").value(aName))
                .andExpect(jsonPath("$[0].read").value(false))
                .andExpect(jsonPath("$[0].kind").value("attack_won"))
                .andExpect(jsonPath("$[0].data.attackerSent.marauder").value(50))
                .andExpect(jsonPath("$[0].data.attackerLost").isEmpty())
                .andExpect(jsonPath("$[0].hidden[0]").value("attackerLosses"));
        forward(a, reportId, "Nobody at all", "[]").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("player_not_found"));
        forward(a, reportId, aName, "[]").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("cannot_forward_to_self"));
    }

    @Test
    void reportsNotMarkedImportantExpire() throws Exception {
        P a = player("Keeper", 0);
        P b = player("Kept", 0);
        give(a, UnitType.MARAUDER, 50);
        arrive(attack(a, b, "{\"marauder\":50}"));
        village(b);
        give(a, UnitType.MARAUDER, 50);
        arrive(attack(a, b, "{\"marauder\":50}"));
        village(b);
        List<Number> ids = JsonPath.read(mvc.perform(get("/api/worlds/1/reports").session(b.session()))
                .andReturn().getResponse().getContentAsString(), "$[*].id");
        long kept = ids.get(0).longValue();
        long old = ids.get(1).longValue();
        String link = share(b, old, "[]");

        mvc.perform(put("/api/reports/" + kept + "/important").session(b.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"important\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.important").value(true));
        mvc.perform(put("/api/reports/" + kept + "/important").session(a.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"important\":true}"))
                .andExpect(status().isNotFound());

        // 61 days later only the important one is left, and the other one's link is gone with it.
        jdbc.update("update reports set happened_at = ? where player_id = ?",
                java.sql.Timestamp.from(clock.instant().minus(Duration.ofDays(61))), b.playerId());
        retention.deleteExpiredReports();
        mvc.perform(get("/api/worlds/1/reports").session(b.session()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(kept))
                .andExpect(jsonPath("$[0].important").value(true));
        mvc.perform(get("/api/public/reports/" + link)).andExpect(status().isNotFound());
    }

    private String share(P p, long reportId, String hide) throws Exception {
        return JsonPath.read(mvc.perform(post("/api/reports/" + reportId + "/share").session(p.session())
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"hide\":" + hide + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.token");
    }

    private long ownReport(P p) throws Exception {
        return ((Number) JsonPath.read(mvc.perform(get("/api/worlds/1/reports").session(p.session()))
                .andReturn().getResponse().getContentAsString(), "$[0].id")).longValue();
    }

    private ResultActions forward(P from, long reportId, String name, String hide) throws Exception {
        return mvc.perform(post("/api/reports/" + reportId + "/forward").session(from.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"playerName\":\"" + name + "\",\"hide\":" + hide + "}"));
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
                        .content("{\"email\":\"shr" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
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
