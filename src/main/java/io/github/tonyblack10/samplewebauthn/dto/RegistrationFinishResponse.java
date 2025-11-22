package io.github.tonyblack10.samplewebauthn.dto;

public class RegistrationFinishResponse {

    private boolean success;
    private String message;
    private String credentialId;

    public RegistrationFinishResponse() {
    }

    public RegistrationFinishResponse(boolean success, String message, String credentialId) {
        this.success = success;
        this.message = message;
        this.credentialId = credentialId;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getCredentialId() {
        return credentialId;
    }

    public void setCredentialId(String credentialId) {
        this.credentialId = credentialId;
    }
}

