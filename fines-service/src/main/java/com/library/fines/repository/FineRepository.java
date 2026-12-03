package com.library.fines.repository;

import com.library.fines.entity.Fine;
import com.library.fines.entity.FineStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface FineRepository extends MongoRepository<Fine, String> {

    Optional<Fine> findByLoanId(String loanId);

    List<Fine> findByMemberIdAndStatus(String memberId, FineStatus status);
}
