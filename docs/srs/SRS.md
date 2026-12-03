# Software Requirements Specification — Library Management System

This SRS follows the IEEE 830 structure. It uses ASD-STE100 style. Short sentences. Active voice. One name for one thing. Every requirement comes from the Development Plan.

---

## 1. Introduction

### 1.1 Purpose

This SRS states the requirements for the Library Management System. The system manages members, books, loans, and fines. Developers use this SRS to build and test the system. Reviewers use this SRS to check the result.

### 1.2 Scope

The system is a microservices web API. A client sends HTTP requests through one API gateway. The gateway routes each request to one of four business services. The system supports registration, login, book catalog, borrowing, returning, renewing, and fines.

The system does not include the following items. These items are in the backlog. Refresh tokens. Token revocation. Book reservations. Waiting lists. Email notification. Circuit breakers. Asymmetric JWT keys. A CI pipeline.

### 1.3 Definitions

| Term | Meaning |
|---|---|
| Staff | A user with `ROLE_ADMIN` or `ROLE_LIBRARIAN`. |
| Owner | The member that a record belongs to. |
| Overdue | `status = ACTIVE` and `dueDate < today`. This is a calculated value. |
| JWT | JSON Web Token. The system signs it with HS256. |
| Feign | A declarative HTTP client. Loans-Service uses it to call other services. |
| Eureka | The service registry. Services register their names and locations. |
| DTO | Data Transfer Object. The system uses Java records. |
| OCL | Object Constraint Language. It states the rules in section 7 of the plan. |
| BCrypt | The password hashing function used by Members-Service. |
| API | Application Programming Interface. |

### 1.4 References

1. Development Plan, `PLAN.md`, sections 0 to 11. This is the source of all requirements.
2. IEEE 830-1998, Recommended Practice for Software Requirements Specifications.
3. ASD-STE100, Simplified Technical English.
4. Spring Boot 4.1.3 documentation.
5. Spring Cloud 2025.1.4 documentation.
6. springdoc-openapi 3.2.0 documentation.
7. MongoDB 8 documentation.

---

## 2. Overall Description

### 2.1 Product perspective

The system is a new product. It has seven Maven modules.

| Module | Runs | Port | Database | Role |
|---|---|---|---|---|
| shared | No | — | — | Response wrapper, exceptions, security, request/response logging, AOP aspects, OpenAPI |
| discovery-server | Yes | 8761 | — | Eureka registry |
| api-gateway | Yes | 8080 | — | Routes, JWT check, one Swagger UI |
| members-service | Yes | 8081 | members_db | Accounts, login, JWT issue, profiles |
| books-service | Yes | 8082 | books_db | Catalog, search, copy count |
| loans-service | Yes | 8083 | loans_db | Loans, orchestration |
| fines-service | Yes | 8084 | fines_db | Fines, payment, waiver |

One MongoDB container holds the four databases. The gateway is the single entry point. A client cannot go around the gateway.

### 2.2 Product functions

The system performs these functions:

- Register a member and issue a JWT on login.
- Manage member profiles, status, and role.
- Manage the book catalog and the copy count.
- Borrow a book after all preconditions pass.
- Return a loan and create a fine when the return is late.
- Renew an active loan up to two times.
- Calculate, pay, and waive fines.
- Enforce role and ownership rules.
- Show one Swagger UI for all four services.

### 2.3 User classes

| Class | Goals |
|---|---|
| Guest | Register. Log in. |
| Member | Search books. Read own profile. Read own loans and fines. Read own unpaid total. Renew own loan. |
| Librarian | Do all Member tasks. List members. Change member status. Create and change books. Make and return loans. Record fine payments. Create fines. |
| Admin | Do all Librarian tasks. Delete a book. Change a member role. Waive a fine. |

### 2.4 Operating environment

- Java 21.
- Spring Boot 4.1.3.
- Spring Cloud 2025.1.4.
- springdoc-openapi 3.2.0.
- MongoDB 8 in a Docker container.
- Maven multi-module build. One root `pom.xml`.
- Docker Compose with seven containers.
- Published ports: 8080 and 8761. The four services have no published port.

### 2.5 Constraints

Design constraints:

- Four business services. One service for each module.
- No separate auth service. Members-Service issues the JWT.
- One `shared` module for cross-cutting code.
- The gateway uses Spring Cloud Gateway WebMVC.
- JWT uses HS256 with one shared secret.
- One MongoDB container with four databases.
- Spring Data MongoDB creates the indexes at startup (`auto-index-creation`). There is no schema migration.
- Entities use Lombok `@Getter` and `@Setter`. DTOs are Java records. No MapStruct.
- Business limits are constants in the service class.
- "Overdue" is calculated. No scheduler runs.
- No delete operation for members. Use `status = SUSPENDED`.

Business constraints:

| Rule | Value |
|---|---|
| Maximum active loans for each member | 5 |
| Loan period | 14 days |
| Maximum renewals for each loan | 2 |
| Fine rate | 0.50 for each overdue day |
| Borrow block | An unpaid fine or an overdue loan blocks borrowing. |

Architecture constraints:

- `Controller → Service → Repository`. A layer calls only the layer below.
- An entity never leaves the service layer.
- A service refers to data of another service by ID only. No reference crosses documents of different services.
- There is no distributed transaction.

---

## 3. Specific Requirements

### 3.1 Functional requirements

#### 3.1.1 Members-Service

| ID | Requirement |
|---|---|
| FR-MEM-01 | The system shall register a member with `ROLE_MEMBER` and `ACTIVE`. |
| FR-MEM-02 | The system shall check the password and the status, then issue a JWT on login. |
| FR-MEM-03 | The system shall list members with pagination for Staff. |
| FR-MEM-04 | The system shall return a member by id to Staff or to the owner. |
| FR-MEM-05 | The system shall update the full name and the phone of a member. Admin or owner may do this. |
| FR-MEM-06 | The system shall change the status of a member. Staff may do this. |
| FR-MEM-07 | The system shall change the role of a member. Admin may do this. |
| FR-MEM-08 | The system shall create one admin account at startup when no admin exists. The credentials come from environment variables. |

Notes: the email is unique. A duplicate email gives 409. A suspended member cannot log in. A wrong email and a wrong password give the same 401 message. `MemberResponse` does not hold the password hash.

#### 3.1.2 Books-Service

| ID | Requirement |
|---|---|
| FR-BOK-01 | The system shall search books by title, author, and category with pagination. |
| FR-BOK-02 | The system shall return a book by id. |
| FR-BOK-03 | The system shall create a book with a unique ISBN. |
| FR-BOK-04 | The system shall change a book. |
| FR-BOK-05 | The system shall delete a book when no copy is on loan. |
| FR-BOK-06 | The system shall decrement `availableCopies` in one atomic MongoDB update. Zero changed documents give 409. |
| FR-BOK-07 | The system shall increment `availableCopies` when a copy returns. |

Notes: `PUT` gives 409 when the new `totalCopies` is below the copies on loan. `DELETE` gives 409 when a copy is on loan.

#### 3.1.3 Loans-Service

| ID | Requirement |
|---|---|
| FR-LOA-01 | The system shall create a loan when all borrow preconditions pass. |
| FR-LOA-02 | The system shall return a loan. When the return is late, the system shall call Fines-Service. |
| FR-LOA-03 | The system shall renew an active loan up to two times. The due date moves 14 days. |
| FR-LOA-04 | The system shall return a loan by id to Staff or to the owner. |
| FR-LOA-05 | The system shall list loans. Staff see all loans. A member sees own loans only. |

Borrow preconditions, evaluated in order:

1. The member is `ACTIVE`.
2. The active loan count is below 5.
3. The member has no active overdue loan.
4. The unpaid total is 0.
5. `availableCopies` is above 0.

Borrow steps:

1. Get the member from Members-Service.
2. Count active loans in `loans_db`.
3. Check for an overdue loan.
4. Get the unpaid total from Fines-Service.
5. Call `checkout` on Books-Service.
6. Save the loan. If the save fails, call `return` on Books-Service, then send the error.

Return steps:

1. Check that the loan is `ACTIVE`.
2. If today is after `dueDate`, call `POST /api/fines`. Accept 409 as success.
3. Call `return` on Books-Service.
4. Set `returnDate` and `status = RETURNED`. Save the loan.

A 404 means the member or the book does not exist. A 409 means a business rule failed. A 503 means a called service is not available.

#### 3.1.4 Fines-Service

| ID | Requirement |
|---|---|
| FR-FIN-01 | The system shall create a fine of `daysOverdue * 0.50` for a late loan. The system uses `BigDecimal`. |
| FR-FIN-02 | The system shall list fines. Staff see all fines. A member sees own fines only. |
| FR-FIN-03 | The system shall return a fine by id to Staff or to the owner. |
| FR-FIN-04 | The system shall return the unpaid total of a member. |
| FR-FIN-05 | The system shall pay an `UNPAID` fine and set `paidAt`. |
| FR-FIN-06 | The system shall waive an `UNPAID` fine. Admin may do this. |

Notes: a second fine for the same `loanId` gives 409. `pay` and `waive` give 409 when the fine is not `UNPAID`.

#### 3.1.5 Security and cross-cutting functions

| ID | Requirement |
|---|---|
| FR-SEC-01 | The gateway shall reject a request with no valid JWT. |
| FR-SEC-02 | Each service shall check the signature and the expiry again. |
| FR-SEC-03 | Each service shall check the role with `@PreAuthorize` next to the endpoint. |
| FR-SEC-04 | Each service shall check ownership on a path id or on a loaded record. |
| FR-SEC-05 | Members-Service shall hash passwords with BCrypt. |
| FR-SEC-06 | The gateway and the services shall keep `/api/auth/**`, `/api-docs/**`, `/swagger-ui/**`, and `/v3/api-docs/**` public. |
| FR-SEC-07 | Each service shall validate request records with `@Valid`. |
| FR-SEC-08 | The system shall log exactly two lines per HTTP request: one request line and one response line. |
| FR-SEC-09 | The request line shall be `<date> → <method> <url>` in green; the response line shall be `<date> ← <method> <url> <duration>ms (<status>)` in red. The log shall not contain a password, a header, or a request body. |

Role matrix:

| Action | Admin | Librarian | Member |
|---|---|---|---|
| Register, log in | Yes | Yes | Yes |
| Search books | Yes | Yes | Yes |
| Add or change a book | Yes | Yes | No |
| Delete a book | Yes | No | No |
| List all members | Yes | Yes | No |
| Change a member status | Yes | Yes | No |
| Change a member role | Yes | No | No |
| Make a loan, return a book | Yes | Yes | No |
| Renew a loan | Yes | Yes | Own loans |
| See loans and fines | All | All | Own |
| Record a fine payment | Yes | Yes | No |
| Waive a fine | Yes | No | No |

#### 3.1.6 Aspect-oriented requirements

| ID | Requirement |
|---|---|
| FR-AOP-01 | `TimingAspect` shall use `@Around` on `execution(* com.library..service..*(..))`. The aspect shall log to `logs/timing.log`. The aspect shall write a WARN line when a service method runs longer than 500 ms. |
| FR-AOP-02 | `AuditAspect` shall use `@AfterReturning` on `execution(* com.library..controller..*(..))`. The aspect shall run only for requests other than GET, HEAD, and OPTIONS. The aspect shall log to `logs/audit.log`. The aspect shall record the user, the HTTP method, the URI, the controller method, and the result type. |
| FR-AOP-03 | Aspect logs shall not contain arguments, headers, bodies, tokens, or passwords. Aspect logs shall not add lines to the HTTP console. |

### 3.2 External interfaces

**User interface.** The system provides a REST API. Each response uses `ApiResponse<T>` with the fields `statusCode`, `message`, `data`, and `error`. `PageResponse<T>` is the `data` for list endpoints. `DELETE` returns 200 with the same wrapper. One Swagger UI is available at `http://localhost:8080/swagger-ui.html`.

**Gateway routes.**

| Route ID | Path predicates | URI |
|---|---|---|
| members | `/api/auth/**`, `/api/members/**`, `/api-docs/members` | `lb://members-service` |
| books | `/api/books/**`, `/api-docs/books` | `lb://books-service` |
| loans | `/api/loans/**`, `/api-docs/loans` | `lb://loans-service` |
| fines | `/api/fines/**`, `/api-docs/fines` | `lb://fines-service` |

**Service interfaces.** Loans-Service uses these Feign calls:

| Target | Call |
|---|---|
| members-service | `GET /api/members/{id}` |
| fines-service | `GET /api/fines/members/{id}/unpaid-total` |
| fines-service | `POST /api/fines` |
| books-service | `POST /api/books/{id}/checkout` |
| books-service | `POST /api/books/{id}/return` |

Feign clients use Eureka service names. No client holds a host or a port. A Feign `RequestInterceptor` bean copies the `Authorization` header. `FeignExceptionHandler` maps 404 to 404, 409 to 409, and all other results to 503.

**Software interfaces.** Each service connects to its own MongoDB database through `DB_URL`. Each service registers with Eureka. Each client reads `EUREKA_URL`. The default is `http://localhost:8761/eureka`.

**Communication interfaces.** The client sends `Authorization: Bearer <token>` with each request. The gateway listens on port 8080. Eureka listens on port 8761. MongoDB listens on internal port 27017.

### 3.3 Performance requirements

| ID | Requirement |
|---|---|
| NFR-PERF-01 | `TimingAspect` shall time service methods with `@Around` on `execution(* com.library..service..*(..))`. The aspect shall write a WARN line to `logs/timing.log` when a method runs longer than 500 ms. |
| NFR-PERF-02 | The checkout update shall be one atomic MongoDB update. Two concurrent requests shall not make `availableCopies` negative. |
| NFR-PERF-03 | One MongoDB container shall hold four databases. This limits memory use on a laptop. |
| NFR-PERF-04 | The gateway shall fetch the Eureka registry at startup. Allow about 30 seconds before use. |

### 3.4 Security requirements

| ID | Requirement |
|---|---|
| NFR-SEC-01 | JWT shall use HS256 with one shared secret of at least 32 characters. |
| NFR-SEC-02 | A JWT shall expire 60 minutes after issue. There is no refresh token. |
| NFR-SEC-03 | The plain password shall not be stored or logged. BCrypt uses only the first 72 bytes, so the password has a maximum of 72 characters. |
| NFR-SEC-04 | Only ports 8080 and 8761 shall be published. |
| NFR-SEC-05 | A role change or a suspension shall take effect at the next login. |

JWT claims:

| Claim | Content |
|---|---|
| `sub` | Member ID |
| `email` | Member email |
| `roles` | A list with one role |
| `exp` | Issue time + 60 minutes |

Check locations:

| Check | Gateway | Service |
|---|---|---|
| Token is present, signature is valid, token is not expired | Yes | Yes |
| Public paths | Yes | Yes |
| Role | No | Yes |
| Ownership | No | Yes |
| Input validation | No | Yes |

### 3.5 Quality attributes

| ID | Requirement |
|---|---|
| NFR-QUAL-01 | Every response shall use `ApiResponse<T>` with the fields `statusCode`, `message`, `data`, and `error`. |
| NFR-QUAL-02 | The system shall not send a stack trace to the client. |
| NFR-QUAL-03 | The system shall follow `Controller → Service → Repository`. |
| NFR-QUAL-04 | The HTTP console shall show exactly two lines per request: one request line and one response line. AOP timing and audit logs shall go to `logs/timing.log` and `logs/audit.log`. These logs shall not appear on the HTTP console. |
| NFR-QUAL-05 | The system shall not use a distributed transaction. Step order and compensation keep data correct for usual failures. |
| NFR-QUAL-06 | Feign clients shall use service names. No client holds a host or a port. |
| NFR-QUAL-07 | A validation failure shall give 400 and a field-to-message map in `data`. |
| NFR-QUAL-08 | The gateway shall show one Swagger UI with the four service documents. |

Error mapping:

| Exception | HTTP code | `error` |
|---|---|---|
| `MethodArgumentNotValidException` | 400 | `"Validation failed"` |
| `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException` | 400 | `"Malformed request"` |
| `NotFoundException` | 404 | The exception message |
| `BusinessRuleException` | 409 | The exception message |
| `AccessDeniedException` | 403 | `"Access denied"` |
| `Exception` | 500 | `"Internal error"` |

---

## 4. Traceability note — OCL constraints C1 to C11

Each constraint has one enforcement point and one test. The table maps each constraint to the requirements above.

| ID | Constraint summary | Requirement | Enforcement point |
|---|---|---|---|
| C1 | Each email is unique. | FR-MEM-01 | `MemberService.register` + unique index on `email` |
| C2 | A member has at most 5 active loans. | FR-LOA-01 | `LoanService.borrow` |
| C3 | `availableCopies` is between 0 and `totalCopies`. | FR-BOK-04, FR-BOK-06 | Atomic update in `BookRepository` + `@Min` on the DTO |
| C4 | `dueDate` is after `loanDate`. | FR-LOA-01 | `LoanService.borrow` sets `dueDate = loanDate + 14` |
| C5 | `returnDate` exists if and only if the loan is returned. | FR-LOA-02 | `LoanService.returnLoan` |
| C6 | A fine amount is not negative. | FR-FIN-01 | `FineService.create` + `@Min(1)` on `daysOverdue` |
| C7 | A loan has at most one fine. | FR-FIN-01 | Unique index on `loanId` in `Fine` |
| C8 | Borrow preconditions and postconditions. | FR-LOA-01 | `LoanService.borrow` |
| C9 | Return preconditions and postconditions. | FR-LOA-02 | `LoanService.returnLoan` |
| C10 | Renew preconditions and postconditions. | FR-LOA-03 | `LoanService.renew` |
| C11 | Pay a fine only when it is unpaid. | FR-FIN-05 | `FineService.pay` |

Test points from the plan:

| ID | Test |
|---|---|
| C1 | Register the same email two times → 409 |
| C2, C8 | Sixth loan → 409; one test for each precondition |
| C3 | Checkout with 0 copies → 409 |
| C4 | Assert on the saved loan |
| C5, C9 | Return two times → 409; late return makes a fine |
| C6 | `daysOverdue = 0` → 400 |
| C7 | Second fine for one loan → 409 |
| C10 | Third renewal → 409; overdue renewal → 409 |
| C11 | Pay two times → 409 |
