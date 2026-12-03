# Class Diagram

One class per layer. A controller calls one service method. A service calls a repository and, for Loans-Service, Feign clients. An entity never leaves the service layer. The conceptual associations are listed at the bottom; the code stores IDs only.

```mermaid
classDiagram
    direction TB

    %% ---------- Entities and enums ----------
    class Member {
        +String id
        +String fullName
        +String email
        +String passwordHash
        +String phone
        +Role role
        +MemberStatus status
        +Instant createdAt
    }
    class Book {
        +String id
        +String isbn
        +String title
        +String author
        +String category
        +Integer publishedYear
        +int totalCopies
        +int availableCopies
    }
    class Loan {
        +String id
        +String memberId
        +String bookId
        +LocalDate loanDate
        +LocalDate dueDate
        +LocalDate returnDate
        +LoanStatus status
        +int renewalCount
    }
    class Fine {
        +String id
        +String loanId
        +String memberId
        +BigDecimal amount
        +FineStatus status
        +Instant createdAt
        +Instant paidAt
    }
    class Role {
        <<enumeration>>
        ROLE_ADMIN
        ROLE_LIBRARIAN
        ROLE_MEMBER
    }
    class MemberStatus {
        <<enumeration>>
        ACTIVE
        SUSPENDED
    }
    class LoanStatus {
        <<enumeration>>
        ACTIVE
        RETURNED
    }
    class FineStatus {
        <<enumeration>>
        UNPAID
        PAID
        WAIVED
    }

    %% ---------- Shared module ----------
    class ApiResponse~T~ {
        +int statusCode
        +String message
        +T data
        +Object error
        +ok(int, T) ApiResponse
        +ok(int, String) ApiResponse
        +ok(int, String, T) ApiResponse
        +fail(int, String) ApiResponse
        +fail(int, String, Object) ApiResponse
        +defaultMessage(int) String
    }
    class PageResponse~T~ {
        +List~T~ content
        +int page
        +int size
        +long totalElements
    }
    class NotFoundException
    class BusinessRuleException
    class GlobalExceptionHandler {
        +handleValidation(MethodArgumentNotValidException) ResponseEntity
        +handleMalformed(Exception) ResponseEntity
        +handleNotFound(NotFoundException) ResponseEntity
        +handleNoRoute(Exception) ResponseEntity
        +handleMethodNotAllowed(HttpRequestMethodNotSupportedException) ResponseEntity
        +handleBusiness(BusinessRuleException) ResponseEntity
        +handleAuthentication(AuthenticationException) ResponseEntity
        +handleAccessDenied(AccessDeniedException) ResponseEntity
        +handleGeneric(Exception) ResponseEntity
    }
    class SecurityConfig {
        +jwtSecretKey() SecretKey
        +jwtDecoder() JwtDecoder
        +securityFilterChain() SecurityFilterChain
    }
    class RequestLoggingFilter {
        +doFilterInternal() void
    }
    class GlobalErrorController {
        +handleError() ResponseEntity
    }
    class OpenApiConfig {
        +openAPI() OpenAPI
    }

    %% ---------- Members-Service ----------
    class AuthController {
        +register(RegisterRequest) MemberResponse
        +login(LoginRequest) TokenResponse
    }
    class MemberController {
        +list(int, int) PageResponse
        +get(String) MemberResponse
        +update(String, UpdateMemberRequest) MemberResponse
        +changeStatus(String, UpdateStatusRequest) MemberResponse
        +changeRole(String, UpdateRoleRequest) MemberResponse
    }
    class AuthService {
        +register(RegisterRequest) MemberResponse
        +login(LoginRequest) TokenResponse
    }
    class MemberService {
        +list(int, int) PageResponse
        +get(String) MemberResponse
        +update(String, UpdateMemberRequest) MemberResponse
        +changeStatus(String, UpdateStatusRequest) MemberResponse
        +changeRole(String, UpdateRoleRequest) MemberResponse
    }
    class MemberRepository {
        <<interface>>
        +findByEmail(String) Member
        +existsByEmail(String) boolean
    }
    class AdminSeeder {
        +run(ApplicationArguments) void
    }

    %% ---------- Books-Service ----------
    class BookController {
        +search(String, String, String, Pageable) PageResponse
        +get(String) BookResponse
        +create(BookRequest) BookResponse
        +update(String, BookRequest) BookResponse
        +delete(String) void
        +checkout(String) BookResponse
        +returnCopy(String) BookResponse
    }
    class BookService {
        +search(String, String, String, Pageable) PageResponse
        +getById(String) BookResponse
        +create(BookRequest) BookResponse
        +update(String, BookRequest) BookResponse
        +delete(String) void
        +checkout(String) BookResponse
        +returnCopy(String) BookResponse
    }
    class BookRepository {
        <<interface>>
        +existsByIsbn(String) boolean
        +checkout(String) long
        +returnCopy(String) long
    }

    %% ---------- Loans-Service ----------
    class LoanController {
        +borrow(LoanRequest) LoanResponse
        +returnLoan(String) LoanResponse
        +renew(String) LoanResponse
        +get(String) LoanResponse
        +list(String, LoanStatus, Boolean, int, int) PageResponse
    }
    class LoanService {
        +borrow(String, String) LoanResponse
        +returnLoan(String) LoanResponse
        +renew(String) LoanResponse
        +get(String) LoanResponse
        +list(String, LoanStatus, Boolean, int, int) PageResponse
    }
    class LoanRepository {
        <<interface>>
        +countByMemberIdAndStatus(String, LoanStatus) long
        +existsByMemberIdAndStatusAndDueDateBefore(String, LoanStatus, LocalDate) boolean
        +search(String, LoanStatus, Boolean, LocalDate, Pageable) Page
    }
    class MembersClient {
        <<interface>>
        +getMember(String) MemberSummary
    }
    class BooksClient {
        <<interface>>
        +checkout(String) void
        +returnBook(String) void
    }
    class FinesClient {
        <<interface>>
        +getUnpaidTotal(String) UnpaidTotal
        +createFine(FineCommand) void
    }

    class FeignExceptionHandler {
        +handle(FeignException) ResponseEntity
    }

    %% ---------- Fines-Service ----------
    class FineController {
        +create(FineRequest) FineResponse
        +list(String, FineStatus, int, int, Authentication) PageResponse
        +get(String, Authentication) FineResponse
        +unpaidTotal(String, Authentication) UnpaidTotalResponse
        +pay(String) FineResponse
        +waive(String) FineResponse
    }
    class FineService {
        +create(FineRequest) FineResponse
        +list(String, FineStatus, int, int, Authentication) PageResponse
        +get(String, Authentication) FineResponse
        +unpaidTotal(String, Authentication) UnpaidTotalResponse
        +pay(String) FineResponse
        +waive(String) FineResponse
    }
    class FineRepository {
        <<interface>>
        +findByLoanId(String) Fine
        +findByMemberIdAndStatus(String, FineStatus) List~Fine~
    }

    %% ---------- Layering ----------
    AuthController --> AuthService
    MemberController --> MemberService
    AuthService --> MemberRepository
    MemberService --> MemberRepository
    AdminSeeder --> MemberRepository

    BookController --> BookService
    BookService --> BookRepository

    LoanController --> LoanService
    LoanService --> LoanRepository
    LoanService --> MembersClient
    LoanService --> BooksClient
    LoanService --> FinesClient

    FineController --> FineService
    FineService --> FineRepository

    MemberRepository --> Member
    BookRepository --> Book
    LoanRepository --> Loan
    FineRepository --> Fine

    GlobalExceptionHandler ..> NotFoundException
    GlobalExceptionHandler ..> BusinessRuleException

    %% ---------- Conceptual associations ----------
    Member "1" --> "0..*" Loan : member.loans
    Book "1" --> "0..*" Loan : loan.book
    Loan "1" --> "0..1" Fine : loan.fine
    Member "1" --> "0..*" Fine : fine.member

    note for Loan "Code stores memberId and bookId only. No reference between documents of different services."
```

Controller base paths: `/api/auth` (AuthController), `/api/members` (MemberController), `/api/books` (BookController), `/api/loans` (LoanController), `/api/fines` (FineController).

## OCL constraints (C1–C11)

Full OCL text, business limits, and enforcement/test points are in [docs/DIAGRAMS_AND_SRS_BRIEF.md](../DIAGRAMS_AND_SRS_BRIEF.md), section 10. This table is a one-line index only.

| ID | One-line summary |
|---|---|
| C1 | Each member email is unique. |
| C2 | A member has at most 5 active loans. |
| C3 | Available copies stay between 0 and totalCopies. |
| C4 | A loan due date is after its loan date. |
| C5 | returnDate exists if and only if the loan status is RETURNED. |
| C6 | A fine amount is not negative. |
| C7 | A loan has at most one fine. |
| C8 | Borrow preconditions: active member, below the loan limit, no overdue loan, no unpaid fine, copy available; postconditions: copy taken and new ACTIVE loan due in 14 days. |
| C9 | Return: loan becomes RETURNED with returnDate, copy is returned, and a late return creates a fine. |
| C10 | Renew: active and not overdue, fewer than 2 renewals; due date extends by 14 days. |
| C11 | Pay: fine must be UNPAID; it becomes PAID with a paidAt timestamp. |
