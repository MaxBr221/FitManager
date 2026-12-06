package com.fitmanager.academy;

/** Comando de criação ou atualização cadastral de academia na camada de serviço. */
public record SaveAcademyCommand(String name, String email, String phone, String address) {}
