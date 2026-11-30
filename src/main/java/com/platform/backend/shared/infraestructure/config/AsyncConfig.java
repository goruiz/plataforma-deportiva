package com.platform.backend.shared.infraestructure.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Turns on {@code @Async} methods (see {@code EmailService#sendPasswordResetInBackground}). */
@Configuration
@EnableAsync
public class AsyncConfig {}
