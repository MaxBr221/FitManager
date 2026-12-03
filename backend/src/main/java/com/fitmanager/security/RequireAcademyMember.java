package com.fitmanager.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Exige ao menos um vínculo ativo ({@code PROFESSIONAL} ou {@code STUDENT}) dentro do {@link
 * com.fitmanager.common.tenancy.AcademyScope} resolvido para a requisição.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@PreAuthorize("@authz.isAcademyMember(authentication)")
public @interface RequireAcademyMember {}
