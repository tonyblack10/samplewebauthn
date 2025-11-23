package io.github.tonyblack10.samplewebauthn.dto;

public record RegistrationFinishRequest(
        String username,
        String id,
        String rawId,
        String type,
        Response response
) {
    public record Response(
            String attestationObject,
            String clientDataJSON
    ) {
    }
}
