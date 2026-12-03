# Entity Relationship Diagram

The diagram shows the conceptual model. In the code, each service keeps IDs only. There is no reference between documents of different services. All IDs are MongoDB ObjectIds stored as `String`. `Fine.loanId` is unique (C7). `Loan.returnDate` and `Fine.paidAt` are nullable.

```mermaid
erDiagram
    MEMBER {
        String id PK
        String fullName
        String email UK
        String passwordHash
        String phone
        Role role
        MemberStatus status
        LocalDateTime createdAt
    }

    BOOK {
        String id PK
        String isbn UK
        String title
        String author
        String category
        Integer publishedYear
        Integer totalCopies
        Integer availableCopies
    }

    LOAN {
        String id PK
        String memberId FK
        String bookId FK
        LocalDate loanDate
        LocalDate dueDate
        LocalDate returnDate
        LoanStatus status
        Integer renewalCount
    }

    FINE {
        String id PK
        String loanId FK, UK
        String memberId FK
        BigDecimal amount
        FineStatus status
        LocalDateTime createdAt
        LocalDateTime paidAt
    }

    MEMBER ||--o{ LOAN : "member.loans"
    BOOK   ||--o{ LOAN : "loan.book"
    LOAN   ||--o| FINE : "loan.fine"
    MEMBER ||--o{ FINE : "fine.member"
```

> **Foreign keys.** The `FK` markers are logical keys across separate MongoDB databases. No physical cross-service FK constraint exists. `LoanService` checks `LOAN.memberId` through `MembersClient`. `BookService.checkout` checks `LOAN.bookId` when `LoanService` calls it. `FineService` checks `FINE.loanId` and `FINE.memberId`. A unique index on `Fine.loanId` enforces C7: one fine per loan.
