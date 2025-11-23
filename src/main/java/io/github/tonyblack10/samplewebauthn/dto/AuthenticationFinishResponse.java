package io.github.tonyblack10.samplewebauthn.dto;

public record AuthenticationFinishResponse(boolean success, String message, String username) {
}
