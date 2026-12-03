package com.library.loans.repository;

import com.library.loans.entity.Loan;
import com.library.loans.entity.LoanStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.LocalDate;

public interface LoanRepository extends MongoRepository<Loan, String> {

    long countByMemberIdAndStatus(String memberId, LoanStatus status);

    boolean existsByMemberIdAndStatusAndDueDateBefore(String memberId, LoanStatus status, LocalDate today);

    // A null filter matches every loan. "Overdue" means ACTIVE with a due date before today.
    @Query("""
            { $and: [
              { $or: [ { $expr: { $eq: [?0, null] } }, { 'memberId': ?0 } ] },
              { $or: [ { $expr: { $eq: [?1, null] } }, { 'status': ?1 } ] },
              { $or: [ { $expr: { $eq: [?2, null] } },
                       { $and: [ { $expr: { $eq: [?2, true] } }, { 'status': 'ACTIVE' }, { 'dueDate': { $lt: ?3 } } ] },
                       { $and: [ { $expr: { $eq: [?2, false] } },
                                 { $or: [ { 'status': { $ne: 'ACTIVE' } }, { 'dueDate': { $gte: ?3 } } ] } ] } ] }
            ] }
            """)
    Page<Loan> search(String memberId, LoanStatus status, Boolean overdue, LocalDate today, Pageable pageable);
}
