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
import org.springframework.jdbc.core.JdbcTemplate;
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
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
class NotificationTests {
    private static final String EMAIL = "jane@example.com";
    private static final String PASSWORD = "OldPassword123!";
    private static final String OTHER_EMAIL = "other@example.com";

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
    @Autowired SentNotificationCleanup cleanup;
    @Autowired JdbcTemplate jdbc;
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

    // TC-SET-001 step 2: a user who never changed anything sees the defaults.
    @Test
    void newAccountsStartWithTheDefaultSettings() throws Exception {
        mvc.perform(get("/api/profile").session(loggedIn()))
                .andExpect(jsonPath("$.notifications.renewalReminders").value(true))
                .andExpect(jsonPath("$.notifications.reminderDaysBefore").value(3))
                .andExpect(jsonPath("$.notifications.weeklySummary").value(false))
                .andExpect(jsonPath("$.notifications.priceChangeAlerts").value(false));
        assertThat(preferences.count()).isZero();
    }

    // TC-SET-001 steps 3 to 5: off, then on with 7 days; out-of-range values are refused and 7 is kept.
    @Test
    void anOutOfRangeLeadTimeIsRefusedAndTheSavedOneKept() throws Exception {
        MockHttpSession session = loggedIn();
        saveSettings(session, settings(false, 3, false)).andExpect(status().isOk())
                .andExpect(jsonPath("$.renewalReminders").value(false));
        saveSettings(session, settings(true, 7, false)).andExpect(status().isOk())
                .andExpect(jsonPath("$.renewalReminders").value(true))
                .andExpect(jsonPath("$.reminderDaysBefore").value(7));

        for (int days : new int[] {0, 31, -1}) {
            saveSettings(session, settings(true, days, false))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.*", hasItem("Choose 1, 3 or 7 days.")));
        }

        mvc.perform(get("/api/profile").session(session))
                .andExpect(jsonPath("$.notifications.renewalReminders").value(true))
                .andExpect(jsonPath("$.notifications.reminderDaysBefore").value(7));
    }

    // TC-SET-001 step 6: the settings are stored, not kept in the session.
    @Test
    void settingsSurviveSigningOutAndBackIn() throws Exception {
        MockHttpSession first = loggedIn();
        saveSettings(first, settings(true, 7, true)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").session(first)).andExpect(status().is2xxSuccessful());

        mvc.perform(get("/api/profile").session(loggedIn()))
                .andExpect(jsonPath("$.notifications.reminderDaysBefore").value(7))
                .andExpect(jsonPath("$.notifications.weeklySummary").value(true));
    }

    // NFR-SEC-002: saving settings changes only the signed-in user's row.
    @Test
    void oneUsersSettingsNeverChangeAnothers() throws Exception {
        users.save(new User("Other", "Person", OTHER_EMAIL, passwordEncoder.encode(PASSWORD), "8165550199"));
        MockHttpSession other = loggedIn(OTHER_EMAIL);
        saveSettings(other, settings(false, 1, true)).andExpect(status().isOk());

        saveSettings(loggedIn(), settings(true, 7, false)).andExpect(status().isOk());

        mvc.perform(get("/api/profile").session(other))
                .andExpect(jsonPath("$.email").value(OTHER_EMAIL))
                .andExpect(jsonPath("$.notifications.renewalReminders").value(false))
                .andExpect(jsonPath("$.notifications.reminderDaysBefore").value(1))
                .andExpect(jsonPath("$.notifications.weeklySummary").value(true));
        assertThat(preferences.count()).isEqualTo(2);
    }

    @Test
    void alertsAreNeverCached() throws Exception {
        mvc.perform(get("/api/notifications").session(loggedIn()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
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
        User other = users.save(new User("Other", "Person", OTHER_EMAIL,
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
        assertThat(email.getText()).contains("Netflix").contains("$9.99")
                .contains("http://localhost:5173/settings");
    }

    @Test
    void pausedAndCancelledSubscriptionsGetNoReminderEmail() {
        Subscription paused = subscription(jane, "Hulu", today.plusDays(1));
        paused.setStatus(Subscription.Status.PAUSED);
        subscriptions.save(paused);
        Subscription cancelled = subscription(jane, "Disney", today.plusDays(1));
        cancelled.setStatus(Subscription.Status.CANCELLED);
        subscriptions.save(cancelled);

        assertThat(reminderJob.sendDueReminders()).isZero();
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    // NFR-SEC-002: each reminder goes only to the subscription's owner and names only their service.
    @Test
    void eachReminderGoesOnlyToTheSubscriptionsOwner() {
        User other = users.save(new User("Other", "Person", OTHER_EMAIL,
                passwordEncoder.encode(PASSWORD), "8165550199"));
        subscription(jane, "Netflix", today.plusDays(1));
        subscription(other, "Spotify", today.plusDays(1));

        assertThat(reminderJob.sendDueReminders()).isEqualTo(2);

        List<SimpleMailMessage> emails = sentEmails(2);
        assertThat(emailTo(emails, EMAIL).getText()).contains("Netflix").doesNotContain("Spotify");
        assertThat(emailTo(emails, OTHER_EMAIL).getText()).contains("Spotify").doesNotContain("Netflix");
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

    // NFR-SEC-002: a summary lists only its reader's subscriptions.
    @Test
    void eachWeeklySummaryListsOnlyItsReadersSubscriptions() throws Exception {
        User other = users.save(new User("Other", "Person", OTHER_EMAIL, passwordEncoder.encode(PASSWORD), "8165550199"));
        subscription(jane, "Netflix", today.plusDays(2));
        subscription(other, "Spotify", today.plusDays(2));
        saveSettings(loggedIn(), settings(true, 3, true)).andExpect(status().isOk());
        saveSettings(loggedIn(OTHER_EMAIL), settings(true, 3, true)).andExpect(status().isOk());

        assertThat(summaryJob.sendWeeklySummaries()).isEqualTo(2);

        List<SimpleMailMessage> emails = sentEmails(2);
        assertThat(emailTo(emails, EMAIL).getText()).contains("Netflix").doesNotContain("Spotify");
        assertThat(emailTo(emails, OTHER_EMAIL).getText()).contains("Spotify").doesNotContain("Netflix");
    }

    // ---- Cleanup ----

    @Test
    void cleanupForgetsOnlySentRecordsOlderThanSixtyDays() {
        subscription(jane, "Netflix", today.plusDays(1));
        subscription(jane, "Spotify", today.plusDays(2));
        assertThat(reminderJob.sendDueReminders()).isEqualTo(2);
        jdbc.update("update sent_notifications set sent_at = ? where reference_key like ?",
                Timestamp.from(Instant.now().minus(Duration.ofDays(61))), "%" + today.plusDays(1));

        cleanup.deleteOldRecords();

        assertThat(jdbc.queryForList("select reference_key from sent_notifications", String.class))
                .singleElement().asString().endsWith(today.plusDays(2).toString());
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

    private static Map<String, Object> settings(boolean reminders, int daysBefore, boolean weeklySummary) {
        return Map.of("renewalReminders", reminders, "reminderDaysBefore", daysBefore,
                "weeklySummary", weeklySummary, "priceChangeAlerts", false);
    }

    private MockHttpSession loggedIn() throws Exception {
        return loggedIn(EMAIL);
    }

    private MockHttpSession loggedIn(String email) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private List<SimpleMailMessage> sentEmails(int count) {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(count)).send(captor.capture());
        return captor.getAllValues();
    }

    private static SimpleMailMessage emailTo(List<SimpleMailMessage> emails, String address) {
        return emails.stream().filter(m -> List.of(m.getTo()).contains(address)).findFirst().orElseThrow();
    }
}
