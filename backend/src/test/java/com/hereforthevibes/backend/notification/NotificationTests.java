package com.hereforthevibes.backend.notification;

import com.hereforthevibes.backend.common.AppTime;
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
import org.springframework.mail.MailSendException;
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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
class NotificationTests {
    private static final String EMAIL = "jane@example.com";
    private static final String PASSWORD = "OldPassword123!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired NotificationPreferencesRepository preferences;
    @Autowired SentNotificationRepository sent;
    @Autowired RenewalReminderJob reminderJob;
    @Autowired WeeklySummaryJob summaryJob;
    @Autowired AppTime time;
    @Autowired PasswordEncoder passwordEncoder;
    @MockitoBean JavaMailSender mailSender;

    private User jane;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        sent.deleteAll();
        preferences.deleteAll();
        subscriptions.deleteAll();
        users.deleteAll();
        jane = users.save(new User("Jane", "Doe", EMAIL, passwordEncoder.encode(PASSWORD), "8165550123"));
        today = time.today();
    }

    // ---- Settings ----

    @Test
    void settingsAreSavedForTheSignedInUser() throws Exception {
        MockHttpSession session = loggedIn();
        saveSettings(session, Map.of("renewalReminders", false, "reminderDaysBefore", 7,
                "weeklySummary", true, "priceChangeAlerts", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reminderDaysBefore").value(7));

        mvc.perform(get("/api/profile").session(session))
                .andExpect(jsonPath("$.notifications.renewalReminders").value(false))
                .andExpect(jsonPath("$.notifications.reminderDaysBefore").value(7))
                .andExpect(jsonPath("$.notifications.weeklySummary").value(true))
                .andExpect(jsonPath("$.notifications.priceChangeAlerts").value(true))
                .andExpect(jsonPath("$.notifications.unusualCharges").doesNotExist());
    }

    @Test
    void reminderDaysMustBeOneThreeOrSeven() throws Exception {
        saveSettings(loggedIn(), Map.of("renewalReminders", true, "reminderDaysBefore", 5,
                "weeklySummary", false, "priceChangeAlerts", false))
                .andExpect(status().isBadRequest());
        assertThat(preferences.count()).isZero();
    }

    @Test
    void everySettingIsRequired() throws Exception {
        saveSettings(loggedIn(), Map.of("renewalReminders", true))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.weeklySummary").isString());
    }

    @Test
    void settingsAndAlertsRequireLogin() throws Exception {
        mvc.perform(put("/api/profile/notifications").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
    }

    // ---- In-app alerts ----

    @Test
    void alertsListActiveRenewalsInsideTheReminderWindow() throws Exception {
        Subscription soon = subscription(jane, "Netflix", today.plusDays(2));
        subscription(jane, "Spotify", today.plusDays(5));
        Subscription paused = subscription(jane, "Hulu", today.plusDays(1));
        paused.setStatus(Subscription.Status.PAUSED);
        subscriptions.save(paused);
        User other = users.save(new User("Other", "Person", "other@example.com",
                passwordEncoder.encode(PASSWORD), "8165550199"));
        subscription(other, "Someone else's", today.plusDays(1));

        mvc.perform(get("/api/notifications").session(loggedIn()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].serviceName").value("Netflix"))
                .andExpect(jsonPath("$[0].daysUntil").value(2))
                .andExpect(jsonPath("$[0].id").value("renewal-" + soon.getId() + "-" + soon.getNextRenewalDate()));
    }

    @Test
    void noAlertsWhenRenewalRemindersAreOff() throws Exception {
        subscription(jane, "Netflix", today.plusDays(1));
        MockHttpSession session = loggedIn();
        saveSettings(session, Map.of("renewalReminders", false, "reminderDaysBefore", 3,
                "weeklySummary", false, "priceChangeAlerts", false)).andExpect(status().isOk());

        mvc.perform(get("/api/notifications").session(session)).andExpect(jsonPath("$.length()").value(0));
    }

    // ---- Renewal reminder emails ----

    @Test
    void remindersGoOutOncePerRenewal() {
        subscription(jane, "Netflix", today.plusDays(3));
        subscription(jane, "Later", today.plusDays(4));

        assertThat(reminderJob.sendDueReminders()).isEqualTo(1);
        assertThat(reminderJob.sendDueReminders()).isZero();

        SimpleMailMessage email = sentEmails(1).getFirst();
        assertThat(email.getTo()).containsExactly(EMAIL);
        assertThat(email.getSubject()).isEqualTo("A subscription renews soon").doesNotContain("Netflix");
        assertThat(email.getText()).contains("Netflix").contains("$9.99");
    }

    @Test
    void remindersFollowTheUsersSettings() throws Exception {
        subscription(jane, "Netflix", today.plusDays(6));
        assertThat(reminderJob.sendDueReminders()).isZero();

        saveSettings(loggedIn(), Map.of("renewalReminders", true, "reminderDaysBefore", 7,
                "weeklySummary", false, "priceChangeAlerts", false)).andExpect(status().isOk());
        assertThat(reminderJob.sendDueReminders()).isEqualTo(1);
    }

    @Test
    void aFailedEmailIsRetriedOnTheNextRun() {
        subscription(jane, "Netflix", today.plusDays(1));
        doThrow(new MailSendException("down")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThat(reminderJob.sendDueReminders()).isZero();
        assertThat(sent.count()).isZero();

        reset(mailSender);
        assertThat(reminderJob.sendDueReminders()).isEqualTo(1);
    }

    // ---- Weekly summary ----

    @Test
    void weeklySummaryOnlyGoesToUsersWhoTurnedItOn() throws Exception {
        subscription(jane, "Netflix", today.plusDays(2));
        assertThat(summaryJob.sendWeeklySummaries()).isZero();

        saveSettings(loggedIn(), Map.of("renewalReminders", true, "reminderDaysBefore", 3,
                "weeklySummary", true, "priceChangeAlerts", false)).andExpect(status().isOk());

        assertThat(summaryJob.sendWeeklySummaries()).isEqualTo(1);
        assertThat(summaryJob.sendWeeklySummaries()).isZero();
        SimpleMailMessage email = sentEmails(1).getFirst();
        assertThat(email.getSubject()).isEqualTo("Your weekly subscription summary");
        assertThat(email.getText()).contains("1 active subscription,").contains("Netflix");
    }

    @Test
    void deletingAnAccountDeletesItsNotificationData() throws Exception {
        subscription(jane, "Netflix", today.plusDays(1));
        saveSettings(loggedIn(), Map.of("renewalReminders", true, "reminderDaysBefore", 3,
                "weeklySummary", true, "priceChangeAlerts", false)).andExpect(status().isOk());
        reminderJob.sendDueReminders();

        subscriptions.deleteAll();
        users.deleteById(jane.getId());

        assertThat(preferences.count()).isZero();
        assertThat(sent.count()).isZero();
    }

    // ---- Helpers ----

    private Subscription subscription(User user, String name, LocalDate renews) {
        return subscriptions.save(new Subscription(user, name, "", Subscription.Category.ENTERTAINMENT,
                new BigDecimal("9.99"), Subscription.BillingCycle.MONTHLY, renews, null));
    }

    private ResultActions saveSettings(MockHttpSession session, Map<String, Object> settings) throws Exception {
        return mvc.perform(put("/api/profile/notifications").session(session)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(settings)));
    }

    private MockHttpSession loggedIn() throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", EMAIL, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private List<SimpleMailMessage> sentEmails(int count) {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(count)).send(captor.capture());
        return captor.getAllValues();
    }
}
