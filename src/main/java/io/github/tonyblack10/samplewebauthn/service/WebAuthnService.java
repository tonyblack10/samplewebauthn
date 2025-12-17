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
        ObjectConverter objectConverter = new ObjectConverter();
        this.cborConverter = objectConverter.getCborConverter();
        // Versão 0.30.0.RELEASE: usar factory com ObjectConverter
        this.webAuthnManager = WebAuthnManager.createNonStrictWebAuthnManager(objectConverter);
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

    @SuppressWarnings("deprecation")
    public UserCredential finishRegistration(RegistrationFinishRequest request) {
        Challenge challenge = getChallenge(request.username());
        if (challenge == null) {
            throw new IllegalArgumentException("Challenge não encontrado para o usuário");
        }

        try {
            byte[] attestationObject = Base64.getUrlDecoder().decode(request.response().attestationObject());
            byte[] clientDataJSON = Base64.getUrlDecoder().decode(request.response().clientDataJSON());

            RegistrationRequest registrationRequest = new RegistrationRequest(
                attestationObject,
                clientDataJSON,
                Collections.emptySet()  // transports
            );

            ServerProperty serverProperty = ServerProperty.builder()
                .origin(new Origin(origin))
                .rpId(rpId)
                .challenge(challenge)
                .build();

            RegistrationParameters registrationParameters = new RegistrationParameters(
                serverProperty,
                null,  // pubKeyCredParams
                false, // userVerificationRequired
                false  // userPresenceRequired
            );

            RegistrationData registrationData = webAuthnManager.validate(registrationRequest, registrationParameters);

            var attObj = Objects.requireNonNull(
                registrationData.getAttestationObject(),
                "AttestationObject não pode ser nulo");

            var attestedCredentialData = Objects.requireNonNull(
                attObj.getAuthenticatorData().getAttestedCredentialData(),
                "AttestedCredentialData não pode ser nulo");

            String credentialId = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(attestedCredentialData.getCredentialId());

            byte[] publicKey = this.cborConverter.writeValueAsBytes(
                attestedCredentialData.getCOSEKey()
            );

            long signCount = attObj.getAuthenticatorData().getSignCount();

            String aaguid = attObj.getAuthenticatorData()
                .getAttestedCredentialData()
                .getAaguid()
                .toString();

            UserCredential credential = new UserCredential(
                request.username(),
                credentialId,
                publicKey,
                signCount,
                aaguid,
                attestationObject
            );

            userCredentialRepository.save(credential);
            removeChallenge(request.username());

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
    @SuppressWarnings("deprecation")
    public String finishAuthentication(AuthenticationFinishRequest request) {
        Challenge challenge = getChallenge(request.username());
        if (challenge == null) {
            throw new IllegalArgumentException("Challenge não encontrado para o usuário");
        }

        try {
            // Decodificar os dados recebidos
            byte[] credentialId = Base64.getUrlDecoder().decode(request.id());
            byte[] authenticatorData = Base64.getUrlDecoder().decode(request.response().authenticatorData());
            byte[] clientDataJSON = Base64.getUrlDecoder().decode(request.response().clientDataJSON());
            byte[] signature = Base64.getUrlDecoder().decode(request.response().signature());

            // Buscar a credencial no banco de dados
            String credentialIdBase64 = request.id();
            UserCredential userCredential = userCredentialRepository.findByCredentialId(credentialIdBase64)
                .orElseThrow(() -> new IllegalArgumentException("Credencial não encontrada"));

            // Verificar se o usuário corresponde
            if (!userCredential.getUsername().equals(request.username())) {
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

            AuthenticatorImpl authenticator = new AuthenticatorImpl(
                attestedCredentialData,
                null,  // attestationStatement
                userCredential.getSignCount()
            );

            // Criar AuthenticationRequest
            AuthenticationRequest authenticationRequest = new AuthenticationRequest(
                credentialId,
                authenticatorData,
                clientDataJSON,
                signature
            );

            ServerProperty serverProperty = ServerProperty.builder()
                .origin(new Origin(origin))
                .rpId(rpId)
                .challenge(challenge)
                .build();

            // Criar AuthenticationParameters
            AuthenticationParameters authenticationParameters = new AuthenticationParameters(
                serverProperty,
                authenticator,
                false, // userVerificationRequired
                false  // userPresenceRequired
            );

            // Versão 0.30.1: usar validate(request, parameters)
            AuthenticationData authenticationData = webAuthnManager.validate(authenticationRequest, authenticationParameters);

            long newSignCount = Objects.requireNonNull(
                authenticationData.getAuthenticatorData(),
                "AuthenticatorData não pode ser nulo")
                .getSignCount();
            long storedSignCount = userCredential.getSignCount();

            // Lógica de signCount conforme especificação
            if (newSignCount == 0 && storedSignCount == 0) {
                // Autenticador não suporta contador - aceitar sem atualizar
                // No-op: continuar sem atualização
                @SuppressWarnings("unused")
                boolean accepted = true;
            } else if (newSignCount > storedSignCount) {
                userCredential.setSignCount(newSignCount);
                userCredentialRepository.save(userCredential);
            } else if (newSignCount < storedSignCount && storedSignCount > 0) {
                throw new IllegalArgumentException("SignCount inválido - possível ataque de clonagem");
            } else if (newSignCount == storedSignCount && storedSignCount > 0) {
                // Aceitar, não atualiza
                // No-op: signCount inalterado (comportamento cross-platform)
                @SuppressWarnings("unused")
                boolean accepted = true;
            }

            // Remover o challenge
            removeChallenge(request.username());

            return userCredential.getUsername();
        }
        catch (Exception e) {
            throw new RuntimeException("Erro ao finalizar autenticação", e);
        }
    }
}
