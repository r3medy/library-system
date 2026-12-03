# Use Case Diagram

Staff means Admin or Librarian. Staff performs every Member use case. Admin performs every Librarian use case. The diagram shows only the use cases that are unique to each actor. The dashed lines show that Loans-Service invokes three endpoints through Feign. The Feign request carries the caller's JWT.

```mermaid
flowchart LR
    guest((Guest))
    member((Member))
    librarian((Librarian))
    admin((Admin))
    loans((Loans-Service<br/>internal actor))

    subgraph MEMBERS[Members-Service]
        UC01(Register)
        UC02(Log in and issue JWT)
        UC03(List members)
        UC04(Read member by id)
        UC05(Update member)
        UC06(Change member status)
        UC07(Change member role)
    end

    subgraph BOOKS[Books-Service]
        UC08(Search books)
        UC09(Read book by id)
        UC10(Create book)
        UC11(Change book)
        UC12(Delete book)
        UC13(Check out a copy)
        UC14(Return a copy)
    end

    subgraph LOANS[Loans-Service]
        UC15(Borrow a book)
        UC16(Return a loan)
        UC17(Renew a loan)
        UC18(Read loan by id)
        UC19(List loans)
    end

    subgraph FINES[Fines-Service]
        UC20(Create a fine)
        UC21(List fines)
        UC22(Read fine by id)
        UC23(Read unpaid total)
        UC24(Pay a fine)
        UC25(Waive a fine)
    end

    guest --- UC01
    guest --- UC02

    member --- UC02
    member --- UC04
    member --- UC05
    member --- UC08
    member --- UC09
    member --- UC17
    member --- UC18
    member --- UC19
    member --- UC21
    member --- UC22
    member --- UC23

    librarian --- UC03
    librarian --- UC04
    librarian --- UC06
    librarian --- UC10
    librarian --- UC11
    librarian --- UC13
    librarian --- UC14
    librarian --- UC15
    librarian --- UC16
    librarian --- UC20
    librarian --- UC24

    admin --- UC05
    admin --- UC07
    admin --- UC12
    admin --- UC25

    loans -.-> UC13
    loans -.-> UC14
    loans -.-> UC20
```
