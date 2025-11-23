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
import com.webauthn4j.authenticator.Authenticator;
import com.webauthn4j.authenticator.AuthenticatorImpl;
import com.webauthn4j.data.attestation.authenticator.AAGUID;
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData;
import com.webauthn4j.data.attestation.authenticator.COSEKey;
import io.github.tonyblack10.samplewebauthn.dto.AuthenticationFinishRequest;
import io.github.tonyblack10.samplewebauthn.dto.RegistrationFinishRequest;
import io.github.tonyblack10.samplewebauthn.entity.UserCredential;
import io.github.tonyblack10.samplewebauthn.repository.UserCredentialRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
public class WebAuthnService {

    private final UserCredentialRepository userCredentialRepository;
    private final WebAuthnManager webAuthnManager;
    private final CborConverter cborConverter;
    private final RedisTemplate<String, String> redisTemplate;
    private final SecureRandom secureRandom = new SecureRandom();

    private static final String CHALLENGE_PREFIX = "webauthn:challenge:";
    private static final long CHALLENGE_TTL_MINUTES = 5;

    @Value("${webauthn.rp.id:localhost}")
    private String rpId;

    @Value("${webauthn.rp.name:Sample WebAuthn App}")
    private String rpName;

    @Value("${webauthn.origin:http://localhost:8081}")
    private String origin;

    public WebAuthnService(UserCredentialRepository userCredentialRepository,
        RedisTemplate<String, String> redisTemplate) {
      this.userCredentialRepository = userCredentialRepository;
      this.redisTemplate = redisTemplate;
      this.webAuthnManager = WebAuthnManager.createNonStrictWebAuthnManager();
      ObjectConverter objectConverter = new ObjectConverter();
      this.cborConverter = objectConverter.getCborConverter();
    }

    /**
     * Armazena um challenge no Redis com TTL
     */
    private void storeChallenge(String username, Challenge challenge) {
        String key = CHALLENGE_PREFIX + username;
        String challengeBase64 = Base64.getUrlEncoder().withoutPadding().encodeToString(challenge.getValue());
        redisTemplate.opsForValue().set(key, challengeBase64, CHALLENGE_TTL_MINUTES, TimeUnit.MINUTES);
    }

    /**
     * Recupera um challenge do Redis
     */
    private Challenge getChallenge(String username) {
        String key = CHALLENGE_PREFIX + username;
        String challengeBase64 = redisTemplate.opsForValue().get(key);
        if (challengeBase64 == null) {
            return null;
        }
        byte[] challengeBytes = Base64.getUrlDecoder().decode(challengeBase64);
        return new DefaultChallenge(challengeBytes);
    }

    /**
     * Remove um challenge do Redis
     */
    private void removeChallenge(String username) {
        String key = CHALLENGE_PREFIX + username;
        redisTemplate.delete(key);
    }

    public Map<String, Object> startRegistration(String username, String displayName) {
        byte[] challengeBytes = new byte[32];
        secureRandom.nextBytes(challengeBytes);
        Challenge challenge = new DefaultChallenge(challengeBytes);

        storeChallenge(username, challenge);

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
        authenticatorSelection.put("residentKey", ResidentKeyRequirement.PREFERRED);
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
        Challenge challenge = getChallenge(request.getUsername());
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
            removeChallenge(request.getUsername());

            return credential;

        } catch (Exception e) {
            throw new RuntimeException("Falha ao validar registro: " + e.getMessage(), e);
        }
    }

    public List<UserCredential> getUserCredentials(String username) {
        return userCredentialRepository.findByUsername(username);
    }

    /**
     * Inicia o processo de autenticação de uma passkey existente.
     * Retorna as opções de credencial pública para o cliente.
     */
    public Map<String, Object> startAuthentication(String username) {
        // Buscar credenciais do usuário
        List<UserCredential> credentials = userCredentialRepository.findByUsername(username);
        if (credentials.isEmpty()) {
            throw new IllegalArgumentException("Nenhuma passkey encontrada para o usuário: " + username);
        }

        // Gerar um novo challenge
        byte[] challengeBytes = new byte[32];
        secureRandom.nextBytes(challengeBytes);
        Challenge challenge = new DefaultChallenge(challengeBytes);

        // Armazenar o challenge
        storeChallenge(username, challenge);

        // Criar as opções de autenticação
        Map<String, Object> publicKeyOptions = new HashMap<>();

        publicKeyOptions.put("challenge", Base64.getUrlEncoder().withoutPadding().encodeToString(challenge.getValue()));
        publicKeyOptions.put("timeout", 60000);
        publicKeyOptions.put("rpId", rpId);
        publicKeyOptions.put("userVerification", "preferred");

        // Adicionar as credenciais permitidas
        List<Map<String, String>> allowCredentials = new ArrayList<>();
        for (UserCredential cred : credentials) {
            Map<String, String> allowCred = new HashMap<>();
            allowCred.put("type", "public-key");
            allowCred.put("id", cred.getCredentialId());
            allowCredentials.add(allowCred);
        }
        publicKeyOptions.put("allowCredentials", allowCredentials);

        return publicKeyOptions;
    }

    /**
     * Finaliza o processo de autenticação de uma passkey.
     * Valida a assinatura recebida do cliente.
     */
    public String finishAuthentication(AuthenticationFinishRequest request) {
        Challenge challenge = getChallenge(request.getUsername());
        if (challenge == null) {
            throw new IllegalArgumentException("Challenge não encontrado para o usuário");
        }

        try {
            // Decodificar os dados recebidos
            byte[] credentialId = Base64.getUrlDecoder().decode(request.getId());
            byte[] authenticatorData = Base64.getUrlDecoder().decode(request.getResponse().getAuthenticatorData());
            byte[] clientDataJSON = Base64.getUrlDecoder().decode(request.getResponse().getClientDataJSON());
            byte[] signature = Base64.getUrlDecoder().decode(request.getResponse().getSignature());

            // Buscar a credencial no banco de dados
            String credentialIdBase64 = request.getId();
            UserCredential userCredential = userCredentialRepository.findByCredentialId(credentialIdBase64)
                .orElseThrow(() -> new IllegalArgumentException("Credencial não encontrada"));

            // Verificar se o usuário corresponde
            if (!userCredential.getUsername().equals(request.getUsername())) {
                throw new IllegalArgumentException("Credencial não pertence ao usuário informado");
            }

            // Criar o Authenticator com os dados da credencial armazenada
            COSEKey coseKey = cborConverter.readValue(userCredential.getPublicKey(), COSEKey.class);

            AAGUID aaguid = userCredential.getAaguid() != null && !userCredential.getAaguid().isEmpty()
                ? new AAGUID(UUID.fromString(userCredential.getAaguid()))
                : AAGUID.ZERO;

            AttestedCredentialData attestedCredentialData = new AttestedCredentialData(
                aaguid,
                credentialId,
                coseKey
            );

            Authenticator authenticator = new AuthenticatorImpl(
                attestedCredentialData,
                null,
                userCredential.getSignCount()
            );

            // Criar ServerProperty
            ServerProperty serverProperty = new ServerProperty(
                new Origin(origin),
                rpId,
                challenge,
                null
            );

            // Criar AuthenticationRequest
            AuthenticationRequest authenticationRequest = new AuthenticationRequest(
                credentialId,
                authenticatorData,
                clientDataJSON,
                signature
            );

            // Criar AuthenticationParameters
            AuthenticationParameters authenticationParameters = new AuthenticationParameters(
                serverProperty,
                authenticator,
                false
            );

            // Validar a autenticação
            AuthenticationData authenticationData = webAuthnManager.parse(authenticationRequest);
            webAuthnManager.validate(authenticationData, authenticationParameters);

            // Atualizar o signCount
            long newSignCount = authenticationData.getAuthenticatorData().getSignCount();
            long storedSignCount = userCredential.getSignCount();

            // Validação do signCount conforme especificação WebAuthn:
            // - Se newSignCount e storedSignCount são ambos 0, o autenticador não suporta contador (comum em CROSS_PLATFORM)
            // - Se newSignCount > storedSignCount, atualizar o contador
            // - Se newSignCount < storedSignCount e ambos > 0, possível ataque de clonagem
            // - Se newSignCount == storedSignCount e ambos > 0, aceitar (alguns autenticadores não incrementam sempre)

            if (newSignCount == 0 && storedSignCount == 0) {
                // Autenticador não suporta contador - aceitar sem atualizar
                // Comum em autenticadores CROSS_PLATFORM (security keys)
            } else if (newSignCount > storedSignCount) {
                // Contador incrementado - atualizar
                userCredential.setSignCount(newSignCount);
                userCredentialRepository.save(userCredential);
            } else if (newSignCount < storedSignCount && storedSignCount > 0) {
                // Contador decrementado - possível ataque de clonagem
                throw new IllegalArgumentException("SignCount inválido - possível ataque de clonagem");
            } else if (newSignCount == storedSignCount && storedSignCount > 0) {
                // Contador igual e maior que 0 - aceitar (alguns autenticadores não incrementam sempre)
                // Não atualizar o signCount
            }

            // Remover o challenge
            removeChallenge(request.getUsername());

            return userCredential.getUsername();

        } catch (Exception e) {
            throw new RuntimeException("Falha ao validar autenticação: " + e.getMessage(), e);
        }
    }
}

