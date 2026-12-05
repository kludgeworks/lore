/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import com.embabel.guide.GuideProperties
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.scheduling.annotation.SchedulingConfigurer
import org.springframework.scheduling.config.ScheduledTaskRegistrar
import org.springframework.stereotype.Component

/**
 * Reads the pages of the active packs again at the times that `guide.refresh.cron` sets, and writes those
 * whose text changed at its source ([DataManager.refreshPages]).
 *
 * It covers what changes while Lore runs: an edited blog post, a page that follows `main`. A change to the
 * config, such as a release tag that Renovate raised, takes effect at the next start instead.
 */
@Component
class ContentRefreshJob(
    private val dataManager: DataManager,
    private val properties: GuideProperties,
) : SchedulingConfigurer {

    private val logger = LoggerFactory.getLogger(ContentRefreshJob::class.java)

    override fun configureTasks(registrar: ScheduledTaskRegistrar) {
        val cron = properties.refresh.cron
        if (cron == Scheduled.CRON_DISABLED) {
            logger.info("Scheduled refresh is off (guide.refresh.cron is {})", cron)
            return
        }
        logger.info("Scheduled refresh at cron '{}'", cron)
        registrar.addCronTask(::refresh, cron)
    }

    fun refresh() {
        logger.info("Scheduled refresh of packs {}", dataManager.activePacks())
        dataManager.refreshPages(dataManager.activePacks())
    }
}
