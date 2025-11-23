package io.github.tonyblack10.samplewebauthn.dto;

public record AuthenticationFinishRequest(
        String username,
        String id,
        String rawId,
        String type,
        Response response
) {
    public record Response(
            String authenticatorData,
            String clientDataJSON,
            String signature,
            String userHandle
    ) {
    }
}
