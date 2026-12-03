package com.library.books;

import com.library.books.dto.BookRequest;
import com.library.books.dto.BookResponse;
import com.library.books.entity.Book;
import com.library.books.repository.BookRepository;
import com.library.books.service.BookService;
import com.library.shared.BusinessRuleException;
import com.library.shared.NotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private BookService bookService;

    private static BookRequest request(int totalCopies) {
        return new BookRequest("9780134687304", "Clean Code", "Robert Martin", "IT", 2008, totalCopies);
    }

    private static Book book(int totalCopies, int availableCopies) {
        Book book = new Book("9780134687304", "Clean Code", "Robert Martin", "IT", 2008,
                totalCopies, availableCopies);
        book.setId("1");
        return book;
    }

    @Test
    void create_duplicateIsbn_rejects() {
        when(bookRepository.existsByIsbn("9780134687304")).thenReturn(true);

        assertThrows(BusinessRuleException.class, () -> bookService.create(request(3)));
        verify(bookRepository, never()).save(any());
    }

    @Test
    void update_belowCopiesOnLoan_rejects() {
        when(bookRepository.findById("1")).thenReturn(Optional.of(book(5, 2)));

        assertThrows(BusinessRuleException.class, () -> bookService.update("1", request(2)));
        verify(bookRepository, never()).save(any());
    }

    @Test
    void update_keepsCopiesOnLoan_updatesRange() {
        when(bookRepository.findById("1")).thenReturn(Optional.of(book(5, 2)));
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        BookResponse response = bookService.update("1", request(4));

        assertEquals(4, response.totalCopies());
        assertEquals(1, response.availableCopies());
    }

    @Test
    void delete_withCopyOnLoan_rejects() {
        when(bookRepository.findById("1")).thenReturn(Optional.of(book(5, 4)));

        assertThrows(BusinessRuleException.class, () -> bookService.delete("1"));
        verify(bookRepository, never()).delete(any(Book.class));
    }

    @Test
    void checkout_missingBook_notFound() {
        when(bookRepository.existsById("1")).thenReturn(false);

        assertThrows(NotFoundException.class, () -> bookService.checkout("1"));
        verify(bookRepository, never()).checkout(any());
    }

    @Test
    void checkout_noFreeCopy_conflict() {
        when(bookRepository.existsById("1")).thenReturn(true);
        when(bookRepository.checkout("1")).thenReturn(0L);

        assertThrows(BusinessRuleException.class, () -> bookService.checkout("1"));
    }

    @Test
    void checkout_usesAtomicUpdate_andReturnsFreshCount() {
        when(bookRepository.existsById("1")).thenReturn(true);
        when(bookRepository.checkout("1")).thenReturn(1L);
        when(bookRepository.findById("1")).thenReturn(Optional.of(book(5, 3)));

        BookResponse response = bookService.checkout("1");

        verify(bookRepository).checkout("1");
        assertEquals(3, response.availableCopies());
    }

    @Test
    void returnCopy_usesAtomicUpdate() {
        when(bookRepository.existsById("1")).thenReturn(true);
        when(bookRepository.returnCopy("1")).thenReturn(1L);
        when(bookRepository.findById("1")).thenReturn(Optional.of(book(5, 4)));

        BookResponse response = bookService.returnCopy("1");

        verify(bookRepository).returnCopy("1");
        assertEquals(4, response.availableCopies());
    }
}
