# Architecture Diagram

Seven Maven modules. Six run as containers. `shared` is a library with no port, compiled into the gateway and the four services. Only ports 8080 and 8761 are published to the host. MongoDB uses internal port 27017 and holds four databases.

```mermaid
flowchart LR
    client["Client / Swagger UI"]

    subgraph INFRA["Infrastructure"]
        gw["API Gateway<br/>port 8080"]
        disc["Eureka Server<br/>port 8761"]
    end

    subgraph SVCS["Business services"]
        members["Members-Service<br/>port 8081"]
        books["Books-Service<br/>port 8082"]
        loans["Loans-Service<br/>port 8083"]
        fines["Fines-Service<br/>port 8084"]
    end

    db[("MongoDB :27017<br/>members_db, books_db, loans_db, fines_db")]

    client -->|"HTTP :8080"| gw

    gw -->|"lb:// route"| members
    gw -->|"lb:// route"| books
    gw -->|"lb:// route"| loans
    gw -->|"lb:// route"| fines

    gw -.->|"fetch registry"| disc
    members -.->|"register"| disc
    books -.->|"register"| disc
    loans -.->|"register"| disc
    fines -.->|"register"| disc

    loans ==>|"Feign GET /api/members/{id}"| members
    loans ==>|"Feign checkout and return copy"| books
    loans ==>|"Feign unpaid-total and create fine"| fines

    members -->|"MongoDB driver"| db
    books -->|"MongoDB driver"| db
    loans -->|"MongoDB driver"| db
    fines -->|"MongoDB driver"| db
```

The gateway rejects requests with no valid JWT. Each service checks the JWT again and checks role and ownership. Feign clients use Eureka service names, never a host or a port. The `Authorization` header is copied to outgoing Feign calls. There is no distributed transaction.
