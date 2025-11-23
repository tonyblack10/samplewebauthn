package io.github.tonyblack10.samplewebauthn.dto;

import java.util.Map;

public record RegistrationStartResponse(Map<String, Object> publicKey) {
}
