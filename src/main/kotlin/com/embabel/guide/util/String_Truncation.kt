/*
 * Copyright 2024-2026 Embabel Software, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.util

fun String.truncate(maxLength: Int = 120): String =
    if (length > maxLength) substring(0, maxLength) + "..." else this
