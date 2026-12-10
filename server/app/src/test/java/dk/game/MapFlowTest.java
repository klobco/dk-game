package dk.game;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class MapFlowTest {

    @Autowired
    MockMvc mvc;

    record Joined(MockHttpSession session, int villageId, int x, int y, String name) {
    }

    @Test
    void mapShowsOwnAndOtherVillagesAround() throws Exception {
        Joined me = join("Mapper");
        Joined other = join("Neighbour");

        mvc.perform(get("/api/worlds/1/map").param("x", "" + me.x()).param("y", "" + me.y()).param("radius", "15")
                        .session(me.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mapSize").value(500))
                .andExpect(jsonPath("$.villages[?(@.id == " + me.villageId() + ")].own").value(true))
                .andExpect(jsonPath("$.villages[?(@.id == " + me.villageId() + ")].playerName").value(me.name()));

        // The neighbour spawned near the centre too; look around their village.
        mvc.perform(get("/api/worlds/1/map").param("x", "" + other.x()).param("y", "" + other.y()).param("radius", "1")
                        .session(me.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.villages[?(@.id == " + other.villageId() + ")].own").value(false))
                .andExpect(jsonPath("$.villages[?(@.id == " + other.villageId() + ")].playerName").value(other.name()));
    }

    @Test
    void minimapShowsVillagesAsColouredDots() throws Exception {
        Joined me = join("Minimapper");
        Joined other = join("MiniNeighbour");
        String mine = "[" + me.x() + "," + me.y() + ",1]";
        String theirs = "[" + other.x() + "," + other.y() + ",2]";
        String body = mvc.perform(get("/api/worlds/1/minimap").param("x", "" + me.x()).param("y", "" + me.y())
                        .param("radius", "50").session(me.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.radius").value(50))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(body.replace(" ", "")).contains(mine).contains(theirs);
        mvc.perform(get("/api/worlds/1/minimap").param("x", "250").param("y", "250").param("radius", "61")
                        .session(me.session()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_radius"));
    }

    @Test
    void playerProfileShowsRankPointsAndVillages() throws Exception {
        Joined me = join("Viewer");
        Joined other = join("Profiled");
        String body = mvc.perform(get("/api/worlds/1/map").param("x", "" + other.x()).param("y", "" + other.y())
                        .param("radius", "1").session(me.session()))
                .andReturn().getResponse().getContentAsString();
        long playerId = com.jayway.jsonpath.JsonPath.<List<Number>>read(body,
                "$.villages[?(@.id == " + other.villageId() + ")].playerId").getFirst().longValue();
        mvc.perform(get("/api/worlds/1/players/" + playerId).session(me.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(other.name()))
                .andExpect(jsonPath("$.own").value(false))
                .andExpect(jsonPath("$.rank").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.villageCount").value(1))
                .andExpect(jsonPath("$.villages[0].id").value(other.villageId()))
                .andExpect(jsonPath("$.villages[0].x").value(other.x()));
        mvc.perform(get("/api/worlds/1/players/999999999").session(me.session()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("player_not_found"));
    }

    @Test
    void radiusIsLimitedAndOnlyPlayersOfTheWorldCanLook() throws Exception {
        Joined me = join("Limiter");
        mvc.perform(get("/api/worlds/1/map").param("x", "250").param("y", "250").param("radius", "16")
                        .session(me.session()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_radius"));
        mvc.perform(get("/api/worlds/1/map").param("x", "abc").param("y", "250").session(me.session()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_input"));

        MockHttpSession outsider = register();
        mvc.perform(get("/api/worlds/1/map").param("x", "250").param("y", "250").session(outsider))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_joined"));
    }

    private MockHttpSession register() throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"map" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        return (MockHttpSession) reg.getRequest().getSession(false);
    }

    private Joined join(String prefix) throws Exception {
        MockHttpSession session = register();
        String name = prefix + " " + (System.nanoTime() % 100000);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerName\":\"" + name + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String body = joined.getResponse().getContentAsString();
        return new Joined(session, JsonPath.read(body, "$.villages[0].id"), JsonPath.read(body, "$.villages[0].x"),
                JsonPath.read(body, "$.villages[0].y"), name);
    }
}
