package io.github.tonyblack10.samplewebauthn.dto;

public class AuthenticationStartRequest {

    private String username;

    public AuthenticationStartRequest() {
    }

    public AuthenticationStartRequest(String username) {
        this.username = username;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }
}


