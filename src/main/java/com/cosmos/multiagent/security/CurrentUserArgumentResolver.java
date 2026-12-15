// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.security;

import com.cosmos.multiagent.config.AppProperties;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.Map;

@Component
public class CurrentUserArgumentResolver implements HandlerMethodArgumentResolver {

    private final AppProperties props;

    public CurrentUserArgumentResolver(AppProperties props) {
        this.props = props;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return CurrentUser.class.isAssignableFrom(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest,
            WebDataBinderFactory binderFactory) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new IllegalStateException("No authenticated user in SecurityContext");
        }
        Object principal = auth.getPrincipal();
        String defaultTenant = props.security().defaultTenant();

        if (principal instanceof CurrentUser cu) {
            return cu;
        }
        if (principal instanceof OidcUser oidc) {
            return fromClaims(oidc.getClaims(), oidc.getSubject(), oidc.getEmail(), defaultTenant);
        }
        if (principal instanceof OAuth2User oauth2) {
            Map<String, Object> attrs = oauth2.getAttributes();
            String email = attrs.get("email") != null ? String.valueOf(attrs.get("email")) : null;
            return fromClaims(attrs, oauth2.getName(), email, defaultTenant);
        }
        return new CurrentUser(auth.getName(), defaultTenant, null);
    }

    private static CurrentUser fromClaims(
            Map<String, Object> claims,
            String fallbackSub,
            String email,
            String defaultTenant) {
        String userId = claimAsString(claims, "oid");
        if (userId == null) {
            userId = claimAsString(claims, "sub");
        }
        if (userId == null) {
            userId = fallbackSub;
        }
        String tenantId = claimAsString(claims, "tid");
        if (tenantId == null) {
            tenantId = defaultTenant;
        }
        return new CurrentUser(userId, tenantId, email);
    }

    private static String claimAsString(Map<String, Object> claims, String key) {
        if (claims == null) {
            return null;
        }
        Object val = claims.get(key);
        if (val == null) {
            return null;
        }
        String str = String.valueOf(val).trim();
        return str.isEmpty() ? null : str;
    }
}
