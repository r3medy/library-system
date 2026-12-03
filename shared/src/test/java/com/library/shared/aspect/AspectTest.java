package com.library.shared.aspect;

import java.util.List;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.library.shared.testsupport.controller.DummyController;
import com.library.shared.testsupport.service.DummyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AspectTest {

    private AnnotationConfigApplicationContext context;

    @AfterEach
    void cleanUp() {
        if (context != null) {
            context.close();
        }
        RequestContextHolder.resetRequestAttributes();
        SecurityContextHolder.clearContext();
    }

    @Test
    void timingAspect_logsSuccessfulServiceCallWithoutArguments() {
        ListAppender<ILoggingEvent> appender = attach("ASPECT_TIMING");
        try {
            DummyService service = context().getBean(DummyService.class);

            assertEquals("ok:hunter2", service.work("hunter2"));

            assertEquals(1, appender.list.size());
            String message = appender.list.get(0).getFormattedMessage();
            assertTrue(message.contains("DummyService#work"));
            assertTrue(message.contains("outcome=SUCCESS"));
            assertFalse(message.contains("hunter2"));
        } finally {
            detach("ASPECT_TIMING", appender);
        }
    }

    @Test
    void timingAspect_logsFailureOutcome() {
        ListAppender<ILoggingEvent> appender = attach("ASPECT_TIMING");
        try {
            DummyService service = context().getBean(DummyService.class);

            assertThrows(IllegalStateException.class, service::fail);

            assertEquals(1, appender.list.size());
            assertTrue(appender.list.get(0).getFormattedMessage().contains("outcome=FAILURE"));
        } finally {
            detach("ASPECT_TIMING", appender);
        }
    }

    @Test
    void auditAspect_logsWriteWithUserAndUri() {
        ListAppender<ILoggingEvent> appender = attach("ASPECT_AUDIT");
        try {
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(
                    new MockHttpServletRequest("POST", "/api/test")));
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken("alice", "n/a", List.of()));

            DummyController controller = context().getBean(DummyController.class);
            assertEquals("written:body-secret", controller.write("body-secret"));

            assertEquals(1, appender.list.size());
            String message = appender.list.get(0).getFormattedMessage();
            assertTrue(message.contains("user=alice"));
            assertTrue(message.contains("method=POST"));
            assertTrue(message.contains("uri=/api/test"));
            assertTrue(message.contains("controller=DummyController#write"));
            assertTrue(message.contains("result=String"));
            assertFalse(message.contains("body-secret"));
        } finally {
            detach("ASPECT_AUDIT", appender);
        }
    }

    @Test
    void auditAspect_skipsReadRequests() {
        ListAppender<ILoggingEvent> appender = attach("ASPECT_AUDIT");
        try {
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(
                    new MockHttpServletRequest("GET", "/api/test")));

            DummyController controller = context().getBean(DummyController.class);
            assertEquals("read", controller.read());

            assertTrue(appender.list.isEmpty());
        } finally {
            detach("ASPECT_AUDIT", appender);
        }
    }

    private AnnotationConfigApplicationContext context() {
        if (context == null) {
            context = new AnnotationConfigApplicationContext();
            context.register(AspectConfig.class, TimingAspect.class, AuditAspect.class,
                    DummyService.class, DummyController.class);
            context.refresh();
        }
        return context;
    }

    private static ListAppender<ILoggingEvent> attach(String loggerName) {
        Logger logger = (Logger) LoggerFactory.getLogger(loggerName);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        return appender;
    }

    private static void detach(String loggerName, ListAppender<ILoggingEvent> appender) {
        ((Logger) LoggerFactory.getLogger(loggerName)).detachAppender(appender);
    }

    @Configuration
    @EnableAspectJAutoProxy
    static class AspectConfig {
    }
}
