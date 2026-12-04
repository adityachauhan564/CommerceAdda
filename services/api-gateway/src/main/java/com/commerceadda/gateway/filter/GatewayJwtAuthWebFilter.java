package com.commerceadda.gateway.filter;

import com.commerceadda.gateway.security.GatewayJwtService;
import com.commerceadda.gateway.security.GatewayUserPrincipal;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Strips any client-supplied X-User-* / X-Seller-Id headers to prevent spoofing,
 * validates Bearer JWTs when present, populates ReactiveSecurityContextHolder,
 * and injects trusted identity headers for downstream microservices.
 */
public class GatewayJwtAuthWebFilter implements WebFilter {

    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLES_HEADER = "X-User-Roles";
    public static final String USER_EMAIL_HEADER = "X-User-Email";
    public static final String SELLER_ID_HEADER = "X-Seller-Id";
    private static final String BEARER_PREFIX = "Bearer ";

    private final GatewayJwtService jwtService;

    public GatewayJwtAuthWebFilter(GatewayJwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);

        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            try {
                GatewayUserPrincipal principal = jwtService.parseToken(token);
                List<SimpleGrantedAuthority> authorities = principal.roles().stream()
                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                        .toList();
                var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);

                ServerHttpRequest trustedRequest = sanitizeAndInjectHeaders(exchange.getRequest(), principal);
                return chain.filter(exchange.mutate().request(trustedRequest).build())
                        .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication));
            } catch (RuntimeException ex) {
                ServerHttpRequest sanitized = stripIdentityHeaders(exchange.getRequest());
                return chain.filter(exchange.mutate().request(sanitized).build());
            }
        }

        ServerHttpRequest sanitized = stripIdentityHeaders(exchange.getRequest());
        return chain.filter(exchange.mutate().request(sanitized).build());
    }

    private ServerHttpRequest stripIdentityHeaders(ServerHttpRequest request) {
        return request.mutate()
                .headers(headers -> {
                    headers.remove(USER_ID_HEADER);
                    headers.remove(USER_ROLES_HEADER);
                    headers.remove(USER_EMAIL_HEADER);
                    headers.remove(SELLER_ID_HEADER);
                })
                .build();
    }

    private ServerHttpRequest sanitizeAndInjectHeaders(
            ServerHttpRequest request,
            GatewayUserPrincipal principal
    ) {
        String joinedRoles = principal.roles().stream().sorted().reduce((a, b) -> a + "," + b).orElse("");
        return request.mutate()
                .headers(headers -> {
                    headers.remove(USER_ID_HEADER);
                    headers.remove(USER_ROLES_HEADER);
                    headers.remove(USER_EMAIL_HEADER);
                    headers.remove(SELLER_ID_HEADER);
                    headers.set(USER_ID_HEADER, principal.userId().toString());
                    headers.set(USER_ROLES_HEADER, joinedRoles);
                    if (principal.email() != null) {
                        headers.set(USER_EMAIL_HEADER, principal.email());
                    }
                    if (principal.sellerId() != null) {
                        headers.set(SELLER_ID_HEADER, principal.sellerId().toString());
                    }
                })
                .build();
    }
}
