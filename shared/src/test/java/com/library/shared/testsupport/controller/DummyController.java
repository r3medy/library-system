package com.library.shared.testsupport.controller;

/**
 * Test fixture for {@code execution(* com.library..controller..*(..))}.
 */
public class DummyController {

    public String write(String value) {
        return "written:" + value;
    }

    public String read() {
        return "read";
    }
}
