package uk.ac.cf._5.group14.One_To_One.Explore;

import jakarta.servlet.http.Cookie;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import uk.ac.cf._5.group14.One_To_One.Membership.EmailService;
import uk.ac.cf._5.group14.One_To_One.TrainerClient.TrainerClientLinkRepository;
import uk.ac.cf._5.group14.One_To_One.Users.User;
import uk.ac.cf._5.group14.One_To_One.Users.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TrainerSelectionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TrainerClientLinkRepository links;
    @MockitoBean EmailService mail;
    private User trainer;
    private String profile;

    @BeforeEach
    void setUp() {
        trainer = users.findByUsername("trainer_demo").orElseThrow();
        profile = "/trainers/" + trainer.getId() + "/profile";
    }

    private Cookie selectCoach() throws Exception {
        var result = mvc.perform(get("/login").param("coach", trainer.getId().toString()))
                .andExpect(redirectedUrl("/login?role=client")).andReturn();
        Cookie cookie = result.getResponse().getCookie("SESSION");
        assertThat(cookie).isNotNull();
        return cookie;
    }

    @Test
    void signupAndEmailVerificationReturnToReviewWithoutCreatingARequest() throws Exception {
        long before = links.count();
        Cookie cookie = selectCoach();
        mvc.perform(get("/signup/client").cookie(cookie))
                .andExpect(status().isOk()).andExpect(model().attribute("selectedCoachName", trainer.getFullName()));
        mvc.perform(post("/signup/client").cookie(cookie).with(csrf())
                        .param("email", "selection@example.test").param("username", "review_probe")
                        .param("password", "Sample-test-97!").param("confirmPassword", "Sample-test-97!"))
                .andExpect(redirectedUrl("/verify/email/code"));
        var code = ArgumentCaptor.forClass(String.class);
        verify(mail).sendEmailVerification(any(), any(), code.capture(), any());
        mvc.perform(post("/verify/email/confirm").cookie(cookie).with(csrf()).param("code", code.getValue()))
                .andExpect(redirectedUrl("/verify/email/code"));
        mvc.perform(post("/login").cookie(cookie).with(csrf())
                        .param("username", "review_probe").param("password", "Sample-test-97!"))
                .andExpect(redirectedUrl(profile + "#request-trainer"));
        var page = Jsoup.parse(mvc.perform(get(profile).with(user("review_probe").roles("CLIENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(page.select("#request-trainer form[method=post][action=/client/trainers/"
                + trainer.getId() + "/request] input[name=_csrf]")).isNotEmpty();
        assertThat(links.count()).isEqualTo(before);
    }

    @Test
    void failedLoginPreservesSelectionAndIgnoresRedirectParametersOnRetry() throws Exception {
        Cookie cookie = selectCoach();
        mvc.perform(post("/login").cookie(cookie).with(csrf())
                        .param("username", "demo").param("password", "incorrect"))
                .andExpect(redirectedUrl("/login?error=invalid&role=client"));
        mvc.perform(get("/login").cookie(cookie).param("error", "invalid"))
                .andExpect(model().attribute("selectedCoachName", trainer.getFullName()));
        mvc.perform(post("/login").cookie(cookie).with(csrf())
                        .param("username", "demo").param("password", "Demo123!")
                        .param("next", "//outside.example"))
                .andExpect(redirectedUrl(profile + "#request-trainer"));
    }

    @Test
    void wrongRoleGoesToItsNormalDashboard() throws Exception {
        mvc.perform(post("/login").cookie(selectCoach()).with(csrf()).param("loginType", "trainer")
                        .param("username", "trainer_demo").param("trainerCode", "1203-4005-6789")
                        .param("password", "Demo123!"))
                .andExpect(redirectedUrl("/trainer/dashboard"));
    }

    @Test
    void rejectsInvalidAndNewlyHiddenDestinations() throws Exception {
        mvc.perform(get("/login").param("coach", "//outside.example"))
                .andExpect(redirectedUrl(TrainerSelection.UNAVAILABLE));
        Cookie cookie = selectCoach();
        trainer.setTrainerVerified(false);
        users.saveAndFlush(trainer);
        mvc.perform(post("/login").cookie(cookie).with(csrf())
                        .param("username", "demo").param("password", "Demo123!"))
                .andExpect(redirectedUrl(TrainerSelection.UNAVAILABLE));
    }
}
