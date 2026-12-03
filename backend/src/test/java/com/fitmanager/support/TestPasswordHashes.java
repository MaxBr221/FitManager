package com.fitmanager.support;

/** Hashes BCrypt válidos de referência para uso exclusivo em fixtures de teste. */
public final class TestPasswordHashes {

    public static final String VALID_BCRYPT_HASH =
            "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";
    public static final String ALTERNATE_BCRYPT_HASH =
            "$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5E2j8sE6Q9q4wN1Q2xY8vX4H5zJ6W";

    private TestPasswordHashes() {}
}
