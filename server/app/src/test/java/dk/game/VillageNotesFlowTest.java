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
class VillageNotesFlowTest {

    @Autowired
    MockMvc mvc;

    record P(MockHttpSession session, long villageId) {
    }

    @Test
    void ownerKeepsNotesOthersCannotSeeThem() throws Exception {
        P a = player();
        P b = player();

        notes(a, a.villageId()).andExpect(status().isOk()).andExpect(jsonPath("$.body").value(""));
        save(a, a.villageId(), "  Farm the grey village at 12|40  ").andExpect(status().isOk())
                .andExpect(jsonPath("$.body").value("Farm the grey village at 12|40"));
        notes(a, a.villageId()).andExpect(jsonPath("$.body").value("Farm the grey village at 12|40"));
        save(a, a.villageId(), "second").andExpect(jsonPath("$.body").value("second"));

        // Another player's village is unknown to them, for reading and writing.
        notes(b, a.villageId()).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("village_not_found"));
        save(b, a.villageId(), "mine").andExpect(status().isNotFound());

        save(a, a.villageId(), "x".repeat(5001)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("notes_too_long"));
        save(a, a.villageId(), "").andExpect(jsonPath("$.body").value(""));
        notes(a, a.villageId()).andExpect(jsonPath("$.body").value(""));
    }

    private ResultActions notes(P p, long villageId) throws Exception {
        return mvc.perform(get("/api/villages/" + villageId + "/notes").session(p.session()));
    }

    private ResultActions save(P p, long villageId, String body) throws Exception {
        return mvc.perform(put("/api/villages/" + villageId + "/notes").session(p.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"" + body + "\"}"));
    }

    private P player() throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"notes" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerName\":\"Notes" + (System.nanoTime() % 100000) + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        return new P(session, ((Number) JsonPath.read(joined.getResponse().getContentAsString(), "$.villages[0].id")).longValue());
    }
}
