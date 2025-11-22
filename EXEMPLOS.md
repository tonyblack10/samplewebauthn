# Exemplos de Uso da API WebAuthn

## 📖 Guia Completo de Testes

### 1️⃣ Iniciar Registro de Passkey

**Request:**
```bash
curl -X POST http://localhost:8080/webauthn/register/start \
  -H "Content-Type: application/json" \
  -d '{
    "username": "joao.silva@exemplo.com",
    "displayName": "João Silva"
  }'
```

**Response Esperada:**
```json
{
  "publicKey": {
    "challenge": "aB3dE5fG7hI9jK1lM3nO5pQ7rS9tU1vW3xY5zA",
    "rp": {
      "name": "Sample WebAuthn App",
      "id": "localhost"
    },
    "user": {
      "id": "X9yZ1aB2cD3eF4gH5iJ6kL7mN8oP9qR0sT",
      "name": "joao.silva@exemplo.com",
      "displayName": "João Silva"
    },
    "pubKeyCredParams": [
      {
        "type": "public-key",
        "alg": -7
      },
      {
        "type": "public-key",
        "alg": -257
      }
    ],
    "authenticatorSelection": {
      "authenticatorAttachment": "platform",
      "requireResidentKey": false,
      "residentKey": "preferred",
      "userVerification": "preferred"
    },
    "timeout": 60000,
    "attestation": "none"
  }
}
```

### 2️⃣ Finalizar Registro (via JavaScript)

**Código JavaScript para o Navegador:**
```javascript
async function registrarPasskey() {
  try {
    // 1. Iniciar registro
    const startResponse = await fetch('http://localhost:8080/webauthn/register/start', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: 'joao.silva@exemplo.com',
        displayName: 'João Silva'
      })
    });
    
    const { publicKey } = await startResponse.json();
    
    // 2. Converter challenge de Base64URL para ArrayBuffer
    publicKey.challenge = base64UrlToArrayBuffer(publicKey.challenge);
    publicKey.user.id = base64UrlToArrayBuffer(publicKey.user.id);
    
    // 3. Criar credencial usando WebAuthn API
    const credential = await navigator.credentials.create({ publicKey });
    
    // 4. Finalizar registro no servidor
    const finishResponse = await fetch('http://localhost:8080/webauthn/register/finish', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: 'joao.silva@exemplo.com',
        id: credential.id,
        rawId: arrayBufferToBase64Url(credential.rawId),
        type: credential.type,
        response: {
          attestationObject: arrayBufferToBase64Url(credential.response.attestationObject),
          clientDataJSON: arrayBufferToBase64Url(credential.response.clientDataJSON)
        }
      })
    });
    
    const result = await finishResponse.json();
    console.log('Resultado:', result);
    
  } catch (error) {
    console.error('Erro:', error);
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

### 3️⃣ Listar Credenciais de um Usuário

**Request:**
```bash
curl http://localhost:8080/webauthn/credentials/joao.silva@exemplo.com
```

**Response Esperada:**
```json
[
  {
    "id": 1,
    "username": "joao.silva@exemplo.com",
    "credentialId": "aB3dE5fG7hI9jK1lM3nO5pQ7rS9tU1vW3xY5zA1bC2dD3eE4fF5gG6hH7iI8jJ9kK",
    "publicKey": [/* array de bytes */],
    "signCount": 0,
    "aaguid": "00000000-0000-0000-0000-000000000000",
    "createdAt": "2025-11-22T15:30:45.123Z",
    "attestationObject": [/* array de bytes */]
  }
]
```

## 🧪 Cenários de Teste

### Teste 1: Registro Bem-Sucedido
```bash
# 1. Iniciar registro
curl -X POST http://localhost:8080/webauthn/register/start \
  -H "Content-Type: application/json" \
  -d '{"username":"teste1@exemplo.com","displayName":"Teste 1"}'

# 2. Usar a interface web para completar
# Abra: http://localhost:8080/index.html

# 3. Verificar credencial criada
curl http://localhost:8080/webauthn/credentials/teste1@exemplo.com
```

### Teste 2: Múltiplas Credenciais
```bash
# Registrar primeira passkey
curl -X POST http://localhost:8080/webauthn/register/start \
  -H "Content-Type: application/json" \
  -d '{"username":"multi@exemplo.com","displayName":"Multi User"}'

# Completar no navegador...

# Registrar segunda passkey (diferente dispositivo)
curl -X POST http://localhost:8080/webauthn/register/start \
  -H "Content-Type: application/json" \
  -d '{"username":"multi@exemplo.com","displayName":"Multi User"}'

# Verificar ambas as credenciais
curl http://localhost:8080/webauthn/credentials/multi@exemplo.com
```

### Teste 3: Erro - Username Vazio
```bash
curl -X POST http://localhost:8080/webauthn/register/start \
  -H "Content-Type: application/json" \
  -d '{"username":"","displayName":"Teste"}'

# Esperado: HTTP 400 Bad Request
```

### Teste 4: Erro - Challenge Não Encontrado
```bash
# Tentar finalizar sem iniciar registro
curl -X POST http://localhost:8080/webauthn/register/finish \
  -H "Content-Type: application/json" \
  -d '{
    "username": "naoexiste@exemplo.com",
    "id": "fake_id",
    "rawId": "fake_raw_id",
    "type": "public-key",
    "response": {
      "attestationObject": "fake",
      "clientDataJSON": "fake"
    }
  }'

# Esperado: HTTP 400 com mensagem "Challenge não encontrado"
```

## 📱 Teste com Diferentes Navegadores

### Chrome/Edge (Windows 10+)
```
✅ Windows Hello
✅ Biometria (se disponível)
✅ PIN
```

### Firefox
```
✅ Windows Hello
✅ Biometria
```

### Safari (macOS)
```
✅ Touch ID
✅ Face ID (iOS)
```

## 🔍 Verificação no Banco H2

1. Acesse: `http://localhost:8080/h2-console`
2. Configure:
   - JDBC URL: `jdbc:h2:mem:webauthndb`
   - Username: `sa`
   - Password: (deixe em branco)
3. Execute:
```sql
SELECT * FROM user_credentials;

SELECT username, credential_id, created_at 
FROM user_credentials 
ORDER BY created_at DESC;

SELECT username, COUNT(*) as total_passkeys 
FROM user_credentials 
GROUP BY username;
```

## 🎯 Validações Importantes

### O que o servidor valida:
- ✅ Challenge corresponde ao gerado
- ✅ Origem da requisição (localhost)
- ✅ Relying Party ID (localhost)
- ✅ Formato do attestation object
- ✅ Assinatura do client data
- ✅ Formato da chave pública
- ✅ Algoritmos suportados (ES256, RS256)

### O que NÃO é validado (modo non-strict):
- ⚠️ Attestation statement completo
- ⚠️ Certificado do autenticador
- ⚠️ Metadata do dispositivo

## 🐛 Troubleshooting

### Erro: "NotSupportedError"
**Causa:** Navegador não suporta WebAuthn  
**Solução:** Use Chrome 67+, Firefox 60+, Safari 13+ ou Edge 18+

### Erro: "NotAllowedError"
**Causa:** Usuário cancelou ou timeout  
**Solução:** Tente novamente e complete a autenticação rapidamente

### Erro: "InvalidStateError"
**Causa:** Credencial já existe para este usuário  
**Solução:** Use outro username ou remova a credencial existente

### Erro: "SecurityError"
**Causa:** Contexto inseguro (HTTP em vez de HTTPS)  
**Solução:** Use localhost ou configure HTTPS

### Erro: "Challenge não encontrado"
**Causa:** Challenge expirou ou não foi gerado  
**Solução:** Inicie o registro novamente com /register/start

## 📊 Logs de Debug

Para ver logs detalhados, adicione ao `application.yaml`:
```yaml
logging:
  level:
    com.webauthn4j: DEBUG
    io.github.tonyblack10.samplewebauthn: DEBUG
```

## 🎓 Recursos Adicionais

- [WebAuthn Guide](https://webauthn.guide/)
- [WebAuthn4J Documentation](https://webauthn4j.github.io/webauthn4j/en/)
- [MDN WebAuthn API](https://developer.mozilla.org/en-US/docs/Web/API/Web_Authentication_API)
- [FIDO Alliance](https://fidoalliance.org/)

