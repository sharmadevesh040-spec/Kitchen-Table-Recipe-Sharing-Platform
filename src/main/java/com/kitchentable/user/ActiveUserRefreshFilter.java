package com.kitchentable.user;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Reloads the signed-in user on each request so disabled or deleted accounts lose access immediately.
 */
public class ActiveUserRefreshFilter extends OncePerRequestFilter {

    private final UserRepository userRepository;

    public ActiveUserRefreshFilter(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/uploads/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof AppUserPrincipal principal) {
            Optional<User> currentOpt = userRepository.findById(principal.getId());
            if (currentOpt.isEmpty() || !currentOpt.get().isEnabled()) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
            } else {
                User current = currentOpt.get();
                if (current.getRole() != principal.getRole()
                        || !current.getEmail().equals(principal.getUsername())
                        || !current.getName().equals(principal.getDisplayName())) {
                    AppUserPrincipal refreshed = new AppUserPrincipal(current);
                    UsernamePasswordAuthenticationToken updated = new UsernamePasswordAuthenticationToken(
                            refreshed, auth.getCredentials(), refreshed.getAuthorities()
                    );
                    updated.setDetails(auth.getDetails());
                    SecurityContextHolder.getContext().setAuthentication(updated);
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
