# Sequence Diagrams

Three flows: login, borrow, and return. Responses travel back through the gateway. Feign calls do not travel through the gateway; the interceptor copies the `Authorization` header.

## 1. Login and JWT flow

```mermaid
sequenceDiagram
    actor Client
    participant GW as API Gateway
    participant MS as Members-Service
    participant DB as members_db

    Client->>GW: POST /api/auth/login (email, password)
    GW->>MS: forward on public path
    MS->>DB: findByEmail(email)
    DB-->>MS: Member with passwordHash and status
    MS->>MS: passwordEncoder.matches(password, hash)
    alt wrong email or wrong password
        MS-->>GW: 401 (same message for both)
        GW-->>Client: 401
    else member is SUSPENDED
        MS-->>GW: 401
        GW-->>Client: 401
    else credentials valid and ACTIVE
        MS->>MS: sign JWT with HS256 and JWT_SECRET
        MS-->>GW: 200 TokenResponse
        GW-->>Client: 200 TokenResponse
    end

    Client->>GW: later request + Authorization Bearer token
    GW->>GW: check signature and expiry
    GW->>MS: route request
    MS->>MS: check signature and expiry again
    MS->>MS: check role and ownership
    MS-->>GW: response in ApiResponse wrapper
    GW-->>Client: response
```

The JWT claims are `sub` = member ID, `email`, `roles` with one role, and `exp` = issue + 60 minutes.

## 2. Borrow flow

```mermaid
sequenceDiagram
    actor Staff
    participant GW as API Gateway
    participant LS as Loans-Service
    participant LDB as loans_db
    participant MS as Members-Service
    participant FS as Fines-Service
    participant BS as Books-Service

    Staff->>GW: POST /api/loans (memberId, bookId) + JWT
    GW->>LS: route after JWT check
    LS->>MS: GET /api/members/{id} through Feign
    MS-->>LS: MemberSummary with status
    alt member is not ACTIVE
        LS-->>GW: 409 member not active
        GW-->>Staff: 409
    else member is ACTIVE
        LS->>LDB: count ACTIVE loans of member
        LDB-->>LS: count
        alt count = 5
            LS-->>GW: 409 loan limit reached
            GW-->>Staff: 409
        else count below 5
            LS->>LDB: find overdue ACTIVE loan
            LDB-->>LS: overdue result
            alt loan is overdue
                LS-->>GW: 409 overdue loan
                GW-->>Staff: 409
            else no overdue loan
                LS->>FS: GET /api/fines/members/{id}/unpaid-total
                FS-->>LS: amount
                alt amount > 0
                    LS-->>GW: 409 unpaid fine
                    GW-->>Staff: 409
                else amount = 0
                    LS->>BS: POST /api/books/{id}/checkout
                    BS-->>LS: 200 BookResponse or 409
                    alt checkout gives 409
                        LS-->>GW: 409 no copy available
                        GW-->>Staff: 409
                    else checkout gives 200
                        LS->>LDB: save ACTIVE loan, dueDate = loanDate + 14, renewalCount = 0
                        alt save fails
                            LS->>BS: POST /api/books/{id}/return (compensation)
                            BS-->>LS: 200
                            LS-->>GW: 500
                            GW-->>Staff: 500
                        else save succeeds
                            LS-->>GW: 201 LoanResponse
                            GW-->>Staff: 201 LoanResponse
                        end
                    end
                end
            end
        end
    end
```

## 3. Return flow

```mermaid
sequenceDiagram
    actor Staff
    participant GW as API Gateway
    participant LS as Loans-Service
    participant LDB as loans_db
    participant FS as Fines-Service
    participant BS as Books-Service

    Staff->>GW: POST /api/loans/{id}/return + JWT
    GW->>LS: route after JWT check
    LS->>LDB: find Loan by id
    LDB-->>LS: Loan with status and dueDate
    alt loan is not ACTIVE
        LS-->>GW: 409 loan not active
        GW-->>Staff: 409
    else loan is ACTIVE
        alt today > dueDate
            LS->>FS: POST /api/fines (loanId, memberId, daysOverdue)
            FS-->>LS: 201 FineResponse or 409
            Note over LS: A 409 means the fine exists. Accept it as success.
        else return is on time
            LS->>LS: skip fine creation
        end
        LS->>BS: POST /api/books/{bookId}/return
        BS-->>LS: 200 BookResponse
        LS->>LDB: save loan with returnDate = today and status = RETURNED
        LDB-->>LS: saved loan
        LS-->>GW: 200 LoanResponse
        GW-->>Staff: 200 LoanResponse
    end
```
