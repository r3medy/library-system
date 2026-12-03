package com.library.fines.entity;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;

@Document("fines")
@Getter
@Setter
public class Fine {

    @Id
    private String id;

    @Indexed(unique = true)
    private String loanId;

    private String memberId;

    private BigDecimal amount;

    private FineStatus status;

    private Instant createdAt;

    private Instant paidAt;
}
