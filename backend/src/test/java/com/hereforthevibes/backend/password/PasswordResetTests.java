package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.common.SecureTokens;
import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class PasswordResetTests {
    private static final String EMAIL = "jane@example.com";
    private static final String PASSWORD = "OldPassword123!";
    private static final String NEW_PASSWORD = "NewPassword456!";
    private static final Pattern LINK = Pattern.compile(
            "http://localhost:5173/resetpassword\\?token=(" + SecureTokens.FORMAT + ")");
    private static final long MAIL_WAIT_MS = 5000;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired PasswordResetTokenRepository resetTokens;
    @Autowired PasswordResetService passwordResetService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired AuthRateLimits rateLimits;
    @MockitoBean JavaMailSender mailSender;

    private User jane;

    @BeforeEach
    void setUp() {
        rateLimits.clear();
        resetTokens.deleteAll();
        users.deleteAll();
        jane = users.save(new User("Jane", "Doe", EMAIL, passwordEncoder.encode(PASSWORD), "8165550123"));
    }

    // ---- Requesting a link ----

    @Test
    void registeredEmailGetsAResetLinkThatIsStoredOnlyAsAHash() throws Exception {
        forgotPassword(EMAIL).andExpect(status().isOk());

        SimpleMailMessage email = sentEmails(1).getFirst();
        assertThat(email.getTo()).containsExactly(EMAIL);
        assertThat(email.getSubject()).isEqualTo("Reset your Subscription Tracker password");
        String token = tokenFrom(email);

        List<PasswordResetToken> stored = resetTokens.findAll();
        assertThat(stored).hasSize(1);
        PasswordResetToken row = stored.getFirst();
        assertThat(resetTokens.findByTokenHash(SecureTokens.hash(token))).isPresent();
        assertThat(resetTokens.findByTokenHash(token)).isEmpty();
        assertThat(Duration.between(row.getCreatedAt(), row.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(row.getUsedAt()).isNull();
    }

    @Test
    void emailMatchesRegardlessOfCaseOrSpaces() throws Exception {
        forgotPassword("  JANE@Example.COM ").andExpect(status().isOk());
        assertThat(sentEmails(1).getFirst().getTo()).containsExactly(EMAIL);
    }

    @Test
    void unknownEmailGetsTheSameResponseAndNoEmail() throws Exception {
        String known = forgotPassword(EMAIL).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String unknown = forgotPassword("nobody@example.com").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(unknown).isEqualTo(known);
        verify(mailSender, after(500).times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void invalidEmailIsRejected() throws Exception {
        forgotPassword("not-an-email").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").isString());
        forgotPassword("").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").value("Email address is required."));
    }

    @Test
    void hugeEmailIsRejectedQuickly() throws Exception {
        String huge = "a@" + ".a".repeat(50_000) + " ";
        long start = System.nanoTime();
        forgotPassword(huge).andExpect(status().isBadRequest());
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void repeatedRequestsForOneEmailAreLimited() throws Exception {
        forgotPassword(EMAIL).andExpect(status().isOk());
        forgotPassword(EMAIL).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errors.form").isString());
    }

    @Test
    void limitForUnknownEmailMatchesKnownEmail() throws Exception {
        forgotPassword("nobody@example.com").andExpect(status().isOk());
        forgotPassword("nobody@example.com").andExpect(status().isTooManyRequests());
    }

    @Test
    void newLinkCancelsOlderLinks() throws Exception {
        String older = passwordResetService.issueToken(EMAIL).orElseThrow().token();
        String newer = passwordResetService.issueToken(EMAIL).orElseThrow().token();

        resetPassword(older, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.token").isString());
        resetPassword(newer, NEW_PASSWORD).andExpect(status().isOk());
    }

    // ---- Using a link ----

    @Test
    void validLinkChangesThePassword() throws Exception {
        String token = requestToken();

        resetPassword(token, NEW_PASSWORD).andExpect(status().isOk());

        login(PASSWORD).andExpect(status().isUnauthorized());
        login(NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void linkWorksOnlyOnce() throws Exception {
        String token = requestToken();
        resetPassword(token, NEW_PASSWORD).andExpect(status().isOk());
        resetPassword(token, "AnotherPassword789!").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.token").isString());
    }

    @Test
    void currentPasswordIsRejectedAndTheLinkStillWorks() throws Exception {
        String token = requestToken();

        resetPassword(token, PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password")
                        .value("Choose a password different from your current one."));

        resetPassword(token, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void weakPasswordIsRejectedAndTheLinkStillWorks() throws Exception {
        String token = requestToken();
        resetPassword(token, "weak").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").isString());
        resetPassword(token, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void expiredLinkIsRejected() throws Exception {
        String token = SecureTokens.generate();
        Instant created = Instant.now().minus(Duration.ofMinutes(20));
        resetTokens.save(new PasswordResetToken(jane, SecureTokens.hash(token), created,
                created.plus(PasswordResetService.TOKEN_LIFETIME)));

        resetPassword(token, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.token").isString());
        login(PASSWORD).andExpect(status().isOk());
    }

    @Test
    void unknownAndMalformedTokensGetTheSameAnswer() throws Exception {
        String unknown = resetPassword(SecureTokens.generate(), NEW_PASSWORD).andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        String malformed = resetPassword("' OR 1=1 --", NEW_PASSWORD).andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        String missing = mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("password", NEW_PASSWORD))))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();

        assertThat(malformed).isEqualTo(unknown);
        assertThat(missing).isEqualTo(unknown);
        login(PASSWORD).andExpect(status().isOk());
    }

    @Test
    void twoRequestsRacingWithOneLinkOnlyOneSucceeds() throws Exception {
        String token = passwordResetService.issueToken(EMAIL).orElseThrow().token();
        Callable<Boolean> attempt = () -> {
            try {
                passwordResetService.resetPassword(token, NEW_PASSWORD);
                return true;
            } catch (InvalidResetTokenException e) {
                return false;
            }
        };

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> results = pool.invokeAll(List.of(attempt, attempt));
            long successes = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) successes++;
            }
            assertThat(successes).isEqualTo(1);
        }
    }

    @Test
    void resetEndsEveryExistingSession() throws Exception {
        MockHttpSession session = loggedInSession(PASSWORD);
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());

        resetPassword(requestToken(), NEW_PASSWORD).andExpect(status().isOk());

        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void ownerIsEmailedAfterThePasswordChanges() throws Exception {
        resetPassword(requestToken(), NEW_PASSWORD).andExpect(status().isOk());

        SimpleMailMessage notice = sentEmails(2).get(1);
        assertThat(notice.getTo()).containsExactly(EMAIL);
        assertThat(notice.getSubject()).isEqualTo("Your Subscription Tracker password was changed");
    }

    @Test
    void resetAttemptsAreLimited() throws Exception {
        for (int i = 0; i < 10; i++) {
            resetPassword(SecureTokens.generate(), NEW_PASSWORD).andExpect(status().isBadRequest());
        }
        resetPassword(SecureTokens.generate(), NEW_PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void tokensAndPasswordsNeverAppearInResponsesOrLogs(CapturedOutput output) throws Exception {
        String token = requestToken();
        String response = resetPassword(token, NEW_PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        sentEmails(2);

        assertThat(response).doesNotContain(token, NEW_PASSWORD);
        assertThat(output.getAll()).doesNotContain(token, NEW_PASSWORD, PASSWORD, EMAIL);
    }

    @Test
    void malformedRequestDoesNotExposeOrLogPassword(CapturedOutput output) throws Exception {
        String response = mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"x\",\"password\":\"" + NEW_PASSWORD + "\""))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain(NEW_PASSWORD);
        assertThat(output.getAll()).doesNotContain(NEW_PASSWORD);
    }

    // ---- Helpers ----

    private String requestToken() throws Exception {
        forgotPassword(EMAIL).andExpect(status().isOk());
        return tokenFrom(sentEmails(1).getFirst());
    }

    /** Waits for the background sender, then returns every email sent so far. */
    private List<SimpleMailMessage> sentEmails(int expected) {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(MAIL_WAIT_MS).times(expected)).send(captor.capture());
        return captor.getAllValues();
    }

    private static String tokenFrom(SimpleMailMessage email) {
        Matcher matcher = LINK.matcher(email.getText());
        assertThat(matcher.find()).as("email contains a reset link").isTrue();
        return matcher.group(1);
    }

    private ResultActions forgotPassword(String email) throws Exception {
        return mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", email))));
    }

    private ResultActions resetPassword(String token, String password) throws Exception {
        return mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("token", token, "password", password))));
    }

    private ResultActions login(String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", EMAIL, "password", password))));
    }

    private MockHttpSession loggedInSession(String password) throws Exception {
        MvcResult result = login(password).andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
