# Diagrams and SRS — Input Brief

This file is the single input for the diagram and SRS work.
It is self-contained. It comes only from the Development Plan.
A separate agent can regenerate all six diagrams and the SRS from this file.
If the API or an entity changes, update this file first.

Language rule: ASD-STE100. Short sentences. Active voice. One name for one thing.

---

## 1. Actors and goals

"Staff" means `ROLE_ADMIN` or `ROLE_LIBRARIAN`.
"Owner" means the member that the record belongs to.

| Actor | Goal |
|---|---|
| Guest | Register an account. Log in. |
| Member (`ROLE_MEMBER`) | Log in. Search books. Read own profile. Update own profile. Read own loans. Read own fines. Read own unpaid total. Renew own loan. |
| Librarian (`ROLE_LIBRARIAN`) | All Member goals. Read all members. Change member status. Create and change books. Check out a copy. Return a copy. Make a loan. Return a loan. Renew a loan. Read all loans and fines. Record a fine payment. Create a fine. |
| Admin (`ROLE_ADMIN`) | All Librarian goals. Delete a book. Change a member role. Waive a fine. Seed the admin account at startup. |
| Loans-Service (internal actor) | Call Members-Service, Books-Service, and Fines-Service through Feign. It carries the caller's JWT. It does not go through the gateway. |

The service checks role and ownership. The gateway checks the token only.

---

## 2. Use case list with actor mapping

| ID | Use case | Actor | Access rule | Source |
|---|---|---|---|---|
| UC-01 | Register | Guest | Public | Members |
| UC-02 | Log in and issue JWT | Guest | Public | Members |
| UC-03 | List members | Librarian, Admin | Staff | Members |
| UC-04 | Read member by id | Staff, Owner | Staff or owner | Members |
| UC-05 | Update member | Admin, Owner | Admin or owner | Members |
| UC-06 | Change member status | Librarian, Admin | Staff | Members |
| UC-07 | Change member role | Admin | Admin | Members |
| UC-08 | Search books | Member, Librarian, Admin | Authenticated | Books |
| UC-09 | Read book by id | Member, Librarian, Admin | Authenticated | Books |
| UC-10 | Create book | Librarian, Admin | Staff | Books |
| UC-11 | Change book | Librarian, Admin | Staff | Books |
| UC-12 | Delete book | Admin | Admin | Books |
| UC-13 | Check out a copy | Librarian, Admin, Loans-Service | Staff | Books |
| UC-14 | Return a copy | Librarian, Admin, Loans-Service | Staff | Books |
| UC-15 | Borrow a book | Librarian, Admin | Staff | Loans |
| UC-16 | Return a loan | Librarian, Admin | Staff | Loans |
| UC-17 | Renew a loan | Member, Librarian, Admin | Staff or owner | Loans |
| UC-18 | Read loan by id | Member, Librarian, Admin | Staff or owner | Loans |
| UC-19 | List loans | Member, Librarian, Admin | Staff sees all; member sees own | Loans |
| UC-20 | Create a fine | Librarian, Admin, Loans-Service | Staff | Fines |
| UC-21 | List fines | Member, Librarian, Admin | Staff sees all; member sees own | Fines |
| UC-22 | Read fine by id | Member, Librarian, Admin | Staff or owner | Fines |
| UC-23 | Read unpaid total | Member, Librarian, Admin | Staff or owner | Fines |
| UC-24 | Pay a fine | Librarian, Admin | Staff | Fines |
| UC-25 | Waive a fine | Admin | Admin | Fines |

UC-13, UC-14, and UC-20 are invoked by Loans-Service through Feign. The Feign interceptor copies the `Authorization` header. The called service runs its usual JWT and role checks.

---

## 3. Entities: attributes, keys, relations

### 3.1 Conceptual entities

| Entity | Attributes | Key | Note |
|---|---|---|---|
| Member | id, fullName, email, passwordHash, phone, role, status, createdAt | PK id; UK email | `passwordHash` never leaves Member-Service. |
| Book | id, isbn, title, author, category, publishedYear, totalCopies, availableCopies | PK id; UK isbn | Copies follow C3. |
| Loan | id, memberId, bookId, loanDate, dueDate, returnDate, status, renewalCount | PK id | `returnDate` is nullable. |
| Fine | id, loanId, memberId, amount, status, createdAt, paidAt | PK id; UK loanId | `paidAt` is nullable. C7: one fine per loan. |

Enums:

- `Role { ROLE_ADMIN, ROLE_LIBRARIAN, ROLE_MEMBER }`
- `MemberStatus { ACTIVE, SUSPENDED }`
- `LoanStatus { ACTIVE, RETURNED }`
- `FineStatus { UNPAID, PAID, WAIVED }`

"Overdue" is a calculated value. `status = ACTIVE and dueDate < today`. There is no scheduler and no extra status.

### 3.2 Relations (conceptual model)

| Relation | Cardinality | Meaning |
|---|---|---|
| Member — Loan | 1 : 0..* | `member.loans` |
| Book — Loan | 1 : 0..* | `loan.book` |
| Loan — Fine | 1 : 0..1 | `loan.fine`. C7 limits a loan to one fine. |
| Member — Fine | 1 : 0..* | `fine.memberId` |

### 3.3 Implementation rule

Services hold IDs only. There is no reference between documents of different services. `memberId`, `bookId`, and `loanId` are plain fields.
An entity never leaves the service layer. Each response record has one static method `from(entity)`.

---

## 4. Classes per layer and their operations

### 4.1 `shared` module (library, no port)

| Class | Kind | Main operations / members |
|---|---|---|
| `ApiResponse<T>` | record | `ok(statusCode, data)`, `ok(statusCode, message)`, `fail(statusCode, message)`, `fail(statusCode, message, error)`; fields `statusCode`, `message`, `data`, `error` |
| `PageResponse<T>` | record | fields `content`, `page`, `size`, `totalElements` |
| `NotFoundException` | class | message; maps to 404 |
| `BusinessRuleException` | class | message; maps to 409 |
| `GlobalExceptionHandler` | `@RestControllerAdvice` | `handleValidation` → 400, `handleMalformed` → 400, `handleNotFound` → 404, `handleNoRoute` → 404, `handleMethodNotAllowed` → 405, `handleBusiness` → 409, `handleAuthentication` → 401, `handleAccessDenied` → 403, `handleGeneric` → 500 |
| `SecurityConfig` | config | `jwtDecoder()`, `securityFilterChain()`, `@EnableMethodSecurity` |
| `RequestLoggingFilter` | filter | one green `→` request line and one red `←` response line per HTTP request |
| `GlobalErrorController` | `@RestController` | servlet error fallback with the same `ApiResponse` shape |
| `OpenApiConfig` | config | bearer JWT scheme; server URL `/` |

### 4.2 Members-Service (port 8081, database `members_db`)

| Layer | Class | Main operations |
|---|---|---|
| Controller | `AuthController` | `register(RegisterRequest)`, `login(LoginRequest)` |
| Controller | `MemberController` | `list(page, size)`, `get(id)`, `update(id, UpdateMemberRequest)`, `changeStatus(id, UpdateStatusRequest)`, `changeRole(id, UpdateRoleRequest)` |
| Service | `AuthService` | `register`, `login`; use `BCryptPasswordEncoder` |
| Service | `MemberService` | `list`, `get`, `update`, `changeStatus`, `changeRole` |
| Repository | `MemberRepository` | `findByEmail`, `existsByEmail`; extends `MongoRepository<Member, String>` |
| Entity | `Member`, `Role`, `MemberStatus` | attributes in section 3 |
| DTO | `RegisterRequest`, `LoginRequest`, `TokenResponse`, `UpdateMemberRequest`, `UpdateStatusRequest`, `UpdateRoleRequest`, `MemberResponse` | records; `MemberResponse.from(entity)` |
| Boot | `AdminSeeder` | create one admin at startup if none exists |

Notes: registration sets `ROLE_MEMBER` and `ACTIVE`. A suspended member cannot log in. A wrong email and a wrong password give the same 401 message. `MemberResponse` never holds the password hash.

### 4.3 Books-Service (port 8082, database `books_db`)

| Layer | Class | Main operations |
|---|---|---|
| Controller | `BookController` | `search(title, author, category, pageable)`, `get(id)`, `create(BookRequest)`, `update(id, BookRequest)`, `delete(id)`, `checkout(id)`, `returnCopy(id)` |
| Service | `BookService` | `search`, `getById`, `create`, `update`, `delete`, `checkout` (atomic decrement), `returnCopy` (increment) |
| Repository | `BookRepository` | `existsByIsbn`, atomic `checkout` and `returnCopy` updates; extends `MongoRepository<Book, String>` |
| Entity | `Book` | attributes in section 3 |
| DTO | `BookRequest`, `BookResponse` | records; `BookResponse.from(entity)` |

Notes: `checkout` runs one MongoDB update with the filter `{ _id: id, availableCopies: { $gt: 0 } }` and `{ $inc: { availableCopies: -1 } }`. Zero changed documents gives 409. `returnCopy` uses the filter `availableCopies < totalCopies` and `$inc` +1. Search uses query-by-example (case-insensitive "contains" on title, author, category). `PUT` gives 409 when the new `totalCopies` is below copies on loan. `DELETE` gives 409 when a copy is on loan.

### 4.4 Loans-Service (port 8083, database `loans_db`)

| Layer | Class | Main operations |
|---|---|---|
| Controller | `LoanController` | `borrow(LoanRequest)`, `returnLoan(id)`, `renew(id)`, `get(id)`, `list(filters, page, size)` |
| Service | `LoanService` | `borrow(memberId, bookId)`, `returnLoan(id)`, `renew(id)`, `get`, `list` |
| Repository | `LoanRepository` | `countByMemberIdAndStatus`, `existsByMemberIdAndStatusAndDueDateBefore`, `search(memberId, status, overdue, today, pageable)`; extends `MongoRepository<Loan, String>` |
| Entity | `Loan`, `LoanStatus` | attributes in section 3 |
| DTO | `LoanRequest`, `LoanResponse` | records; `LoanResponse.from(entity)`; `overdue` is calculated |
| Client | `MembersClient` | `getMember(id)` → `MemberSummary` |
| Client | `BooksClient` | `checkout(id)`, `returnCopy(id)` |
| Client | `FinesClient` | `getUnpaidTotal(memberId)`, `createFine(FineCommand)` |
| Client support | `RequestInterceptor` bean, `FeignExceptionHandler` | copy `Authorization`; 404 → 404, 409 → 409, other → 503 |
| Boot | `LoansApplication` | `@EnableFeignClients` |

Notes: Loans-Service is the orchestrator. 404 means the member or the book does not exist. 409 means a business rule failed. 503 means a called service is not available. There is no distributed transaction; step order and compensation keep data correct for usual failures.

### 4.5 Fines-Service (port 8084, database `fines_db`)

| Layer | Class | Main operations |
|---|---|---|
| Controller | `FineController` | `create(FineRequest)`, `list(filters, page, size)`, `get(id)`, `unpaidTotal(memberId)`, `pay(id)`, `waive(id)` |
| Service | `FineService` | `create`, `list`, `get`, `unpaidTotal`, `pay`, `waive`; `amount = daysOverdue * 0.50` with `BigDecimal` |
| Repository | `FineRepository` | `findByLoanId`, `findByMemberIdAndStatus`; extends `MongoRepository<Fine, String>` |
| Entity | `Fine`, `FineStatus` | attributes in section 3 |
| DTO | `FineRequest`, `FineResponse`, `UnpaidTotalResponse` | records; `FineResponse.from(entity)` |

Notes: `FineService` computes the unpaid total as the sum of the member's `UNPAID` fine amounts. Amounts are stored as Decimal128. The list uses query-by-example on `memberId` and `status`. `POST /api/fines` gives 409 when a fine for the same `loanId` exists. `pay` and `waive` give 409 when the fine is not `UNPAID`.

### 4.6 Infrastructure

| Module | Class | Operation |
|---|---|---|
| discovery-server | `DiscoveryServerApplication` | `@EnableEurekaServer` |
| api-gateway | `ApiGatewayApplication` | four `lb://` routes; reject invalid JWT; one Swagger UI |

---

## 5. Step lists for the three flows

### 5.1 Login (JWT flow, plan section 4.2)

1. The client sends `POST /api/auth/login` with email and password.
2. Members-Service checks the password with `passwordEncoder.matches`.
3. Members-Service checks that the member is `ACTIVE`.
4. Members-Service signs a JWT with HS256 and `JWT_SECRET`.
5. The client sends `Authorization: Bearer <token>` with each later request.
6. The gateway checks the signature and the expiry. It then routes the request.
7. The service checks the signature and the expiry again. It then checks the role and the ownership.

JWT claims: `sub` = member ID; `email` = member email; `roles` = one role; `exp` = issue time + 60 minutes. There is no refresh token. A role change or a suspension takes effect at the next login.

### 5.2 Borrow (plan section 3)

Caller: `POST /api/loans`.

1. Get the member. If the member is not `ACTIVE`, stop with 409.
2. Count the active loans of the member in the local database. If the count is 5, stop with 409.
3. If the member has an overdue loan, stop with 409.
4. Get the unpaid total. If it is more than 0, stop with 409.
5. Call `checkout` on the book.
6. Save the loan. If the save fails, call `return` on the book, then send the error.

### 5.3 Return (plan section 3)

Caller: `POST /api/loans/{id}/return`.

1. If the loan is not `ACTIVE`, stop with 409.
2. If today is after `dueDate`, call `POST /api/fines`. Accept 409 as success, because the fine exists.
3. Call `return` on the book.
4. Set `returnDate` and `status = RETURNED`. Save the loan.

---

## 6. Decision flow for borrow and return

### 6.1 Borrow decision (from OCL C8 and C3)

Evaluated in order. A failed precondition gives 409 with the rule in the `error` field.

1. `MemberActive`: member status is `ACTIVE` (C8).
2. `BelowLimit`: active loan count < 5 (C8, C2).
3. `NoOverdue`: the member has no active loan with `dueDate < today` (C8).
4. `NoUnpaidFine`: the member has no `UNPAID` fine (C8).
5. `CopyAvailable`: `availableCopies > 0` (C8, C3).

Then: checkout decrements `availableCopies` by 1. Save a new `ACTIVE` loan. Postconditions: `dueDate = loanDate + 14`; `renewalCount = 0` (C8, C4). If the save fails, compensate with a book return.

### 6.2 Return decision (from OCL C9 and C5)

1. `IsActive`: loan status is `ACTIVE` (C9). Otherwise 409.
2. If `today > dueDate`, create a fine. `amount = (returnDate - dueDate) * 0.50` (C9, C6). A 409 from Fines-Service means the fine exists; accept it.
3. Return the copy: `availableCopies = availableCopies + 1` (C9).
4. Set `returnDate = today` and `status = RETURNED` (C9, C5). Save the loan.

---

## 7. Components, ports, and connections

Seven Maven modules. Six of them run. `shared` is a library with no port.

| Module | Runs | Port | Database | Role |
|---|---|---|---|---|
| `shared` | No | — | — | Wrapper, exceptions, security, AOP, OpenAPI |
| `discovery-server` | Yes | 8761 | — | Eureka registry and dashboard |
| `api-gateway` | Yes | 8080 | — | Single entry point, routes, JWT check, Swagger UI |
| `members-service` | Yes | 8081 | `members_db` | Accounts, login, JWT issue, profiles |
| `books-service` | Yes | 8082 | `books_db` | Catalog, search, copy count |
| `loans-service` | Yes | 8083 | `loans_db` | Borrow, return, renew, orchestration |
| `fines-service` | Yes | 8084 | `fines_db` | Fine amounts, payment, waiver |

MongoDB runs in one container on internal port 27017. It holds four databases. Only ports 8080 and 8761 are published to the host. A client cannot go around the gateway.

Connections:

- Client → gateway: HTTP on port 8080.
- Gateway → each service: `lb://<service-name>` through Eureka.
- Each service → Eureka: register with `spring.application.name`; read `EUREKA_URL`.
- Gateway → Eureka: fetch the registry. Wait about 30 seconds after startup.
- Loans-Service → Members-Service: Feign `GET /api/members/{id}`.
- Loans-Service → Fines-Service: Feign `GET /api/fines/members/{id}/unpaid-total` and `POST /api/fines`.
- Loans-Service → Books-Service: Feign `POST /api/books/{id}/checkout` and `POST /api/books/{id}/return`.
- Each service → MongoDB: MongoDB driver to its own database.

---

## 8. Functional requirements

These IDs are used in the SRS.

| ID | Requirement | Actor |
|---|---|---|
| FR-MEM-01 | The system shall register a member with `ROLE_MEMBER` and `ACTIVE`. | Guest |
| FR-MEM-02 | The system shall check the password and issue a JWT on login. | Guest |
| FR-MEM-03 | The system shall list members with pagination. | Staff |
| FR-MEM-04 | The system shall return a member by id to staff or the owner. | Staff, Owner |
| FR-MEM-05 | The system shall update the full name and phone of a member. | Admin, Owner |
| FR-MEM-06 | The system shall change the status of a member. | Staff |
| FR-MEM-07 | The system shall change the role of a member. | Admin |
| FR-MEM-08 | The system shall create one admin account at startup when no admin exists. | System |
| FR-BOK-01 | The system shall search books by title, author, and category. | Authenticated |
| FR-BOK-02 | The system shall return a book by id. | Authenticated |
| FR-BOK-03 | The system shall create a book. | Staff |
| FR-BOK-04 | The system shall change a book. | Staff |
| FR-BOK-05 | The system shall delete a book when no copy is on loan. | Admin |
| FR-BOK-06 | The system shall decrement `availableCopies` in one atomic update. | Staff, Loans-Service |
| FR-BOK-07 | The system shall increment `availableCopies` on a copy return. | Staff, Loans-Service |
| FR-LOA-01 | The system shall create a loan after all borrow preconditions pass. | Staff |
| FR-LOA-02 | The system shall return a loan and create a fine when the return is late. | Staff |
| FR-LOA-03 | The system shall renew an active loan up to two times. | Staff, Owner |
| FR-LOA-04 | The system shall return a loan by id to staff or the owner. | Staff, Owner |
| FR-LOA-05 | The system shall list loans; a member sees own loans only. | Staff, Member |
| FR-FIN-01 | The system shall create a fine of `daysOverdue * 0.50` for a late loan. | Staff, Loans-Service |
| FR-FIN-02 | The system shall list fines; a member sees own fines only. | Staff, Member |
| FR-FIN-03 | The system shall return a fine by id to staff or the owner. | Staff, Owner |
| FR-FIN-04 | The system shall return the unpaid total for a member. | Staff, Owner |
| FR-FIN-05 | The system shall pay an unpaid fine. | Staff |
| FR-FIN-06 | The system shall waive an unpaid fine. | Admin |
| FR-SEC-01 | The gateway shall reject a request with no valid JWT. | System |
| FR-SEC-02 | Each service shall check the signature and the expiry again. | System |
| FR-SEC-03 | Each service shall check the role with `@PreAuthorize`. | System |
| FR-SEC-04 | Each service shall check ownership on a path id or a loaded record. | System |
| FR-SEC-05 | Members-Service shall hash passwords with BCrypt. | System |
| FR-SEC-06 | The gateway and the services shall keep the listed paths public. | System |
| FR-SEC-07 | Each service shall validate request records with `@Valid`. | System |

---

## 9. Non-functional requirements

| ID | Requirement |
|---|---|
| NFR-PERF-01 | The timing advice shall log a WARN line when a service method runs longer than 500 ms. |
| NFR-PERF-02 | The checkout update shall be one atomic MongoDB update. Two concurrent requests shall not make `availableCopies` negative. |
| NFR-PERF-03 | One MongoDB container shall hold four databases to limit memory use on a laptop. |
| NFR-PERF-04 | The gateway shall fetch the Eureka registry at startup. Allow about 30 seconds before use. |
| NFR-SEC-01 | JWT shall use HS256 with one shared secret of at least 32 characters. |
| NFR-SEC-02 | A JWT shall expire 60 minutes after issue. No refresh token exists. |
| NFR-SEC-03 | The plain password shall never be stored or logged. |
| NFR-SEC-04 | Only ports 8080 and 8761 shall be published. |
| NFR-QUAL-01 | Every response shall use `ApiResponse<T>` with the fields `statusCode`, `message`, `data`, and `error`. |
| NFR-QUAL-02 | The system shall not send a stack trace to the client. |
| NFR-QUAL-03 | The system shall follow `Controller → Service → Repository`. A layer calls only the layer below. |
| NFR-QUAL-04 | Request/response logging shall be the only application logging. |
| NFR-QUAL-05 | The system shall not use a distributed transaction. Step order and compensation keep data correct for usual failures. |
| NFR-QUAL-06 | Each module shall register with Eureka. Feign clients shall use service names, never host or port. |

---

## 10. Constraints and OCL rules C1–C11

The conceptual model has associations. In code, services hold IDs only. A date is a day number, so `date + 14` is valid.

### 10.1 Invariants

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

### 10.2 Preconditions and postconditions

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

### 10.3 Business limits

| Rule | Value |
|---|---|
| Maximum active loans for each member | 5 |
| Loan period | 14 days |
| Maximum renewals for each loan | 2 |
| Fine rate | 0.50 for each overdue day |
| Borrow block | An unpaid fine or an overdue loan blocks borrowing. |

### 10.4 Enforcement and test points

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

## 11. Deliverable map

| Deliverable | Brief section used |
|---|---|
| `docs/diagrams/use-case.md` | 1, 2 |
| `docs/diagrams/erd.md` | 3 |
| `docs/diagrams/class.md` | 3, 4 |
| `docs/diagrams/sequence.md` | 5 |
| `docs/diagrams/activity.md` | 6 |
| `docs/diagrams/architecture.md` | 7 |
| `docs/srs/SRS.md` | 8, 9, 10 |
