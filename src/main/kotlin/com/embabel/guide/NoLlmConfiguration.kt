/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide

import com.embabel.agent.spi.LlmService
import com.embabel.agent.spi.support.springai.SpringAiLlmService
import org.springframework.ai.chat.model.ChatModel
import org.springframework.ai.chat.model.ChatResponse
import org.springframework.ai.chat.prompt.ChatOptions
import org.springframework.ai.chat.prompt.Prompt
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Lore serves MCP tools only (search and browse) and never calls an LLM. The Embabel agent
 * platform nevertheless refuses to start without at least one registered model, so this registers
 * a placeholder that fails loudly if anything does call it.
 */
@Configuration
class NoLlmConfiguration {

    @Bean(MODEL_NAME)
    fun noLlmService(): LlmService<*> = SpringAiLlmService(
        name = MODEL_NAME,
        provider = "none",
        chatModel = NoLlmChatModel(),
    )

    private class NoLlmChatModel : ChatModel {
        override fun call(prompt: Prompt): ChatResponse =
            throw UnsupportedOperationException("Lore has no LLM configured; this call should not happen")

        override fun getDefaultOptions(): ChatOptions = ChatOptions.builder().build()
    }

    companion object {
        const val MODEL_NAME = "no-llm"
    }
}
