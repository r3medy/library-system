package com.library.books.repository;

import com.library.books.entity.Book;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;

public interface BookRepository extends MongoRepository<Book, String> {

    boolean existsByIsbn(String isbn);

    @Query("{ '_id': ?0, 'availableCopies': { $gt: 0 } }")
    @Update("{ $inc: { 'availableCopies': -1 } }")
    long checkout(String id);

    @Query("{ '_id': ?0, $expr: { $lt: ['$availableCopies', '$totalCopies'] } }")
    @Update("{ $inc: { 'availableCopies': 1 } }")
    long returnCopy(String id);
}
