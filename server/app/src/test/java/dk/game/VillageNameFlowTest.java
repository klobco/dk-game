package dk.game;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
class VillageNameFlowTest {

    @Autowired
    MockMvc mvc;

    record P(MockHttpSession session, long villageId) {
    }

    @Test
    void ownerRenamesVillageNamesNeedNotBeUnique() throws Exception {
        P a = player();
        P b = player();

        rename(a, a.villageId(), "  001   North  ").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("001 North"));
        mvc.perform(get("/api/villages/" + a.villageId()).session(a.session())).andExpect(jsonPath("$.name").value("001 North"));

        // Two villages may share a name.
        rename(a, a.villageId(), "001").andExpect(status().isOk()).andExpect(jsonPath("$.name").value("001"));
        rename(b, b.villageId(), "001").andExpect(status().isOk()).andExpect(jsonPath("$.name").value("001"));

        // Both show up in suggestions, told apart by their coordinates.
        mvc.perform(get("/api/worlds/1/suggest").param("kind", "village").param("q", "001").session(a.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + a.villageId() + ")].name").value("001"))
                .andExpect(jsonPath("$[?(@.id == " + b.villageId() + ")].name").value("001"));

        rename(a, a.villageId(), "   ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("village_name_empty"));
        rename(a, a.villageId(), null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("village_name_empty"));
        rename(a, a.villageId(), "x".repeat(33)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("village_name_too_long"));
        rename(a, a.villageId(), "ž".repeat(32)).andExpect(status().isOk());
        rename(a, a.villageId(), "bad\u200bname").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("village_name_invalid"));
        rename(a, a.villageId(), "two\nlines").andExpect(status().isOk()).andExpect(jsonPath("$.name").value("two lines"));

        // Someone else's village is unknown to them.
        rename(b, a.villageId(), "mine").andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("village_not_found"));
    }

    private ResultActions rename(P p, long villageId, String name) throws Exception {
        String body = name == null ? "{\"name\":null}"
                : "{\"name\":\"" + name.replace("\n", "\\n").replace("\u200b", "\\u200b") + "\"}";
        return mvc.perform(put("/api/villages/" + villageId + "/name").session(p.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private P player() throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"vname" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerName\":\"Vn" + (System.nanoTime() % 1000000) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        return new P(session, ((Number) JsonPath.read(joined.getResponse().getContentAsString(), "$.villages[0].id")).longValue());
    }
}
