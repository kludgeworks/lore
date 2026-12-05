/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide

import jakarta.validation.Validation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.boot.context.properties.bind.BindException
import org.springframework.boot.context.properties.bind.Bindable
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.context.properties.bind.validation.BindValidationException
import org.springframework.boot.context.properties.bind.validation.ValidationBindHandler
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource
import org.springframework.validation.beanvalidation.SpringValidatorAdapter

class ValidCronTest {

    private val validator = Validation.buildDefaultValidatorFactory().validator

    private fun violations(cron: String) = validator.validate(RefreshConfig(cron))

    @Test
    fun `a Spring cron expression and - are valid`() {
        assertTrue(violations("0 0 4 * * SUN").isEmpty())
        assertTrue(violations("0 */15 9-17 * * MON-FRI").isEmpty())
        assertTrue(violations("@weekly").isEmpty())
        assertTrue(violations("-").isEmpty())
        assertTrue(validator.validate(RefreshConfig()).isEmpty()) { "not set means no refresh" }
    }

    @Test
    fun `a malformed cron expression names the property`() {
        for (cron in listOf("0 4 * * SUN", "0 0 25 * * *", "weekly", "")) {
            val found = violations(cron)
            assertEquals(1, found.size, cron)
            assertEquals("cron", found.single().propertyPath.toString())
        }
    }

    @Test
    fun `binding a malformed guide refresh cron fails, as at startup`() {
        val binder = Binder(MapConfigurationPropertySource(mapOf("guide.refresh.cron" to "weekly")))
        val failure = assertThrows<BindException> {
            binder.bind("guide.refresh", Bindable.of(RefreshConfig::class.java),
                ValidationBindHandler(SpringValidatorAdapter(validator)))
        }
        val errors = (failure.cause as BindValidationException).validationErrors
        assertEquals("guide.refresh", errors.name.toString())
        assertEquals("cron", (errors.allErrors.single() as org.springframework.validation.FieldError).field)
    }
}
