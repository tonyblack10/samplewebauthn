# WebAuthn Passkey Registration - Spring Boot Application

## 📋 Descrição

Esta aplicação Spring Boot implementa um endpoint completo para registro de passkeys usando WebAuthn4J, permitindo que os usuários registrem chaves de autenticação biométrica de forma segura.

## 🚀 Funcionalidades Implementadas

### Endpoints da API

#### 1. **POST /webauthn/register/start**
Inicia o processo de registro de uma nova passkey.

**Request Body:**
```json
{
  "username": "usuario@example.com",
  "displayName": "Nome do Usuário"
}
```

**Response:**
```json
{
  "publicKey": {
    "challenge": "base64url_encoded_challenge",
    "rp": {
      "name": "Sample WebAuthn App",
      "id": "localhost"
    },
    "user": {
      "id": "base64url_encoded_user_id",
      "name": "usuario@example.com",
      "displayName": "Nome do Usuário"
    },
    "pubKeyCredParams": [
      { "type": "public-key", "alg": -7 },
      { "type": "public-key", "alg": -257 }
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

#### 2. **POST /webauthn/register/finish**
Finaliza o processo de registro validando a credencial criada.

**Request Body:**
```json
{
  "username": "usuario@example.com",
  "id": "credential_id",
  "rawId": "base64url_encoded_raw_id",
  "type": "public-key",
  "response": {
    "attestationObject": "base64url_encoded_attestation",
    "clientDataJSON": "base64url_encoded_client_data"
  }
}
```

**Response (Sucesso):**
```json
{
  "success": true,
  "message": "Passkey registrada com sucesso!",
  "credentialId": "base64url_encoded_credential_id"
}
```

**Response (Erro):**
```json
{
  "success": false,
  "message": "Descrição do erro",
  "credentialId": null
}
```

#### 3. **GET /webauthn/credentials/{username}**
Lista todas as credenciais registradas para um usuário.

**Response:**
```json
[
  {
    "id": 1,
    "username": "usuario@example.com",
    "credentialId": "base64url_encoded_credential_id",
    "publicKey": "byte_array",
    "signCount": 0,
    "aaguid": "00000000-0000-0000-0000-000000000000",
    "createdAt": "2025-11-22T10:30:00Z",
    "attestationObject": "byte_array"
  }
]
```

## 🏗️ Arquitetura

### Componentes Principais

1. **WebAuthnController**: Controller REST que expõe os endpoints
2. **WebAuthnService**: Serviço que implementa a lógica de negócio WebAuthn
3. **UserCredential**: Entidade JPA que armazena as credenciais
4. **UserCredentialRepository**: Repositório para acesso aos dados
5. **DTOs**: Classes para request/response (RegistrationStartRequest, RegistrationStartResponse, etc.)

### Fluxo de Registro

```
Cliente                      Backend                     WebAuthn4J
   |                            |                             |
   |--POST /register/start----->|                             |
   |                            |--gerar challenge----------->|
   |<--publicKey options--------|                             |
   |                            |                             |
   |--navigator.credentials---->|                             |
   |  .create()                 |                             |
   |                            |                             |
   |--POST /register/finish---->|                             |
   |                            |--validar credencial-------->|
   |                            |<--validação OK--------------|
   |                            |--salvar no banco----------->|
   |<--success response---------|                             |
```

## 🔧 Configuração

### application.yaml

```yaml
spring:
  application:
    name: samplewebauthn
  datasource:
    url: jdbc:h2:mem:webauthndb
    driver-class-name: org.h2.Driver
    username: sa
    password:
  jpa:
    database-platform: org.hibernate.dialect.H2Dialect
    hibernate:
      ddl-auto: create-drop
    show-sql: true
  h2:
    console:
      enabled: true
      path: /h2-console

webauthn:
  rp:
    id: localhost
    name: Sample WebAuthn App
  origin: http://localhost:8080

server:
  port: 8080
```

### Dependências (build.gradle)

```groovy
dependencies {
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
    implementation 'org.springframework.boot:spring-boot-starter-webmvc'
    implementation 'com.webauthn4j:webauthn4j-core:0.30.0.RELEASE'
    runtimeOnly 'com.h2database:h2'
}
```

## 🖥️ Interface Web

Uma página HTML completa está disponível em `src/main/resources/static/index.html` para testar o registro de passkeys com uma interface moderna e intuitiva.

### Recursos da Interface:

- ✅ Formulário de registro com validação
- ✅ Integração com WebAuthn API do navegador
- ✅ Conversão automática de Base64URL
- ✅ Listagem de credenciais registradas
- ✅ Feedback visual de sucesso/erro
- ✅ Design moderno e responsivo

## 🚀 Como Executar

### 1. Compilar o projeto:
```bash
./gradlew build
```

### 2. Executar a aplicação:
```bash
./gradlew bootRun
```

### 3. Acessar a interface web:
```
http://localhost:8080/index.html
```

### 4. Acessar o console H2 (opcional):
```
http://localhost:8080/h2-console
```
- JDBC URL: `jdbc:h2:mem:webauthndb`
- Username: `sa`
- Password: (vazio)

## 🔒 Segurança

### Aspectos Implementados:

1. **Challenge Aleatório**: Cada registro gera um challenge criptograficamente seguro de 32 bytes
2. **Validação de Origem**: O servidor valida a origem da requisição
3. **Validação de Relying Party**: Verifica o domínio do RP
4. **Armazenamento Seguro**: Chaves públicas armazenadas no banco de dados
5. **Sign Count**: Detecta clonagem de autenticadores
6. **AAGUID**: Identifica o tipo de autenticador

### Melhorias para Produção:

⚠️ **IMPORTANTE**: Esta é uma implementação de demonstração. Para produção, considere:

1. **Armazenamento de Challenge**: Use Redis ou cache distribuído em vez de HashMap em memória
2. **HTTPS**: Configure SSL/TLS para comunicação segura
3. **CORS**: Configure políticas CORS adequadas
4. **Rate Limiting**: Implemente limitação de taxa para prevenir abuso
5. **Timeout de Challenge**: Expire challenges antigos automaticamente
6. **Auditoria**: Registre tentativas de registro e autenticação
7. **User Verification**: Implemente verificação adicional de usuário
8. **Backup de Credenciais**: Permita múltiplas passkeys por usuário

## 📚 Tecnologias Utilizadas

- **Spring Boot 4.0.0**: Framework principal
- **WebAuthn4J 0.30.0**: Biblioteca para validação WebAuthn
- **Spring Data JPA**: Persistência de dados
- **H2 Database**: Banco de dados em memória
- **Java 21**: Linguagem de programação

## 🧪 Testando a Aplicação

### Usando a Interface Web:

1. Abra `http://localhost:8080/index.html`
2. Digite um nome de usuário
3. Clique em "Registrar Passkey"
4. Siga as instruções do navegador para criar a passkey
5. A credencial será exibida na lista após o registro bem-sucedido

### Usando cURL:

```bash
# Iniciar registro
curl -X POST http://localhost:8080/webauthn/register/start \
  -H "Content-Type: application/json" \
  -d '{"username":"teste@exemplo.com","displayName":"Usuário Teste"}'

# Listar credenciais
curl http://localhost:8080/webauthn/credentials/teste@exemplo.com
```

## 🌐 Navegadores Suportados

- ✅ Chrome/Edge 67+
- ✅ Firefox 60+
- ✅ Safari 13+
- ✅ Opera 54+

## 📝 Notas Adicionais

- A aplicação usa H2 em memória, então os dados são perdidos ao reiniciar
- O challenge é armazenado temporariamente em memória por requisição
- A validação é configurada como "non-strict" para facilitar desenvolvimento
- Suporta autenticadores de plataforma (biometria do dispositivo)

## 🤝 Contribuindo

Sinta-se à vontade para abrir issues ou enviar pull requests com melhorias!

## 📄 Licença

Este projeto é fornecido como exemplo educacional.

