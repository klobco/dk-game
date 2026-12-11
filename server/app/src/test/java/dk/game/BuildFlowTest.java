package dk.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dk.game.event.GameWorker;
import dk.game.rules.BuildingType;
import dk.game.rules.Resources;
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
class BuildFlowTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    MockMvc mvc;

    @Autowired
    TestSupport.MutableClock clock;

    @Autowired
    GameWorker worker;

    @Autowired
    VillageRepository villages;

    @Autowired
    TransactionTemplate tx;

    MockHttpSession session;
    int villageId;

    @BeforeEach
    void newPlayer() throws Exception {
        int n = SEQ.incrementAndGet();
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"builder" + n + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"Builder " + n + "x" + (System.nanoTime() % 100000) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        villageId = JsonPath.read(joined.getResponse().getContentAsString(), "$.villages[0].id");
    }

    @Test
    void upgradeFinishesAfterBuildTimeAndProductionRises() throws Exception {
        // Sawmill 2 costs 63/77/50 (each resource has its own growth) and takes 900 * 1.18 * 1.2^-13 * 0.95 (Keep 1) = 94 s.
        build("sawmill")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resources.timber").value(437.0))
                .andExpect(jsonPath("$.resources.stone").value(423.0))
                .andExpect(jsonPath("$.buildQueue.length()").value(1))
                .andExpect(jsonPath("$.buildQueue[0].targetLevel").value(2))
                .andExpect(jsonPath("$.buildings[?(@.key == 'sawmill')].level").value(1))
                .andExpect(jsonPath("$.buildings[?(@.key == 'sawmill')].queuedLevel").value(2));

        clock.advance(Duration.ofSeconds(93));
        village().andExpect(jsonPath("$.buildings[?(@.key == 'sawmill')].level").value(1));

        clock.advance(Duration.ofSeconds(1));
        village()
                .andExpect(jsonPath("$.buildings[?(@.key == 'sawmill')].level").value(2))
                .andExpect(jsonPath("$.buildQueue.length()").value(0))
                .andExpect(jsonPath("$.productionPerHour.timber").value(34.89))
                // 437 + 30/h * 94 s = 437.8, shown rounded down
                .andExpect(jsonPath("$.resources.timber").value(437.0));
    }

    @Test
    void ordersQueueOneAfterAnotherUpToTheQueueSize() throws Exception {
        MvcResult first = build("sawmill").andReturn();
        String firstFinish = JsonPath.read(first.getResponse().getContentAsString(), "$.buildQueue[0].finishesAt");

        build("quarry")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.buildQueue.length()").value(2))
                .andExpect(jsonPath("$.buildQueue[1].startsAt").value(firstFinish))
                .andExpect(jsonPath("$.buildings[?(@.key == 'mine')].blockedBy").value("queue_full"));

        build("mine")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("queue_full"));
    }

    @Test
    void sameBuildingCanBeQueuedTwice() throws Exception {
        build("sawmill").andExpect(status().isOk());
        build("sawmill")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.buildQueue[1].targetLevel").value(3))
                .andExpect(jsonPath("$.buildings[?(@.key == 'sawmill')].queuedLevel").value(3));
    }

    @Test
    void cancellingTheLastOrderRefundsItInFull() throws Exception {
        MvcResult afterFirst = build("sawmill").andReturn();
        MvcResult afterSecond = build("quarry").andReturn();
        long firstId = ((Number) JsonPath.read(afterFirst.getResponse().getContentAsString(), "$.buildQueue[0].id")).longValue();
        long secondId = ((Number) JsonPath.read(afterSecond.getResponse().getContentAsString(), "$.buildQueue[1].id")).longValue();

        mvc.perform(delete("/api/villages/" + villageId + "/build/" + firstId).session(session).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("can_only_cancel_last"));

        mvc.perform(delete("/api/villages/" + villageId + "/build/" + secondId).session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.buildQueue.length()").value(1))
                .andExpect(jsonPath("$.resources.timber").value(437.0))
                .andExpect(jsonPath("$.resources.stone").value(423.0));
    }

    @Test
    void rulesAreEnforcedOnTheServer() throws Exception {
        build("stables")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("requirements_not_met"));
        build("dragon_lair")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unknown_building"));

        tx.executeWithoutResult(s -> {
            Village v = villages.findById((long) villageId).orElseThrow();
            v.setResources(Resources.of(10, 10, 10), clock.instant());
        });
        build("sawmill")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("not_enough_resources"));
    }

    @Test
    void workerFinishesBuildingsWhenNobodyIsLooking() throws Exception {
        build("mine").andExpect(status().isOk());
        clock.advance(Duration.ofHours(1));

        int applied = 0;
        for (int n = worker.runOnce(); n > 0; n = worker.runOnce()) {
            applied += n;
        }
        assertThat(applied).isGreaterThanOrEqualTo(1);

        Integer level = tx.execute(s -> villages.findById((long) villageId).orElseThrow().level(BuildingType.MINE));
        assertThat(level).isEqualTo(2);
    }

    @Test
    void otherPlayersCannotBuildInYourVillage() throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"intruder" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andReturn();
        MockHttpSession intruder = (MockHttpSession) reg.getRequest().getSession(false);
        mvc.perform(post("/api/villages/" + villageId + "/build").session(intruder).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"building\":\"sawmill\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void buildingScreenShowsEffectAndNextLevels() throws Exception {
        build("sawmill").andExpect(status().isOk());
        mvc.perform(get("/api/villages/" + villageId + "/buildings/sawmill").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effect").value("production_per_hour"))
                .andExpect(jsonPath("$.level").value(1))
                .andExpect(jsonPath("$.queuedLevel").value(2))
                .andExpect(jsonPath("$.currentValue").value(30.0))
                .andExpect(jsonPath("$.next.level").value(3))
                .andExpect(jsonPath("$.next.value").value(org.hamcrest.Matchers.greaterThan(30.0)));
        mvc.perform(get("/api/villages/" + villageId + "/buildings/granary").session(session))
                .andExpect(jsonPath("$.effect").value("population_cap"))
                .andExpect(jsonPath("$.currentValue").value(240.0));
        village().andExpect(jsonPath("$.population.buildings").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.population.units").value(0));
        mvc.perform(get("/api/villages/" + villageId + "/buildings/tower").session(session))
                .andExpect(status().isBadRequest());
    }

    private ResultActions build(String building) throws Exception {
        return mvc.perform(post("/api/villages/" + villageId + "/build").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"building\":\"" + building + "\"}"));
    }

    private ResultActions village() throws Exception {
        return mvc.perform(get("/api/villages/" + villageId).session(session)).andExpect(status().isOk());
    }
}
