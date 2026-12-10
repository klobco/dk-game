package dk.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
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
class MessageFlowTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    TestSupport.MutableClock clock;

    record P(MockHttpSession session, long villageId, int x, int y, long playerId, String name) {
    }

    @Test
    void playersTalkInConversations() throws Exception {
        P a = player("Writer");
        P b = player("Reader");
        P c = player("Outsider");

        String created = start(a, "[\"" + b.name().toUpperCase() + "\"]", "Hello", "Hi [b]there[/b]")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        // B sees one unread conversation, in the list and as a count on the village.
        village(b).andExpect(jsonPath("$.unreadMessages").value(1));
        village(a).andExpect(jsonPath("$.unreadMessages").value(0));
        mvc.perform(get("/api/worlds/1/conversations").session(b.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].subject").value("Hello"))
                .andExpect(jsonPath("$[0].unread").value(true))
                .andExpect(jsonPath("$[0].lastAuthor").value(a.name()))
                .andExpect(jsonPath("$[0].members.length()").value(2));

        // Opening reads it; others cannot open it.
        mvc.perform(get("/api/conversations/" + id).session(b.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].body").value("Hi [b]there[/b]"))
                .andExpect(jsonPath("$.messages[0].authorName").value(a.name()));
        village(b).andExpect(jsonPath("$.unreadMessages").value(0));
        mvc.perform(get("/api/conversations/" + id).session(c.session())).andExpect(status().isNotFound());
        reply(c, id, "let me in").andExpect(status().isNotFound());

        // A reply comes first and makes it unread for A.
        clock.advance(Duration.ofMinutes(1));
        reply(b, id, "Hello back").andExpect(status().isCreated());
        village(a).andExpect(jsonPath("$.unreadMessages").value(1));
        mvc.perform(get("/api/conversations/" + id).session(a.session()))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].body").value("Hello back"))
                .andExpect(jsonPath("$.more").value(false));

        // Bad input.
        start(a, "[\"" + a.name() + "\"]", "Me", "x").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("cannot_message_self"));
        start(a, "[\"Nobody at all\"]", "Hey", "x").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("player_not_found"));
        start(a, "[\"" + b.name() + "\"]", " ", "x").andExpect(jsonPath("$.code").value("subject_required"));
        reply(a, id, "  ").andExpect(jsonPath("$.code").value("message_empty"));
        reply(a, id, "x".repeat(10_001)).andExpect(jsonPath("$.code").value("message_too_long"));

        // Leaving hides it for A only; when B leaves too it is gone.
        mvc.perform(delete("/api/conversations/" + id).session(a.session()).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/worlds/1/conversations").session(a.session())).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/conversations/" + id).session(b.session())).andExpect(status().isOk());
        mvc.perform(delete("/api/conversations/" + id).session(b.session()).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/conversations/" + id).session(b.session())).andExpect(status().isNotFound());
    }

    @Test
    void tagsResolveToVillagesAndPlayers() throws Exception {
        P a = player("Tagger");
        String coord = a.x() + "|" + a.y();
        mvc.perform(post("/api/worlds/1/resolve-tags").session(a.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"coords\":[\"" + coord + "\",\"bad\",\"0|0\"],\"players\":[\"" + a.name().toLowerCase()
                                + "\",\"Nobody at all\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.villages['" + coord + "'].id").value(a.villageId()))
                .andExpect(jsonPath("$.villages['" + coord + "'].playerName").value(a.name()))
                .andExpect(jsonPath("$.villages.bad").doesNotExist())
                .andExpect(jsonPath("$.players['" + a.name().toLowerCase() + "'].id").value(a.playerId()))
                .andExpect(jsonPath("$.players['nobody at all']").doesNotExist());
    }

    private ResultActions start(P from, String to, String subject, String body) throws Exception {
        return mvc.perform(post("/api/worlds/1/conversations").session(from.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"to\":" + to + ",\"subject\":\"" + subject + "\",\"body\":\"" + body + "\"}"));
    }

    private ResultActions reply(P from, long id, String body) throws Exception {
        return mvc.perform(post("/api/conversations/" + id + "/messages").session(from.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"" + body + "\"}"));
    }

    private ResultActions village(P p) throws Exception {
        return mvc.perform(get("/api/villages/" + p.villageId()).session(p.session())).andExpect(status().isOk());
    }

    private P player(String prefix) throws Exception {
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"msg" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) reg.getRequest().getSession(false);
        String name = prefix + " " + (System.nanoTime() % 100000);
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerName\":\"" + name + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String body = joined.getResponse().getContentAsString();
        return new P(session, ((Number) JsonPath.read(body, "$.villages[0].id")).longValue(),
                JsonPath.read(body, "$.villages[0].x"), JsonPath.read(body, "$.villages[0].y"),
                ((Number) JsonPath.read(body, "$.playerId")).longValue(), name);
    }
}
