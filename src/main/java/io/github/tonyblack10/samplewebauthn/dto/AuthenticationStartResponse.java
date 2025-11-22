package io.github.tonyblack10.samplewebauthn.dto;

import java.util.Map;

public class AuthenticationStartResponse {

    private Map<String, Object> publicKeyOptions;

    public AuthenticationStartResponse() {
    }

    public AuthenticationStartResponse(Map<String, Object> publicKeyOptions) {
        this.publicKeyOptions = publicKeyOptions;
    }

    public Map<String, Object> getPublicKeyOptions() {
        return publicKeyOptions;
    }

    public void setPublicKeyOptions(Map<String, Object> publicKeyOptions) {
        this.publicKeyOptions = publicKeyOptions;
    }
}

