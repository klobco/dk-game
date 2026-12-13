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
class TribeDiplomacyFlowTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    TestSupport.MutableClock clock;

    record P(MockHttpSession session, long villageId, long playerId, String name) {
    }

    record T(long id, String tag) {
    }

    @Test
    void alliesNeedBothSidesEnemiesOnlyOne() throws Exception {
        P a = player("Alpha");
        P aMember = player("Alpha member");
        P b = player("Beta");
        P c = player("Gamma");
        T ta = tribe(a, "A");
        T tb = tribe(b, "B");
        T tc = tribe(c, "C");
        call(a, post("/api/worlds/1/tribe/invites"), "{\"name\":\"" + aMember.name() + "\"}");
        call(aMember, post("/api/worlds/1/tribe-invites/" + ta.id() + "/accept"), "").andExpect(status().isOk());

        // Recruits see diplomacy but can't change it.
        mvc.perform(get("/api/worlds/1/tribe/diplomacy").session(aMember.session()))
                .andExpect(jsonPath("$.canEdit").value(false));
        call(aMember, post("/api/worlds/1/tribe/diplomacy"), "{\"tag\":\"" + tb.tag() + "\",\"kind\":\"ALLY\"}")
                .andExpect(status().isForbidden());

        // A offers an alliance: B's founder gets a report and sees the offer; nothing is mutual yet.
        call(a, post("/api/worlds/1/tribe/diplomacy"), "{\"tag\":\"" + tb.tag().toLowerCase() + "\",\"kind\":\"ALLY\"}")
                .andExpect(jsonPath("$.outgoing[0].tribe.id").value(tb.id()))
                .andExpect(jsonPath("$.relations.length()").value(0));
        mvc.perform(get("/api/worlds/1/reports").session(b.session()))
                .andExpect(jsonPath("$[0].kind").value("diplomacy_requested"))
                .andExpect(jsonPath("$[0].data.tribe.tag").value(ta.tag()))
                .andExpect(jsonPath("$[0].data.relation").value("ALLY"));
        mvc.perform(get("/api/villages/" + b.villageId()).session(b.session()))
                .andExpect(jsonPath("$.tribeNotices").value(1));
        call(b, post("/api/worlds/1/tribe/diplomacy/requests/" + ta.id() + "/accept"), "")
                .andExpect(jsonPath("$.relations[0].kind").value("ALLY"))
                .andExpect(jsonPath("$.incoming.length()").value(0));
        mvc.perform(get("/api/worlds/1/tribe/diplomacy").session(aMember.session()))
                .andExpect(jsonPath("$.relations[0].tribe.id").value(tb.id()))
                .andExpect(jsonPath("$.relations[0].kind").value("ALLY"));
        mvc.perform(get("/api/worlds/1/reports").session(a.session()))
                .andExpect(jsonPath("$[0].kind").value("diplomacy_accepted"));

        // The map colours B's villages as allies for A's members, and C's as plain others.
        mvc.perform(get("/api/worlds/1/map?x=" + coord(b, "x") + "&y=" + coord(b, "y") + "&radius=1")
                        .session(aMember.session()))
                .andExpect(jsonPath("$.villages[?(@.id == " + b.villageId() + ")].relation").value("ally"))
                .andExpect(jsonPath("$.villages[?(@.id == " + b.villageId() + ")].tribeTag").value(tb.tag()))
                // totals for the hover card: the owner's points and villages, the tribe's points
                .andExpect(jsonPath("$.villages[?(@.id == " + b.villageId() + ")].playerVillages").value(1))
                .andExpect(jsonPath("$.villages[?(@.id == " + b.villageId() + ")].playerPoints").isNotEmpty())
                .andExpect(jsonPath("$.villages[?(@.id == " + b.villageId() + ")].tribePoints").isNotEmpty());

        // An alliance must end before marking an enemy; enemies are invisible to the other side.
        call(a, post("/api/worlds/1/tribe/diplomacy"), "{\"tag\":\"" + tb.tag() + "\",\"kind\":\"ENEMY\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("relation_end_first"));
        call(a, post("/api/worlds/1/tribe/diplomacy"), "{\"tag\":\"" + tc.tag() + "\",\"kind\":\"ENEMY\"}")
                .andExpect(jsonPath("$.relations.length()").value(2));
        mvc.perform(get("/api/worlds/1/tribe/diplomacy").session(c.session()))
                .andExpect(jsonPath("$.relations.length()").value(0))
                .andExpect(jsonPath("$.incoming.length()").value(0));
        mvc.perform(get("/api/worlds/1/reports").session(c.session()))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/worlds/1/minimap?x=" + coord(c, "x") + "&y=" + coord(c, "y") + "&radius=1")
                        .session(a.session()))
                .andExpect(jsonPath("$.villages[?(@[0] == " + coord(c, "x") + " && @[1] == " + coord(c, "y") + ")][2]").value(7));

        // Crossed offers of a pact accept each other.
        call(c, post("/api/worlds/1/tribe/diplomacy"), "{\"tag\":\"" + tb.tag() + "\",\"kind\":\"NAP\"}");
        call(b, post("/api/worlds/1/tribe/diplomacy"), "{\"tag\":\"" + tc.tag() + "\",\"kind\":\"NAP\"}")
                .andExpect(jsonPath("$.relations[?(@.tribe.id == " + tc.id() + ")].kind").value("NAP"));

        // Ending the alliance ends it for both and tells the other side.
        call(b, delete("/api/worlds/1/tribe/diplomacy/relations/" + ta.id()), "").andExpect(status().isOk());
        mvc.perform(get("/api/worlds/1/tribe/diplomacy").session(a.session()))
                .andExpect(jsonPath("$.relations.length()").value(1))
                .andExpect(jsonPath("$.relations[0].kind").value("ENEMY"));
        mvc.perform(get("/api/worlds/1/reports").session(a.session()))
                .andExpect(jsonPath("$[0].kind").value("diplomacy_ended"));
        mvc.perform(get("/api/worlds/1/tribe").session(a.session()))
                .andExpect(jsonPath("$.events[0].kind").value("relation_ended"));

        // Declined offers go away and the offering tribe hears of it.
        call(a, post("/api/worlds/1/tribe/diplomacy"), "{\"tag\":\"" + tb.tag() + "\",\"kind\":\"NAP\"}");
        call(b, delete("/api/worlds/1/tribe/diplomacy/requests/" + ta.id()), "")
                .andExpect(jsonPath("$.incoming.length()").value(0));
        mvc.perform(get("/api/worlds/1/reports").session(a.session()))
                .andExpect(jsonPath("$[0].kind").value("diplomacy_declined"));
        call(a, post("/api/worlds/1/tribe/diplomacy"), "{\"tag\":\"" + ta.tag() + "\",\"kind\":\"ALLY\"}")
                .andExpect(jsonPath("$.code").value("relation_self"));
    }

    private final java.util.Map<Long, int[]> coords = new java.util.HashMap<>();

    private int coord(P p, String axis) throws Exception {
        int[] xy = coords.computeIfAbsent(p.villageId(), id -> {
            try {
                String v = mvc.perform(get("/api/villages/" + id).session(p.session())).andReturn().getResponse()
                        .getContentAsString();
                return new int[] {JsonPath.read(v, "$.x"), JsonPath.read(v, "$.y")};
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        return axis.equals("x") ? xy[0] : xy[1];
    }

    private T tribe(P p, String prefix) throws Exception {
        String tag = prefix + (System.nanoTime() % 10000);
        String home = call(p, post("/api/worlds/1/tribes"), "{\"name\":\"Tribe " + tag + "\",\"tag\":\"" + tag + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new T(((Number) JsonPath.read(home, "$.tribe.id")).longValue(), tag);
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
                        .content("{\"email\":\"dipl" + System.nanoTime() + "@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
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
