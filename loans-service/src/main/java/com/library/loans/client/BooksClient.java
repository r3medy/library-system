package com.library.loans.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

@FeignClient(name = "books-service")
public interface BooksClient {

    @PostMapping("/api/books/{id}/checkout")
    void checkout(@PathVariable("id") String id);

    @PostMapping("/api/books/{id}/return")
    void returnBook(@PathVariable("id") String id);
}
