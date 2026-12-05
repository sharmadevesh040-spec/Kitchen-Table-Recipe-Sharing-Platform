package com.kitchentable.config;

import com.kitchentable.activity.ActivityService;
import com.kitchentable.activity.ActivityType;
import com.kitchentable.user.ActiveUserRefreshFilter;
import com.kitchentable.user.AppUserPrincipal;
import com.kitchentable.user.Role;
import com.kitchentable.user.UserRepository;
import com.kitchentable.web.GlobalModelAdvice;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.ViewResolver;

import java.util.HashMap;
import java.util.Map;

@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            UserRepository userRepository,
            AuthenticationSuccessHandler loginSuccessHandler,
            AuthenticationFailureHandler loginFailureHandler,
            AccessDeniedHandler accessDeniedHandler
    ) throws Exception {
        ActiveUserRefreshFilter refreshFilter = new ActiveUserRefreshFilter(userRepository);

        http
                .addFilterAfter(refreshFilter, SecurityContextHolderFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/",
                                "/recipes",
                                "/recipes/{id:[0-9]+}",
                                "/login",
                                "/register",
                                "/css/**",
                                "/js/**",
                                "/uploads/**",
                                "/error",
                                "/error/**"
                        ).permitAll()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers(
                                "/my",
                                "/my/**",
                                "/recipes/new",
                                "/recipes/{id:[0-9]+}/edit",
                                "/recipes/{id:[0-9]+}/rate",
                                "/recipes/{id:[0-9]+}/comments"
                        ).hasRole("USER")
                        .requestMatchers(
                                "/recipes/{id:[0-9]+}/delete",
                                "/comments/{id:[0-9]+}/delete"
                        ).authenticated()
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("email")
                        .passwordParameter("password")
                        .successHandler(loginSuccessHandler)
                        .failureHandler(loginFailureHandler)
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout")
                        .permitAll()
                )
                .exceptionHandling(ex -> ex
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .headers(headers -> headers
                        .contentTypeOptions(Customizer.withDefaults())
                );

        return http.build();
    }

    @Bean
    public AccessDeniedHandler accessDeniedHandler(
            ViewResolver viewResolver,
            GlobalModelAdvice globalModelAdvice
    ) {
        return (request, response, accessDeniedException) -> {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("text/html;charset=UTF-8");
            Map<String, Object> model = new HashMap<>();
            model.put("site", globalModelAdvice.siteModel());
            model.put("currentUser", globalModelAdvice.currentUser(SecurityContextHolder.getContext().getAuthentication()));
            try {
                View view = viewResolver.resolveViewName("error/403", LocaleContextHolder.getLocale());
                if (view != null) {
                    view.render(model, request, response);
                    return;
                }
            } catch (Exception ignored) {
                // Fall back to forwarding if direct view rendering fails.
            }
            request.getRequestDispatcher("/error/403").forward(request, response);
        };
    }

    @Bean
    public AuthenticationSuccessHandler loginSuccessHandler(ActivityService activityService) {
        return (request, response, authentication) -> {
            String target = "/recipes";
            if (authentication.getPrincipal() instanceof AppUserPrincipal principal) {
                activityService.record(
                        ActivityType.USER_LOGGED_IN,
                        principal.getId(),
                        principal.getDisplayName(),
                        null,
                        null,
                        "Signed in"
                );
                if (principal.getRole() == Role.ADMIN) {
                    target = "/admin";
                }
            }
            response.sendRedirect(request.getContextPath() + target);
        };
    }

    @Bean
    public AuthenticationFailureHandler loginFailureHandler() {
        return (request, response, exception) -> {
            if (isDisabledException(exception)) {
                response.sendRedirect(request.getContextPath() + "/login?disabled");
            } else {
                response.sendRedirect(request.getContextPath() + "/login?error");
            }
        };
    }

    private static boolean isDisabledException(Throwable throwable) {
        Throwable cursor = throwable;
        while (cursor != null) {
            if (cursor instanceof DisabledException) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }
}
