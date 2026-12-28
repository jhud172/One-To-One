package uk.ac.cf._5.group14.One_To_One.SecurityTests;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TutorialRoleFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void legacyAdminBookmarkBypassesTour() throws Exception {
        mockMvc.perform(get("/tutorial")
                        .with(user("admin_demo").roles("PLATFORM_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/dashboard"));
    }

    @Test
    void legacyBookmarksReturnEachRoleToTheCorrectDashboard() throws Exception {
        mockMvc.perform(get("/tutorial").with(user("demo").roles("CLIENT")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        mockMvc.perform(get("/tutorial").with(user("trainer_demo").roles("TRAINER")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/trainer/dashboard"));

        mockMvc.perform(get("/tutorial").with(user("gymadmin_demo").roles("GYM_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/gym/dashboard"));
    }

    @Test
    void oldReplayLinkDoesNotReopenTheTour() throws Exception {
        jdbcTemplate.update("update users set has_seen_tutorial = true where username = ?", "admin_demo");

        mockMvc.perform(get("/tutorial")
                        .param("restart", "true")
                        .with(user("admin_demo").roles("PLATFORM_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/dashboard"));
    }

    @Test
    void staleCompletionFormsRedirectWithoutChangingUserData() throws Exception {
        jdbcTemplate.update("update users set has_seen_tutorial = false where username = ?", "admin_demo");
        mockMvc.perform(post("/tutorial/complete")
                        .with(user("admin_demo").roles("PLATFORM_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/dashboard"));
        assertThat(jdbcTemplate.queryForObject("select has_seen_tutorial from users where username = ?",
                Boolean.class, "admin_demo")).isFalse();
    }

    @Test
    void guestPagesDoNotLoadChatOrReplayTheTour() throws Exception {
        for (String route : new String[]{"/", "/faq", "/pricing"}) {
            String page = mockMvc.perform(get(route).param("tour", "start"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(page).doesNotContain("siteTour", "site-tour", "tutorial.css", "chatWidget",
                    "chatFab", "chat/chat.js", "bundles/assistant.css", "charlie-avatar.svg");
        }
    }

    @Test
    void helpOnlyLoadsOnRequestAndShowsAccountToolsOnlyToMembers() throws Exception {
        String guest = mockMvc.perform(get("/faq").param("ask", "true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(guest).contains("id=\"chatInput\"", "/js/chat/chat.js", "bundles/assistant.css", "noindex")
                .doesNotContain("chatFab", "charlieWelcome", "chatProChatBtn", "chatNotificationsToggle2",
                        "chatUseCameraBtn", "charlie-avatar.svg");

        String member = mockMvc.perform(get("/faq").param("ask", "true").with(user("demo").roles("CLIENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(member).contains("id=\"chatInput\"", "chatNotificationsToggle2", "chatProChatBtn", "/chatv2/history")
                .doesNotContain("chatFab", "charlieWelcome", "siteTour", "/tutorial");
    }

    @Test
    void signedInPageIgnoresStaleContinuationLinks() throws Exception {
        String page = mockMvc.perform(get("/faq").param("tour", "continue").with(user("demo").roles("CLIENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("platformPanelRoot", "quickActionsRoot")
                .doesNotContain("siteTour", "site-tour", "chatWidget", "/tutorial", "chat/chat.js", "tutorial.css");
    }
}
