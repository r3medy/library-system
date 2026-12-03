package com.library.books;

import com.library.books.controller.BookController;
import com.library.books.dto.BookResponse;
import com.library.books.service.BookService;
import com.library.shared.NotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = BookController.class)
@Import(BookControllerTest.TestSecurityConfig.class)
@AutoConfigureMockMvc(addFilters = false)
class BookControllerTest {

    // ponytail: no filter chain in a web slice; method security needs only this.
    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookService bookService;

    private static void login(String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("u", "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void get_returnsWrappedResponse() throws Exception {
        login("LIBRARIAN");
        when(bookService.getById("1")).thenReturn(
                new BookResponse("1", "9780134687304", "Clean Code", "Robert Martin",
                        "IT", 2008, 5, 4));

        mockMvc.perform(get("/api/books/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.id").value("1"))
                .andExpect(jsonPath("$.data.availableCopies").value(4))
                .andExpect(jsonPath("$.error").isMap())
                .andExpect(jsonPath("$.error").isEmpty());
    }

    @Test
    void get_missingBook_returns404UnifiedSchema() throws Exception {
        login("LIBRARIAN");
        when(bookService.getById("99")).thenThrow(new NotFoundException("Not found"));

        mockMvc.perform(get("/api/books/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.statusCode").value(404))
                .andExpect(jsonPath("$.message").value("Not found"))
                .andExpect(jsonPath("$.data").isMap())
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.error").isMap())
                .andExpect(jsonPath("$.error").isEmpty());
    }

    @Test
    void create_invalidBody_returns400() throws Exception {
        login("LIBRARIAN");
        String body = """
                {"isbn":"", "title":"", "author":"", "publishedYear":1000, "totalCopies":0}
                """;

        mockMvc.perform(post("/api/books")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.statusCode").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.data").isMap())
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.error.title").exists());
    }

    @Test
    void delete_admin_returnsUnifiedSchema() throws Exception {
        login("ADMIN");

        mockMvc.perform(delete("/api/books/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("Book deleted"))
                .andExpect(jsonPath("$.data").isMap())
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.error").isMap())
                .andExpect(jsonPath("$.error").isEmpty());

        verify(bookService).delete("1");
    }

    @Test
    void create_member_forbidden() throws Exception {
        login("MEMBER");
        String body = """
                {"isbn":"9780134687304", "title":"Clean Code", "author":"Robert Martin",
                 "category":"IT", "publishedYear":2008, "totalCopies":5}
                """;

        mockMvc.perform(post("/api/books")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isForbidden());
    }
}
