/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide

import jakarta.validation.Constraint
import jakarta.validation.ConstraintValidator
import jakarta.validation.ConstraintValidatorContext
import jakarta.validation.Payload
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.scheduling.support.CronExpression
import kotlin.reflect.KClass

/**
 * The value is a cron expression that Spring's scheduler accepts, or `-` ([Scheduled.CRON_DISABLED]).
 * A null value is valid: use `@NotNull` to require one.
 */
@MustBeDocumented
@Target(AnnotationTarget.FIELD)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [CronValidator::class])
annotation class ValidCron(
    val message: String =
        "must be a Spring cron expression (second minute hour day-of-month month day-of-week), or - for none",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

/** Checks a [ValidCron] value with the parser that the scheduler uses. */
class CronValidator : ConstraintValidator<ValidCron, String> {
    override fun isValid(value: String?, context: ConstraintValidatorContext): Boolean =
        value == null || value == Scheduled.CRON_DISABLED || CronExpression.isValidExpression(value)
}
