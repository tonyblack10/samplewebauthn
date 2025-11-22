package io.github.tonyblack10.samplewebauthn.entity;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.Type;

@Entity
@Table(name = "user_credentials")
public class UserCredential {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String username;

    @Column(nullable = false, unique = true)
    private String credentialId;

    @Lob
    @Column(nullable = false, columnDefinition = "bytea")
    @JdbcTypeCode(java.sql.Types.BINARY)
    private byte[] publicKey;

    @Column(nullable = false)
    private long signCount;

    @Column(nullable = false)
    private String aaguid;

    @Column(nullable = false)
    private Instant createdAt;

    @Lob
    @JdbcTypeCode(java.sql.Types.BINARY)
    @Column(columnDefinition = "bytea")
    private byte[] attestationObject;

    public UserCredential() {
    }

    public UserCredential(String username, String credentialId, byte[] publicKey, long signCount, String aaguid, byte[] attestationObject) {
        this.username = username;
        this.credentialId = credentialId;
        this.publicKey = publicKey;
        this.signCount = signCount;
        this.aaguid = aaguid;
        this.attestationObject = attestationObject;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getCredentialId() {
        return credentialId;
    }

    public void setCredentialId(String credentialId) {
        this.credentialId = credentialId;
    }

    public byte[] getPublicKey() {
        return publicKey;
    }

    public void setPublicKey(byte[] publicKey) {
        this.publicKey = publicKey;
    }

    public long getSignCount() {
        return signCount;
    }

    public void setSignCount(long signCount) {
        this.signCount = signCount;
    }

    public String getAaguid() {
        return aaguid;
    }

    public void setAaguid(String aaguid) {
        this.aaguid = aaguid;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public byte[] getAttestationObject() {
        return attestationObject;
    }

    public void setAttestationObject(byte[] attestationObject) {
        this.attestationObject = attestationObject;
    }
}

