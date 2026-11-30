package com.breathingroom.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on the small background job that deletes old security log lines. */
@Configuration
@EnableScheduling
public class SchedulingConfig {}
