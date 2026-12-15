// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.security;

import com.cosmos.multiagent.config.AppProperties;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Component
public class AnonymousDemoFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(AnonymousDemoFilter.class);
    static final String DEMO_COOKIE_NAME = "DEMO_USER_ID";

    private final AppProperties props;
    private final Environment env;

    public AnonymousDemoFilter(AppProperties props, Environment env) {
        this.props = props;
        this.env = env;
    }

    @PostConstruct
    void validateNotProd() {
        if (props.security().anonymousDemo()) {
            if (env.acceptsProfiles(Profiles.of("prod"))) {
                throw new IllegalStateException("app.security.anonymous-demo=true is forbidden on the 'prod' profile");
            }
            logger.warn("SECURITY WARNING: app.security.anonymous-demo=true is enabled. Do NOT use in production.");
        }
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (props.security().anonymousDemo()
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String demoUserId = extractDemoCookie(request);
            if (demoUserId == null) {
                demoUserId = "demo-" + UUID.randomUUID();
                ResponseCookie cookie = ResponseCookie.from(DEMO_COOKIE_NAME, demoUserId)
                        .httpOnly(true)
                        .secure(request.isSecure())
                        .sameSite("Lax")
                        .path("/")
                        .maxAge(Duration.ofDays(7))
                        .build();
                response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
            }
            CurrentUser demoUser = new CurrentUser(demoUserId, props.security().defaultTenant(), null);
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    demoUser, null, List.of(new SimpleGrantedAuthority("ROLE_DEMO")));
            SecurityContextHolder.getContext().setAuthentication(auth);
        }
        filterChain.doFilter(request, response);
    }

    private static String extractDemoCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (DEMO_COOKIE_NAME.equals(cookie.getName())
                    && cookie.getValue() != null
                    && !cookie.getValue().isBlank()) {
                return cookie.getValue().trim();
            }
        }
        return null;
    }
}
