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
class ManorFlowTest {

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
    void crownsAreMintedWithResources() throws Exception {
        P a = player("Minter", 1);
        P b = player("Nomanor", 0);
        manor(a).andExpect(jsonPath("$.crownsMinted").value(0)).andExpect(jsonPath("$.nextEnvoyCrowns").value(1))
                .andExpect(jsonPath("$.canMint").value(3));
        mint(a, 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.crownsMinted").value(2))
                .andExpect(jsonPath("$.crownsFree").value(2))
                .andExpect(jsonPath("$.canMint").value(1));
        village(a).andExpect(jsonPath("$.resources.timber").value(org.hamcrest.Matchers.lessThan(44_100.0)));
        mint(a, 2).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("not_enough_resources"));
        mint(b, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("manor_required"));
    }

    @Test
    void theNthEnvoyNeedsNCrownsAndADeadEnvoyGivesThemBack() throws Exception {
        P a = player("Lord", 1);
        P b = player("Fortress", 0);
        jdbc.update("update players set crowns_minted = 3 where id = ?", a.playerId());

        recruit(a, 1).andExpect(status().isOk());
        manor(a).andExpect(jsonPath("$.claims").value(1)).andExpect(jsonPath("$.crownsFree").value(2))
                .andExpect(jsonPath("$.nextEnvoyCrowns").value(2));
        MvcResult second = recruit(a, 1).andExpect(status().isOk()).andReturn();
        manor(a).andExpect(jsonPath("$.crownsFree").value(0));
        recruit(a, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("not_enough_crowns"));

        // Cancelling the second batch frees its 2 crowns again.
        List<Number> ids = JsonPath.read(second.getResponse().getContentAsString(), "$.recruitQueue[*].id");
        mvc.perform(delete("/api/villages/" + a.villageId() + "/recruit/" + ids.get(ids.size() - 1))
                        .session(a.session()).with(csrf()))
                .andExpect(status().isOk());
        manor(a).andExpect(jsonPath("$.claims").value(1)).andExpect(jsonPath("$.crownsFree").value(2));

        // An envoy that dies in battle frees its crown.
        jdbc.update("delete from recruit_orders where village_id = ?", a.villageId());
        tx.executeWithoutResult(s -> villages.findById(a.villageId()).orElseThrow().addUnits(UnitType.ENVOY, 2));
        tx.executeWithoutResult(s -> villages.findById(b.villageId()).orElseThrow().addUnits(UnitType.PIKEMAN, 500));
        manor(a).andExpect(jsonPath("$.claims").value(2)).andExpect(jsonPath("$.crownsFree").value(0));
        MvcResult sent = mvc.perform(post("/api/villages/" + a.villageId() + "/commands").session(a.session())
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"attack\",\"x\":" + b.x() + ",\"y\":" + b.y() + ",\"units\":{\"envoy\":2}}"))
                .andExpect(status().isOk()).andReturn();
        // Away envoys still count.
        manor(a).andExpect(jsonPath("$.claims").value(2));
        String body = sent.getResponse().getContentAsString();
        clock.advance(java.time.Duration.between(Instant.parse(JsonPath.read(body, "$.serverTime")),
                Instant.parse(JsonPath.<List<String>>read(body, "$.movements[*].arrivesAt").get(0))));
        village(b);
        manor(a).andExpect(jsonPath("$.claims").value(0)).andExpect(jsonPath("$.crownsFree").value(3))
                .andExpect(jsonPath("$.nextEnvoyCrowns").value(1));
    }

    @Test
    void envoysDoNotShowInTheSmithy() throws Exception {
        P a = player("Smithless", 1);
        mvc.perform(get("/api/villages/" + a.villageId() + "/smithy").session(a.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.units[?(@.unit == 'envoy')]").isEmpty());
    }

    // --- helpers ---

    private P player(String prefix, int manorLevel) throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mnr" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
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
