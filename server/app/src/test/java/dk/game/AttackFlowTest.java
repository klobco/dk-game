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
import dk.game.rules.UnitType;
import dk.game.village.Village;
import dk.game.village.VillageRepository;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class AttackFlowTest {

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
    GameWorker worker;

    record P(MockHttpSession session, long villageId, int x, int y, long playerId) {
    }

    @Test
    void winningAttackKillsDefendersLootsAndComesHome() throws Exception {
        P a = player("Raider", false);
        P b = player("Victim", false);
        give(a, Map.of(UnitType.MARAUDER, 100L));
        give(b, Map.of(UnitType.SHIELDBEARER, 10L));
        setResources(b, Resources.of(400, 400, 400));
        setResources(a, Resources.of(0, 0, 0));

        MvcResult sent = send(a, "attack", b, Map.of("marauder", 100L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.units[?(@.key == 'marauder')].home").value(0))
                .andExpect(jsonPath("$.movements[0].direction").value("outgoing"))
                .andExpect(jsonPath("$.movements[0].kind").value("attack"))
                .andExpect(jsonPath("$.movements[0].to.id").value(b.villageId()))
                // away troops still use population: 100 marauders
                .andReturn();
        Duration travel = travel(sent, 0);

        village(b)
                .andExpect(jsonPath("$.movements[0].direction").value("incoming"))
                .andExpect(jsonPath("$.movements[0].units").doesNotExist());

        clock.advance(travel);
        // 100 marauders (4500) beat 10 shieldbearers (200); (200/4500)^1.5 = 0.9% -> 1 lost.
        village(b)
                .andExpect(jsonPath("$.units[?(@.key == 'shieldbearer')].home").value(0))
                .andExpect(jsonPath("$.movements.length()").value(0))
                .andExpect(jsonPath("$.unreadReports").value(1));

        MvcResult attacker = village(a)
                .andExpect(jsonPath("$.movements[0].direction").value("returning"))
                .andExpect(jsonPath("$.movements[0].units.marauder").value(99))
                // 99 marauders carry 1485, but only what B had is taken (plus a little production)
                .andExpect(jsonPath("$.movements[0].loot.timber").value(org.hamcrest.Matchers.greaterThanOrEqualTo(400.0)))
                .andReturn();
        double timberBefore = ((Number) JsonPath.read(attacker.getResponse().getContentAsString(), "$.resources.timber")).doubleValue();
        Duration back = travel(attacker, 0);

        clock.advance(back);
        village(a)
                .andExpect(jsonPath("$.units[?(@.key == 'marauder')].home").value(99))
                .andExpect(jsonPath("$.movements.length()").value(0))
                .andExpect(jsonPath("$.resources.timber").value(org.hamcrest.Matchers.greaterThanOrEqualTo(timberBefore + 400)));

        mvc.perform(get("/api/worlds/1/reports").session(a.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kind").value("attack_won"))
                .andExpect(jsonPath("$[0].data.attackerLost.marauder").value(1))
                .andExpect(jsonPath("$[0].data.defenderUnits.shieldbearer").value(10));
        MvcResult list = mvc.perform(get("/api/worlds/1/reports").session(b.session()))
                .andExpect(jsonPath("$[0].kind").value("defense_lost"))
                .andExpect(jsonPath("$[0].read").value(false))
                .andReturn();
        long reportId = ((Number) JsonPath.read(list.getResponse().getContentAsString(), "$[0].id")).longValue();
        mvc.perform(get("/api/reports/" + reportId).session(b.session()))
                .andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.data.attacker.id").value(a.villageId()));
        mvc.perform(get("/api/reports/" + reportId).session(a.session()))
                .andExpect(status().isNotFound());
        village(b).andExpect(jsonPath("$.unreadReports").value(0));
    }

    @Test
    void lostAttackHidesDefendersAndNobodyComesBack() throws Exception {
        P a = player("Loser", false);
        P b = player("Wall", false);
        give(a, Map.of(UnitType.SHIELDBEARER, 5L));
        give(b, Map.of(UnitType.PIKEMAN, 50L));

        Duration travel = travel(send(a, "attack", b, Map.of("shieldbearer", 5L)).andReturn(), 0);
        clock.advance(travel);

        // The battle happens when the target village is brought up to date (by the worker or a visit).
        // 40 attack vs 750 defense: (40/750)^1.5 = 1.2% of 50 -> 1 pikeman lost
        village(b).andExpect(jsonPath("$.units[?(@.key == 'pikeman')].home").value(49));
        village(a)
                .andExpect(jsonPath("$.movements.length()").value(0))
                .andExpect(jsonPath("$.units[?(@.key == 'shieldbearer')].home").value(0));
        mvc.perform(get("/api/worlds/1/reports").session(a.session()))
                .andExpect(jsonPath("$[0].kind").value("attack_lost"))
                .andExpect(jsonPath("$[0].data.defenderUnits").doesNotExist());
    }

    @Test
    void supportDefendsTheHostAndCanBeCalledHome() throws Exception {
        P a = player("Helper", false);
        P b = player("Friend", false);
        P c = player("Bully", false);
        give(a, Map.of(UnitType.PIKEMAN, 20L));
        give(c, Map.of(UnitType.OUTRIDER, 10L));

        clock.advance(travel(send(a, "support", b, Map.of("pikeman", 20L)).andReturn(), 0));
        village(b).andExpect(jsonPath("$.stationedHere[0].village.id").value(a.villageId()))
                .andExpect(jsonPath("$.stationedHere[0].units.pikeman").value(20));
        // Both sides get a report: the sender that its troops arrived, the host that support came.
        mvc.perform(get("/api/worlds/1/reports").session(b.session()))
                .andExpect(jsonPath("$[0].kind").value("support_received"))
                .andExpect(jsonPath("$[0].data.units.pikeman").value(20))
                .andExpect(jsonPath("$[0].data.from.id").value(a.villageId()))
                .andExpect(jsonPath("$[0].data.from.playerId").value(a.playerId()));
        mvc.perform(get("/api/worlds/1/reports").session(a.session()))
                .andExpect(jsonPath("$[0].kind").value("support_arrived"));

        // 10 outriders (1200 cavalry attack) meet 20 support + 20 own pikemen (40 * 55 = 2200 vs cavalry).
        // Defenders win and lose (1200 / 2200)^1.5 = 40%: 8 of the 20 support pikemen.
        give(b, Map.of(UnitType.PIKEMAN, 20L));
        clock.advance(travel(send(c, "attack", b, Map.of("outrider", 10L)).andReturn(), 0));
        village(b);
        mvc.perform(get("/api/worlds/1/reports").session(b.session()))
                .andExpect(jsonPath("$[0].kind").value("defense_won"))
                .andExpect(jsonPath("$[0].data.defenderUnits.pikeman").value(40))
                .andExpect(jsonPath("$[0].data.defenderLost.pikeman").value(16));

        MvcResult helper = village(a)
                .andExpect(jsonPath("$.stationedAway[0].village.id").value(b.villageId()))
                .andReturn();
        long stationId = ((Number) JsonPath.read(helper.getResponse().getContentAsString(), "$.stationedAway[0].id")).longValue();
        long left = ((Number) JsonPath.read(helper.getResponse().getContentAsString(), "$.stationedAway[0].units.pikeman")).longValue();
        assertThat(left).isEqualTo(12);

        MvcResult recalled = mvc.perform(delete("/api/villages/" + a.villageId() + "/stations/" + stationId)
                        .session(a.session()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stationedAway.length()").value(0))
                .andExpect(jsonPath("$.movements[0].direction").value("returning"))
                .andReturn();
        clock.advance(travel(recalled, 0));
        village(a).andExpect(jsonPath("$.units[?(@.key == 'pikeman')].home").value((int) left));
    }

    @Test
    void siegeEnginesTearDownTheRampartAndTheTargetedBuilding() throws Exception {
        P a = player("Sieger", false);
        P b = player("Walled", false);
        tx.executeWithoutResult(s -> {
            Village v = villages.findById(b.villageId()).orElseThrow();
            v.setLevel(BuildingType.RAMPART, 5);
            v.setLevel(BuildingType.BARRACKS, 6);
        });
        give(a, Map.of(UnitType.MARAUDER, 300L, UnitType.RAM, 20L, UnitType.TREBUCHET, 12L));
        give(b, Map.of(UnitType.SHIELDBEARER, 5L));

        MvcResult sent = mvc.perform(post("/api/villages/" + a.villageId() + "/commands").session(a.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"attack\",\"x\":" + b.x() + ",\"y\":" + b.y()
                                + ",\"units\":{\"marauder\":300,\"ram\":20,\"trebuchet\":12},\"siegeTarget\":\"barracks\"}"))
                .andExpect(status().isOk()).andReturn();
        clock.advance(travel(sent, 0));
        village(b);

        // 20 rams: the defenders fought behind Rampart 0 (5 - 20 / 4); about 20 survivors tear down 2 levels.
        int rampart = tx.execute(s -> villages.findById(b.villageId()).orElseThrow().level(BuildingType.RAMPART));
        int barracks = tx.execute(s -> villages.findById(b.villageId()).orElseThrow().level(BuildingType.BARRACKS));
        assertThat(rampart).isEqualTo(3);
        assertThat(barracks).isEqualTo(4);
        String data = jdbc.queryForObject(
                "select data::text from reports where player_id = ? order by id desc limit 1", String.class, b.playerId());
        assertThat(data).contains("\"rampartInBattle\":0").contains("\"target\":\"barracks\"");
    }

    @Test
    void workerResolvesBattlesWhenNobodyIsLooking() throws Exception {
        P a = player("Night", false);
        P b = player("Sleeper", false);
        give(a, Map.of(UnitType.MARAUDER, 10L));
        give(b, Map.of(UnitType.SHIELDBEARER, 1L));
        clock.advance(travel(send(a, "attack", b, Map.of("marauder", 10L)).andReturn(), 0));

        int applied = 0;
        for (int n = worker.runOnce(); n > 0; n = worker.runOnce()) {
            applied += n;
        }
        assertThat(applied).isGreaterThanOrEqualTo(1);
        Long left = tx.execute(s -> villages.findById(b.villageId()).orElseThrow().units(UnitType.SHIELDBEARER));
        assertThat(left).isZero();
        Long reports = jdbc.queryForObject("select count(*) from reports where player_id = ?", Long.class, b.playerId());
        assertThat(reports).isEqualTo(1);
    }

    @Test
    void rulesAreEnforcedOnTheServer() throws Exception {
        P a = player("Checker", false);
        P b = player("Newbie", true);
        give(a, Map.of(UnitType.SHIELDBEARER, 5L));

        send(a, "attack", b, Map.of("shieldbearer", 6L)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("not_enough_units"));
        send(a, "attack", b, Map.of("shieldbearer", 0L)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("no_units"));
        send(a, "attack", b, Map.of("dragon", 1L)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unknown_unit"));
        send(a, "attack", a, Map.of("shieldbearer", 1L)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("cannot_target_self"));
        send(a, "attack", b, Map.of("shieldbearer", 1L)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("target_protected"));
        // Support to a protected player is fine.
        send(a, "support", b, Map.of("shieldbearer", 1L)).andExpect(status().isOk());
        mvc.perform(post("/api/villages/" + a.villageId() + "/commands").session(a.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"attack\",\"x\":-5,\"y\":-5,\"units\":{\"shieldbearer\":1}}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("target_not_found"));
    }

    @Test
    void attackingEndsYourOwnProtection() throws Exception {
        P a = player("Eager", true);
        P b = player("Target", false);
        give(a, Map.of(UnitType.SHIELDBEARER, 1L));
        send(a, "attack", b, Map.of("shieldbearer", 1L)).andExpect(status().isOk());
        Instant until = jdbc.queryForObject("select protected_until from players where id = ?", Instant.class, a.playerId());
        assertThat(until).isEqualTo(clock.instant());
    }

    // --- helpers ---

    private P player(String prefix, boolean keepProtection) throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"atk" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"" + prefix + " " + (System.nanoTime() % 100000) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String body = joined.getResponse().getContentAsString();
        long playerId = ((Number) JsonPath.read(body, "$.playerId")).longValue();
        if (!keepProtection) {
            jdbc.update("update players set protected_until = null where id = ?", playerId);
        }
        return new P(session, ((Number) JsonPath.read(body, "$.villages[0].id")).longValue(),
                JsonPath.read(body, "$.villages[0].x"), JsonPath.read(body, "$.villages[0].y"), playerId);
    }

    private void give(P p, Map<UnitType, Long> units) {
        tx.executeWithoutResult(s -> {
            Village v = villages.findById(p.villageId()).orElseThrow();
            units.forEach(v::addUnits);
        });
    }

    private void setResources(P p, Resources r) {
        tx.executeWithoutResult(s -> villages.findById(p.villageId()).orElseThrow().setResources(r, clock.instant()));
    }

    private ResultActions send(P from, String kind, P to, Map<String, Long> units) throws Exception {
        StringBuilder json = new StringBuilder();
        units.forEach((k, v) -> json.append(json.isEmpty() ? "" : ",").append('"').append(k).append("\":").append(v));
        return mvc.perform(post("/api/villages/" + from.villageId() + "/commands").session(from.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"" + kind + "\",\"x\":" + to.x() + ",\"y\":" + to.y() + ",\"units\":{" + json + "}}"));
    }

    private ResultActions village(P p) throws Exception {
        return mvc.perform(get("/api/villages/" + p.villageId()).session(p.session())).andExpect(status().isOk());
    }

    /** Time from the response's server time until movement {@code index} arrives. */
    private static Duration travel(MvcResult result, int index) throws Exception {
        String body = result.getResponse().getContentAsString();
        List<String> arrivals = JsonPath.read(body, "$.movements[*].arrivesAt");
        Instant now = Instant.parse(JsonPath.read(body, "$.serverTime"));
        return Duration.between(now, Instant.parse(arrivals.get(index)));
    }
}
