# Guia de Autenticação com Passkey (WebAuthn)

Este documento descreve como usar os endpoints de autenticação implementados com webauthn4j.

## Endpoints de Autenticação

### 1. Iniciar Autenticação

**POST** `/webauthn/authenticate/start`

Inicia o processo de autenticação para um usuário existente.

#### Request Body
```json
{
  "username": "usuario@example.com"
}
```

#### Response (200 OK)
```json
{
  "publicKeyOptions": {
    "challenge": "base64url-encoded-challenge",
    "timeout": 60000,
    "rpId": "localhost",
    "userVerification": "preferred",
    "allowCredentials": [
      {
        "type": "public-key",
        "id": "base64url-encoded-credential-id"
      }
    ]
  }
}
```

#### Possíveis Erros
- **404 Not Found**: Usuário não encontrado ou sem passkeys registradas
- **400 Bad Request**: Username vazio ou inválido
- **500 Internal Server Error**: Erro interno do servidor

### 2. Finalizar Autenticação

**POST** `/webauthn/authenticate/finish`

Valida a assinatura da passkey e completa o processo de autenticação.

#### Request Body
```json
{
  "username": "usuario@example.com",
  "id": "base64url-encoded-credential-id",
  "rawId": "base64url-encoded-credential-id",
  "type": "public-key",
  "response": {
    "authenticatorData": "base64url-encoded-authenticator-data",
    "clientDataJSON": "base64url-encoded-client-data",
    "signature": "base64url-encoded-signature",
    "userHandle": "base64url-encoded-user-handle"
  }
}
```

#### Response (200 OK)
```json
{
  "success": true,
  "message": "Autenticação realizada com sucesso!",
  "username": "usuario@example.com"
}
```

#### Response (400 Bad Request) - Erro de Validação
```json
{
  "success": false,
  "message": "Erro: Challenge não encontrado para o usuário",
  "username": null
}
```

#### Response (500 Internal Server Error)
```json
{
  "success": false,
  "message": "Erro ao autenticar: [detalhes do erro]",
  "username": null
}
```

## Fluxo de Autenticação

### Diagrama de Sequência

```
Cliente                    Backend                  Autenticador
  |                           |                           |
  |-- POST /authenticate/start                            |
  |    {username}             |                           |
  |                           |                           |
  |  <-- publicKeyOptions ----|                           |
  |                           |                           |
  |-- navigator.credentials.get()                         |
  |                           |                      -----|
  |                           |                      |    |
  |                           |              Verificação  |
  |                           |              Biométrica   |
  |                           |                      |    |
  |  <-- credential (assinada)                      -----|
  |                           |                           |
  |-- POST /authenticate/finish                           |
  |    {credential}           |                           |
  |                           |                           |
  |                      Validação                        |
  |                      da assinatura                    |
  |                           |                           |
  |  <-- {success, username}--|                           |
  |                           |                           |
```

### Passo a Passo

1. **Usuário informa o username**
   - O cliente envia o username para `/authenticate/start`

2. **Backend gera challenge**
   - Busca as credenciais do usuário no banco de dados
   - Gera um challenge aleatório (32 bytes)
   - Armazena o challenge temporariamente
   - Retorna as opções de autenticação incluindo:
     - Challenge
     - Lista de credenciais permitidas (allowCredentials)
     - RPId e configurações

3. **Cliente solicita autenticação**
   - Converte o challenge de Base64URL para ArrayBuffer
   - Converte os IDs das credenciais permitidas
   - Chama `navigator.credentials.get({ publicKey })`
   - Autenticador solicita verificação biométrica

4. **Autenticador assina o desafio**
   - Usuário realiza autenticação biométrica
   - Autenticador cria assinatura usando a chave privada
   - Retorna os dados autenticados

5. **Cliente envia para validação**
   - Converte os dados de ArrayBuffer para Base64URL
   - Envia para `/authenticate/finish`

6. **Backend valida a assinatura**
   - Busca a credencial no banco de dados
   - Reconstrói o autenticador com a chave pública armazenada
   - Usa webauthn4j para validar:
     - Assinatura criptográfica
     - Challenge corresponde ao armazenado
     - Origin e RPId corretos
     - SignCount não regrediu (proteção contra clonagem)
   - Atualiza o signCount no banco de dados
   - Remove o challenge temporário

7. **Resposta de sucesso**
   - Backend confirma autenticação bem-sucedida
   - Retorna username do usuário autenticado

## Implementação no Cliente (JavaScript)

### Exemplo Completo

```javascript
async function authenticate(username) {
    try {
        // 1. Iniciar autenticação
        const startResponse = await fetch('/webauthn/authenticate/start', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ username })
        });

        if (!startResponse.ok) {
            throw new Error('Erro ao iniciar autenticação');
        }

        const { publicKeyOptions } = await startResponse.json();

        // 2. Converter challenge e allowCredentials
        publicKeyOptions.challenge = base64UrlToArrayBuffer(publicKeyOptions.challenge);
        
        if (publicKeyOptions.allowCredentials) {
            publicKeyOptions.allowCredentials = publicKeyOptions.allowCredentials.map(cred => ({
                ...cred,
                id: base64UrlToArrayBuffer(cred.id)
            }));
        }

        // 3. Obter credencial do autenticador
        const credential = await navigator.credentials.get({ 
            publicKey: publicKeyOptions 
        });

        if (!credential) {
            throw new Error('Autenticação cancelada');
        }

        // 4. Preparar dados para envio
        const finishData = {
            username: username,
            id: arrayBufferToBase64Url(credential.rawId),
            rawId: arrayBufferToBase64Url(credential.rawId),
            type: credential.type,
            response: {
                authenticatorData: arrayBufferToBase64Url(credential.response.authenticatorData),
                clientDataJSON: arrayBufferToBase64Url(credential.response.clientDataJSON),
                signature: arrayBufferToBase64Url(credential.response.signature),
                userHandle: credential.response.userHandle 
                    ? arrayBufferToBase64Url(credential.response.userHandle) 
                    : null
            }
        };

        // 5. Finalizar autenticação
        const finishResponse = await fetch('/webauthn/authenticate/finish', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(finishData)
        });

        const result = await finishResponse.json();

        if (!finishResponse.ok || !result.success) {
            throw new Error(result.message || 'Erro ao validar autenticação');
        }

        // Sucesso!
        console.log('Autenticado como:', result.username);
        return result.username;

    } catch (error) {
        console.error('Erro de autenticação:', error);
        throw error;
    }
}

// Funções auxiliares
function base64UrlToArrayBuffer(base64url) {
    const base64 = base64url.replace(/-/g, '+').replace(/_/g, '/');
    const paddedBase64 = base64.padEnd(base64.length + (4 - base64.length % 4) % 4, '=');
    const binaryString = atob(paddedBase64);
    const bytes = new Uint8Array(binaryString.length);
    for (let i = 0; i < binaryString.length; i++) {
        bytes[i] = binaryString.charCodeAt(i);
    }
    return bytes.buffer;
}

function arrayBufferToBase64Url(buffer) {
    const bytes = new Uint8Array(buffer);
    let binary = '';
    for (let i = 0; i < bytes.length; i++) {
        binary += String.fromCharCode(bytes[i]);
    }
    return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=/g, '');
}
```

## Segurança

### Validações Implementadas

1. **Challenge único por sessão**
   - Cada tentativa de autenticação gera um novo challenge
   - Challenge é usado uma única vez e depois descartado

2. **Validação de assinatura criptográfica**
   - webauthn4j valida a assinatura usando a chave pública armazenada
   - Garante que a credencial não foi adulterada

3. **Proteção contra clonagem (SignCount)**
   - Cada autenticação incrementa o signCount
   - Se o signCount regredir, indica possível clonagem
   - Autenticação é rejeitada nesse caso

4. **Validação de Origin e RPId**
   - Garante que a autenticação veio do domínio correto
   - Previne ataques de phishing

5. **Verificação de credencial**
   - Valida que a credencial pertence ao usuário informado
   - Busca a credencial no banco de dados

### Possíveis Ataques e Mitigações

| Ataque | Mitigação |
|--------|-----------|
| Replay Attack | Challenge único e validação de timestamp |
| Clonagem de credencial | Verificação de signCount |
| Phishing | Validação de origin e RPId |
| Man-in-the-Middle | Assinatura criptográfica sobre clientDataJSON |

## Testando a Implementação

### Via Interface Web

1. Acesse http://localhost:8081/index.html
2. Registre uma passkey
3. Acesse http://localhost:8081/login.html
4. Faça login com a passkey registrada

### Via cURL (Exemplo de teste manual)

```bash
# 1. Iniciar autenticação
curl -X POST http://localhost:8081/webauthn/authenticate/start \
  -H "Content-Type: application/json" \
  -d '{"username":"teste@example.com"}'

# 2. Finalizar autenticação (requer dados reais do autenticador)
# Este passo não pode ser feito manualmente via cURL pois requer
# a assinatura do autenticador físico/virtual
```

## Limitações Conhecidas

1. **Challenge em memória**
   - Atualmente armazenado em HashMap em memória
   - Em produção, considere usar cache distribuído (Redis)
   - Challenges não expiram automaticamente

2. **Sem sessão web**
   - Implementação atual não cria sessão HTTP
   - Retorna apenas confirmação de autenticação
   - Integre com Spring Security para sessões completas

3. **API Deprecadas**
   - Algumas APIs do webauthn4j 0.30.0.RELEASE estão deprecated
   - Considere atualizar para versão mais recente

## Próximos Passos

1. **Integrar com Spring Security**
   - Criar UserDetails e AuthenticationProvider
   - Gerenciar sessões web após autenticação

2. **Implementar expiração de challenges**
   - Adicionar timestamp aos challenges
   - Limpar challenges expirados automaticamente

3. **Suporte a autenticação sem username**
   - Implementar "usernameless" authentication
   - Usar resident keys (discoverable credentials)

4. **Logging e auditoria**
   - Registrar tentativas de autenticação
   - Alertas para signCount suspeitos

5. **Testes automatizados**
   - Unit tests para WebAuthnService
   - Integration tests para os endpoints

