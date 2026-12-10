package com.hereforthevibes.backend.profile;

import com.hereforthevibes.backend.password.PasswordResetService;
import com.hereforthevibes.backend.password.PasswordResetTokenRepository;
import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
class ProfilePasswordTests {
    private static final String EMAIL = "jane@example.com";
    private static final String PASSWORD = "OldPassword123!";
    private static final String NEW_PASSWORD = "NewPassword456!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired PasswordResetTokenRepository resetTokens;
    @Autowired PasswordResetService passwordResetService;
    @Autowired PasswordEncoder passwordEncoder;
    @MockitoBean JavaMailSender mailSender;

    @BeforeEach
    void setUp() {
        resetTokens.deleteAll();
        users.deleteAll();
        users.save(new User("Jane", "Doe", EMAIL, passwordEncoder.encode(PASSWORD), "8165550123"));
    }

    @Test
    void correctCurrentPasswordChangesIt() throws Exception {
        MockHttpSession session = loggedInSession(PASSWORD);

        changePassword(session, PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        login(PASSWORD).andExpect(status().isUnauthorized());
        login(NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void thisSessionStaysSignedInUnderANewIdAndOtherSessionsEnd() throws Exception {
        MockHttpSession session = loggedInSession(PASSWORD);
        MockHttpSession otherDevice = loggedInSession(PASSWORD);
        String idBefore = session.getId();

        changePassword(session, PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        assertThat(session.getId()).isNotEqualTo(idBefore);
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(otherDevice)).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongCurrentPasswordIsRejected() throws Exception {
        changePassword(loggedInSession(PASSWORD), "WrongPassword1!", NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").value("Current password is incorrect."));
        login(PASSWORD).andExpect(status().isOk());
    }

    @Test
    void tooManyWrongCurrentPasswordsSignsTheSessionOut() throws Exception {
        MockHttpSession session = loggedInSession(PASSWORD);
        for (int i = 1; i < ProfileController.MAX_FAILED_PASSWORD_CHECKS; i++) {
            changePassword(session, "WrongPassword1!", NEW_PASSWORD).andExpect(status().isBadRequest());
        }

        changePassword(session, "WrongPassword1!", NEW_PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.form").isString());

        assertThat(session.isInvalid()).isTrue();
        login(PASSWORD).andExpect(status().isOk());
    }

    @Test
    void successResetsTheWrongPasswordCount() throws Exception {
        MockHttpSession session = loggedInSession(PASSWORD);
        for (int i = 1; i < ProfileController.MAX_FAILED_PASSWORD_CHECKS; i++) {
            changePassword(session, "WrongPassword1!", NEW_PASSWORD).andExpect(status().isBadRequest());
        }
        changePassword(session, PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        changePassword(session, "WrongPassword1!", "ThirdPassword789!").andExpect(status().isBadRequest());
    }

    @Test
    void newPasswordMustDifferFromTheCurrentOne() throws Exception {
        changePassword(loggedInSession(PASSWORD), PASSWORD, PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword")
                        .value("Choose a password different from your current one."));
    }

    @Test
    void newPasswordMustFollowTheRules() throws Exception {
        changePassword(loggedInSession(PASSWORD), PASSWORD, "alllowercase1!")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").value("Password must include an uppercase letter."));
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(post("/api/profile/password").contentType(MediaType.APPLICATION_JSON)
                        .content(body(PASSWORD, NEW_PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changingThePasswordCancelsOpenResetLinks() throws Exception {
        String token = passwordResetService.issueToken(EMAIL).orElseThrow().token();

        changePassword(loggedInSession(PASSWORD), PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("token", token, "password", "ThirdPassword789!"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.token").isString());
    }

    private ResultActions changePassword(MockHttpSession session, String current, String next) throws Exception {
        return mvc.perform(post("/api/profile/password").session(session)
                .contentType(MediaType.APPLICATION_JSON).content(body(current, next)));
    }

    private String body(String current, String next) throws Exception {
        return mapper.writeValueAsString(Map.of("currentPassword", current, "newPassword", next));
    }

    private ResultActions login(String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", EMAIL, "password", password))));
    }

    private MockHttpSession loggedInSession(String password) throws Exception {
        return (MockHttpSession) login(password).andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }
}
