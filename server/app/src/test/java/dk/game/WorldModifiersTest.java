package dk.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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

/** World settings are multipliers on the balance data: speed x each setting's own modifier. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class WorldModifiersTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void modifiersScaleTheirOwnPartOfTheGame() throws Exception {
        Long worldId = jdbc.queryForObject("""
                insert into worlds (name, speed, map_size, config_version, unit_speed, recruit_speed, build_speed,
                                    production_speed, beginner_protection_hours)
                values ('Fast world', 2, 200, 'default-1', 0.8, 0.5, 2, 1.5, 0) returning id""", Long.class);

        String normal = village(1L);
        String fast = village(worldId);

        // Units move at speed x unit_speed = 1.6, so 18 minutes per tile become 11.25.
        double minutes = JsonPath.<java.util.List<Number>>read(fast, "$.units[?(@.key == 'shieldbearer')].minutesPerTile").get(0).doubleValue();
        assertThat(minutes).isEqualTo(18 / 1.6);
        // Recruiting at speed x recruit_speed = 1: the same as on a speed 1 world.
        Number recruitNormal = JsonPath.<java.util.List<Number>>read(normal, "$.units[?(@.key == 'shieldbearer')].recruitMillis").get(0);
        Number recruitFast = JsonPath.<java.util.List<Number>>read(fast, "$.units[?(@.key == 'shieldbearer')].recruitMillis").get(0);
        assertThat(recruitFast.longValue()).isEqualTo(recruitNormal.longValue());
        // Building at speed x build_speed = 4.
        long buildNormal = JsonPath.<java.util.List<Number>>read(normal, "$.buildings[?(@.key == 'sawmill')].nextBuildSeconds").get(0).longValue();
        long buildFast = JsonPath.<java.util.List<Number>>read(fast, "$.buildings[?(@.key == 'sawmill')].nextBuildSeconds").get(0).longValue();
        assertThat(buildFast).isBetween(buildNormal / 4 - 1, buildNormal / 4 + 1);
        // Production at speed x production_speed = 3.
        double timberNormal = JsonPath.<Number>read(normal, "$.productionPerHour.timber").doubleValue();
        double timberFast = JsonPath.<Number>read(fast, "$.productionPerHour.timber").doubleValue();
        assertThat(timberFast).isEqualTo(timberNormal * 3);
        // No beginner protection on this world.
        assertThat(JsonPath.<Object>read(fast, "$.protectedUntil")).isNull();
    }

    private String village(long worldId) throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mod" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/" + worldId + "/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"Mod" + (System.nanoTime() % 1_000_000) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        int villageId = JsonPath.read(joined.getResponse().getContentAsString(), "$.villages[0].id");
        jdbc.update("insert into village_buildings values (?, 'BARRACKS', 1)", villageId);
        return mvc.perform(get("/api/villages/" + villageId).session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }
}
