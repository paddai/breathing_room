package com.breathingroom.backend.security;

import com.breathingroom.backend.logic.TokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads "Authorization: Bearer <token>", checks it, and tells Spring Security who the user is AND what role they have.
 * The role is read from the database on every request (never from the token), so turning an account off or changing its role takes effect at once.
 * Only full login tokens count: the short-lived sign-in step tokens are refused here.
 * Not a @Component on purpose: it is added to the security chain only.
 */
public class TokenAuthFilter extends OncePerRequestFilter {

    private final TokenService tokens;
    private final AccountLookup accounts;

    public TokenAuthFilter(TokenService tokens, AccountLookup accounts) {
        this.tokens = tokens;
        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            Optional<Long> userId = tokens.verify(header.substring(7).trim());
            if (userId.isPresent()) {
                Optional<AccountLookup.Account> account = accounts.find(userId.get());
                if (account.isPresent() && account.get().enabled()) {
                    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                            userId.get(), null, List.of(new SimpleGrantedAuthority("ROLE_" + account.get().role()))));
                }
            }
        }
        chain.doFilter(request, response);
    }
}
