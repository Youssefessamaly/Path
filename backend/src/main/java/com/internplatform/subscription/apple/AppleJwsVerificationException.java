package com.internplatform.subscription.apple;

/** Thrown for any malformed or untrusted Apple-signed payload — missing/empty x5c, a chain that
 *  doesn't terminate at Apple's Root CA, an expired certificate, or a signature that doesn't
 *  verify. The controller treats this the same everywhere: reject with 400, never apply a
 *  state transition. */
public class AppleJwsVerificationException extends RuntimeException {

    public AppleJwsVerificationException(String message) {
        super(message);
    }

    public AppleJwsVerificationException(String message, Throwable cause) {
        super(message, cause);
    }
}
