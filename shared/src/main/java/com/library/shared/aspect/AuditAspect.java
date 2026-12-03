package com.library.shared.aspect;

import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Audits successful write operations in the controller layer to the
 * {@code ASPECT_AUDIT} file logger.
 *
 * <p>The pointcut {@code execution(* com.library..controller..*(..))} matches
 * the execution of any method (any return type) declared in a
 * {@code controller} sub-package anywhere under {@code com.library}; the
 * {@code ..} wildcards span any number of package levels and {@code *(..)}
 * matches any method with any arguments. The advice runs only after a
 * controller method returns normally, and only for non-read HTTP methods
 * (GET, HEAD and OPTIONS are skipped). No arguments, headers, bodies, tokens
 * or passwords are logged — only the caller name, method, URI, controller
 * method and the simple name of the result type.
 */
@Aspect
@Component
@Order(2)
public class AuditAspect {

    private static final Logger log = LoggerFactory.getLogger("ASPECT_AUDIT");

    @AfterReturning(
            pointcut = "execution(* com.library..controller..*(..))",
            returning = "result")
    public void auditWrite(JoinPoint joinPoint, Object result) {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return;
        }

        String httpMethod = request.getMethod();
        if ("GET".equalsIgnoreCase(httpMethod)
                || "HEAD".equalsIgnoreCase(httpMethod)
                || "OPTIONS".equalsIgnoreCase(httpMethod)) {
            return;
        }

        String controller = joinPoint.getSignature().getDeclaringType().getSimpleName()
                + "#" + joinPoint.getSignature().getName();
        String resultType = result == null ? "null" : result.getClass().getSimpleName();
        log.info("user={} method={} uri={} controller={} result={}",
                currentUser(), httpMethod, request.getRequestURI(), controller, resultType);
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    private static String currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String name = authentication == null ? null : authentication.getName();
        return (name == null || name.isBlank()) ? "anonymous" : name;
    }
}
