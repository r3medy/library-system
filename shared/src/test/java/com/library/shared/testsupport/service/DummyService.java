package com.library.shared.testsupport.service;

/**
 * Test fixture for {@code execution(* com.library..service..*(..))}.
 */
public class DummyService {

    public String work(String value) {
        return "ok:" + value;
    }

    public void fail() {
        throw new IllegalStateException("boom");
    }
}
