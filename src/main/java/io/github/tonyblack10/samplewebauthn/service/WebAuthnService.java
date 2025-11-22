package io.github.tonyblack10.samplewebauthn.service;

import com.webauthn4j.WebAuthnManager;
import com.webauthn4j.converter.util.CborConverter;
import com.webauthn4j.converter.util.ObjectConverter;
import com.webauthn4j.data.*;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.Challenge;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.server.ServerProperty;
import io.github.tonyblack10.samplewebauthn.dto.RegistrationFinishRequest;
import io.github.tonyblack10.samplewebauthn.entity.UserCredential;
import io.github.tonyblack10.samplewebauthn.repository.UserCredentialRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.*;

@Service
public class WebAuthnService {

    private final UserCredentialRepository userCredentialRepository;
    private final WebAuthnManager webAuthnManager;
    private final CborConverter cborConverter;
    private final Map<String, Challenge> challengeStore = new HashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${webauthn.rp.id:localhost}")
    private String rpId;

    @Value("${webauthn.rp.name:Sample WebAuthn App}")
    private String rpName;

    @Value("${webauthn.origin:http://localhost:8080}")
    private String origin;

    public WebAuthnService(UserCredentialRepository userCredentialRepository) {
        this.userCredentialRepository = userCredentialRepository;
        this.webAuthnManager = WebAuthnManager.createNonStrictWebAuthnManager();
        ObjectConverter objectConverter = new ObjectConverter();
        this.cborConverter = objectConverter.getCborConverter();
    }

    public Map<String, Object> startRegistration(String username, String displayName) {
        byte[] challengeBytes = new byte[32];
        secureRandom.nextBytes(challengeBytes);
        Challenge challenge = new DefaultChallenge(challengeBytes);

        challengeStore.put(username, challenge);

        byte[] userId = new byte[32];
        secureRandom.nextBytes(userId);

        Map<String, Object> publicKeyOptions = new HashMap<>();

        Map<String, String> rp = new HashMap<>();
        rp.put("name", rpName);
        rp.put("id", rpId);
        publicKeyOptions.put("rp", rp);

        Map<String, Object> user = new HashMap<>();
        user.put("id", Base64.getUrlEncoder().withoutPadding().encodeToString(userId));
        user.put("name", username);
        user.put("displayName", displayName != null ? displayName : username);
        publicKeyOptions.put("user", user);

        publicKeyOptions.put("challenge", Base64.getUrlEncoder().withoutPadding().encodeToString(challenge.getValue()));

        List<Map<String, Object>> pubKeyCredParams = new ArrayList<>();

        Map<String, Object> es256 = new HashMap<>();
        es256.put("type", "public-key");
        es256.put("alg", COSEAlgorithmIdentifier.ES256.getValue());
        pubKeyCredParams.add(es256);

        Map<String, Object> rs256 = new HashMap<>();
        rs256.put("type", "public-key");
        rs256.put("alg", COSEAlgorithmIdentifier.RS256.getValue());
        pubKeyCredParams.add(rs256);

        publicKeyOptions.put("pubKeyCredParams", pubKeyCredParams);

        Map<String, Object> authenticatorSelection = new HashMap<>();
        authenticatorSelection.put("authenticatorAttachment", AuthenticatorAttachment.CROSS_PLATFORM);
        authenticatorSelection.put("requireResidentKey", false);
        authenticatorSelection.put("residentKey", "preferred");
        authenticatorSelection.put("userVerification", "preferred");
        publicKeyOptions.put("authenticatorSelection", authenticatorSelection);

        publicKeyOptions.put("timeout", 60000);
        publicKeyOptions.put("attestation", "none");

        List<UserCredential> existingCredentials = userCredentialRepository.findByUsername(username);
        if (!existingCredentials.isEmpty()) {
            List<Map<String, String>> excludeCredentials = new ArrayList<>();
            for (UserCredential cred : existingCredentials) {
                Map<String, String> excludeCred = new HashMap<>();
                excludeCred.put("type", "public-key");
                excludeCred.put("id", cred.getCredentialId());
                excludeCredentials.add(excludeCred);
            }
            publicKeyOptions.put("excludeCredentials", excludeCredentials);
        }

        return publicKeyOptions;
    }

    public UserCredential finishRegistration(RegistrationFinishRequest request) {
        Challenge challenge = challengeStore.get(request.getUsername());
        if (challenge == null) {
            throw new IllegalArgumentException("Challenge não encontrado para o usuário");
        }

        try {
            byte[] attestationObject = Base64.getUrlDecoder().decode(request.getResponse().getAttestationObject());
            byte[] clientDataJSON = Base64.getUrlDecoder().decode(request.getResponse().getClientDataJSON());

            ServerProperty serverProperty = new ServerProperty(
                new Origin(origin),
                rpId,
                challenge,
                null
            );

            RegistrationRequest registrationRequest = new RegistrationRequest(
                attestationObject,
                clientDataJSON,
                Collections.emptySet()  // transports
            );

            RegistrationParameters registrationParameters = new RegistrationParameters(
                serverProperty,
                false
            );

            RegistrationData registrationData = webAuthnManager.parse(registrationRequest);
            webAuthnManager.validate(registrationData, registrationParameters);

            String credentialId = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(registrationData.getAttestationObject()
                    .getAuthenticatorData()
                    .getAttestedCredentialData()
                    .getCredentialId());

            byte[] publicKey = this.cborConverter.writeValueAsBytes(
                registrationData.getAttestationObject()
                    .getAuthenticatorData()
                    .getAttestedCredentialData()
                    .getCOSEKey()
            );

            long signCount = registrationData.getAttestationObject()
                .getAuthenticatorData()
                .getSignCount();

            String aaguid = registrationData.getAttestationObject()
                .getAuthenticatorData()
                .getAttestedCredentialData()
                .getAaguid()
                .toString();

            UserCredential credential = new UserCredential(
                request.getUsername(),
                credentialId,
                publicKey,
                signCount,
                aaguid,
                attestationObject
            );

            userCredentialRepository.save(credential);
            challengeStore.remove(request.getUsername());

            return credential;

        } catch (Exception e) {
            throw new RuntimeException("Falha ao validar registro: " + e.getMessage(), e);
        }
    }

    public List<UserCredential> getUserCredentials(String username) {
        return userCredentialRepository.findByUsername(username);
    }
}

