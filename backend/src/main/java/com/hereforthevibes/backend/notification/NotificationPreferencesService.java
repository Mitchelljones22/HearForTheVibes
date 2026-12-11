package com.hereforthevibes.backend.notification;

import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class NotificationPreferencesService {
    private final NotificationPreferencesRepository preferences;
    private final UserRepository userRepository;

    public NotificationPreferencesService(NotificationPreferencesRepository preferences,
                                          UserRepository userRepository) {
        this.preferences = preferences;
        this.userRepository = userRepository;
    }

    public NotificationSettings get(Long userId) {
        return preferences.findById(userId)
                .map(NotificationPreferences::toSettings)
                .orElse(NotificationSettings.DEFAULTS);
    }

    /** Settings for several users in one query; users without a row get the defaults. */
    public Map<Long, NotificationSettings> getAll(Collection<Long> userIds) {
        Map<Long, NotificationSettings> settings = new HashMap<>();
        userIds.forEach(id -> settings.put(id, NotificationSettings.DEFAULTS));
        preferences.findAllById(userIds).forEach(p -> settings.put(p.getUserId(), p.toSettings()));
        return settings;
    }

    /** Users who turned on the weekly summary, with their accounts loaded. */
    public List<User> weeklySummaryRecipients() {
        return preferences.findWeeklySummaryRecipients().stream().map(NotificationPreferences::getUser).toList();
    }

    @Transactional
    public NotificationSettings update(Long userId, NotificationSettings settings) {
        preferences.findById(userId).ifPresentOrElse(
                existing -> existing.apply(settings),
                () -> preferences.save(new NotificationPreferences(userRepository.getReferenceById(userId), settings)));
        return settings;
    }
}
