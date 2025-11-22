package io.github.tonyblack10.samplewebauthn.dto;

import java.util.Map;

public class RegistrationStartResponse {

    private Map<String, Object> publicKey;

    public RegistrationStartResponse() {
    }

    public RegistrationStartResponse(Map<String, Object> publicKey) {
        this.publicKey = publicKey;
    }

    public Map<String, Object> getPublicKey() {
        return publicKey;
    }

    public void setPublicKey(Map<String, Object> publicKey) {
        this.publicKey = publicKey;
    }
}

