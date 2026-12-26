package com.fitmanager.academy;

import java.util.UUID;

/** Payload para atribuir ou remover ({@code null}) o plano SaaS de uma academia (SAAS-05). */
public record AssignAcademyPlanRequest(UUID planId) {}
