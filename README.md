# Saga coreografada com Spring Boot e Kafka

Projeto de demonstração de uma saga coreografada para processar pedidos usando microsserviços, Apache Kafka e bancos de dados dedicados.

## Arquitetura

A aplicação é composta por quatro microsserviços:

| Serviço | Responsabilidade | Persistência | Porta |
|---|---|---|---:|
| `order-service` | Recebe pedidos, inicia o fluxo e disponibiliza os pedidos e eventos | MongoDB | 3000 |
| `product-validation-service` | Valida os produtos do pedido | PostgreSQL (`product-db`) | 8090 |
| `payment-service` | Registra o pagamento do pedido | PostgreSQL (`payment-db`) | 8091 |
| `inventory-service` | Atualiza o estoque dos produtos | PostgreSQL (`inventory-db`) | 8092 |

Os serviços se comunicam por eventos Kafka. O `order-service` inicia o fluxo; os demais serviços processam os eventos e publicam os resultados para a próxima etapa. O histórico da saga pode ser consultado pela API do `order-service`.

### Tecnologias e ferramentas

- Java e Spring Boot
- Apache Kafka e Redpanda Console
- PostgreSQL e MongoDB
- Docker e Docker Compose
- Gradle
- IntelliJ IDEA Community Edition

> **Versões:** a configuração atual dos projetos Gradle usa Java 25 e Spring Boot 4.2.0. Isso difere das versões Java 17 e Spring Boot 3 mencionadas na descrição original; para executar o código atual, use a configuração dos arquivos `build.gradle.kts`.

## Pré-requisitos

- Docker com Docker Compose
- Python 3, somente se for usar `build.py`
- Java compatível com a configuração Gradle, para executar os serviços fora do Docker

## Executar com Docker Compose

Na raiz do repositório, construa as imagens e inicie todos os serviços:

```bash
docker compose up --build -d
```

Para acompanhar os logs:

```bash
docker compose logs -f
```

Para parar e remover os containers:

```bash
docker compose down
```

### Executar somente os bancos e o Kafka

```bash
docker compose up -d order-db kafka product-db payment-db inventory-db
```

## Executar pelo script de automação

Na raiz do repositório:

```bash
python build.py
```

O script compila os quatro microsserviços com `build -x test`, executa `docker compose down --remove-orphans` e inicia a stack com `docker compose up --build -d`.

## Compilar ou executar um serviço manualmente

Cada serviço inclui o Gradle Wrapper. Por exemplo, no Windows:

```powershell
cd order-service
.\gradlew.bat build -x test
.\gradlew.bat bootRun
```

No Linux ou macOS:

```bash
cd order-service
./gradlew build -x test
./gradlew bootRun
```

Repita os comandos no diretório do serviço desejado (`order-service`, `product-validation-service`, `payment-service` ou `inventory-service`). Para executar o JAR, compile o serviço e rode o arquivo executável gerado em `build/libs`, por exemplo:

```bash
java -jar build/libs/order-service-0.0.1-SNAPSHOT.jar
```

Ao executar aplicações fora do Docker, configure as variáveis de ambiente de cada serviço para apontar para os bancos e o broker acessíveis pelo host. Os nomes de host internos do Compose, como `kafka` e `order-db`, só são resolvidos dentro da rede Docker.

## Endpoints e ferramentas

- Swagger UI do `order-service`: <http://localhost:3000/swagger-ui.html>
- Redpanda Console: <http://localhost:8081>

| Componente | Endereço/porta local |
|---|---|
| Order Service | `localhost:3000` |
| Product Validation Service | `localhost:8090` |
| Payment Service | `localhost:8091` |
| Inventory Service | `localhost:8092` |
| Kafka | `localhost:9092` |
| Redpanda Console | `localhost:8081` |
| PostgreSQL — Product DB | `localhost:5432` |
| PostgreSQL — Payment DB | `localhost:5433` |
| PostgreSQL — Inventory DB | `localhost:5434` |
| MongoDB — Order DB | `localhost:27017` |

## API de pedidos

### Iniciar uma saga

`POST http://localhost:3000/api/order`

Exemplo de corpo da requisição:

```json
{
  "products": [
    {
      "product": {
        "code": "COMIC_BOOKS",
        "unitValue": 15.50
      },
      "quantity": 3
    },
    {
      "product": {
        "code": "BOOKS",
        "unitValue": 9.90
      },
      "quantity": 1
    }
  ]
}
```

A resposta inicial contém o identificador do pedido (`id`) e o identificador de correlação da saga (`transactionId`). O processamento ocorre de forma assíncrona; consulte os eventos para acompanhar o resultado.

### Consultar a saga

É possível consultar o evento pelo identificador do pedido ou pelo identificador da transação:

```text
GET http://localhost:3000/api/event?orderId=<orderId>
GET http://localhost:3000/api/event?transactionId=<transactionId>
```

Para listar os eventos:

```text
GET http://localhost:3000/api/event/all
```

O evento inclui o pedido atualizado e seu histórico, com origem, status, mensagem e data de cada etapa processada.

## Produtos e estoque inicial

Os produtos são cadastrados no serviço de validação, e o estoque inicial é configurado no serviço de inventário:

| Código | Quantidade disponível |
|---|---:|
| `COMIC_BOOKS` | 4 |
| `BOOKS` | 2 |
| `MOVIES` | 5 |
| `MUSIC` | 9 |

## Acessar o MongoDB

Com os containers em execução, conecte-se ao MongoDB:

```bash
docker exec -it order-db mongosh --host localhost --port 27017 --username admin --password --authenticationDatabase admin
```

O comando solicitará a senha configurada no `docker-compose.yml`.

No shell do MongoDB, alguns comandos úteis:

```javascript
show dbs
use admin
show collections
db.order.find()
db.event.find()
db.order.find({ "products.product.code": "COMIC_BOOKS" })
```
