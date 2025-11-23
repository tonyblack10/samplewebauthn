package io.github.tonyblack10.samplewebauthn.dto;

public record RegistrationFinishResponse(boolean success, String message, String credentialId) {
}
