package com.library.books.service;

import com.library.books.dto.BookRequest;
import com.library.books.dto.BookResponse;
import com.library.books.entity.Book;
import com.library.books.repository.BookRepository;
import com.library.shared.PageResponse;
import com.library.shared.BusinessRuleException;
import com.library.shared.NotFoundException;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.ExampleMatcher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
public class BookService {

    private final BookRepository bookRepository;

    public BookService(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    public PageResponse<BookResponse> search(String title, String author, String category, Pageable pageable) {
        Book probe = new Book(null, blankToNull(title), blankToNull(author), blankToNull(category), null, 0, 0);
        ExampleMatcher matcher = ExampleMatcher.matching()
                .withIgnorePaths("totalCopies", "availableCopies")
                .withStringMatcher(ExampleMatcher.StringMatcher.CONTAINING)
                .withIgnoreCase();
        Page<BookResponse> page = bookRepository.findAll(Example.of(probe, matcher), pageable)
                .map(BookResponse::from);
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements());
    }

    public BookResponse getById(String id) {
        return BookResponse.from(findBook(id));
    }

    public BookResponse create(BookRequest request) {
        if (bookRepository.existsByIsbn(request.isbn())) {
            throw new BusinessRuleException("ISBN already exists: " + request.isbn());
        }
        Book book = new Book();
        apply(request, book);
        book.setAvailableCopies(request.totalCopies());
        return BookResponse.from(bookRepository.save(book));
    }

    public BookResponse update(String id, BookRequest request) {
        Book book = findBook(id);
        if (!book.getIsbn().equals(request.isbn()) && bookRepository.existsByIsbn(request.isbn())) {
            throw new BusinessRuleException("ISBN already exists: " + request.isbn());
        }
        int onLoan = book.getTotalCopies() - book.getAvailableCopies();
        if (request.totalCopies() < onLoan) {
            throw new BusinessRuleException("New totalCopies is below the number of copies on loan");
        }
        apply(request, book);
        book.setAvailableCopies(request.totalCopies() - onLoan);
        return BookResponse.from(bookRepository.save(book));
    }

    public void delete(String id) {
        Book book = findBook(id);
        if (book.getTotalCopies() - book.getAvailableCopies() > 0) {
            throw new BusinessRuleException("Cannot delete a book that has copies on loan");
        }
        bookRepository.delete(book);
    }

    public BookResponse checkout(String id) {
        if (!bookRepository.existsById(id)) {
            throw new NotFoundException("Book not found: " + id);
        }
        if (bookRepository.checkout(id) == 0) {
            throw new BusinessRuleException("No available copy for book: " + id);
        }
        return BookResponse.from(bookRepository.findById(id).orElseThrow());
    }

    public BookResponse returnCopy(String id) {
        if (!bookRepository.existsById(id)) {
            throw new NotFoundException("Book not found: " + id);
        }
        if (bookRepository.returnCopy(id) == 0) {
            throw new BusinessRuleException("No copy to return for book: " + id);
        }
        return BookResponse.from(bookRepository.findById(id).orElseThrow());
    }

    private Book findBook(String id) {
        return bookRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Book not found: " + id));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private void apply(BookRequest request, Book book) {
        book.setIsbn(request.isbn());
        book.setTitle(request.title());
        book.setAuthor(request.author());
        book.setCategory(request.category());
        book.setPublishedYear(request.publishedYear());
        book.setTotalCopies(request.totalCopies());
    }
}
