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
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class SmithyFlowTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    MockMvc mvc;

    @Autowired
    TestSupport.MutableClock clock;

    @Autowired
    VillageRepository villages;

    @Autowired
    TransactionTemplate tx;

    MockHttpSession session;
    int villageId;

    @BeforeEach
    void playerWithBarracks() throws Exception {
        int n = SEQ.incrementAndGet();
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"smith" + n + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"Smith " + n + "x" + (System.nanoTime() % 100000) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        villageId = JsonPath.read(joined.getResponse().getContentAsString(), "$.villages[0].id");
        tx.executeWithoutResult(s -> {
            Village v = villages.findById((long) villageId).orElseThrow();
            v.setLevel(BuildingType.BARRACKS, 5);
            v.setLevel(BuildingType.GRANARY, 20);
            v.setLevel(BuildingType.STOREHOUSE, 25);
            v.setResources(Resources.of(100_000, 100_000, 100_000), clock.instant());
        });
    }

    @Test
    void unitsNeedResearchBeforeTraining() throws Exception {
        recruit("marauder", 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("not_researched"));
        mvc.perform(get("/api/villages/" + villageId).session(session))
                .andExpect(jsonPath("$.units[?(@.key == 'marauder')].blockedBy").value("not_researched"))
                .andExpect(jsonPath("$.units[?(@.key == 'shieldbearer')].techLevel").value(1));

        // Marauder research needs Smithy 2.
        smithyLevel(1);
        research("marauder").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("smithy_too_low"));
        smithyLevel(2);
        MvcResult started = research("marauder").andExpect(status().isOk())
                .andExpect(jsonPath("$.active.unit").value("marauder"))
                .andExpect(jsonPath("$.active.targetLevel").value(1))
                .andReturn();
        // One research at a time.
        research("pikeman").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("research_busy"));

        long seconds = Duration.between(
                java.time.Instant.parse(JsonPath.read(started.getResponse().getContentAsString(), "$.active.startsAt")),
                java.time.Instant.parse(JsonPath.read(started.getResponse().getContentAsString(), "$.active.finishesAt")))
                .toSeconds();
        clock.advance(Duration.ofSeconds(seconds - 1));
        recruit("marauder", 1).andExpect(status().isConflict());
        clock.advance(Duration.ofSeconds(1));
        recruit("marauder", 1).andExpect(status().isOk());
        smithy().andExpect(jsonPath("$.active").doesNotExist())
                .andExpect(jsonPath("$.units[?(@.unit == 'marauder')].level").value(1))
                .andExpect(jsonPath("$.units[?(@.unit == 'marauder')].nextLevel").value(2));
    }

    @Test
    void cancellingResearchRefundsItAndUpgradesNeedMoreSmithy() throws Exception {
        // Pikemen are known from the start, so the first order is already an upgrade: it needs Smithy 5.
        smithyLevel(4);
        research("pikeman").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("smithy_too_low"));
        smithyLevel(5);
        double before = timber();
        MvcResult started = research("pikeman").andExpect(status().isOk())
                .andExpect(jsonPath("$.active.targetLevel").value(2)).andReturn();
        assertThat(timber()).isLessThan(before);
        long id = ((Number) JsonPath.read(started.getResponse().getContentAsString(), "$.active.id")).longValue();
        mvc.perform(delete("/api/villages/" + villageId + "/smithy/" + id).session(session).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").doesNotExist());
        assertThat(timber()).isEqualTo(before);
    }

    private void smithyLevel(int level) {
        tx.executeWithoutResult(s -> villages.findById((long) villageId).orElseThrow().setLevel(BuildingType.SMITHY, level));
    }

    private double timber() throws Exception {
        return ((Number) JsonPath.read(mvc.perform(get("/api/villages/" + villageId).session(session))
                .andReturn().getResponse().getContentAsString(), "$.resources.timber")).doubleValue();
    }

    private ResultActions smithy() throws Exception {
        return mvc.perform(get("/api/villages/" + villageId + "/smithy").session(session)).andExpect(status().isOk());
    }

    private ResultActions research(String unit) throws Exception {
        return mvc.perform(post("/api/villages/" + villageId + "/smithy").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"unit\":\"" + unit + "\"}"));
    }

    private ResultActions recruit(String unit, int count) throws Exception {
        return mvc.perform(post("/api/villages/" + villageId + "/recruit").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"unit\":\"" + unit + "\",\"count\":" + count + "}"));
    }
}
