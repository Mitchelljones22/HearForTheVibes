package com.hereforthevibes.backend.profile;

import com.hereforthevibes.backend.common.AppTime;
import com.hereforthevibes.backend.emailchange.EmailChangeTokenRepository;
import com.hereforthevibes.backend.notification.NotificationPreferencesRepository;
import com.hereforthevibes.backend.notification.NotificationPreferencesService;
import com.hereforthevibes.backend.notification.NotificationSettings;
import com.hereforthevibes.backend.notification.SentNotificationRepository;
import com.hereforthevibes.backend.password.PasswordResetService;
import com.hereforthevibes.backend.password.PasswordResetTokenRepository;
import com.hereforthevibes.backend.plaid.PlaidItem;
import com.hereforthevibes.backend.plaid.PlaidItemRepository;
import com.hereforthevibes.backend.subscription.Subscription;
import com.hereforthevibes.backend.subscription.SubscriptionRepository;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** DELETE /api/profile: only the session's own account, only with the password twice and the box ticked. */
@SpringBootTest(properties = {"plaid.client-id=", "plaid.secret="})
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
class AccountDeletionTests {
    private static final String JANE = "jane@example.com";
    private static final String BOB = "bob@example.com";
    private static final String PASSWORD = "DeleteTest123!";
    private static final String WRONG = "WrongPassword1!";
    private static final long MAIL_WAIT_MS = 2000;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired PlaidItemRepository plaidItems;
    @Autowired PasswordResetTokenRepository resetTokens;
    @Autowired EmailChangeTokenRepository emailChangeTokens;
    @Autowired NotificationPreferencesRepository notificationPreferences;
    @Autowired SentNotificationRepository sentNotifications;
    @Autowired NotificationPreferencesService notificationPreferencesService;
    @Autowired PasswordResetService passwordResetService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired AppTime time;
    @MockitoBean JavaMailSender mailSender;

    private User jane;
    private User bob;

    @BeforeEach
    void setUp() {
        sentNotifications.deleteAll();
        notificationPreferences.deleteAll();
        emailChangeTokens.deleteAll();
        resetTokens.deleteAll();
        subscriptions.deleteAll();
        plaidItems.deleteAll();
        users.deleteAll();
        jane = createUserWithData("Jane", JANE, "8165550123");
        bob = createUserWithData("Bob", BOB, "8165550124");
    }

    @Test
    void sendsAThankYouEmailToTheDeletedAddress() throws Exception {
        deleteAccount(loggedInSession(JANE), body(PASSWORD, PASSWORD, true)).andExpect(status().isNoContent());

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(MAIL_WAIT_MS).times(1)).send(captor.capture());
        SimpleMailMessage email = captor.getValue();
        assertThat(email.getTo()).containsExactly(JANE);
        assertThat(email.getSubject()).isEqualTo("Your Subscription Tracker account was deleted");
        DateTimeFormatter date = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);
        String created = date.format(time.dateOf(jane.getCreatedAt()));
        assertThat(email.getText()).contains("Hi Jane,").contains("Thank you for using Subscription Tracker")
                .contains("Account life: " + created + " - " + date.format(time.today()));
    }

    @Test
    void noEmailWhenNothingWasDeleted() throws Exception {
        deleteAccount(loggedInSession(JANE), body(WRONG, WRONG, true)).andExpect(status().isBadRequest());
        deleteAccount(loggedInSession(JANE), body(PASSWORD, PASSWORD, false)).andExpect(status().isBadRequest());

        verify(mailSender, after(500).never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void deletesTheAccountAndEverythingItOwns() throws Exception {
        MockHttpSession session = loggedInSession(JANE);

        deleteAccount(session, body(PASSWORD, PASSWORD, true)).andExpect(status().isNoContent());

        assertThat(users.findById(jane.getId())).isEmpty();
        assertThat(subscriptions.findByUser_IdOrderByNextRenewalDateAsc(jane.getId())).isEmpty();
        assertThat(plaidItems.findByUser_IdOrderByLinkedAtAsc(jane.getId())).isEmpty();
        assertThat(notificationPreferences.findById(jane.getId())).isEmpty();
        assertThat(resetTokens.count()).isEqualTo(1); // Bob's
        assertThat(session.isInvalid()).isTrue();
        login(JANE).andExpect(status().isUnauthorized());
    }

    @Test
    void leavesEveryOtherAccountUntouched() throws Exception {
        long bobSubscriptions = subscriptions.findByUser_IdOrderByNextRenewalDateAsc(bob.getId()).size();
        long bobBanks = plaidItems.findByUser_IdOrderByLinkedAtAsc(bob.getId()).size();

        deleteAccount(loggedInSession(JANE), body(PASSWORD, PASSWORD, true)).andExpect(status().isNoContent());

        assertThat(users.count()).isEqualTo(1);
        assertThat(users.findById(bob.getId())).isPresent();
        assertThat(subscriptions.findByUser_IdOrderByNextRenewalDateAsc(bob.getId())).hasSize((int) bobSubscriptions);
        assertThat(plaidItems.findByUser_IdOrderByLinkedAtAsc(bob.getId())).hasSize((int) bobBanks);
        assertThat(notificationPreferences.findById(bob.getId())).isPresent();
        assertThat(resetTokens.count()).isEqualTo(1);
        login(BOB).andExpect(status().isOk());
    }

    @Test
    void anotherUsersIdInTheBodyIsIgnored() throws Exception {
        Map<String, Object> request = new HashMap<>(body(PASSWORD, PASSWORD, true));
        request.put("id", bob.getId());
        request.put("userId", bob.getId());

        deleteAccount(loggedInSession(JANE), request).andExpect(status().isNoContent());

        assertThat(users.findById(jane.getId())).isEmpty();
        assertThat(users.findById(bob.getId())).isPresent();
    }

    @Test
    void anotherSessionOfTheDeletedAccountStopsWorking() throws Exception {
        MockHttpSession otherDevice = loggedInSession(JANE);

        deleteAccount(loggedInSession(JANE), body(PASSWORD, PASSWORD, true)).andExpect(status().isNoContent());

        mvc.perform(get("/api/auth/me").session(otherDevice)).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordDeletesNothing() throws Exception {
        deleteAccount(loggedInSession(JANE), body(WRONG, WRONG, true))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("Password is incorrect."));
        assertNothingDeleted();
    }

    @Test
    void passwordsMustMatch() throws Exception {
        deleteAccount(loggedInSession(JANE), body(PASSWORD, PASSWORD + "x", true))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.confirmPassword").value("Passwords do not match."));
        assertNothingDeleted();
    }

    @Test
    void checkboxMustBeTicked() throws Exception {
        deleteAccount(loggedInSession(JANE), body(PASSWORD, PASSWORD, false))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.confirmed").isString());

        Map<String, Object> missing = new HashMap<>(body(PASSWORD, PASSWORD, true));
        missing.remove("confirmed");
        deleteAccount(loggedInSession(JANE), missing)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.confirmed").isString());
        assertNothingDeleted();
    }

    @Test
    void bothPasswordsAreRequired() throws Exception {
        deleteAccount(loggedInSession(JANE), body("", "", true))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").isString())
                .andExpect(jsonPath("$.errors.confirmPassword").isString());
        assertNothingDeleted();
    }

    @Test
    void sqlInPasswordIsJustAWrongPassword() throws Exception {
        String injection = "' OR '1'='1'; DELETE FROM users; --";
        deleteAccount(loggedInSession(JANE), body(injection, injection, true))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("Password is incorrect."));
        assertNothingDeleted();
    }

    @Test
    void tooManyWrongPasswordsSignsTheSessionOut() throws Exception {
        MockHttpSession session = loggedInSession(JANE);
        for (int i = 1; i < ProfileController.MAX_FAILED_PASSWORD_CHECKS; i++) {
            deleteAccount(session, body(WRONG, WRONG, true)).andExpect(status().isBadRequest());
        }

        deleteAccount(session, body(WRONG, WRONG, true)).andExpect(status().isUnauthorized());

        assertThat(session.isInvalid()).isTrue();
        assertNothingDeleted();
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(delete("/api/profile").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body(PASSWORD, PASSWORD, true))))
                .andExpect(status().isUnauthorized());
        assertNothingDeleted();
    }

    @Test
    void passwordsAreNeverEchoedBack() throws Exception {
        String response = deleteAccount(loggedInSession(JANE), body(PASSWORD, PASSWORD + "x", true))
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain(PASSWORD);
    }

    private void assertNothingDeleted() {
        assertThat(users.count()).isEqualTo(2);
        assertThat(subscriptions.count()).isEqualTo(4);
        assertThat(plaidItems.count()).isEqualTo(2);
        assertThat(notificationPreferences.count()).isEqualTo(2);
        assertThat(resetTokens.count()).isEqualTo(2);
    }

    private User createUserWithData(String name, String email, String phone) {
        User user = users.save(new User(name, "Doe", email, passwordEncoder.encode(PASSWORD), phone));
        for (String service : new String[]{"Netflix", "Spotify"}) {
            subscriptions.save(new Subscription(user, service, "Standard", Subscription.Category.ENTERTAINMENT,
                    new BigDecimal("9.99"), Subscription.BillingCycle.MONTHLY, LocalDate.now().plusDays(10), null));
        }
        plaidItems.save(new PlaidItem(user, "item-" + name, "access-sandbox-" + name, "First Platypus Bank"));
        notificationPreferencesService.update(user.getId(), new NotificationSettings(true, 3, true, false));
        passwordResetService.issueToken(email).orElseThrow();
        return user;
    }

    private static Map<String, Object> body(String password, String confirmPassword, boolean confirmed) {
        return Map.of("password", password, "confirmPassword", confirmPassword, "confirmed", confirmed);
    }

    private ResultActions deleteAccount(MockHttpSession session, Map<String, Object> request) throws Exception {
        return mvc.perform(delete("/api/profile").session(session)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)));
    }

    private ResultActions login(String email) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", email, "password", PASSWORD))));
    }

    private MockHttpSession loggedInSession(String email) throws Exception {
        return (MockHttpSession) login(email).andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }
}
