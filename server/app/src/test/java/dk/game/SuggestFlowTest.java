package dk.game;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class SuggestFlowTest {

    @Autowired
    MockMvc mvc;

    record P(MockHttpSession session, long villageId, int x, int y, long playerId, String name) {
    }

    @Test
    void suggestsPlayersVillagesAndTribes() throws Exception {
        String tag = "Q" + (System.nanoTime() % 10000);
        P a = player("Zorbix" + tag);
        P b = player("Zorbix" + tag + "Two");
        P c = player("Other" + tag);

        // Players: contains the text, prefix first, never the one asking.
        suggest(c, "player", "zorbix" + tag.toLowerCase())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value(a.name()))
                .andExpect(jsonPath("$[1].name").value(b.name()));
        suggest(a, "player", "bix" + tag)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(b.playerId()));
        // Too short, or LIKE wildcards typed literally, find nothing.
        suggest(a, "player", "z").andExpect(jsonPath("$.length()").value(0));
        suggest(a, "player", "%%%").andExpect(jsonPath("$.length()").value(0));

        // Villages: by owner name, or by coordinates.
        suggest(c, "village", a.name())
                .andExpect(jsonPath("$[0].id").value(a.villageId()))
                .andExpect(jsonPath("$[0].x").value(a.x()))
                .andExpect(jsonPath("$[0].playerName").value(a.name()));
        suggest(c, "village", b.x() + "|" + b.y())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(b.villageId()));

        // Tribes: by tag or name.
        mvc.perform(post("/api/worlds/1/tribes").session(a.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Suggest " + tag + "\",\"tag\":\"" + tag + "\"}"))
                .andExpect(status().is2xxSuccessful());
        suggest(c, "tribe", tag)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].tag").value(tag));
        suggest(c, "player", a.name()).andExpect(jsonPath("$[0].tag").value(tag));

        suggest(c, "spaceship", "abc").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_suggest_kind"));
    }

    private ResultActions suggest(P p, String kind, String q) throws Exception {
        return mvc.perform(get("/api/worlds/1/suggest").param("kind", kind).param("q", q)
                .param("x", String.valueOf(p.x())).param("y", String.valueOf(p.y())).session(p.session()));
    }

    private P player(String name) throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"sug" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerName\":\"" + name + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String body = joined.getResponse().getContentAsString();
        return new P(session, ((Number) JsonPath.read(body, "$.villages[0].id")).longValue(),
                JsonPath.read(body, "$.villages[0].x"), JsonPath.read(body, "$.villages[0].y"),
                ((Number) JsonPath.read(body, "$.playerId")).longValue(), name);
    }
}
