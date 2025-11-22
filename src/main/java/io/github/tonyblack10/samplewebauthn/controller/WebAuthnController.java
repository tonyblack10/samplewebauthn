package io.github.tonyblack10.samplewebauthn.controller;

import io.github.tonyblack10.samplewebauthn.dto.*;
import io.github.tonyblack10.samplewebauthn.entity.UserCredential;
import io.github.tonyblack10.samplewebauthn.service.WebAuthnService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/webauthn")
public class WebAuthnController {

    private final WebAuthnService webAuthnService;

    public WebAuthnController(WebAuthnService webAuthnService) {
        this.webAuthnService = webAuthnService;
    }

    /**
     * Inicia o processo de registro de uma nova passkey.
     * Retorna as opções de credencial pública para o cliente.
     */
    @PostMapping("/register/start")
    public ResponseEntity<RegistrationStartResponse> startRegistration(
            @RequestBody RegistrationStartRequest request) {
        try {
            if (request.getUsername() == null || request.getUsername().trim().isEmpty()) {
                return ResponseEntity.badRequest().build();
            }

            Map<String, Object> publicKeyOptions = webAuthnService.startRegistration(
                    request.getUsername(),
                    request.getDisplayName()
            );

            RegistrationStartResponse response = new RegistrationStartResponse(publicKeyOptions);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Finaliza o processo de registro de uma nova passkey.
     * Valida a credencial recebida do cliente e a armazena.
     */
    @PostMapping("/register/finish")
    public ResponseEntity<RegistrationFinishResponse> finishRegistration(
            @RequestBody RegistrationFinishRequest request) {
        try {
            UserCredential credential = webAuthnService.finishRegistration(request);

            RegistrationFinishResponse response = new RegistrationFinishResponse(
                    true,
                    "Passkey registrada com sucesso!",
                    credential.getCredentialId()
            );

            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            RegistrationFinishResponse response = new RegistrationFinishResponse(
                    false,
                    "Erro: " + e.getMessage(),
                    null
            );
            return ResponseEntity.badRequest().body(response);
        } catch (Exception e) {
            RegistrationFinishResponse response = new RegistrationFinishResponse(
                    false,
                    "Erro ao registrar passkey: " + e.getMessage(),
                    null
            );
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * Lista todas as credenciais de um usuário.
     */
    @GetMapping("/credentials/{username}")
    public ResponseEntity<List<UserCredential>> getUserCredentials(@PathVariable String username) {
        List<UserCredential> credentials = webAuthnService.getUserCredentials(username);
        return ResponseEntity.ok(credentials);
    }

    /**
     * Inicia o processo de autenticação de uma passkey.
     * Retorna as opções de credencial pública para o cliente.
     */
    @PostMapping("/authenticate/start")
    public ResponseEntity<AuthenticationStartResponse> startAuthentication(
            @RequestBody AuthenticationStartRequest request) {
        try {
            if (request.getUsername() == null || request.getUsername().trim().isEmpty()) {
                return ResponseEntity.badRequest().build();
            }

            Map<String, Object> publicKeyOptions = webAuthnService.startAuthentication(
                    request.getUsername()
            );

            AuthenticationStartResponse response = new AuthenticationStartResponse(publicKeyOptions);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Finaliza o processo de autenticação de uma passkey.
     * Valida a assinatura recebida do cliente.
     */
    @PostMapping("/authenticate/finish")
    public ResponseEntity<AuthenticationFinishResponse> finishAuthentication(
            @RequestBody AuthenticationFinishRequest request) {
        try {
            String username = webAuthnService.finishAuthentication(request);

            AuthenticationFinishResponse response = new AuthenticationFinishResponse(
                    true,
                    "Autenticação realizada com sucesso!",
                    username
            );

            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            AuthenticationFinishResponse response = new AuthenticationFinishResponse(
                    false,
                    "Erro: " + e.getMessage(),
                    null
            );
            return ResponseEntity.badRequest().body(response);
        } catch (Exception e) {
            AuthenticationFinishResponse response = new AuthenticationFinishResponse(
                    false,
                    "Erro ao autenticar: " + e.getMessage(),
                    null
            );
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }
}
