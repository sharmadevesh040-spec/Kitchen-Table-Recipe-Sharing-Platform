package com.kitchentable;

import com.kitchentable.activity.ActivityLogRepository;
import com.kitchentable.config.Messages;
import com.kitchentable.settings.SettingsService;
import com.kitchentable.settings.SystemSetting;
import com.kitchentable.settings.SystemSettingRepository;
import com.kitchentable.user.Role;
import com.kitchentable.user.User;
import com.kitchentable.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthAndSecurityTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SystemSettingRepository settingRepository;

    @Autowired
    private SettingsService settingsService;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanDatabase() {
        activityLogRepository.deleteAll();
        userRepository.deleteAll();
        settingRepository.deleteAll();
        settingsService.refreshCache();
    }

    @Test
    void anonymousIsRedirectedToLoginFromProtectedRoutes() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/my"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/recipes/new"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void roleAccessIsEnforcedWithStyled403() throws Exception {
        mockMvc.perform(get("/admin").with(user("cook@example.com").roles("USER")))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("403 Forbidden")));

        mockMvc.perform(get("/my").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("403 Forbidden")));

        mockMvc.perform(get("/recipes/new").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("403 Forbidden")));
    }

    @Test
    void postWithoutCsrfTokenIsRefused() throws Exception {
        mockMvc.perform(post("/register")
                        .param("name", "Test User")
                        .param("email", "test@example.com")
                        .param("password", "Secret@123")
                        .param("confirmPassword", "Secret@123"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/logout").with(user("cook@example.com").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void registrationCreatesUserAndRejectsDuplicateCaseInsensitively() throws Exception {
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("name", "Ananya Rao")
                        .param("email", "Ananya@Example.COM")
                        .param("password", "Cook@12345")
                        .param("confirmPassword", "Cook@12345"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        User saved = userRepository.findByEmailIgnoreCase("ananya@example.com").orElseThrow();
        assertThat(saved.getEmail()).isEqualTo("ananya@example.com");
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(passwordEncoder.matches("Cook@12345", saved.getPasswordHash())).isTrue();

        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("name", "Duplicate")
                        .param("email", "ANANYA@example.com")
                        .param("password", "Cook@12345")
                        .param("confirmPassword", "Cook@12345"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(Messages.EMAIL_ALREADY_IN_USE)))
                .andExpect(content().string(containsString("Duplicate")));
    }

    @Test
    void closedRegistrationRefusesGetFormAndPost() throws Exception {
        settingRepository.save(new SystemSetting("registration.open", "false"));
        settingsService.refreshCache();

        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(Messages.REGISTRATION_CLOSED)));

        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("name", "New Person")
                        .param("email", "new@example.com")
                        .param("password", "Cook@12345")
                        .param("confirmPassword", "Cook@12345"))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString(Messages.REGISTRATION_CLOSED)));

        assertThat(userRepository.findByEmailIgnoreCase("new@example.com")).isEmpty();
    }

    @Test
    void loginRedirectsByRoleAndShowsGenericErrorsAndDisabledNotice() throws Exception {
        createUser("Cook", "cook@example.com", "Cook@12345", Role.USER, true);
        createUser("Admin", "admin@example.com", "Admin@12345", Role.ADMIN, true);
        createUser("Disabled", "disabled@example.com", "Cook@12345", Role.USER, false);

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "cook@example.com")
                        .param("password", "Cook@12345"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/recipes"));

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "admin@example.com")
                        .param("password", "Admin@12345"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        MvcResult unknownEmail = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "nobody@example.com")
                        .param("password", "WrongPass1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"))
                .andReturn();

        MvcResult wrongPassword = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "cook@example.com")
                        .param("password", "WrongPass1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"))
                .andReturn();

        assertThat(unknownEmail.getResponse().getRedirectedUrl())
                .isEqualTo(wrongPassword.getResponse().getRedirectedUrl());

        mockMvc.perform(get("/login?error"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(Messages.LOGIN_INVALID)));

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "disabled@example.com")
                        .param("password", "Cook@12345"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?disabled"));

        mockMvc.perform(get("/login?disabled"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(Messages.LOGIN_DISABLED)));
    }

    @Test
    void disabledOrDeletedUserSessionStopsWorkingOnNextRequest() throws Exception {
        User cook = createUser("Cook", "cook@example.com", "Cook@12345", Role.USER, true);

        MvcResult loginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "cook@example.com")
                        .param("password", "Cook@12345"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(session).isNotNull();

        cook.setEnabled(false);
        userRepository.save(cook);

        mockMvc.perform(get("/recipes/new").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        User second = createUser("Second", "second@example.com", "Cook@12345", Role.USER, true);
        MvcResult secondLogin = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "second@example.com")
                        .param("password", "Cook@12345"))
                .andReturn();
        MockHttpSession secondSession = (MockHttpSession) secondLogin.getRequest().getSession(false);

        userRepository.deleteById(second.getId());

        mockMvc.perform(get("/recipes/new").session(secondSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void h2ConsoleIsNotReachable() throws Exception {
        mockMvc.perform(get("/h2-console"))
                .andExpect(status().is3xxRedirection());
    }

    private User createUser(String name, String email, String rawPassword, Role role, boolean enabled) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setEnabled(enabled);
        return userRepository.save(user);
    }
}
