package com.kitchentable.user;

import com.kitchentable.activity.ActivityService;
import com.kitchentable.activity.ActivityType;
import com.kitchentable.config.Messages;
import com.kitchentable.settings.SettingsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.BindingResult;

import java.util.Locale;

@Service
public class AccountService {

    private final UserRepository userRepository;
    private final SettingsService settingsService;
    private final ActivityService activityService;
    private final PasswordEncoder passwordEncoder;

    public AccountService(
            UserRepository userRepository,
            SettingsService settingsService,
            ActivityService activityService,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.settingsService = settingsService;
        this.activityService = activityService;
        this.passwordEncoder = passwordEncoder;
    }

    public boolean isRegistrationOpen() {
        return settingsService.current().registrationOpen();
    }

    @Transactional
    public User register(RegistrationForm form, BindingResult bindingResult) {
        if (!isRegistrationOpen()) {
            throw new RegistrationClosedException(Messages.REGISTRATION_CLOSED);
        }

        String normalizedEmail = form.email() == null ? "" : form.email().trim().toLowerCase(Locale.ROOT);
        if (!normalizedEmail.isEmpty() && userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            bindingResult.rejectValue("email", "duplicate", Messages.EMAIL_ALREADY_IN_USE);
        }

        if (form.password() != null && !form.password().equals(form.confirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "mismatch", Messages.PASSWORD_MISMATCH);
        }

        if (bindingResult.hasErrors()) {
            return null;
        }

        User user = new User();
        user.setName(form.name().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(form.password()));
        user.setRole(Role.USER);
        user.setEnabled(true);
        User saved = userRepository.save(user);
        activityService.record(ActivityType.USER_REGISTERED, saved, null, "Registered account");
        return saved;
    }

    public static class RegistrationClosedException extends RuntimeException {
        public RegistrationClosedException(String message) {
            super(message);
        }
    }
}
