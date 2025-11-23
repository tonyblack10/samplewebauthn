# Fix: SignCount Validation para Autenticadores CROSS_PLATFORM

## Problema
Ao tentar autenticar com uma passkey CROSS_PLATFORM (como security keys USB, NFC, etc.), o sistema sempre retornava o erro:
```
Falha ao validar autenticação: SignCount inválido - possível ataque de clonagem
```

## Causa Raiz
O código original em `WebAuthnService.java` validava o `signCount` de forma muito restritiva:

```java
if (newSignCount > userCredential.getSignCount()) {
    userCredential.setSignCount(newSignCount);
    userCredentialRepository.save(userCredential);
} else {
    throw new IllegalArgumentException("SignCount inválido - possível ataque de clonagem");
}
```

Este código rejeitava qualquer caso onde o novo `signCount` não fosse **estritamente maior** que o armazenado.

### Por que isso é um problema?

Segundo a especificação WebAuthn (W3C), muitos autenticadores CROSS_PLATFORM **não implementam um contador de assinaturas**, retornando sempre `signCount = 0`. Isso é **totalmente válido** e esperado.

O contador de assinaturas é opcional e serve para detectar possíveis ataques de clonagem de credenciais. No entanto:
- **CROSS_PLATFORM authenticators** (security keys): Frequentemente retornam `signCount = 0`
- **PLATFORM authenticators** (biometria do dispositivo): Geralmente implementam o contador

## Solução Implementada

O código foi modificado para seguir corretamente a especificação WebAuthn:

```java
long newSignCount = authenticationData.getAuthenticatorData().getSignCount();
long storedSignCount = userCredential.getSignCount();

// Validação do signCount conforme especificação WebAuthn:
// - Se newSignCount e storedSignCount são ambos 0, o autenticador não suporta contador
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
```

### Casos Tratados

1. **Ambos são 0** (`newSignCount == 0 && storedSignCount == 0`):
   - Autenticador não suporta contador
   - ✅ **ACEITAR** sem atualizar
   - Comum em security keys CROSS_PLATFORM

2. **Novo maior que armazenado** (`newSignCount > storedSignCount`):
   - Contador incrementou normalmente
   - ✅ **ACEITAR** e atualizar o valor armazenado

3. **Novo menor que armazenado** (`newSignCount < storedSignCount && storedSignCount > 0`):
   - Possível ataque de clonagem de credencial
   - ❌ **REJEITAR** com erro

4. **Ambos iguais e maiores que 0** (`newSignCount == storedSignCount && storedSignCount > 0`):
   - Alguns autenticadores não incrementam o contador em todas as operações
   - ✅ **ACEITAR** sem atualizar

## Resultado

Agora o sistema:
- ✅ Aceita autenticação com security keys CROSS_PLATFORM que retornam `signCount = 0`
- ✅ Continua protegendo contra ataques de clonagem quando o contador decresce
- ✅ Funciona com autenticadores que implementam contador (PLATFORM)
- ✅ Segue a especificação WebAuthn corretamente

## Arquivos Modificados
- `src/main/java/io/github/tonyblack10/samplewebauthn/service/WebAuthnService.java`
  - Método `finishAuthentication()`, linhas ~307-329

## Referências
- [WebAuthn Specification - Signature Counter](https://www.w3.org/TR/webauthn-2/#signature-counter)
- [WebAuthn Guide - Clone Detection](https://webauthn.guide/#sign-counter)

