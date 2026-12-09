package dk.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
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
class ApiFlowTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    MockMvc mvc;

    @Autowired
    TestSupport.MutableClock clock;

    @Test
    void registerJoinWorldAndSeeFirstVillage() throws Exception {
        MockHttpSession session = register("anna" + SEQ.incrementAndGet() + "@example.com", "sk");

        mvc.perform(get("/api/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locale").value("sk"))
                .andExpect(jsonPath("$.skin").value("default"));

        mvc.perform(get("/api/worlds").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("World 1"))
                .andExpect(jsonPath("$[0].playerId").doesNotExist());

        String name = "Žofia " + SEQ.incrementAndGet();
        MvcResult joined = mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.villages.length()").value(1))
                .andReturn();
        int villageId = JsonPath.read(joined.getResponse().getContentAsString(), "$.villages[0].id");

        mvc.perform(get("/api/villages/" + villageId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resources.timber").value(500.0))
                .andExpect(jsonPath("$.productionPerHour.timber").value(30.0))
                .andExpect(jsonPath("$.storageCapacity").value(1000.0))
                .andExpect(jsonPath("$.population.used").value(30))
                .andExpect(jsonPath("$.population.cap").value(240))
                .andExpect(jsonPath("$.buildings[?(@.key == 'sawmill')].level").value(1))
                .andExpect(jsonPath("$.buildings[?(@.key == 'barracks')].missingRequirements[0].building").value("keep"));

        // Two hours later the village has produced 60 more of each resource.
        clock.advance(Duration.ofHours(2));
        mvc.perform(get("/api/villages/" + villageId).session(session))
                .andExpect(jsonPath("$.resources.timber").value(560.0))
                .andExpect(jsonPath("$.resources.ore").value(460.0));

        mvc.perform(get("/api/worlds/1/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.villages[0].id").value(villageId));
    }

    @Test
    void cannotJoinTwiceOrReuseAName() throws Exception {
        MockHttpSession first = register("ben" + SEQ.incrementAndGet() + "@example.com", "en");
        String name = "Ben" + SEQ.incrementAndGet();
        join(first, name).andExpect(status().isCreated());
        join(first, "Other" + SEQ.incrementAndGet())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("already_joined"));

        MockHttpSession second = register("cyril" + SEQ.incrementAndGet() + "@example.com", "cs");
        join(second, name.toUpperCase())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("player_name_taken"));
    }

    @Test
    void villagesAreOnlyVisibleToTheirOwner() throws Exception {
        MockHttpSession owner = register("dana" + SEQ.incrementAndGet() + "@example.com", "en");
        MvcResult joined = join(owner, "Dana" + SEQ.incrementAndGet()).andReturn();
        int villageId = JsonPath.read(joined.getResponse().getContentAsString(), "$.villages[0].id");

        MockHttpSession stranger = register("eve" + SEQ.incrementAndGet() + "@example.com", "en");
        mvc.perform(get("/api/villages/" + villageId).session(stranger))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("village_not_found"));
    }

    @Test
    void newVillagesGetDifferentTiles() throws Exception {
        MvcResult a = join(register("f" + SEQ.incrementAndGet() + "@example.com", "en"), "Fero" + SEQ.incrementAndGet()).andReturn();
        MvcResult b = join(register("g" + SEQ.incrementAndGet() + "@example.com", "en"), "Gabo" + SEQ.incrementAndGet()).andReturn();
        String tileA = JsonPath.read(a.getResponse().getContentAsString(), "$.villages[0].x") + ","
                + JsonPath.read(a.getResponse().getContentAsString(), "$.villages[0].y");
        String tileB = JsonPath.read(b.getResponse().getContentAsString(), "$.villages[0].x") + ","
                + JsonPath.read(b.getResponse().getContentAsString(), "$.villages[0].y");
        assertThat(tileA).isNotEqualTo(tileB);
    }

    @Test
    void loginLogoutAndErrors() throws Exception {
        String email = "hana" + SEQ.incrementAndGet() + "@example.com";
        register(email, "en");

        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email.toUpperCase() + "\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("email_taken"));

        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"wrong-pass\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("wrong_email_or_password"));

        MvcResult login = mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"secret-pass\"}"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(put("/api/me/locale").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locale\":\"cs\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locale").value("cs"));
        mvc.perform(put("/api/me/locale").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locale\":\"de\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields[0].field").value("locale"));

        mvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/me").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("not_logged_in"));
    }

    @Test
    void stateChangesWithoutCsrfTokenAreRejected() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@example.com\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void registrationValidatesInput() throws Exception {
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"short\",\"locale\":\"en\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_input"))
                .andExpect(jsonPath("$.fields.length()").value(2));
    }

    private MockHttpSession register(String email, String locale) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"secret-pass\",\"locale\":\"" + locale + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private org.springframework.test.web.servlet.ResultActions join(MockHttpSession session, String name) throws Exception {
        return mvc.perform(post("/api/worlds/1/join").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"playerName\":\"" + name + "\"}"));
    }
}
