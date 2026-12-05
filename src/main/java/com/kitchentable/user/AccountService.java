package com.kitchentable.user;

import com.kitchentable.config.Messages;
import com.kitchentable.settings.SystemSettingRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.BindingResult;

import java.util.Locale;

@Service
public class AccountService {

    private final UserRepository userRepository;
    private final SystemSettingRepository settingRepository;
    private final PasswordEncoder passwordEncoder;

    public AccountService(
            UserRepository userRepository,
            SystemSettingRepository settingRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.settingRepository = settingRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public boolean isRegistrationOpen() {
        return settingRepository.findById("registration.open")
                .map(s -> Boolean.parseBoolean(s.getValue()))
                .orElse(true);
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
        return userRepository.save(user);
    }

    public static class RegistrationClosedException extends RuntimeException {
        public RegistrationClosedException(String message) {
            super(message);
        }
    }
}
