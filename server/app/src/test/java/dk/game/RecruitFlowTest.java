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
import java.util.List;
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
class RecruitFlowTest {

    /** Shieldbearer at Barracks 1 on a speed 1 world. */
    private static final Duration SHIELDBEARER = Duration.ofSeconds(540);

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
                        .content("{\"email\":\"recruiter" + n + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"Recruiter " + n + "x" + (System.nanoTime() % 100000) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        villageId = JsonPath.read(joined.getResponse().getContentAsString(), "$.villages[0].id");
        tx.executeWithoutResult(s -> {
            Village v = villages.findById((long) villageId).orElseThrow();
            v.setLevel(BuildingType.BARRACKS, 1);
            v.setLevel(BuildingType.GRANARY, 20);
            v.setLevel(BuildingType.STOREHOUSE, 20);
            v.setResources(Resources.of(10_000, 10_000, 10_000), clock.instant());
        });
    }

    @Test
    void unitsFinishOneByOneAndAreReadyAtOnce() throws Exception {
        // Martin's example: 100 units, after 9 unit times 9 are ready, not 0 until the whole batch is done.
        recruit("shieldbearer", 100)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recruitQueue.length()").value(1))
                .andExpect(jsonPath("$.recruitQueue[0].perUnitMillis").value(540_000))
                .andExpect(unit("shieldbearer", "home", 0))
                .andExpect(unit("shieldbearer", "training", 100))
                .andExpect(jsonPath("$.resources.timber").value(7000.0));

        clock.advance(SHIELDBEARER.multipliedBy(9));
        village()
                .andExpect(unit("shieldbearer", "home", 9))
                .andExpect(unit("shieldbearer", "training", 91))
                .andExpect(jsonPath("$.recruitQueue[0].done").value(9));

        clock.advance(SHIELDBEARER.minusSeconds(1));
        village().andExpect(unit("shieldbearer", "home", 9));

        clock.advance(Duration.ofSeconds(1));
        village().andExpect(unit("shieldbearer", "home", 10));

        clock.advance(SHIELDBEARER.multipliedBy(90));
        village()
                .andExpect(unit("shieldbearer", "home", 100))
                .andExpect(unit("shieldbearer", "training", 0))
                .andExpect(jsonPath("$.recruitQueue.length()").value(0));

        Long home = tx.execute(s -> villages.findById((long) villageId).orElseThrow()
                .units(dk.game.rules.UnitType.SHIELDBEARER));
        assertThat(home).isEqualTo(100);
    }

    @Test
    void batchesInOneBuildingRunOneAfterAnotherButBuildingsRunSideBySide() throws Exception {
        tx.executeWithoutResult(s -> {
            Village v = villages.findById((long) villageId).orElseThrow();
            v.setLevel(BuildingType.STABLES, 1);
            v.setTech(UnitType.SCOUT, 1);
        });

        MvcResult first = recruit("shieldbearer", 10).andExpect(status().isOk()).andReturn();
        String firstFinish = JsonPath.read(first.getResponse().getContentAsString(), "$.recruitQueue[0].finishesAt");
        String now = JsonPath.read(first.getResponse().getContentAsString(), "$.serverTime");

        MvcResult second = recruit("pikeman", 5)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recruitQueue.length()").value(2))
                .andReturn();
        List<String> pikeStarts = JsonPath.read(second.getResponse().getContentAsString(),
                "$.recruitQueue[?(@.unit == 'pikeman')].startsAt");
        assertThat(pikeStarts).containsExactly(firstFinish);

        MvcResult third = recruit("scout", 2).andExpect(status().isOk()).andReturn();
        List<String> scoutStarts = JsonPath.read(third.getResponse().getContentAsString(),
                "$.recruitQueue[?(@.unit == 'scout')].startsAt");
        assertThat(scoutStarts).containsExactly(now);
    }

    @Test
    void cancellingRefundsUnitsNotYetFinished() throws Exception {
        MvcResult first = recruit("shieldbearer", 10).andReturn();
        long firstId = ((Number) JsonPath.read(first.getResponse().getContentAsString(), "$.recruitQueue[0].id")).longValue();
        MvcResult second = recruit("pikeman", 4).andReturn();
        List<Number> pikeIds = JsonPath.read(second.getResponse().getContentAsString(),
                "$.recruitQueue[?(@.unit == 'pikeman')].id");

        mvc.perform(delete("/api/villages/" + villageId + "/recruit/" + firstId).session(session).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("can_only_cancel_last"));
        mvc.perform(delete("/api/villages/" + villageId + "/recruit/" + pikeIds.getFirst()).session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recruitQueue.length()").value(1));

        clock.advance(SHIELDBEARER.multipliedBy(3));
        double before = ((Number) JsonPath.read(village().andReturn().getResponse().getContentAsString(),
                "$.resources.timber")).doubleValue();

        // 7 of 10 are not finished: 7 * 30 timber back. The 3 finished stay.
        mvc.perform(delete("/api/villages/" + villageId + "/recruit/" + firstId).session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recruitQueue.length()").value(0))
                .andExpect(unit("shieldbearer", "home", 3))
                .andExpect(jsonPath("$.resources.timber").value(before + 7 * 30));

        mvc.perform(delete("/api/villages/" + villageId + "/recruit/" + firstId).session(session).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("recruit_order_not_found"));
    }

    @Test
    void unitsInTrainingUsePopulation() throws Exception {
        long used = ((Number) JsonPath.read(village().andReturn().getResponse().getContentAsString(),
                "$.population.used")).longValue();
        recruit("shieldbearer", 30).andExpect(jsonPath("$.population.used").value(used + 30));
    }

    @Test
    void rulesAreEnforcedOnTheServer() throws Exception {
        recruit("marauder", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("building_too_low"));
        village().andExpect(unit("marauder", "blockedBy", "building_too_low"));
        recruit("scout", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("building_too_low"));
        recruit("dragon", 1)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unknown_unit"));
        recruit("shieldbearer", 0)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_count"));
        recruit("shieldbearer", 300)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("not_enough_resources"));

        tx.executeWithoutResult(s -> villages.findById((long) villageId).orElseThrow()
                .setLevel(BuildingType.GRANARY, 1));
        recruit("shieldbearer", 300)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("not_enough_population"));
    }

    @Test
    void otherPlayersCannotRecruitInYourVillage() throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"intruder" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andReturn();
        MockHttpSession intruder = (MockHttpSession) reg.getRequest().getSession(false);
        mvc.perform(post("/api/villages/" + villageId + "/recruit").session(intruder).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"unit\":\"shieldbearer\",\"count\":1}"))
                .andExpect(status().isNotFound());
    }

    private ResultActions recruit(String unit, int count) throws Exception {
        return mvc.perform(post("/api/villages/" + villageId + "/recruit").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"unit\":\"" + unit + "\",\"count\":" + count + "}"));
    }

    private ResultActions village() throws Exception {
        return mvc.perform(get("/api/villages/" + villageId).session(session)).andExpect(status().isOk());
    }

    private static org.springframework.test.web.servlet.ResultMatcher unit(String key, String field, Object value) {
        return jsonPath("$.units[?(@.key == '" + key + "')]." + field).value(value);
    }
}
