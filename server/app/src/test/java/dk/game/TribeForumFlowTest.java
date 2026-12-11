package dk.game;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class TribeForumFlowTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    TestSupport.MutableClock clock;

    record P(MockHttpSession session, long villageId, long playerId, String name) {
    }

    @Test
    void forumsFollowRoles() throws Exception {
        P leader = player("Chief");
        P recruit = player("Newbie");
        String tag = "F" + (System.nanoTime() % 10000);
        String home = call(leader, post("/api/worlds/1/tribes"), "{\"name\":\"Forum " + tag + "\",\"tag\":\"" + tag + "\"}")
                .andReturn().getResponse().getContentAsString();
        long tribeId = ((Number) JsonPath.read(home, "$.tribe.id")).longValue();
        call(leader, post("/api/worlds/1/tribe/invites"), "{\"name\":\"" + recruit.name() + "\"}");
        call(recruit, post("/api/worlds/1/tribe-invites/" + tribeId + "/accept"), "").andExpect(status().isOk());

        // The leader sees all three default forums; a recruit only the general one.
        String forums = mvc.perform(get("/api/worlds/1/tribe/forums").session(leader.session()))
                .andExpect(jsonPath("$.forums.length()").value(3))
                .andExpect(jsonPath("$.canManage").value(true))
                .andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(forums, "$.forums[*].id");
        long general = ids.get(0);
        long hidden = ids.get(2);
        mvc.perform(get("/api/worlds/1/tribe/forums").session(recruit.session()))
                .andExpect(jsonPath("$.forums.length()").value(1))
                .andExpect(jsonPath("$.forums[0].defaultKey").value("general"));

        // A thread in the hidden forum stays hidden from the recruit, even by id.
        long secret = id(call(leader, post("/api/worlds/1/tribe/forums/" + hidden + "/threads"),
                "{\"title\":\"Plans\",\"body\":\"Attack at dawn\"}").andExpect(status().isCreated()));
        mvc.perform(get("/api/worlds/1/tribe/threads/" + secret).session(recruit.session()))
                .andExpect(status().isNotFound());
        call(recruit, post("/api/worlds/1/tribe/forums/" + hidden + "/threads"), "{\"title\":\"x\",\"body\":\"y\"}")
                .andExpect(status().isNotFound());

        // A general thread is unread for the recruit until opened.
        clock.advance(Duration.ofMinutes(1));
        long hello = id(call(leader, post("/api/worlds/1/tribe/forums/" + general + "/threads"),
                "{\"title\":\"Welcome\",\"body\":\"Hi all\"}"));
        mvc.perform(get("/api/villages/" + recruit.villageId()).session(recruit.session()))
                .andExpect(jsonPath("$.tribeNotices").value(1));
        mvc.perform(get("/api/worlds/1/tribe/threads/" + hello).session(recruit.session()))
                .andExpect(jsonPath("$.posts[0].body").value("Hi all"))
                .andExpect(jsonPath("$.posts[0].canEdit").value(false))
                .andExpect(jsonPath("$.canReply").value(true));
        mvc.perform(get("/api/villages/" + recruit.villageId()).session(recruit.session()))
                .andExpect(jsonPath("$.tribeNotices").value(0));

        // Replies; a locked thread takes no more replies from members.
        call(recruit, post("/api/worlds/1/tribe/threads/" + hello + "/posts"), "{\"body\":\"Thanks\"}")
                .andExpect(status().isCreated());
        call(leader, put("/api/worlds/1/tribe/threads/" + hello), "{\"locked\":true,\"pinned\":true}")
                .andExpect(status().isOk());
        call(recruit, put("/api/worlds/1/tribe/threads/" + hello), "{\"locked\":false}")
                .andExpect(status().isForbidden());
        call(recruit, post("/api/worlds/1/tribe/threads/" + hello + "/posts"), "{\"body\":\"More\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("thread_locked"));
        String page = mvc.perform(get("/api/worlds/1/tribe/forums/" + general).session(leader.session()))
                .andExpect(jsonPath("$.threads[0].pinned").value(true))
                .andExpect(jsonPath("$.threads[0].posts").value(2))
                .andExpect(jsonPath("$.threads[0].lastAuthor").value(recruit.name()))
                .andReturn().getResponse().getContentAsString();

        // Authors edit their own posts; others can't, leaders can delete.
        String thread = mvc.perform(get("/api/worlds/1/tribe/threads/" + hello).session(recruit.session()))
                .andReturn().getResponse().getContentAsString();
        long first = ((Number) JsonPath.read(thread, "$.posts[0].id")).longValue();
        long reply = ((Number) JsonPath.read(thread, "$.posts[1].id")).longValue();
        call(recruit, put("/api/worlds/1/tribe/posts/" + first), "{\"body\":\"hacked\"}").andExpect(status().isForbidden());
        call(recruit, put("/api/worlds/1/tribe/posts/" + reply), "{\"body\":\"Thanks a lot\"}").andExpect(status().isOk());
        call(leader, delete("/api/worlds/1/tribe/posts/" + reply), "").andExpect(status().isOk());
        mvc.perform(get("/api/worlds/1/tribe/threads/" + hello).session(leader.session()))
                .andExpect(jsonPath("$.posts.length()").value(1))
                .andExpect(jsonPath("$.thread.lastAuthor").value(leader.name()));

        // Leaders add forums for chosen roles; recruits can't.
        call(recruit, post("/api/worlds/1/tribe/forums"), "{\"name\":\"Mine\",\"minRole\":\"RECRUIT\"}")
                .andExpect(status().isForbidden());
        call(leader, post("/api/worlds/1/tribe/forums"), "{\"name\":\"Leaders only\",\"minRole\":\"LEADER\"}")
                .andExpect(jsonPath("$.forums.length()").value(4));
        call(leader, delete("/api/worlds/1/tribe/forums/" + hidden), "")
                .andExpect(jsonPath("$.forums.length()").value(3));
        mvc.perform(get("/api/worlds/1/tribe/threads/" + secret).session(leader.session())).andExpect(status().isNotFound());
    }

    private long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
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
                        .content("{\"email\":\"forum" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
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
