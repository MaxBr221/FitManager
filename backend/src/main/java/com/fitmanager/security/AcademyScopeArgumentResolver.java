package com.fitmanager.security;

import com.fitmanager.common.exception.UnauthorizedException;
import com.fitmanager.common.tenancy.AcademyScope;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** Injeta {@link AcademyScope} resolvido no servidor diretamente em parâmetros de controllers. */
public class AcademyScopeArgumentResolver implements HandlerMethodArgumentResolver {

    private final SecurityAuthorizationService authorizationService;

    public AcademyScopeArgumentResolver(SecurityAuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return AcademyScope.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest,
            WebDataBinderFactory binderFactory) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthenticatedUser authenticatedUser)) {
            throw new UnauthorizedException("Token de autenticação ausente ou inválido.");
        }
        return authorizationService.resolveCurrentRequestAcademyScope(authenticatedUser);
    }
}
