package app.queueless;

import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.csrf.CsrfFilter;

@Configuration
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
class Security {
    @Bean UserDetailsService users() {
        return username -> { throw new UsernameNotFoundException("Login unavailable"); };
    }

    @Bean SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/q/*", "/t/*", "/queue.js", "/queue.css",
                        "/api/csrf", "/api/queues/*", "/api/tickets/*").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/queues/*/tickets").permitAll()
                .requestMatchers(HttpMethod.DELETE, "/api/tickets/*").permitAll()
                .anyRequest().denyAll())
            .addFilterAfter(new JoinLimits(), CsrfFilter.class)
            .headers(h -> h.contentSecurityPolicy(p -> p.policyDirectives(
                    "default-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'"))
                .referrerPolicy(r -> r.policy(ReferrerPolicy.NO_REFERRER)))
            .requestCache(c -> c.disable())
            .logout(l -> l.disable())
            .exceptionHandling(e -> e.accessDeniedHandler((req, res, ex) -> {
                res.setStatus(403);
                res.setContentType("application/json");
                res.getWriter().write("{\"error\":\"Request denied. Refresh the page and try again.\"}");
            }))
            .build();
    }
}
