# Activity Diagrams

Two decision flows. A failed precondition raises `BusinessRuleException`, mapped to 409. The `error` field names the rule.

## 1. Borrow decision flow

```mermaid
flowchart TD
    A["POST /api/loans"] --> B{"Member ACTIVE?<br/>C8 MemberActive"}
    B -- No --> X["409 member not active"]
    B -- Yes --> C{"Active loan count below 5?<br/>C8 BelowLimit and C2"}
    C -- No --> Y["409 loan limit reached"]
    C -- Yes --> D{"Overdue active loan?<br/>C8 NoOverdue"}
    D -- Yes --> Z["409 overdue loan"]
    D -- No --> E{"Unpaid total = 0?<br/>C8 NoUnpaidFine"}
    E -- No --> W["409 unpaid fine"]
    E -- Yes --> F{"availableCopies above 0?<br/>C8 CopyAvailable and C3"}
    F -- No --> V["409 no copy available"]
    F -- Yes --> G["checkout: availableCopies minus 1"]
    G --> H{"Save loan succeeds?"}
    H -- No --> I["compensate: call book return"]
    I --> J["500 error"]
    H -- Yes --> K["New ACTIVE loan<br/>dueDate = loanDate + 14<br/>renewalCount = 0"]
    K --> L["201 LoanResponse"]
```

## 2. Return decision flow

```mermaid
flowchart TD
    A["POST /api/loans/{id}/return"] --> B{"Loan ACTIVE?<br/>C9 IsActive"}
    B -- No --> X["409 loan not active"]
    B -- Yes --> C{"today after dueDate?<br/>C9 FineIfLate"}
    C -- Yes --> D["POST /api/fines<br/>amount = daysOverdue times 0.50"]
    D --> E{"Fines-Service gives 409?"}
    E -- Yes --> F["Accept: fine already exists"]
    E -- No --> G["Fine created, C6 amount not negative"]
    C -- No --> H["Skip fine creation"]
    F --> I["book return: availableCopies plus 1"]
    G --> I
    H --> I
    I --> J["Set returnDate = today and status = RETURNED<br/>C5 and C9"]
    J --> K["200 LoanResponse"]
```
