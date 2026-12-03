# Library Management System — Development Plan

This document records the design and current implementation status. It contains no full implementation code.
Last reviewed: 2026-12-03. A checked item is implemented or verified as stated. An unchecked item is incomplete or not verified.
The language follows ASD-STE100: short sentences, active voice, one name for one thing.

## 0. Baseline

### 0.1 Versions

| Item | Version | Note |
|---|---|---|
| Java | 21 | Use records for all DTOs. |
| Spring Boot | 4.1.3 | The default version on start.spring.io on 2026-11-21. |
| Spring Cloud | 2025.1.4 | start.spring.io maps this train to Spring Boot 4.0.x and 4.1.x. |
| springdoc-openapi | 3.2.0 | start.spring.io maps this version to Spring Boot 4.1.x. Do not use 3.2.1; it is for Spring Boot 4.2.x. |
| MongoDB | 8 (Docker image `mongo:8`) | |
| Build tool | Maven, multi-module | One root `pom.xml`. |

Version notes:

- Generate each module on start.spring.io with Spring Boot 4.1.3. The site then selects the correct Spring Cloud and springdoc versions.
- Spring Boot 4 uses Jackson 3 (package `tools.jackson`). Do not copy Jackson 2 imports from old tutorials.
- Spring Boot 4 renamed some starters (examples: `spring-boot-starter-webmvc`, `spring-boot-starter-aspectj`, `spring-boot-starter-security-oauth2-resource-server`). Copy the exact names from start.spring.io.
- Spring Cloud OpenFeign is managed by the 2025.1.4 BOM and is used by Loans-Service.


### 0.2 Design decisions

| Decision | Reason |
|---|---|
| Four business services: Members, Books, Loans, Fines. | One service for each module. This is the required minimum. |
| No separate auth service. Members-Service owns the accounts and issues the JWT. | The accounts are the members. A fifth service adds work and no value. |
| One `shared` Maven module. | The response wrapper, exception handling, JWT checks, request logging, and AOP aspects are shared by the gateway and business services. |
| The gateway uses the WebMVC variant of Spring Cloud Gateway. | All modules then use one stack (servlet). The gateway can use the same security class as the services. |
| JWT uses HS256 with one shared secret. The code uses the Spring Security resource-server support. | No extra JWT library is necessary. |
| One MongoDB container with four databases. | Each service owns its database. One container uses less memory on a laptop. |
| Spring Data MongoDB creates the indexes at startup (`auto-index-creation`). | There is no schema migration. |
| Use Lombok for mutable entity accessors; use records for DTOs. Do not use MapStruct. | Lombok removes handwritten getters and setters. Records need no accessors. Static `from(entity)` methods do the mapping. |
| Business limits are constants in the service class. | Each limit has one call site. |
| "Overdue" is a calculated value: `status = ACTIVE and dueDate < today`. | No scheduler and no extra status are necessary. |
| No delete operation for members. Use `status = SUSPENDED`. | Loans and fines refer to the member ID. |

### 0.3 Business rules

| Rule | Value |
|---|---|
| Maximum active loans for each member | 5 |
| Loan period | 14 days |
| Maximum renewals for each loan | 2 |
| Fine rate | 0.50 for each overdue day |
| A member with an unpaid fine or an overdue loan cannot borrow. | |

---

## 1. Project overview and module breakdown

All client calls go through the gateway: `http://localhost:8080`.
All responses use the wrapper from section 5.2. The "Response DTO" column shows the content of `data`.
All endpoints can also return `401` (no valid token) and `403` (wrong role). The tables do not repeat these codes, except where an ownership check applies.

"Staff" means `ROLE_ADMIN` or `ROLE_LIBRARIAN`. "Owner" means the member that the record belongs to.

### 1.1 Members-Service (`members-service`, port 8081, database `members_db`)

Responsibilities: registration, login, JWT issue, member profile, member status, member role.

Entity: `Member(id, fullName, email [unique], passwordHash, phone, role, status, createdAt)`
Enums: `Role { ROLE_ADMIN, ROLE_LIBRARIAN, ROLE_MEMBER }`, `MemberStatus { ACTIVE, SUSPENDED }`

| Method | Path | Access | Request DTO | Response DTO | Status codes |
|---|---|---|---|---|---|
| POST | `/api/auth/register` | Public | `RegisterRequest(fullName, email, password, phone)` | `MemberResponse` | 201, 400, 409 |
| POST | `/api/auth/login` | Public | `LoginRequest(email, password)` | `TokenResponse(accessToken, tokenType, expiresIn)` | 200, 400, 401 |
| GET | `/api/members?page=&size=` | Staff | — | `PageResponse<MemberResponse>` | 200 |
| GET | `/api/members/{id}` | Staff or owner | — | `MemberResponse` | 200, 403, 404 |
| PUT | `/api/members/{id}` | Admin or owner | `UpdateMemberRequest(fullName, phone)` | `MemberResponse` | 200, 400, 403, 404 |
| PATCH | `/api/members/{id}/status` | Staff | `UpdateStatusRequest(status)` | `MemberResponse` | 200, 400, 404 |
| PATCH | `/api/members/{id}/role` | Admin | `UpdateRoleRequest(role)` | `MemberResponse` | 200, 400, 404 |

`MemberResponse(id, fullName, email, phone, role, status, createdAt)`. It never contains the password hash.

Notes:

- Registration always sets `ROLE_MEMBER` and `ACTIVE`.
- An admin makes a librarian with `PATCH /role`.
- The service makes one admin account at startup if no admin exists. The credentials come from environment variables.
- A suspended member cannot log in.

### 1.2 Books-Service (`books-service`, port 8082, database `books_db`)

Responsibilities: book catalog, search, copy count.

Entity: `Book(id, isbn [unique], title, author, category, publishedYear, totalCopies, availableCopies)`

| Method | Path | Access | Request DTO | Response DTO | Status codes |
|---|---|---|---|---|---|
| GET | `/api/books?title=&author=&category=&page=&size=` | Authenticated | — | `PageResponse<BookResponse>` | 200 |
| GET | `/api/books/{id}` | Authenticated | — | `BookResponse` | 200, 404 |
| POST | `/api/books` | Staff | `BookRequest(isbn, title, author, category, publishedYear, totalCopies)` | `BookResponse` | 201, 400, 409 |
| PUT | `/api/books/{id}` | Staff | `BookRequest` | `BookResponse` | 200, 400, 404, 409 |
| DELETE | `/api/books/{id}` | Admin | — | No body | 204, 404, 409 |
| POST | `/api/books/{id}/checkout` | Staff | — | `BookResponse` | 200, 404, 409 |
| POST | `/api/books/{id}/return` | Staff | — | `BookResponse` | 200, 404, 409 |

`BookResponse(id, isbn, title, author, category, publishedYear, totalCopies, availableCopies)`

Notes:

- `checkout` decreases `availableCopies` by 1. `return` increases it by 1. Loans-Service calls these two endpoints.
- `checkout` must be one atomic MongoDB update: filter `{ _id: id, availableCopies: { $gt: 0 } }`, update `{ $inc: { availableCopies: -1 } }`. If the update changes 0 documents, return 409. This prevents a negative count when two requests arrive together. `return` uses the filter `availableCopies < totalCopies` and `$inc` +1.
- `PUT` returns 409 if the new `totalCopies` is less than the number of copies on loan.
- `DELETE` returns 409 if a copy is on loan.

### 1.3 Loans-Service (`loans-service`, port 8083, database `loans_db`)

Responsibilities: borrow, return, renew, loan history. This service is the orchestrator. It calls the three other services.

Entity: `Loan(id, memberId, bookId, loanDate, dueDate, returnDate [nullable], status, renewalCount)`
Enum: `LoanStatus { ACTIVE, RETURNED }`

| Method | Path | Access | Request DTO | Response DTO | Status codes |
|---|---|---|---|---|---|
| POST | `/api/loans` | Staff | `LoanRequest(memberId, bookId)` | `LoanResponse` | 201, 400, 404, 409, 503 |
| POST | `/api/loans/{id}/return` | Staff | — | `LoanResponse` | 200, 404, 409, 503 |
| POST | `/api/loans/{id}/renew` | Staff or owner | — | `LoanResponse` | 200, 403, 404, 409 |
| GET | `/api/loans/{id}` | Staff or owner | — | `LoanResponse` | 200, 403, 404 |
| GET | `/api/loans?memberId=&status=&overdue=&page=&size=` | Staff: all loans. Member: own loans only. | — | `PageResponse<LoanResponse>` | 200, 403 |

`LoanResponse(id, memberId, bookId, loanDate, dueDate, returnDate, status, renewalCount, overdue)`

Notes:

- 404 on `POST /api/loans` means that the member or the book does not exist.
- 409 means that a business rule failed. The `error` field gives the rule.
- 503 means that a called service is not available.

### 1.4 Fines-Service (`fines-service`, port 8084, database `fines_db`)

Responsibilities: fine calculation, fine payment, fine waiver, unpaid total.

Entity: `Fine(id, loanId [unique], memberId, amount, status, createdAt, paidAt [nullable])`
Enum: `FineStatus { UNPAID, PAID, WAIVED }`

| Method | Path | Access | Request DTO | Response DTO | Status codes |
|---|---|---|---|---|---|
| POST | `/api/fines` | Staff | `FineRequest(loanId, memberId, daysOverdue)` | `FineResponse` | 201, 400, 409 |
| GET | `/api/fines?memberId=&status=&page=&size=` | Staff: all fines. Member: own fines only. | — | `PageResponse<FineResponse>` | 200, 403 |
| GET | `/api/fines/{id}` | Staff or owner | — | `FineResponse` | 200, 403, 404 |
| GET | `/api/fines/members/{memberId}/unpaid-total` | Staff or owner | — | `UnpaidTotalResponse(memberId, unpaidTotal)` | 200, 403 |
| POST | `/api/fines/{id}/pay` | Staff | — | `FineResponse` | 200, 404, 409 |
| POST | `/api/fines/{id}/waive` | Admin | — | `FineResponse` | 200, 404, 409 |

`FineResponse(id, loanId, memberId, amount, status, createdAt, paidAt)`

Notes:

- Fines-Service owns the rate. It calculates `amount = daysOverdue × 0.50`. Use `BigDecimal`.
- `POST /api/fines` returns 409 if a fine for the same `loanId` exists. This makes the call safe to repeat.
- `pay` and `waive` return 409 if the fine is not `UNPAID`.

---

## 2. Infrastructure services

### 2.1 Eureka Server (`discovery-server`, port 8761)

- One class with `@EnableEurekaServer`.
- Set `eureka.client.register-with-eureka: false` and `eureka.client.fetch-registry: false`.
- Each other module is a Eureka client. Each module sets `spring.application.name` to its service name.
- Each client reads the server address from the environment variable `EUREKA_URL`. The default is `http://localhost:8761/eureka`.

### 2.2 API Gateway (`api-gateway`, port 8080)

The gateway is the single entry point. It has three functions:

1. It routes each request to a service through `lb://<service-name>`.
2. It rejects a request that has no valid JWT (see section 4).
3. It shows one Swagger UI for all services (see section 8).

| Route ID | Path predicates | URI |
|---|---|---|
| members | `/api/auth/**`, `/api/members/**`, `/api-docs/members` | `lb://members-service` |
| books | `/api/books/**`, `/api-docs/books` | `lb://books-service` |
| loans | `/api/loans/**`, `/api-docs/loans` | `lb://loans-service` |
| fines | `/api/fines/**`, `/api-docs/fines` | `lb://fines-service` |

Skeleton (verify the property prefix against the Spring Cloud Gateway reference for the 2025.1 train):

```yaml
spring:
  cloud:
    gateway:
      server:
        webmvc:
          routes:
            - id: books
              uri: lb://books-service
              predicates:
                - Path=/api/books/**,/api-docs/books
```

### 2.3 Docker Compose

Containers: `mongo`, `discovery-server`, `api-gateway`, and the four services.

- Publish only ports 8080 (gateway) and 8761 (Eureka dashboard). The four services have no published port. Thus a client cannot go around the gateway.
- Each runnable module has a dedicated Dockerfile. The root `Dockerfile` remains as a parameterized build option that uses `MODULE`.
- MongoDB creates each database on the first write.
- A `.env` file holds the secrets. Commit `.env.example`. Do not commit `.env`.

```yaml
services:
  mongo:
    image: mongo:8
    environment:
      MONGO_INITDB_ROOT_USERNAME: library
      MONGO_INITDB_ROOT_PASSWORD: ${DB_PASSWORD}
    volumes:
      - mongodata:/data/db
    healthcheck:
      test: ["CMD", "mongosh", "--quiet", "--eval", "db.adminCommand('ping')"]

  discovery-server:
    build: { context: ., dockerfile: discovery-server/Dockerfile }
    ports: ["8761:8761"]

  books-service:
    build: { context: ., dockerfile: books-service/Dockerfile }
    environment:
      EUREKA_URL: http://discovery-server:8761/eureka
      DB_URL: mongodb://library:${DB_PASSWORD}@mongo:27017/books_db?authSource=admin
      JWT_SECRET: ${JWT_SECRET}
    depends_on:
      mongo: { condition: service_healthy }
      discovery-server: { condition: service_started }

  api-gateway:
    build: { context: ., dockerfile: api-gateway/Dockerfile }
    ports: ["8080:8080"]
    environment:
      EUREKA_URL: http://discovery-server:8761/eureka
      JWT_SECRET: ${JWT_SECRET}

volumes:
  mongodata:
```

Notes:

- Set `eureka.instance.prefer-ip-address: true` in each client. Containers then find each other by IP address.
- After startup, wait approximately 30 seconds. The gateway needs this time to get the registry from Eureka.
- `JWT_SECRET` must have a minimum of 32 characters. HS256 needs a 256-bit key.

---

## 3. Inter-service communication

Loans-Service uses OpenFeign. Each Feign client uses the Eureka service name. No client contains a host or a port.

| Caller | Target | Call | Why |
|---|---|---|---|
| Loans-Service | `members-service` | `GET /api/members/{id}` | The member must exist and must be `ACTIVE`. Members-Service owns this data. |
| Loans-Service | `fines-service` | `GET /api/fines/members/{id}/unpaid-total` | A member with an unpaid fine cannot borrow. |
| Loans-Service | `books-service` | `POST /api/books/{id}/checkout` | The book must have a free copy. Books-Service owns the copy count. |
| Loans-Service | `books-service` | `POST /api/books/{id}/return` | The copy becomes available again. |
| Loans-Service | `fines-service` | `POST /api/fines` | A late return makes a fine. Fines-Service owns the rate. |

How:

1. Add `@EnableFeignClients` to `LoansApplication`.
2. Write one interface for each target, for example `@FeignClient(name = "books-service")`.
3. A method that needs the response body returns `ApiResponse<T>`; the others return `void`. `T` is a small record that Loans-Service declares (for example `MemberSummary`). Do not share DTO classes between services.
4. Write one Feign `RequestInterceptor`. It copies the `Authorization` header of the incoming request to the outgoing request. The called service then does its usual JWT and role checks. No service account is necessary.
5. Write one `@RestControllerAdvice` in Loans-Service for `FeignException`: 404 → 404, 409 → 409, all other results → 503.

Borrow flow (`POST /api/loans`):

1. Get the member. If the member is not `ACTIVE`, stop with 409.
2. Count the active loans of the member in the local database. If the count is 5, stop with 409.
3. If the member has an overdue loan, stop with 409.
4. Get the unpaid total. If it is more than 0, stop with 409.
5. Call `checkout` on the book.
6. Save the loan. If the save fails, call `return` on the book, then send the error.

Return flow (`POST /api/loans/{id}/return`):

1. If the loan is not `ACTIVE`, stop with 409.
2. If today is after `dueDate`, call `POST /api/fines`. Accept 409 as success, because the fine exists.
3. Call `return` on the book.
4. Set `returnDate` and `status = RETURNED`. Save the loan.

Known limit: there is no distributed transaction. The order of the steps and the compensation in step 6 keep the data correct for usual failures. Write this limit in the report.

---

## 4. Security

### 4.1 Password hashing

- Members-Service declares one `BCryptPasswordEncoder` bean.
- `register` stores `passwordEncoder.encode(password)`. The plain password is never stored and never logged.
- `login` uses `passwordEncoder.matches(...)`. A wrong email and a wrong password give the same 401 message.

### 4.2 JWT flow

1. The client sends `POST /api/auth/login` with email and password.
2. Members-Service checks the password and the member status.
3. Members-Service signs a JWT with HS256 and `JWT_SECRET`.
4. The client sends `Authorization: Bearer <token>` with each subsequent request.
5. The gateway checks the signature and the expiry. It then routes the request.
6. The service checks the signature and the expiry again. It then checks the role and the ownership.

| Claim | Content |
|---|---|
| `sub` | Member ID |
| `email` | Member email |
| `roles` | List with one role, for example `["ROLE_MEMBER"]` |
| `exp` | Issue time + 60 minutes |

There is no refresh token. The client logs in again after 60 minutes. A role change or a suspension has an effect at the subsequent login.

### 4.3 Where the checks are

| Check | Gateway | Service |
|---|---|---|
| Token is present, signature is valid, token is not expired | Yes | Yes |
| Public paths: `/api/auth/**`, `/api-docs/**`, `/swagger-ui/**`, `/v3/api-docs/**` | Yes | Yes |
| Role (`@PreAuthorize`) | No | Yes |
| Ownership (a member sees only own data) | No | Yes |
| Input validation (`@Valid`) | No | Yes |

Reasons:

- The gateway stops anonymous traffic early.
- The service is the trust boundary for its data. It must not trust the caller, because Feign calls do not go through the gateway.
- The role rules are next to the endpoint that they protect. The gateway route table stays small.

### 4.4 Implementation

- One class `SecurityConfig` in `shared`. The gateway and the four services use it.
- It declares a `JwtDecoder` (`NimbusJwtDecoder.withSecretKey`), a stateless `SecurityFilterChain`, and `@EnableMethodSecurity`.
- It maps the `roles` claim to authorities with no prefix change.
- It writes 401 and 403 responses in the wrapper format.
- Disable CSRF. The API is stateless and uses no cookies.
- Only Members-Service declares a `JwtEncoder`. Only Members-Service can issue a token.
- Role check: `@PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN')")`.
- Ownership check on a path ID: `@PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN') or #id.toString() == authentication.name")`.
- Ownership check on a loaded record (loan, fine): compare `memberId` with `authentication.name` in the service method. Throw `AccessDeniedException` if they are different.

### 4.5 Role matrix

| Action | ADMIN | LIBRARIAN | MEMBER |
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

---

## 5. Cross-cutting concerns

All classes in this section are in the `shared` module. Each service starts with `@SpringBootApplication(scanBasePackages = "com.library")`, thus Spring finds them.

### 5.1 Request/response logging and AOP

`RequestLoggingFilter` (a `OncePerRequestFilter` in `shared`) writes exactly two lines for each HTTP request. `logback-spring.xml` sends the `HTTP_TRAFFIC` logger straight to the console with a `%msg%n` pattern. `TimingAspect` writes service timings to `logs/timing.log`; it warns when a call exceeds 500 ms. `AuditAspect` writes successful non-read controller calls to `logs/audit.log`. Neither aspect logs arguments or response bodies, and their loggers do not add lines to the HTTP console.

Request line (arrow in green):

```
2026-12-03 12:39:08.608 → GET /api/loans/2
```

Response line (arrow in red, with the duration and the status):

```
2026-12-03 12:39:08.840 ← GET /api/loans/2 230ms (403)
```

The filter never writes headers, arguments, or query secrets. It logs the URL, the method, the duration, and the status code only.

### 5.2 Standard response wrapper

`ApiResponse<T>(int statusCode, String message, T data, Object error)` — one record in `shared` with factory methods `ok(statusCode, data)`, `ok(statusCode, message)`, `ok(statusCode, message, data)`, `fail(statusCode, message)`, and `fail(statusCode, message, error)`. The JSON shape is always the same, success or failure:

| Field | Success | Failure |
|---|---|---|
| `statusCode` | The HTTP code, for example 201 | The HTTP code, for example 409 |
| `message` | `"OK"`, `"Created"`, or a short confirmation | A short message such as `"Not found"` |
| `data` | The response DTO, or `{}` when there is none | `{}` |
| `error` | `{}` | `{}`, or a map of field errors for a validation failure |

```json
{ "statusCode": 404, "message": "Not found", "data": {}, "error": {} }
```

Rules:

- Each controller method returns `ResponseEntity<ApiResponse<T>>`. The wrapping is explicit. Do not use a `ResponseBodyAdvice`.
- `GlobalExceptionHandler`, `GlobalErrorController`, `SecurityConfig`, and `FeignExceptionHandler` all build the same record, so every error path has this shape too.
- `PageResponse<T>(content, page, size, totalElements)` is the `data` for list endpoints.
- `DELETE /api/books/{id}` returns 200 with `{ "statusCode": 200, "message": "Book deleted", "data": {}, "error": {} }`.

### 5.3 Global exception handler

One class `GlobalExceptionHandler` with `@RestControllerAdvice`.

| Exception | HTTP code | `message` | `error` |
|---|---|---|---|
| `MethodArgumentNotValidException` (from `@Valid`) | 400 | `"Validation failed"` | field → message |
| `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException`, `MissingServletRequestParameterException` | 400 | `"Malformed request"` | `{}` |
| `NotFoundException` (own class) | 404 | The exception message | `{}` |
| `NoResourceFoundException`, `NoHandlerFoundException` | 404 | `"Not found"` | `{}` |
| `HttpRequestMethodNotSupportedException` | 405 | `"Method not allowed"` | `{}` |
| `BusinessRuleException` (own class) | 409 | The exception message | `{}` |
| `AuthenticationException` | 401 | The exception message | `{}` |
| `AccessDeniedException` | 403 | `"Access denied"` | `{}` |
| `Exception` (all others) | 500 | `"Internal error"`. Do not send the stack trace to the client. | `{}` |

Only two own exception classes are necessary: `NotFoundException` and `BusinessRuleException`.

### 5.4 Validation

Put Bean Validation annotations on the request records. Put `@Valid` on each `@RequestBody` parameter.

| DTO | Constraints |
|---|---|
| `RegisterRequest` | `fullName` `@NotBlank`; `email` `@NotBlank @Email`; `password` `@Size(min = 8, max = 72)`; `phone` `@Pattern` |
| `LoginRequest` | `email` `@NotBlank`; `password` `@NotBlank` |
| `BookRequest` | `isbn` `@NotBlank @Pattern`; `title`, `author` `@NotBlank`; `publishedYear` `@Min(1400)`; `totalCopies` `@Min(1)` |
| `LoanRequest` | `memberId`, `bookId` `@NotBlank` |
| `FineRequest` | `loanId`, `memberId` `@NotBlank`; `daysOverdue` `@Min(1)` |
| `UpdateStatusRequest`, `UpdateRoleRequest` | `@NotNull` enum |

BCrypt uses only the first 72 bytes of a password. This is the reason for `max = 72`.

---

## 6. Layered architecture rule

`Controller → Service → Repository`. A layer calls only the layer directly below it.

| Layer | Does | Does not |
|---|---|---|
| Controller | Reads the HTTP request. Validates the DTO. Calls one service method. Wraps the result. | Contain business rules. Touch a repository or an entity. |
| Service | Holds the business rules. Each write is a single-document atomic operation. Maps entity ↔ DTO. Calls Feign clients. | Know about HTTP classes. |
| Repository | Extends `MongoRepository<X, String>`. Holds derived queries and `@Query`/`@Update` methods. | Contain rules. |

Rules:

1. A controller method receives a request record and returns a response record. An entity never leaves the service layer.
2. Each response record has a static method `from(entity)`. This is the only mapping code.
3. The service class is a concrete class. Do not write a service interface with one implementation.
4. A service refers to data of a different service only by ID (`memberId`, `bookId`, `loanId`). There is no reference between documents of different services.

To verify rule 1, search each `controller` package for an import of `.entity.`. There must be none, except enums.

---

## 7. OCL constraints

The constraints use the conceptual model, where `Member`, `Book`, `Loan`, and `Fine` have associations (`member.loans`, `loan.book`, `loan.fine`). In the code, the services hold only IDs.
A date is a day number, thus `date + 14` is valid.

### 7.1 Invariants

```ocl
-- C1: Each email is unique.
context Member inv UniqueEmail:
  Member.allInstances()->isUnique(email)

-- C2: A member cannot have more than 5 active loans.
context Member inv MaxActiveLoans:
  self.loans->select(l | l.status = LoanStatus::ACTIVE)->size() <= 5

-- C3: The number of available copies is in the range 0 to totalCopies.
context Book inv CopyRange:
  self.totalCopies >= 1 and
  self.availableCopies >= 0 and self.availableCopies <= self.totalCopies

-- C4: The due date is after the loan date.
context Loan inv DueAfterLoan:
  self.dueDate > self.loanDate

-- C5: A loan has a return date if and only if it is returned.
context Loan inv ReturnConsistency:
  (self.status = LoanStatus::RETURNED) = (not self.returnDate.oclIsUndefined())

-- C6: A fine amount is not negative.
context Fine inv NonNegativeAmount:
  self.amount >= 0

-- C7: A loan has a maximum of one fine.
context Loan inv OneFine:
  self.fine->size() <= 1
```

### 7.2 Preconditions and postconditions

```ocl
-- C8: Borrow
context LoanService::borrow(m : Member, b : Book) : Loan
  pre  MemberActive:  m.status = MemberStatus::ACTIVE
  pre  BelowLimit:    m.loans->select(l | l.status = LoanStatus::ACTIVE)->size() < 5
  pre  NoOverdue:     m.loans->forAll(l | l.status = LoanStatus::ACTIVE implies l.dueDate >= today)
  pre  NoUnpaidFine:  m.fines->select(f | f.status = FineStatus::UNPAID)->isEmpty()
  pre  CopyAvailable: b.availableCopies > 0
  post CopyTaken:     b.availableCopies = b.availableCopies@pre - 1
  post LoanMade:      result.oclIsNew() and result.status = LoanStatus::ACTIVE and
                      result.dueDate = result.loanDate + 14 and result.renewalCount = 0

-- C9: Return
context LoanService::returnLoan(l : Loan) : Loan
  pre  IsActive:      l.status = LoanStatus::ACTIVE
  post IsReturned:    l.status = LoanStatus::RETURNED and l.returnDate = today
  post CopyBack:      l.book.availableCopies = l.book.availableCopies@pre + 1
  post FineIfLate:    l.returnDate > l.dueDate implies
                      l.fine.amount = (l.returnDate - l.dueDate) * 0.50

-- C10: Renew
context LoanService::renew(l : Loan) : Loan
  pre  IsActive:      l.status = LoanStatus::ACTIVE
  pre  BelowRenewals: l.renewalCount < 2
  pre  NotOverdue:    l.dueDate >= today
  post Extended:      l.dueDate = l.dueDate@pre + 14 and
                      l.renewalCount = l.renewalCount@pre + 1

-- C11: Pay a fine
context FineService::pay(f : Fine) : Fine
  pre  IsUnpaid:      f.status = FineStatus::UNPAID
  post IsPaid:        f.status = FineStatus::PAID and not f.paidAt.oclIsUndefined()
```

### 7.3 Traceability

Each constraint has one place in the code and a minimum of one test.

| ID | Enforced in | Test |
|---|---|---|
| C1 | `MemberService.register` + unique index on `email` | Register the same email two times → 409 |
| C2, C8 | `LoanService.borrow` | Sixth loan → 409; each precondition has one test |
| C3 | Atomic update in `BookRepository` + `@Min` on the DTO | Checkout with 0 copies → 409 |
| C4 | `LoanService.borrow` sets `dueDate = loanDate + 14` | Assert on the saved loan |
| C5, C9 | `LoanService.returnLoan` | Return two times → 409; late return makes a fine |
| C6 | `FineService.create` + `@Min(1)` on `daysOverdue` | `daysOverdue = 0` → 400 |
| C7 | Unique index on `loanId` in `Fine` | Second fine for one loan → 409 |
| C10 | `LoanService.renew` | Third renewal → 409; overdue renewal → 409 |
| C11 | `FineService.pay` | Pay two times → 409 |

---

## 8. Documentation

### 8.1 Swagger UI

- Each service uses `springdoc-openapi-starter-webmvc-api`. Each service sets `springdoc.api-docs.path` to `/api-docs/<name>`, for example `/api-docs/books`.
- The gateway uses `springdoc-openapi-starter-webmvc-ui`. It lists the four documents in `springdoc.swagger-ui.urls`.
- Result: one page, `http://localhost:8080/swagger-ui.html`, with a drop-down list of the four services.
- One class `OpenApiConfig` in `shared` declares the bearer JWT scheme and the server URL `/`. The relative URL makes "Try it out" send each request through the gateway.
- The aggregated UI and four API-doc routes are configured.
- Per-endpoint descriptions, request examples, response examples, and status-code annotations are currently absent. The detailed Swagger annotation task was rolled back on request. Add these annotations only if that requirement is reinstated.

### 8.2 Postman collection

File: `docs/postman/library.postman_collection.json` (Collection v2.1 export).

| Folder | Requests |
|---|---|
| Auth | Register, log in as admin, log in as member |
| Members | List, get, update, change status, change role |
| Books | Create, search, get, update, delete |
| Loans | Borrow, renew, return, list |
| Fines | List, unpaid total, pay, waive |
| Negative cases | No token → 401; member makes a book → 403; invalid body → 400; sixth loan → 409 |

- One collection variable `baseUrl = http://localhost:8080`.
- The login request has a test script that saves `data.accessToken` in the variable `token`.
- The collection uses bearer authentication with `{{token}}`.
- Each request has one test that checks the status code. You can then run the collection with Newman as a smoke test.

---

## 9. Project file structure

Base package: `com.library`.

```text
library-management-system/
├── pom.xml                         # parent POM: versions, module list
├── Dockerfile                      # parameterized multi-stage build
├── docker-compose.yml
├── .env.example
├── .gitignore
├── README.md                       # how to build, run, and test
├── PLAN.md

├── docs/
│   ├── DIAGRAMS_AND_SRS_BRIEF.md   # input for the diagram and SRS agent
│   ├── diagrams/                   # output of that agent
│   ├── srs/                        # output of that agent
│   └── postman/library.postman_collection.json
│
├── shared/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/library/shared/  # response, error, security, logging, OpenAPI
│       ├── main/java/com/library/shared/aspect/  # TimingAspect, AuditAspect
│       ├── main/resources/logback-spring.xml
│       └── test/java/com/library/shared/  # SharedComponentsTest, AspectTest
│
├── discovery-server/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/library/discovery/DiscoveryServerApplication.java
│       └── resources/application.yml
│
├── api-gateway/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/library/gateway/ApiGatewayApplication.java
│       └── resources/application.yml         # routes + swagger-ui urls
│
├── members-service/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/library/members/
│       │   ├── MembersApplication.java
│       │   ├── AdminSeeder.java
│       │   ├── controller/  AuthController.java, MemberController.java
│       │   ├── service/     AuthService.java, MemberService.java
│       │   ├── repository/  MemberRepository.java
│       │   ├── entity/      Member.java, Role.java, MemberStatus.java
│       │   └── dto/         RegisterRequest, LoginRequest, TokenResponse,
│       │                    UpdateMemberRequest, UpdateStatusRequest,
│       │                    UpdateRoleRequest, MemberResponse
│       ├── main/resources/application.yml
│       └── test/java/com/library/members/    AuthServiceTest, MemberControllerTest
│
├── books-service/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/library/books/
│       │   ├── BooksApplication.java
│       │   ├── controller/  BookController.java
│       │   ├── service/     BookService.java
│       │   ├── repository/  BookRepository.java
│       │   ├── entity/      Book.java
│       │   └── dto/         BookRequest, BookResponse
│       ├── main/resources/application.yml
│       └── test/java/com/library/books/      BookServiceTest, BookControllerTest
│
├── loans-service/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/library/loans/
│       │   ├── LoansApplication.java         # @EnableFeignClients
│       │   ├── controller/  LoanController.java
│       │   ├── service/     LoanService.java
│       │   ├── repository/  LoanRepository.java
│       │   ├── entity/      Loan.java, LoanStatus.java
│       │   ├── dto/         LoanRequest, LoanResponse
│       │   └── client/      MembersClient, BooksClient, FinesClient,
│       │                    MemberSummary, UnpaidTotal, FineCommand,
│       │                    FeignExceptionHandler
│       ├── main/resources/application.yml
│       └── test/java/com/library/loans/      LoanServiceTest, LoanControllerTest
│
└── fines-service/
    ├── Dockerfile
    ├── pom.xml
    └── src/
        ├── main/java/com/library/fines/
        │   ├── FinesApplication.java
        │   ├── controller/  FineController.java
        │   ├── service/     FineService.java
        │   ├── repository/  FineRepository.java
        │   ├── entity/      Fine.java, FineStatus.java
        │   └── dto/         FineRequest, FineResponse, UnpaidTotalResponse
        ├── main/resources/application.yml
        └── test/java/com/library/fines/      FineServiceTest, FineControllerTest
```

Module dependencies:

| Module | Depends on `shared` | Main starters |
|---|---|---|
| `shared` | — | Web MVC, validation, AspectJ, OAuth2 resource server, springdoc API |
| `discovery-server` | No | Eureka server |
| `api-gateway` | Yes | Gateway server WebMVC, Eureka client, springdoc UI |
| `members-service`, `books-service`, `fines-service` | Yes | Data MongoDB, Eureka client |
| `loans-service` | Yes | Data MongoDB, Eureka client, OpenFeign |

---

## 10. Implementation roadmap and status

The original estimate was approximately 70 hours for one student. The project is now implemented. Checkboxes show current completion; runtime checks remain open when they were not run.

### Phase 0 — Setup (4 h)

- [ ] Install JDK 21, Maven, Docker Desktop, and Postman.
- [x] Initialize the Git repository and add the `.gitignore`.
- [x] Make the parent `pom.xml` with Spring Boot 4.1.3 and the Spring Cloud 2025.1.4 BOM.
- [x] Make the seven Maven modules.
- [x] Confirm that OpenFeign is in the Spring Cloud 2025.1.4 BOM.
- [x] Verify: `mvn clean verify` passes across all eight reactor projects.

### Phase 1 — Infrastructure (5 h)

- [x] Write `discovery-server`.
- [x] Write `api-gateway` with the four routes and JWT checks.
- [x] Configure MongoDB in Docker Compose.
- [ ] Verify at runtime: the Eureka dashboard opens at `http://localhost:8761`.
- [ ] Verify at runtime: the `mongo` container is healthy.

### Phase 2 — `shared` module, first part (4 h)

- [x] Write `ApiResponse` and `PageResponse`.
- [x] Write the exception classes and `GlobalExceptionHandler`.
- [ ] Add focused tests for every exception-handler method. Existing shared tests cover the response shape and unmapped-route case.

### Phase 3 — Business services, CRUD only (18 h)

Build the services in this order: Books, Members, Fines, Loans. Books has no dependencies, thus it is the simplest start.

For each service:

- [x] Write entities and repositories for all four services.
- [x] Write request and response records with validation.
- [x] Write service classes with local business rules.
- [x] Write controllers.
- [x] Configure each service to register with Eureka.
- [ ] Verify: each endpoint operates through the gateway.
- [x] Verify: controllers do not return entity objects directly.

Loans-Service has only local rules in this phase. Do not make remote calls at this time.

### Phase 4 — Security (10 h)

- [x] Add BCrypt to `register`.
- [x] Write `login` and JWT issuance in Members-Service.
- [x] Write `SecurityConfig` in `shared`.
- [x] Add `@PreAuthorize` rules and ownership checks.
- [x] Write `AdminSeeder`.
- [ ] Verify: no token → 401 at the gateway.
- [ ] Verify: a member token on `POST /api/books` → 403.
- [ ] Verify: member A cannot read the loans of member B.
- [ ] Verify: the database holds a BCrypt hash, not the password.

### Phase 5 — Inter-service calls (8 h)

- [x] Write the three Feign clients and their summary records.
- [x] Write the auth-forwarding `RequestInterceptor` bean and `FeignExceptionHandler`.
- [x] Complete the borrow and return flows from section 3.
- [x] Test that a loan decreases `availableCopies`.
- [x] Test that a late return creates a fine.
- [x] Test that an unpaid fine blocks borrowing.
- [ ] Verify: with Books-Service stopped, `POST /api/loans` gives 503 and saves no loan.

### Phase 6 — Logging and validation (5 h)

- [x] Write `RequestLoggingFilter` and the `HTTP_TRAFFIC` console appender.
- [x] Add `TimingAspect` and `AuditAspect`; keep their logs in separate files.
- [x] Test that the aspects fire and omit sensitive arguments.
- [x] Verify: request tests capture one green request line and one red response line.
- [x] Verify: logs omit passwords, headers, and request bodies.
- [x] Verify: invalid request bodies return 400.

### Phase 7 — Documentation (4 h)

- [x] Add springdoc to the services and gateway.
- [x] Write `OpenApiConfig` and configure the aggregated Swagger UI.
- [ ] Verify at runtime: Swagger UI lists all four services and accepts a token.
- [x] Build the Postman collection and export it to `docs/postman/`.
- [x] Write `README.md` with the service port table.
- [ ] Add endpoint examples and status-code annotations. These were rolled back on request.

### Phase 8 — Docker (4 h)

- [x] Write the root parameterized `Dockerfile` and dedicated Dockerfiles for each runnable module.
- [x] Complete `docker-compose.yml` and `.env.example`.
- [ ] Verify: `docker compose up --build` starts all containers on a clean machine.
- [ ] Verify: only ports 8080 and 8761 are open.

### Phase 9 — Testing (8 h)

- [x] Add service unit tests with Mockito.
- [x] Add controller tests with `@WebMvcTest` for validation, response wrappers, 401, and 403.
- [ ] Run the Postman collection with Newman against Docker Compose.
- [x] Verify: `mvn clean verify` passes across all modules.
- [ ] Verify: Newman reports no failures against Docker Compose.

### Phase 10 — Diagrams and SRS (parallel work)

- [x] Create `docs/DIAGRAMS_AND_SRS_BRIEF.md`, six diagrams, and the SRS.
- [x] Review the class diagram, ERD, and SRS against the current code.

### Backlog (do not build now)

These items are not requirements. Add an item only when a requirement needs it.


- Refresh tokens and token revocation.
- Book reservations and a waiting list.
- Email notification for an overdue loan.
- Resilience4j circuit breaker on the Feign clients.
- Asymmetric JWT keys (RS256), thus only Members-Service holds the signing key.
- A CI pipeline (GitHub Actions) that runs `mvn verify`.

---

## 11. Documentation status

The documentation deliverables exist in the repository. `docs/DIAGRAMS_AND_SRS_BRIEF.md` is the source brief for the diagrams and SRS. It gives:

| Input | Used for |
|---|---|
| Actors and their goals | Use case diagram, SRS user classes |
| Use case list with actor mapping | Use case diagram, SRS functional requirements |
| Entities, attributes, keys, relations | ERD, class diagram |
| Classes for each layer and their operations | Class diagram |
| Step lists for login, borrow, and return | Sequence diagrams |
| Decision flow for borrow and return | Activity diagrams |
| Components, ports, and connections | Architecture diagram |
| Functional and non-functional requirements, constraints, OCL rules | IEEE 830 SRS |

Current deliverables:

- Six diagrams in `docs/diagrams/`: use case, ERD, class, sequence, activity, architecture.
- One SRS in `docs/srs/SRS.md` with the IEEE 830 structure.

If the API or an entity changes, update the brief, diagrams, SRS, Postman collection, and this plan.

## 12. Remaining requirement gaps

- Add a web or mobile frontend that calls the API through the gateway.
- Add structured use-case descriptions with actors, preconditions, main flows, and alternatives.
- Add the final report and cover sheet, including member contributions and AOP pointcut explanations and logs.
- Add individual member commits and a remote repository if the course requires them. The local repository has no commits or remote.
- Add the full OCL constraints to the class diagram. The brief contains the full rules and enforcement mapping; the diagram currently has summaries.
- Add endpoint request examples, response examples, and status codes to the OpenAPI documentation if the Swagger task is reinstated.
- Run Docker Compose and Newman end to end. These checks remain unverified.
- Confirm whether the course accepts Spring Data MongoDB where section 6 names Spring Data JPA.
