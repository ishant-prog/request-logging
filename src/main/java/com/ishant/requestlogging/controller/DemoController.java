package com.ishant.requestlogging.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Demo-only endpoint to produce a server error on purpose. It does NOT exist in the prod profile. */
@RestController
@RequestMapping("/api/demo")
@Profile("!prod")
public class DemoController {

    @GetMapping("/crash")
    public String crash() {
        throw new IllegalStateException("Simulated failure for log testing");
    }
}
