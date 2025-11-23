package io.github.tonyblack10.samplewebauthn.dto;

import java.util.Map;

public record AuthenticationStartResponse(Map<String, Object> publicKeyOptions) {
}
