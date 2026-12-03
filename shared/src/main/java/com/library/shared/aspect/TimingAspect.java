package com.library.shared.aspect;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Times every service-layer method execution and writes the result to the
 * {@code ASPECT_TIMING} file logger.
 *
 * <p>The pointcut {@code execution(* com.library..service..*(..))} matches the
 * execution of any method (any return type) whose declaring class lives in a
 * {@code service} sub-package anywhere under {@code com.library} — for example
 * {@code com.library.books.service.BookService}. The {@code ..} segments match
 * any number of package levels and {@code *(..)} matches any method name with
 * any arguments. Neither arguments nor return values are logged, so sensitive
 * payloads such as passwords or personal data never reach the log file.
 */
@Aspect
@Component
@Order(1)
public class TimingAspect {

    private static final Logger log = LoggerFactory.getLogger("ASPECT_TIMING");
    private static final long SLOW_THRESHOLD_MS = 500;

    @Around("execution(* com.library..service..*(..))")
    public Object measureDuration(ProceedingJoinPoint joinPoint) throws Throwable {
        String signature = joinPoint.getSignature().getDeclaringType().getSimpleName()
                + "#" + joinPoint.getSignature().getName();
        long startNanos = System.nanoTime();
        boolean success = false;
        try {
            Object result = joinPoint.proceed();
            success = true;
            return result;
        } finally {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
            String outcome = success ? "SUCCESS" : "FAILURE";
            if (durationMs > SLOW_THRESHOLD_MS) {
                log.warn("SLOW {} duration={}ms outcome={}", signature, durationMs, outcome);
            } else {
                log.info("{} duration={}ms outcome={}", signature, durationMs, outcome);
            }
        }
    }
}
