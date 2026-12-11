package dk.game;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class TribeFlowTest {

    @Autowired
    MockMvc mvc;

    record P(MockHttpSession session, long villageId, long playerId, String name) {
    }

    @Test
    void foundInviteApplyAndRoles() throws Exception {
        P founder = player("Founder");
        P second = player("Second");
        P third = player("Third");
        String tag = "T" + (System.nanoTime() % 10000);

        // Bad names and tags are refused; a good one founds the tribe with its founder.
        call(founder, post("/api/worlds/1/tribes"), "{\"name\":\"ab\",\"tag\":\"X\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("tribe_name_invalid"));
        call(founder, post("/api/worlds/1/tribes"), "{\"name\":\"Good name\",\"tag\":\"has space\"}")
                .andExpect(jsonPath("$.code").value("tribe_tag_invalid"));
        String home = call(founder, post("/api/worlds/1/tribes"), "{\"name\":\"Iron Hand " + tag + "\",\"tag\":\"" + tag + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("FOUNDER"))
                .andExpect(jsonPath("$.permissions.length()").value(4))
                .andExpect(jsonPath("$.members.length()").value(1))
                .andExpect(jsonPath("$.events[0].kind").value("founded"))
                .andReturn().getResponse().getContentAsString();
        long tribeId = ((Number) JsonPath.read(home, "$.tribe.id")).longValue();
        call(second, post("/api/worlds/1/tribes"), "{\"name\":\"Other\",\"tag\":\"" + tag.toLowerCase() + "\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("tribe_tag_taken"));

        // An invite shows for the player and on their village; accepting makes them a recruit.
        call(founder, post("/api/worlds/1/tribe/invites"), "{\"name\":\"" + second.name() + "\"}")
                .andExpect(jsonPath("$.invites[0].playerName").value(second.name()));
        call(founder, post("/api/worlds/1/tribe/invites"), "{\"name\":\"" + second.name() + "\"}")
                .andExpect(jsonPath("$.code").value("already_invited"));
        mvc.perform(get("/api/villages/" + second.villageId()).session(second.session()))
                .andExpect(jsonPath("$.tribeNotices").value(1));
        mvc.perform(get("/api/worlds/1/tribe").session(second.session()))
                .andExpect(jsonPath("$.tribe").doesNotExist())
                .andExpect(jsonPath("$.myInvites[0].tribeId").value(tribeId));
        call(second, post("/api/worlds/1/tribe-invites/" + tribeId + "/accept"), "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RECRUIT"))
                .andExpect(jsonPath("$.permissions.length()").value(0))
                .andExpect(jsonPath("$.invites.length()").value(0));

        // Recruits can't invite or manage.
        call(second, post("/api/worlds/1/tribe/invites"), "{\"name\":\"" + third.name() + "\"}")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("tribe_forbidden"));
        call(second, put("/api/worlds/1/tribe/members/" + founder.playerId() + "/role"), "{\"role\":\"RECRUIT\"}")
                .andExpect(status().isForbidden());

        // A third player applies from the tribe's page; a trusted member accepts.
        mvc.perform(get("/api/worlds/1/tribes/" + tribeId).session(third.session()))
                .andExpect(jsonPath("$.canApply").value(true))
                .andExpect(jsonPath("$.members.length()").value(2));
        call(third, post("/api/worlds/1/tribes/" + tribeId + "/application"), "{\"text\":\"Let me in\"}")
                .andExpect(jsonPath("$.applied").value(true)).andExpect(jsonPath("$.canApply").value(false));
        call(founder, put("/api/worlds/1/tribe/members/" + second.playerId() + "/role"), "{\"role\":\"TRUSTED\"}")
                .andExpect(jsonPath("$.events[0].kind").value("role_changed"));
        mvc.perform(get("/api/worlds/1/tribe").session(second.session()))
                .andExpect(jsonPath("$.applications[0].text").value("Let me in"));
        call(second, post("/api/worlds/1/tribe/applications/" + third.playerId() + "/accept"), "")
                .andExpect(jsonPath("$.members.length()").value(3));

        // Trusted can't remove anyone; the founder can remove members below them.
        call(second, delete("/api/worlds/1/tribe/members/" + third.playerId()), "")
                .andExpect(status().isForbidden());
        call(founder, put("/api/worlds/1/tribe/members/" + third.playerId() + "/role"), "{\"role\":\"LEADER\"}")
                .andExpect(status().isOk());
        // A leader can't touch another leader or the founder.
        call(third, put("/api/worlds/1/tribe/members/" + founder.playerId() + "/role"), "{\"role\":\"MEMBER\"}")
                .andExpect(status().isForbidden());
        call(third, delete("/api/worlds/1/tribe/members/" + second.playerId()), "")
                .andExpect(jsonPath("$.members.length()").value(2));
        call(third, delete("/api/worlds/1/tribe"), "").andExpect(status().isForbidden());

        // The founder can't just leave, but can hand over the founder role and then leave.
        call(founder, post("/api/worlds/1/tribe/leave"), "")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("founder_must_hand_over"));
        call(founder, put("/api/worlds/1/tribe/members/" + third.playerId() + "/role"), "{\"role\":\"FOUNDER\"}")
                .andExpect(jsonPath("$.role").value("LEADER"));
        call(founder, post("/api/worlds/1/tribe/leave"), "").andExpect(jsonPath("$.tribe").doesNotExist());

        // Profiles, tags in messages and the tribe ranking know the tribe.
        mvc.perform(get("/api/worlds/1/players/" + third.playerId()).session(founder.session()))
                .andExpect(jsonPath("$.tribe.tag").value(tag));
        call(founder, post("/api/worlds/1/resolve-tags"), "{\"coords\":[],\"players\":[],\"tribes\":[\"" + tag.toLowerCase() + "\"]}")
                .andExpect(jsonPath("$.tribes['" + tag.toLowerCase() + "'].id").value(tribeId));
        mvc.perform(get("/api/worlds/1/tribe-ranking").session(founder.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mine").doesNotExist());

        // The last one out dissolves it.
        call(third, delete("/api/worlds/1/tribe"), "").andExpect(jsonPath("$.tribe").doesNotExist());
        mvc.perform(get("/api/worlds/1/tribes/" + tribeId).session(third.session())).andExpect(status().isNotFound());
    }

    private ResultActions call(P p, MockHttpServletRequestBuilder req, String body) throws Exception {
        req = req.session(p.session()).with(csrf());
        if (!body.isEmpty()) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(req);
    }

    private P player(String prefix) throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"tribe" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);
        String name = prefix + " " + (System.nanoTime() % 100000);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerName\":\"" + name + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String body = joined.getResponse().getContentAsString();
        return new P(session, ((Number) JsonPath.read(body, "$.villages[0].id")).longValue(),
                ((Number) JsonPath.read(body, "$.playerId")).longValue(), name);
    }
}
