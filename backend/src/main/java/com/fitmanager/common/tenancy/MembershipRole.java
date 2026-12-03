package com.fitmanager.common.tenancy;

/**
 * Papéis operacionais de vínculo dentro de uma academia específica.
 *
 * <p>Mantido separado do papel global de governança da plataforma (ADR-0001).
 */
public enum MembershipRole {
    PROFESSIONAL,
    STUDENT
}
