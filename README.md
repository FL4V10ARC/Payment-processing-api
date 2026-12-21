# Payment Processing API

API REST para gerenciamento de pagamentos, desenvolvida com Java e Spring Boot. O projeto tem como objetivo aplicar conceitos de desenvolvimento backend, autenticação, persistência de dados, segurança e processamento de eventos.

## Tecnologias utilizadas

- **Java 21**
- **Spring Boot**
- **Spring Security**
- **JWT** — autenticação baseada em tokens
- **Spring Data JPA / Hibernate** — persistência de dados
- **PostgreSQL** — banco de dados relacional
- **Flyway** — gerenciamento de migrações do banco
- **Redis** — armazenamento de chaves de idempotência
- **Apache Kafka** — infraestrutura de mensageria
- **Springdoc OpenAPI / Swagger** — documentação da API
- **Maven** — gerenciamento de dependências e build
- **Docker Compose** — inicialização dos serviços de infraestrutura

## Funcionalidades

- Cadastro de usuários.
- Autenticação de usuários com JWT.
- Criação de pagamentos.
- Consulta de pagamento por identificador.
- Listagem dos pagamentos do usuário autenticado.
- Histórico de alterações de status dos pagamentos.
- Solicitação de reembolso de pagamentos aprovados.
- Validação dos dados recebidos pela API.
- Controle de acesso aos pagamentos por usuário.
- Idempotência na criação de pagamentos utilizando Redis.
- Registro de auditoria das alterações de pagamento.
- Persistência de eventos utilizando o padrão Outbox.

## Arquitetura do projeto

O projeto utiliza uma organização em camadas, separando responsabilidades:

```text
src/main/java/com/flavio/paymentprocessing/
│
├── config/
│   ├── OpenApiConfig.java
│   └── SecurityConfig.java
│
├── controller/
│   ├── AuthController.java
│   └── PaymentController.java
│
├── dto/
│   └── Objetos de transferência de dados
│
├── entity/
│   ├── OutboxEvent.java
│   ├── Payment.java
│   ├── PaymentAudit.java
│   └── User.java
│
├── enums/
│   ├── OutboxStatus.java
│   ├── PaymentStatus.java
│   └── Role.java
│
├── exception/
│   ├── BusinessException.java
│   └── GlobalExceptionHandler.java
│
├── repository/
│   └── Interfaces de acesso aos dados
│
├── security/
│   ├── CustomUserDetailsService.java
│   ├── JwtAuthenticationFilter.java
│   └── JwtService.java
│
└── service/
    ├── AuthService.java
    ├── IdempotencyService.java
    └── PaymentService.java
```

### Responsabilidades das camadas

| Camada     | Responsabilidade                         |
| ---------- | ---------------------------------------- |
| Controller | Receber e responder às requisições HTTP. |
| Service    | Implementar as regras de negócio.        |
| Repository | Acessar e persistir dados no banco.      |
| Entity     | Representar as entidades do sistema.     |
| DTO        | Transportar dados entre cliente e API.   |
| Security   | Gerenciar autenticação e tokens JWT.     |
| Config     | Centralizar configurações da aplicação.  |
| Exception  | Tratar exceções da aplicação.            |

## Pré-requisitos

Antes de executar o projeto, tenha instalado:

- Java JDK 21.
- Docker e Docker Compose.
- PostgreSQL.
- Git.

## Configuração do ambiente

### 1. Clone o repositório

```bash
git clone <URL_DO_REPOSITORIO>
```

Entre na pasta do projeto:

```bash
cd Payment-processing-api
```

### 2. Configure as variáveis da aplicação

Crie seu arquivo local de configuração a partir do exemplo:

No Windows PowerShell:

```powershell
Copy-Item src/main/resources/application.properties.example src/main/resources/application.properties
```

Edite o arquivo `application.properties` e configure:

- URL, usuário e senha do PostgreSQL.
- Chave secreta JWT em Base64.
- Tempo de expiração do JWT.
- Endereço do Redis.
- Endereço do Kafka.

**Importante:** o arquivo `application.properties` contém configurações locais e credenciais. Não o envie ao Git. Utilize valores próprios no seu ambiente e nunca publique senhas ou chaves secretas.

A chave JWT deve ser uma chave Base64 válida e suficientemente forte para o algoritmo de assinatura utilizado.

### 3. Inicie os serviços de infraestrutura

O Docker Compose disponibiliza Redis, Zookeeper e Kafka.

```bash
docker compose up -d
```

Para verificar os containers:

```bash
docker compose ps
```

**Observação:** o PostgreSQL não está definido no `docker-compose.yml` atual. Ele deve estar instalado e em execução separadamente, com o banco configurado conforme o arquivo `application.properties`.

### 4. Execute a aplicação

No Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

No Linux ou macOS:

```bash
./mvnw spring-boot:run
```

Por padrão, a aplicação Spring Boot utiliza a porta `8080`, caso não exista outra configuração.

## Endpoints da API

A API utiliza autenticação JWT para proteger as operações de pagamento.

### Autenticação

| Método | Endpoint         | Descrição          |
| ------ | ---------------- | ------------------ |
| POST   | `/auth/register` | Cadastrar usuário  |
| POST   | `/auth/login`    | Autenticar usuário |

As rotas de autenticação são públicas.

### Pagamentos

| Método | Endpoint                 | Descrição                    |
| ------ | ------------------------ | ---------------------------- |
| POST   | `/payments`              | Criar pagamento              |
| GET    | `/payments`              | Listar pagamentos do usuário |
| GET    | `/payments/{id}`         | Consultar pagamento          |
| GET    | `/payments/{id}/history` | Consultar histórico          |
| POST   | `/payments/{id}/refund`  | Solicitar reembolso          |

As rotas de pagamento exigem um token JWT válido.

### Exemplo de criação de pagamento

Requisição:

```http
POST /payments
Authorization: Bearer SEU_TOKEN_JWT
Idempotency-Key: chave-unica-123
Content-Type: application/json
```

Corpo:

```json
{
  "amount": 150.0,
  "description": "Payment example"
}
```

A chave `Idempotency-Key` identifica a solicitação e permite reutilizar o resultado de uma criação anterior durante o período de validade armazenado no Redis.

### Exemplo de solicitação de reembolso

```http
POST /payments/{id}/refund
Authorization: Bearer SEU_TOKEN_JWT
Content-Type: application/json
```

Corpo:

```json
{
  "reason": "Customer requested refund"
}
```

Atualmente, a regra de negócio permite reembolso somente quando o pagamento está com status `APPROVED`.

## Status de pagamento

O projeto utiliza o enum `PaymentStatus` para representar os estados dos pagamentos.

Os estados utilizados no fluxo implementado incluem:

- `PENDING`
- `APPROVED`
- `REFUNDED`

**Limitação atual:** o fluxo de criação registra o pagamento como `PENDING`. O mecanismo responsável por processar eventos e realizar a aprovação automática ainda precisa ser desenvolvido. Portanto, o fluxo completo de aprovação e reembolso ainda não está concluído.

## Padrões e conceitos aplicados

### JWT Authentication

A autenticação utiliza tokens JWT para identificar usuários nas requisições protegidas.

As senhas são armazenadas utilizando BCrypt.

### Idempotência

O Redis armazena a relação entre uma chave de idempotência e o identificador do pagamento criado.

O objetivo é evitar a criação de pagamentos duplicados quando uma mesma solicitação é repetida dentro do período de validade da chave, que atualmente é de 24 horas.

### Auditoria

As alterações de status são registradas na entidade `PaymentAudit`, permitindo consultar o histórico de um pagamento.

### Transactional Outbox

Na criação do pagamento, a aplicação registra um evento na tabela de Outbox, com status inicial `PENDING`.

A implementação atual contempla o armazenamento do evento. O publicador responsável por encaminhar os eventos ao Kafka e o consumidor responsável por processá-los ainda não estão implementados.

## Banco de dados e migrações

O projeto utiliza PostgreSQL e Flyway.

As migrações ficam em:

```text
src/main/resources/db/migration/
```

Arquivos atuais:

- `V1__create_tables.sql`
- `V2__create_outbox_events_table.sql`

O Flyway gerencia a evolução da estrutura do banco de dados durante a inicialização da aplicação.

## Documentação da API

Com a aplicação em execução, a documentação Swagger pode ser acessada em:

```text
http://localhost:8080/swagger-ui.html
```

A especificação OpenAPI fica disponível em:

```text
http://localhost:8080/v3/api-docs
```

## Executando os testes

Para executar os testes automatizados:

```powershell
.\mvnw.cmd test
```

Para gerar o build:

```powershell
.\mvnw.cmd clean package
```

## Próximas melhorias

- Implementar o processamento dos eventos da Outbox.
- Integrar o publicador e o consumidor Kafka.
- Implementar o fluxo de aprovação e rejeição de pagamentos.
- Melhorar o tratamento de tokens JWT inválidos ou expirados.
- Ampliar a cobertura de testes automatizados.
- Melhorar o tratamento global de erros e respostas HTTP.
- Aprimorar a consistência entre as operações no PostgreSQL e Redis.

## Autor

**Flávio Carvalho**

Projeto desenvolvido para estudo e prática de desenvolvimento backend com Java e Spring Boot.
