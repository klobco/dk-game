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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.class)
class AdminFlowTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    record A(MockHttpSession session, long id, String email, String password) {
    }

    @Test
    void onlyAdminsReachThePortal() throws Exception {
        A player = account();
        mvc.perform(get("/api/admin/overview").session(player.session())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        mvc.perform(get("/api/admin/overview")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").session(player.session())).andExpect(jsonPath("$.admin").value(false));

        A admin = admin();
        mvc.perform(get("/api/me").session(admin.session())).andExpect(jsonPath("$.admin").value(true));
        mvc.perform(get("/api/admin/overview").session(admin.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.admins").isNumber());
    }

    @Test
    void adminCreatesAndEditsWorlds() throws Exception {
        A admin = admin();
        String name = "Test world " + System.nanoTime() % 1_000_000;
        String body = world(name, 2.0, 0.8, 400, true);
        String created = mvc.perform(post("/api/admin/worlds").session(admin.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.settings.speed").value(2.0))
                .andExpect(jsonPath("$.settings.unitSpeed").value(0.8))
                .andExpect(jsonPath("$.stats.villages").value(0))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        // Players see it and can join.
        mvc.perform(get("/api/worlds").session(admin.session()))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].speed").value(2.0));

        mvc.perform(post("/api/admin/worlds").session(admin.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("world_name_taken"));
        mvc.perform(post("/api/admin/worlds").session(admin.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(world(name + "x", 0, 1, 400, true)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("world_setting_out_of_range"));

        mvc.perform(put("/api/admin/worlds/" + id).session(admin.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(world(name, 3.0, 1.2, 500, false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.speed").value(3.0))
                .andExpect(jsonPath("$.settings.openForJoin").value(false));
        mvc.perform(get("/api/admin/log").session(admin.session()).param("targetType", "world")
                        .param("targetId", String.valueOf(id)))
                .andExpect(jsonPath("$[0].action").value("world_updated"))
                .andExpect(jsonPath("$[1].action").value("world_created"));
    }

    @Test
    void adminBansRenamesAndPromotes() throws Exception {
        A admin = admin();
        A target = account();
        String playerName = "Target " + System.nanoTime() % 100000;
        String joined = mvc.perform(post("/api/worlds/1/join").session(target.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"playerName\":\"" + playerName + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long playerId = ((Number) JsonPath.read(joined, "$.playerId")).longValue();

        mvc.perform(get("/api/admin/accounts").session(admin.session()).param("q", playerName.toLowerCase()))
                .andExpect(jsonPath("$[0].id").value(target.id()))
                .andExpect(jsonPath("$[0].playerNames[0]").value(playerName + " (World 1)"));
        mvc.perform(get("/api/admin/accounts/" + target.id()).session(admin.session()))
                .andExpect(jsonPath("$.players[0].name").value(playerName))
                .andExpect(jsonPath("$.players[0].villages").value(1));

        mvc.perform(put("/api/admin/players/" + playerId + "/name").session(admin.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + playerName + "x\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(playerName + "x"));

        // A ban ends the session at once and blocks logging in again.
        mvc.perform(post("/api/admin/accounts/" + target.id() + "/ban").session(admin.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"multi account\",\"days\":3}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.banned").value(true));
        mvc.perform(get("/api/me").session(target.session())).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("account_banned"));
        login(target).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("account_banned"));
        mvc.perform(post("/api/admin/accounts/" + target.id() + "/unban").session(admin.session()).with(csrf()))
                .andExpect(jsonPath("$.banned").value(false));
        login(target).andExpect(status().isOk());

        // New password and role.
        mvc.perform(put("/api/admin/accounts/" + target.id() + "/password").session(admin.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"new-secret-1\"}"))
                .andExpect(status().isOk());
        login(new A(null, target.id(), target.email(), "new-secret-1")).andExpect(status().isOk());
        mvc.perform(put("/api/admin/accounts/" + target.id() + "/role").session(admin.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(jsonPath("$.role").value("ADMIN"));

        // Admins can't lock themselves out.
        mvc.perform(post("/api/admin/accounts/" + admin.id() + "/ban").session(admin.session()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"oops\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("cannot_change_own_account"));
    }

    private static String world(String name, double speed, double unitSpeed, int mapSize, boolean open) {
        return """
                {"name":"%s","speed":%s,"unitSpeed":%s,"recruitSpeed":1,"buildSpeed":1,"productionSpeed":1,
                 "traderSpeed":1,"researchSpeed":1,"allegianceSpeed":1,"crownCost":1,"buildCost":1,"unitCost":1,"storageCapacity":1,"beginnerProtectionHours":48,
                 "mapSize":%d,"configVersion":"default-1","openForJoin":%s,"startsAt":"2026-12-01T00:00:00Z","endsAt":null,
                 "barbarianDensity":0,"bonusDensity":0,"npcGrowthSpeed":1,"npcMaxPoints":2500}
                """.formatted(name, speed, unitSpeed, mapSize, open);
    }

    private ResultActions login(A a) throws Exception {
        return mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + a.email() + "\",\"password\":\"" + a.password() + "\"}"));
    }

    private A admin() throws Exception {
        A a = account();
        jdbc.update("update accounts set role = 'ADMIN' where id = ?", a.id());
        return a;
    }

    private A account() throws Exception {
        String email = "adm" + System.nanoTime() + "@example.com";
        MvcResult reg = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"secret-pass\",\"locale\":\"en\"}"))
                .andExpect(status().isCreated()).andReturn();
        long id = ((Number) JsonPath.read(reg.getResponse().getContentAsString(), "$.id")).longValue();
        return new A((MockHttpSession) reg.getRequest().getSession(false), id, email, "secret-pass");
    }
}
