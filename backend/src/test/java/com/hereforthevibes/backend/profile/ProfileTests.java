package com.hereforthevibes.backend.profile;

import com.hereforthevibes.backend.common.AppTime;
import com.hereforthevibes.backend.common.SecureTokens;
import com.hereforthevibes.backend.emailchange.EmailChangeRateLimits;
import com.hereforthevibes.backend.emailchange.EmailChangeTokenRepository;
import com.hereforthevibes.backend.password.PasswordResetService;
import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
class ProfileTests {
    private static final String EMAIL = "jane@example.com";
    private static final String NEW_EMAIL = "jane.new@example.com";
    private static final String PASSWORD = "OldPassword123!";
    private static final String PHONE = "8165550123";
    private static final Pattern LINK = Pattern.compile(
            "http://localhost:5173/confirm-email\\?token=(" + SecureTokens.FORMAT + ")");
    private static final long MAIL_WAIT_MS = 5000;
    private static final String ISO_DATE = "\\d{4}-\\d{2}-\\d{2}";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired EmailChangeTokenRepository emailTokens;
    @Autowired EmailChangeRateLimits rateLimits;
    @Autowired PasswordResetService passwordResetService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired AppTime time;
    @MockitoBean JavaMailSender mailSender;

    private User jane;

    @BeforeEach
    void setUp() {
        rateLimits.clear();
        emailTokens.deleteAll();
        users.deleteAll();
        jane = users.save(new User("Jane", "Doe", EMAIL, passwordEncoder.encode(PASSWORD), PHONE));
    }

    // ---- Viewing ----

    @Test
    void showsTheSignedInUsersOwnProfile() throws Exception {
        users.save(new User("Other", "Person", "other@example.com", passwordEncoder.encode(PASSWORD), "8165550199"));

        mvc.perform(get("/api/profile").session(loggedIn()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(jane.getId()))
                .andExpect(jsonPath("$.firstName").value("Jane"))
                .andExpect(jsonPath("$.lastName").value("Doe"))
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.phone").value(PHONE))
                .andExpect(jsonPath("$.memberSince").value(matchesPattern(ISO_DATE)))
                .andExpect(jsonPath("$.passwordLastChanged").value(matchesPattern(ISO_DATE)))
                .andExpect(jsonPath("$.pendingEmail").doesNotExist())
                .andExpect(jsonPath("$.notifications.renewalReminders").value(true))
                .andExpect(jsonPath("$.notifications.reminderDaysBefore").value(3));
    }

    @Test
    void signingUpRecordsTheMemberSinceDate() throws Exception {
        Instant before = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "New", "lastName", "Member",
                                "email", "new.member@example.com", "phone", "8165550177",
                                "password", PASSWORD))))
                .andExpect(status().isCreated());
        Instant after = Instant.now();

        User created = users.findByEmail("new.member@example.com").orElseThrow();
        assertThat(created.getCreatedAt()).isNotNull().isBetween(before, after);

        MockHttpSession session = (MockHttpSession) mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "new.member@example.com", "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
        mvc.perform(get("/api/profile").session(session))
                .andExpect(jsonPath("$.memberSince").value(time.dateOf(created.getCreatedAt()).toString()));
    }

    @Test
    void memberSinceNeverChangesAfterSignup() throws Exception {
        Instant createdAt = users.findById(jane.getId()).orElseThrow().getCreatedAt();
        assertThat(createdAt).isNotNull();

        // The profile form cannot set it, even if the request tries to.
        Map<String, Object> fields = new HashMap<>(info(EMAIL));
        fields.put("lastName", "Smith");
        fields.put("createdAt", "2000-01-01T00:00:00Z");
        fields.put("memberSince", "2000-01-01");
        update(loggedIn(), fields)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberSince").value(time.dateOf(createdAt).toString()));

        // Saving the user again (as a password change does) leaves it alone too.
        User saved = users.findById(jane.getId()).orElseThrow();
        saved.changePassword(passwordEncoder.encode("NewPassword456!"));
        users.save(saved);

        assertThat(users.findById(jane.getId()).orElseThrow().getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    void neverSendsThePasswordHashAndIsNotCached() throws Exception {
        mvc.perform(get("/api/profile").session(loggedIn()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(not(containsString("password_hash"))))
                .andExpect(content().string(not(containsString("passwordHash"))))
                .andExpect(content().string(not(containsString(jane.getPasswordHash()))));
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(get("/api/profile")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content(body(Map.of())))
                .andExpect(status().isUnauthorized());
    }

    // ---- Updating name and phone ----

    @Test
    void savesNameAndPhoneWithoutAPassword() throws Exception {
        update(loggedIn(), Map.of("firstName", "  Janet ", "lastName", "Smith", "email", EMAIL,
                "phone", "(816) 555-0100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Janet"))
                .andExpect(jsonPath("$.phone").value("8165550100"));

        User saved = users.findById(jane.getId()).orElseThrow();
        assertThat(saved.getFirstName()).isEqualTo("Janet");
        assertThat(saved.getLastName()).isEqualTo("Smith");
        assertThat(saved.getPhoneNumber()).isEqualTo("8165550100");
        verify(mailSender, after(300).never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void ignoresFieldsTheFormCannotChange() throws Exception {
        String hashBefore = jane.getPasswordHash();
        Map<String, Object> fields = new HashMap<>(info(EMAIL));
        fields.put("id", 999);
        fields.put("passwordHash", "attacker");
        fields.put("passwordChangedAt", "2000-01-01T00:00:00Z");

        update(loggedIn(), fields).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(jane.getId()));

        User saved = users.findById(jane.getId()).orElseThrow();
        assertThat(saved.getPasswordHash()).isEqualTo(hashBefore);
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    void validatesEveryField() throws Exception {
        update(loggedIn(), Map.of("firstName", " ", "lastName", "x".repeat(101), "email", "not-an-email",
                "phone", "123"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").value("First name is required."))
                .andExpect(jsonPath("$.errors.lastName").value("Last name must be 100 characters or fewer."))
                .andExpect(jsonPath("$.errors.email").value("Enter a complete email address, like john@example.com."))
                .andExpect(jsonPath("$.errors.phone").value("Enter a 10-digit phone number."));
    }

    @Test
    void phoneUsedByAnotherAccountIsAConflict() throws Exception {
        users.save(new User("Other", "Person", "other@example.com", passwordEncoder.encode(PASSWORD), "8165550199"));
        Map<String, Object> fields = new HashMap<>(info(EMAIL));
        fields.put("phone", "8165550199");

        update(loggedIn(), fields)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.phone").value("Phone number already registered."));
    }

    @Test
    void textThatLooksLikeSqlIsStoredAsPlainText() throws Exception {
        Map<String, Object> fields = new HashMap<>(info(EMAIL));
        fields.put("lastName", "O'Brien'); DROP TABLE users;--");

        update(loggedIn(), fields).andExpect(status().isOk());

        assertThat(users.findById(jane.getId()).orElseThrow().getLastName())
                .isEqualTo("O'Brien'); DROP TABLE users;--");
    }

    // ---- Changing the email ----

    @Test
    void newEmailNeedsTheCurrentPassword() throws Exception {
        update(loggedIn(), info(NEW_EMAIL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword")
                        .value("Enter your current password to change your email."));

        update(loggedIn(), withPassword(NEW_EMAIL, "WrongPassword1!"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").value("Current password is incorrect."));

        assertThat(emailTokens.count()).isZero();
        verify(mailSender, after(300).never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void tooManyWrongPasswordsSignsTheSessionOut() throws Exception {
        MockHttpSession session = loggedIn();
        for (int i = 1; i < ProfileController.MAX_FAILED_PASSWORD_CHECKS; i++) {
            update(session, withPassword(NEW_EMAIL, "WrongPassword1!")).andExpect(status().isBadRequest());
        }
        update(session, withPassword(NEW_EMAIL, "WrongPassword1!")).andExpect(status().isUnauthorized());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void newEmailIsOnlyPendingUntilConfirmedAndBothAddressesAreEmailed() throws Exception {
        update(loggedIn(), withPassword(NEW_EMAIL, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.pendingEmail").value(NEW_EMAIL));

        assertThat(users.findById(jane.getId()).orElseThrow().getEmail()).isEqualTo(EMAIL);
        List<SimpleMailMessage> sent = sentEmails(2);
        SimpleMailMessage link = emailTo(sent, NEW_EMAIL);
        SimpleMailMessage notice = emailTo(sent, EMAIL);
        assertThat(link.getSubject()).isEqualTo("Confirm your new Subscription Tracker email");
        assertThat(notice.getText()).contains(NEW_EMAIL).doesNotContain("confirm-email?token");

        // Only the hash is stored.
        String token = tokenFrom(link);
        assertThat(emailTokens.findByTokenHash(SecureTokens.hash(token))).isPresent();
        assertThat(emailTokens.findByTokenHash(token)).isEmpty();
    }

    @Test
    void confirmingTheLinkChangesTheEmailOnceAndTellsTheOldAddress() throws Exception {
        String token = requestEmailChange();

        confirm(token).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(NEW_EMAIL));

        assertThat(users.findById(jane.getId()).orElseThrow().getEmail()).isEqualTo(NEW_EMAIL);
        SimpleMailMessage changed = sentEmails(3).stream()
                .filter(m -> "Your Subscription Tracker email was changed".equals(m.getSubject()))
                .findFirst().orElseThrow();
        assertThat(changed.getTo()).containsExactly(EMAIL);

        confirm(token).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.token").isString());
        login(NEW_EMAIL).andExpect(status().isOk());
        login(EMAIL).andExpect(status().isUnauthorized());
    }

    @Test
    void aNewerRequestReplacesTheOlderLink() throws Exception {
        String first = requestEmailChange();
        clearInvocations(mailSender);
        rateLimits.clear();
        update(loggedIn(), withPassword("jane.other@example.com", PASSWORD)).andExpect(status().isOk());
        sentEmails(2);

        confirm(first).andExpect(status().isBadRequest());
        assertThat(users.findById(jane.getId()).orElseThrow().getEmail()).isEqualTo(EMAIL);
    }

    @Test
    void emailChangeRequestsAreRateLimited() throws Exception {
        MockHttpSession session = loggedIn();
        update(session, withPassword(NEW_EMAIL, PASSWORD)).andExpect(status().isOk());

        update(session, withPassword("jane.other@example.com", PASSWORD))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errors.form").isString());
        // Nothing from the rejected request was saved.
        assertThat(emailTokens.count()).isEqualTo(1);
    }

    @Test
    void emailTakenBeforeConfirmationIsAConflict() throws Exception {
        String token = requestEmailChange();
        users.save(new User("Other", "Person", NEW_EMAIL, passwordEncoder.encode(PASSWORD), "8165550199"));

        confirm(token).andExpect(status().isConflict()).andExpect(jsonPath("$.errors.email").isString());
        assertThat(users.findById(jane.getId()).orElseThrow().getEmail()).isEqualTo(EMAIL);
    }

    @Test
    void emailUsedByAnotherAccountIsRejectedUpFront() throws Exception {
        users.save(new User("Other", "Person", NEW_EMAIL, passwordEncoder.encode(PASSWORD), "8165550199"));

        update(loggedIn(), withPassword(NEW_EMAIL, PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.email").value("Email already registered."));
        assertThat(emailTokens.count()).isZero();
    }

    @Test
    void malformedOrUnknownTokensGetTheSameAnswer() throws Exception {
        String malformed = confirm("not-a-token").andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        String unknown = confirm(SecureTokens.generate()).andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertThat(malformed).isEqualTo(unknown);
    }

    @Test
    void confirmationAttemptsAreRateLimited() throws Exception {
        for (int i = 0; i < 10; i++) confirm(SecureTokens.generate()).andExpect(status().isBadRequest());
        confirm(SecureTokens.generate()).andExpect(status().isTooManyRequests());
    }

    @Test
    void confirmingCancelsResetLinksSentToTheOldAddress() throws Exception {
        String token = requestEmailChange();
        String resetToken = passwordResetService.issueToken(EMAIL).orElseThrow().token();

        confirm(token).andExpect(status().isOk());

        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("token", resetToken, "password", "ThirdPassword789!"))))
                .andExpect(status().isBadRequest());
    }

    // ---- Helpers ----

    private String requestEmailChange() throws Exception {
        update(loggedIn(), withPassword(NEW_EMAIL, PASSWORD)).andExpect(status().isOk());
        return tokenFrom(emailTo(sentEmails(2), NEW_EMAIL));
    }

    private Map<String, Object> info(String email) {
        return Map.of("firstName", "Jane", "lastName", "Doe", "email", email, "phone", PHONE);
    }

    private Map<String, Object> withPassword(String email, String password) {
        Map<String, Object> fields = new HashMap<>(info(email));
        fields.put("currentPassword", password);
        return fields;
    }

    private ResultActions update(MockHttpSession session, Map<String, Object> fields) throws Exception {
        return mvc.perform(put("/api/profile").session(session)
                .contentType(MediaType.APPLICATION_JSON).content(body(fields)));
    }

    private ResultActions confirm(String token) throws Exception {
        return mvc.perform(post("/api/profile/email/confirm").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("token", token))));
    }

    private ResultActions login(String email) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", email, "password", PASSWORD))));
    }

    private MockHttpSession loggedIn() throws Exception {
        return (MockHttpSession) login(EMAIL).andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private String body(Map<String, ?> fields) throws Exception {
        return mapper.writeValueAsString(fields);
    }

    private List<SimpleMailMessage> sentEmails(int count) {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(MAIL_WAIT_MS).times(count)).send(captor.capture());
        return captor.getAllValues();
    }

    private static SimpleMailMessage emailTo(List<SimpleMailMessage> emails, String address) {
        return emails.stream().filter(m -> List.of(m.getTo()).contains(address)).findFirst().orElseThrow();
    }

    private static String tokenFrom(SimpleMailMessage email) {
        Matcher matcher = LINK.matcher(email.getText());
        assertThat(matcher.find()).as("confirmation link in the email").isTrue();
        return matcher.group(1);
    }
}
