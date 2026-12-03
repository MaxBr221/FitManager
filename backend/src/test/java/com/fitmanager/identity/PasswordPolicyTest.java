package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.support.TestPasswordHashes;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class PasswordPolicyTest {

    private static final String VALID_BCRYPT_2B_12 =
            "$2b$12$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";
    private static final String VALID_BCRYPT_2Y_31 =
            "$2y$31$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

    @Test
    void acceptsValidRawPasswordsIncludingExact72Utf8BytesMultibyteBoundary() {
        assertThatCode(() -> PasswordPolicy.validateRawPassword("12345678")).doesNotThrowAnyException();
        assertThatCode(() -> PasswordPolicy.validateRawPassword("a".repeat(72)))
                .doesNotThrowAnyException();
        assertThatCode(() -> PasswordPolicy.validateRawPassword("á".repeat(36)))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsBlankTooShortOrOver72Utf8BytesPasswords() {
        assertThatThrownBy(() -> PasswordPolicy.validateRawPassword(null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Senha é obrigatória.");
        assertThatThrownBy(() -> PasswordPolicy.validateRawPassword("        "))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Senha é obrigatória.");
        assertThatThrownBy(() -> PasswordPolicy.validateRawPassword("1234567"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Senha deve ter entre 8 caracteres e 72 bytes em UTF-8.");
        assertThatThrownBy(() -> PasswordPolicy.validateRawPassword("a".repeat(73)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Senha deve ter entre 8 caracteres e 72 bytes em UTF-8.");
        assertThatThrownBy(() -> PasswordPolicy.validateRawPassword("á".repeat(36) + "a"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Senha deve ter entre 8 caracteres e 72 bytes em UTF-8.");
    }

    @Test
    void acceptsValidBcryptHashesAndRejectsPlaintextMalformedOrOutOfRangeCostHashes() {
        assertThatCode(
                        () ->
                                PasswordPolicy.requireBcryptHash(
                                        TestPasswordHashes.VALID_BCRYPT_HASH, "obrigatório"))
                .doesNotThrowAnyException();
        assertThatCode(() -> PasswordPolicy.requireBcryptHash(VALID_BCRYPT_2B_12, "obrigatório"))
                .doesNotThrowAnyException();
        assertThatCode(() -> PasswordPolicy.requireBcryptHash(VALID_BCRYPT_2Y_31, "obrigatório"))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> PasswordPolicy.requireBcryptHash(" ", "Hash obrigatório."))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash obrigatório.");
        assertThatThrownBy(
                        () -> PasswordPolicy.requireBcryptHash("SenhaEmTextoPuro123!", "Hash obrigatório."))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha deve estar codificado em BCrypt válido.");
        assertThatThrownBy(
                        () ->
                                PasswordPolicy.requireBcryptHash(
                                        "$2a$09$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy",
                                        "Hash obrigatório."))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha deve estar codificado em BCrypt válido.");
        assertThatThrownBy(
                        () ->
                                PasswordPolicy.requireBcryptHash(
                                        "$2a$32$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy",
                                        "Hash obrigatório."))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha deve estar codificado em BCrypt válido.");
        assertThatThrownBy(
                        () ->
                                PasswordPolicy.requireBcryptHash(
                                        "$2$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy",
                                        "Hash obrigatório."))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha deve estar codificado em BCrypt válido.");
        assertThatThrownBy(
                        () ->
                                PasswordPolicy.requireBcryptHash(
                                        "$2x$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy",
                                        "Hash obrigatório."))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha deve estar codificado em BCrypt válido.");
        assertThatThrownBy(
                        () ->
                                PasswordPolicy.requireBcryptHash(
                                        "{bcrypt}" + TestPasswordHashes.VALID_BCRYPT_HASH,
                                        "Hash obrigatório."))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha deve estar codificado em BCrypt válido.");
        assertThatThrownBy(() -> PasswordPolicy.requireBcryptHash("$2a$10$short", "Hash obrigatório."))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Hash de senha deve estar codificado em BCrypt válido.");
    }

    @Test
    void enforcesFailClosedBcryptStrengthBoundsInPasswordProperties() {
        assertThat(new PasswordProperties(PasswordProperties.DEFAULT_BCRYPT_STRENGTH).bcryptStrength())
                .isEqualTo(10);
        assertThat(new PasswordProperties(PasswordProperties.MAX_BCRYPT_STRENGTH).bcryptStrength())
                .isEqualTo(31);

        assertThatThrownBy(() -> new PasswordProperties(9))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("10 e 31");
        assertThatThrownBy(() -> new PasswordProperties(32))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("10 e 31");
    }
}
