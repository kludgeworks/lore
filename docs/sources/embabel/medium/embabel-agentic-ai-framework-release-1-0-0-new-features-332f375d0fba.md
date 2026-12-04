---
title: "Embabel Agentic AI Framework Release 1.0.0: New Features"
author: "Igor Dayen"
published: "Thu, 30 Jul 2026 23:53:20 GMT"
source: https://medium.com/embabel/embabel-agentic-ai-framework-release-1-0-0-new-features-332f375d0fba
retrieved: "2026-12-04 from the RSS feed"
---

# Embabel Agentic AI Framework Release 1.0.0: New Features

*This blog is co-written with the Embabel Development Team.*

**Embabel Agentic Framework has just reached a long-awaited milestone release, 1.0.0.**

You may take a look at [Embabel's](https://medium.com/me/following-feed/publications/33b58d773744) blogs and at separate blogs published by Embabel founder [Rod Johnson](https://medium.com/u/de5947672915), creator of the Spring Framework.

Also, [Craig Walls](https://medium.com/u/2a4443d21452) and [Jettro Coenradie](https://medium.com/u/4fcb0571c65d) recently published a few [blog posts](http://thetalkingapp.medium.com) on [Embabel](http://github.com/embabel).

Please refer to the [User Guide](https://docs.embabel.com/embabel-agent/guide/1.0.0/index.html#reference.integrations) for features, solutions, and APIs.

Please try [Embabel HUB](http://hub.embabel.com), an Embabel-powered learning tool. You can use voice as well as a communication channel with HUB. Choose one of the built-in personalities, or make your own. HUB uses many of the features covered in this blog: *ToolishRag*, chat-store, ONNX local embeddings, and more.

Here are some of the recently added features and other features not fully covered in previous blogs.

### Structured Output

* **Best-Effort (****createObjectIfPossible)** - returns null instead of throwing when the LLM response cannot be parsed; the GOAP planner automatically replans around the missing output.  
  Use this when incomplete results are acceptable, and you want the planner to find an alternate path rather than fail the entire process. ¹
* **Streaming** — Reactive Flux-based streaming with three modes: typed objects, objects + thinking blocks (StreamingEvent<T>), and raw text chunks.  
  Use this when rendering progressive results in a UI or streaming responses to end users without waiting for the full object. ²

### Native — Anthropic

* **Prompt Caching** — cache system prompt, tool definitions and/or conversation history; cache reads cost 10% of regular input tokens.  
  Use this when making repeated calls against the same large system prompt or document — cache hits reduce input token cost by 90%. ³

### Native — Anthropic & Google GenAI

* **Native Thinking** — PromptRunner.thinking() is the provider-neutral API for extended reasoning; the framework translates it to provider-native payloads: Anthropic sends ThinkingConfig(ThinkingType.ENABLED, budget), Google GenAI sets includeThoughts and thinkingBudget. Token budget controlled via LlmOptions.withThinking(Thinking.withTokenBudget(n)); supportsThinking() guards capability at runtime.  
  Use this when you need the model's reasoning enforced at the provider API level. ¹⁷

### Native — OpenAI

* **Structured JSON Output** — automatically sends output schema via response\_format: {type: json\_schema}; API-level enforcement eliminates JSON parse failures. Conservative schema compatibility check with silent fallback to prompt-based extraction.  
  Use this when JSON parse failures are unacceptable, and schema compliance must be guaranteed at the provider API level. ⁴

### Provider-neutral

* **Thinking / Reasoning Support** — uniform runner.thinking() API across Anthropic, OpenAI, Google GenAI and Ollama. Auto-detects dynamic XML tags (<think>, <analysis>, any custom tag), returns multiple ordered ThinkingBlocks, and preserves thinking blocks even when object parsing fails.  
  Use this when you want to observe or validate the model's reasoning process, irrespective of whether the call succeeds or fails. ⁵

### Tool Loop Operations

* **Tool Call Inspector & Tool Loop Callbacks** — two complementary hook levels: ToolCallInspector (beforeToolCall / afterToolCall) observes individual tool executions in both streaming and non-streaming modes; ToolLoopInspector (read-only) and ToolLoopTransformer (mutating) hook at every round of the multi-round loop (beforeLlmCall, afterLlmCall, afterToolResult, afterIteration). Built-in transformers include SlidingWindowTransformer and ToolResultTruncatingTransformer.  
  Use this when you need auditing, metrics, or cost tracking without modifying agent or tool logic. ⁶
* **Thinking Across Tool Loop** — thinking blocks accumulated from every LLM call in the multi-round tool loop, not just the final response; ThinkingResponse.thinkingBlocks contains reasoning from all iterations.  
  Use this when you need to understand the full reasoning chain across a multi-step agent execution, not just the final answer. ⁷
* **Parallel Tool Loop** — independent tool calls within a single LLM turn execute concurrently; enabled via a single YAML property.  
  Use this when tool calls within a turn are independent — e.g. fetching data from multiple sources simultaneously. ⁹

### Tools

* **Progressive / Folding Tools (****UnfoldingTool)** - hides inner tools until the LLM invokes the facade; two-stage disclosure: short description always visible, childToolUsageNotes revealed only after the LLM commits. Supports flat, category-based, and exclusive modes.  
  Use this when a large toolset degrades model planning quality or hits token limits on the tool description list. ¹⁰
* **ToolishRag** — RAG exposed as typed tool calls (LlmReference + DelegatingTool); the model explicitly decides when and what to retrieve rather than having context silently injected.  
  Use this when you want the model to explicitly decide when and what to retrieve from a knowledge base or data pipeline, invoking it as a typed tool call rather than having documents silently injected into the prompt. ¹¹

### Safety

* **Guardrails** — pre-LLM input validation (UserInputGuardRail) and post-response analysis (AssistantMessageGuardRail); CRITICAL Severity blocks the call; lower severities log only.  
  Use this when safety policies, PII checks, or content moderation must be enforced without coupling those concerns to agent or action logic. ¹²

### Lifecycle

* **Termination APIs** — immediate (exception) and graceful (signal) termination, each with agent-scope and action-scope variants; sealed TerminationException base for joint catch blocks.  
  Use this when an action detects a condition (budget exhausted, invalid input, skippable record) that should stop the current work without crashing the entire agent process. ¹³

### Observability

* **Observability & Budget Enforcement** — LlmInvocationEvent carries per-call cost and token usage; ProcessOptions.withBudget() hard-stops the agent when cumulative spend or action count exceeds the ceiling.  
  Use this when you need hard spending limits and real-time cost visibility per agent run. ¹⁴
* **Token Budget Estimates** — TokenCountEstimator<String> for pre-call token estimation; attach as TokenBudgetGuardRail or read BeforeLlmCallContext.tokenEstimate inside ToolLoopInspector.  
  Use this when you want to prevent expensive LLM calls with oversized inputs before they happen, or enforce per-action context size limits. ¹⁵

### BYOK (Bring Your Own Key)

* **Provider Detection & Key Validation** — ByokFactory<T> validates a user-supplied API key with a low-cost probe call and returns a production LlmService on success, or throws InvalidApiKeyException on failure. detectProvider() races multiple factories concurrently using virtual threads and returns the first that validates - no need to know the provider upfront. Built-in factories: AnthropicModelFactory, OpenAiCompatibleModelFactory.openAi/deepSeek/mistral/gemini. Custom OpenAI-compatible providers supported via OpenAiCompatibleModelFactory.byok().  
  Use this when your product lets users supply their own API keys - eliminates per-user inference cost and separates usage cost from product value. ¹⁸

### Provider SPI

* **LlmMessageSender / LlmMessageStreamer** — framework-agnostic SPI interfaces to plug in any LLM backend; non-streaming: Embabel owns the tool loop; streaming: tool execution is framework-managed, only ToolCallInspector observation possible.  
  Use this when you need custom integration with LLM provider APIs while retaining Embabel's full agent loop. ¹⁶

### Skills

* **Skills Engine** — lazy-loading plugin system for composable agent capabilities. Skills are defined by a YAML frontmatter + Markdown body (SKILL.md) following the [Agent Skills Specification](https://agentskills.io/specification). The system prompt carries only name and description (~50-100 tokens per skill); activate fetches full instructions on demand. Scripts in the scripts/ subdirectory become LLM-callable tools. Load from local directories or GitHub repositories; filter with SkillFilter. Use asIndividualReferences() to expose each skill as its own top-level tool with per-loop repeat suppression.  
  Use this when you have a large, domain-specific instruction library that would overflow the context window if injected in full, or when skills are shared across agents and teams. ¹⁹

### Security

* **Secure MCP (****@SecureAgentTool)** - Spring Security SpEL enforcement on @Action methods exposed as MCP tools. Annotate at method or class level; SecureAgentToolAspect intercepts via AOP and evaluates the expression against the current Authentication before the action body executes - same engine as @PreAuthorize. SecureAgentSecurityConfiguration (activated by the secured profile) adds stateless JWT Bearer token validation on all /sse/, /mcp/ and /message/ endpoints. Method-level annotation takes precedence over class-level.  
  Use this when your MCP server exposes agent tools to external clients,s and access must be scoped per-tool or per-agent by role or authority. ²⁰

### Conversation Persistence

* **Chat Store Support** — ConversationFactory SPI with two storage strategies: IN\_MEMORY (fast, ephemeral) and STORED (persistent). ConversationFactoryProvider resolves the right factory by ConversationStoreType at chatbot creation time. The InMemoryConversationFactory is built-in; persistent storage is provided by the [embabel-chat-store](https://github.com/embabel/embabel-chat-store) module. Conversations can be created for named participants (user + agent) and reloaded by ID across sessions.  
  Use this when you need conversation history to survive server restarts, be queried for analytics, or be shared across multiple agent instances. ²¹

### Embeddings

* **ONNX Embedding Models** — run embedding inference in-process via ONNX Runtime + DJL HuggingFace tokenizer; no external embedding API required. Default model: all-MiniLM-L6-v2 (384 dimensions). Auto-configured via OnnxEmbeddingAutoConfiguration when embabel.agent.platform.models.onnx.embeddings.enabled=true. Model and tokenizer files are downloaded from HuggingFace on first use and cached at~/.embabel/models; set. model-uri/tokenizer-uri to file:// URIs to use pre-downloaded files and avoid network access at startup.  
  Use this when you want zero-latency, zero-cost embeddings with no external dependency, or when your deployment cannot reach external embedding APIs. ²²

### Code Examples

### 1. Structured Output Best-Effort

```
// Called on PromptRunner, not on context directly:  
val person: Person? = context.promptRunner()  
    .createObjectIfPossible(input.text, Person::class.java)  
// Reified Kotlin shorthand:  
val person: Person? = context.promptRunner()  
    .createObjectIfPossible<Person>(input.text)
```

### 2. Structured Output Streaming

```
// Check streaming support and subscribe to partial results:  
val runner = context.promptRunner()  
if (runner.supportsStreaming()) {  
    // Objects only:  
    runner.streaming()  
        .withPrompt(query)  
        .createObjectStream(Report::class.java)  // Flux<Report>  
        .subscribe { partial -> updateUI(partial) }  
    // Objects + thinking (StreamingEvent.Object / StreamingEvent.Thinking):  
    runner.streaming()  
        .withPrompt(query)  
        .createObjectStreamWithThinking(Report::class.java)  // Flux<StreamingEvent<Report>>  
        .subscribe { event ->  
            event.fold(  
                left = { thinking -> log.debug(thinking) },  
                right = { obj -> updateUI(obj) }  
            )  
        }  
}
```

### 3. Anthropic Prompt Caching

```
// Cache system prompt and tools; cache hits cost 10% of regular input tokens:  
val runner = context.promptRunner()  
    .withLlm(LlmOptions().withAnthropicCaching(  
        systemPrompt = true,  
        tools = true,  
        conversationHistory = false,  
    ))  
val summary = runner.createObject(largeDocument.content, Summary::class.java)
```

### 4. Native Structured JSON Output

```
// Default: native output used automatically for compatible OpenAI models - no code change required:  
val result = context.promptRunner()  
    .createObject(prompt, Analysis::class.java)  
// Explicit control:  
val runner = context.promptRunner()  
    .withLlm(LlmOptions().withNativeStructuredOutput(NativeStructuredOutputMode.ENABLED))  
val result = runner.createObject(prompt, Analysis::class.java)  
// Disable (fall back to prompt-based JSON extraction):  
val runner = context.promptRunner()  
    .withLlm(LlmOptions().withNativeStructuredOutput(NativeStructuredOutputMode.DISABLED))  
val result = runner.createObject(prompt, Analysis::class.java)
```

### 5. Thinking / Reasoning Support

```
// Check thinking support, extract blocks by type or tag, and control token budget:  
val runner = context.promptRunner()  
if (runner.supportsThinking()) {  
    val response: ThinkingResponse<ComplexAnalysis> = runner  
        .thinking()  
        .createObject(query, ComplexAnalysis::class.java)  
    // result is null and exception is set if parsing failed - thinking blocks still present:  
    if (response.result != null) {  
        process(response.result)  
    } else {  
        log.warn("Failed: ${response.exception?.message}")  
    }  
    // Multiple blocks extracted and ordered by position; filter by type or tag name:  
    response.getThinkingByType(ThinkingTagType.TAG)    // <think>, <analysis>, dynamic tags  
    response.getThinkingByTag("analysis")              // only <analysis> blocks  
    response.thinkingBlocks.forEach { block ->  
        // block.tagType  - TAG | PREFIX | NO_PREFIX  
        // block.tagValue - "think" / "analysis" / "THINKING" / "plan" (dynamic) / ""  
        // block.content  - reasoning text with all markup stripped  
        log.info("[${block.tagType}/${block.tagValue}] ${block.content.take(200)}")  
    }  
    // Explicit token budget (controls reasoning depth):  
    context.promptRunner()  
        .withLlm(LlmOptions().withThinking(Thinking.withTokenBudget(8000)))  
        .thinking()  
        .createObject(query, ComplexAnalysis::class.java)  
}
```

### 6. Tool Call Inspector

```
// Observe individual tool calls before and after execution:  
class AuditInspector : ToolCallInspector {  
    override fun beforeToolCall(context: BeforeToolCallContext) {  
        log.info("-> ${context.toolCall.name}: ${context.toolCall.arguments}")  
    }  
    override fun afterToolCall(context: AfterToolCallContext) {  
        log.info("<- ${context.toolCall.name} (${context.durationMs}ms): ${context.result}")  
    }  
}  
// Works in both streaming and non-streaming:  
context.promptRunner()  
    .withToolCallInspectors(AuditInspector())  
    .createObject(prompt, Result::class.java)
```

### 7. Thinking Across Tool Loop

```
// Thinking blocks from ALL tool loop iterations are aggregated into the final response:  
val runner = context.promptRunner()  
if (runner.supportsThinking()) {  
    val response: ThinkingResponse<Analysis> = runner  
        .thinking()  
        .createObject(query, Analysis::class.java)  
    // thinkingBlocks contains reasoning from every LLM call in the loop, in order:  
    response.thinkingBlocks.forEach { block ->  
        log.info("${block.tagType}: ${block.content.take(200)}")  
    }  
}
```

### 8. Tool Loop Callbacks

```
// Read-only inspector - observe without modifying:  
class MetricsInspector : ToolLoopInspector {  
    override fun beforeLlmCall(context: BeforeLlmCallContext) {  
        log.info("Round ${context.iteration}, history=${context.history.size}")  
    }  
    override fun afterLlmCall(context: AfterLlmCallContext) {  
        context.usage?.let { metrics.record(it.promptTokens, it.completionTokens) }  
    }  
    override fun afterToolResult(context: AfterToolResultContext) {  
        log.debug("Tool ${context.toolCall.name}: ${context.resultAsString.length} chars")  
    }  
    override fun afterIteration(context: AfterIterationContext) {  
        if (budgetExceeded()) throw TerminateActionException("Budget exceeded")  
    }  
}  
// Mutating transformer - e.g. sliding window to bound context size:  
val transformer = SlidingWindowTransformer(maxMessages = 20)  
// Attach to PromptRunner:  
context.promptRunner()  
    .withToolLoopInspectors(MetricsInspector())  
    .withToolLoopTransformers(transformer)  
    .withToolCallInspectors(ToolCallLoggingInspector())  
    .createObject(prompt, Result::class.java)
```

### 9. Parallel Tool Loop

```
# Enable concurrent execution of independent tool calls within a single LLM turn:  
embabel:  
  agent:  
    platform:  
      toolloop:  
        type: parallel  
        parallel:  
          per-tool-timeout: 30s  
          batch-timeout: 60s
```

### 10. Progressive / Folding Tools

```
// Annotation-based (auto-detects categories from @LlmTool.category):  
@UnfoldingTools(  
    name = "db_ops",  
    description = "Database operations. Invoke to see specific tools.",  
    childToolUsageNotes = "Use query for reads, insert for writes."  
)  
class DatabaseTools {  
    @LlmTool(description = "Execute a SQL query", category = "read")  
    fun query(sql: String): QueryResult { ... }  
    @LlmTool(description = "Insert a record", category = "write")  
    fun insert(table: String, data: String): InsertResult { ... }  
}  
val tool = UnfoldingTool.fromInstance(DatabaseTools())  
context.promptRunner()  
    .withTool(tool)  
    .createObject(query, Output::class.java)  
// Programmatic category-based:  
val fileTool = UnfoldingTool.byCategory(  
    name = "file_ops",  
    description = "File operations.",  
    toolsByCategory = mapOf(  
        "read"  to listOf(readFileTool, listDirTool),  
        "write" to listOf(writeFileTool, deleteTool),  
    )  
)
```

### 11. ToolishRag

```
// Expose a knowledge base as typed search tools for explicit LLM-driven retrieval:  
val rag = ToolishRag(  
    name = "knowledge-search",  
    description = "Search the knowledge base for relevant information",  
    searchOperations = knowledgeBase,  
)  
val answer = context.promptRunner()  
    .withReference(rag)  
    .createObject(question.text, Answer::class.java)
```

### 12. Guardrails

```
// Pre-call input validation and post-call response checks; CRITICAL severity blocks the call:  
class PiiGuardRail : UserInputGuardRail {        // runs before LLM call  
    override val name = "PiiCheck"  
    override val description = "Blocks PII"  
    override fun validate(input: String, blackboard: Blackboard) = ...  
}  
class ToxicityGuardRail : AssistantMessageGuardRail {  // runs after LLM call  
    override val name = "ToxicityCheck"  
    override val description = "Checks response"  
    override fun validate(input: String, blackboard: Blackboard) = ...  
}  
// Attach per-call:  
context.promptRunner()  
    .withGuardRails(PiiGuardRail(), ToxicityGuardRail())  
    .createObject(prompt, Response::class.java)  
// Or register globally as a Spring bean:  
@Component  
class GlobalPiiGuardRail : UserInputGuardRail { ... }
```

### 13. Termination APIs

```
// Immediate - stops tool loop now:  
throw TerminateAgentException("Budget exhausted")     // entire agent -> TERMINATED  
throw TerminateActionException("Skipping this step")  // current action only; planner replans  
// Graceful - stops at next checkpoint:  
processContext.terminateAgent("Shutdown requested")  
processContext.terminateAction("Skip at next opportunity")  
// Catch either immediate variant:  
catch (e: TerminationException) { log.info(e.reason) }
```

### 14. Observability & Budget Enforcement

```
// Per-call cost observation:  
@Component  
class CostTracker : AgenticEventListener {  
    override fun onProcessEvent(event: AgentProcessEvent) {  
        if (event is LlmInvocationEvent) {  
            metrics.record(event.invocation.cost(), event.invocation.usage)  
            val cumulativeCost = event.agentProcess.cost()  
            if (cumulativeCost > alertThreshold) notify()  
        }  
    }  
}  
// Budget enforcement - set on ProcessOptions at run time:  
agentPlatform.runAgentWithInput(  
    goal = goal,  
    input = input,  
    processOptions = ProcessOptions.DEFAULT.withBudget(  
        Budget(cost = 0.10, actions = 20)  
    )  
)
```

### 15. Token Budget Estimates

```
// Estimate token count before the call; enforce as a guardrail or per-round inspector:  
val estimator = TokenCountEstimator.heuristic()  
val estimated: Int = estimator.estimate(prompt)  
if (estimated > tokenBudget)  
    throw TerminateActionException("Prompt exceeds token budget ($estimated tokens)")  
// Declarative guardrail:  
context.promptRunner()  
    .withGuardRails(TokenBudgetGuardRail(estimator, maxTokens = 8000))  
    .createObject(largeInput, Result::class.java)  
// Per-round estimate inside ToolLoopInspector:  
class BudgetInspector : ToolLoopInspector {  
    override fun beforeLlmCall(ctx: BeforeLlmCallContext) {  
        ctx.tokenEstimate?.let {  
            if (it > maxTokens) throw TerminateActionException("Token budget exceeded: $it")  
        }  
    }  
}
```

### 16. LlmMessageSender / LlmMessageStreamer

```
// Non-streaming: Embabel owns the tool loop; called once per iteration  
@Component  
class MyLlmSender : LlmMessageSender {  
    override fun call(messages: List<Message>, tools: List<Tool>): LlmMessageResponse {  
        val raw = myClient.complete(messages, tools)  
        return LlmMessageResponse(  
            message = raw.toMessage(),  
            textContent = raw.text,  
            usage = Usage(raw.inputTokens, raw.outputTokens),  
        )  
    }  
}  
// Streaming: framework manages tool execution; only observation possible  
@Component  
class MyLlmStreamer : LlmMessageStreamer {  
    override fun stream(  
        messages: List<Message>,  
        tools: List<Tool>,  
        toolCallInspectors: List<ToolCallInspector>,  
    ): Flux<String> = myClient.stream(messages, tools)  
}
```

### 17. Native Thinking

```
// Single API - framework translates to provider-native payloads:  
// Anthropic -> ThinkingConfig(ThinkingType.ENABLED, budget)  
// Google GenAI -> includeThoughts + thinkingBudget  
val runner = context.promptRunner()  
    .withLlm(LlmOptions().withThinking(Thinking.withTokenBudget(8000)))  
if (runner.supportsThinking()) {  
    val response: ThinkingResponse<Analysis> = runner  
        .thinking()  
        .createObject(query, Analysis::class.java)  
    response.thinkingBlocks.forEach { block ->  
        log.info("[${block.tagType}/${block.tagValue}] ${block.content.take(200)}")  
    }  
}
```

### 18. BYOK

```
// Sign-up flow - provider unknown, race all candidates concurrently:  
val service: LlmService<*> = detectProvider(  
    AnthropicModelFactory(apiKey = userKey),  
    OpenAiCompatibleModelFactory.openAi(userKey),  
    OpenAiCompatibleModelFactory.deepSeek(userKey),  
    OpenAiCompatibleModelFactory.mistral(userKey),  
    OpenAiCompatibleModelFactory.gemini(userKey),  
)  
val detectedProvider = service.provider  
// Settings flow - provider already known:  
val service = detectProvider(AnthropicModelFactory(apiKey = userKey))  
// Custom OpenAI-compatible provider:  
val service = detectProvider(  
    OpenAiCompatibleModelFactory.byok(  
        baseUrl = "https://api.myprovider.com",  
        apiKey = userKey,  
        validationModel = "my-model-small",  
        validationProvider = "MyProvider",  
    )  
)
```

### 19. Skills Engine

```
// Load from local directory tree (each subdirectory is one skill):  
val skills = Skills(name = "my-skills", description = "Available skills")  
    .withLocalSkills("/path/to/skills")  
// Load from GitHub:  
val skills = Skills(name = "my-skills", description = "Available skills")  
    .withGitHubSkills(owner = "acme", repo = "agent-skills", skillsPath = "skills")  
// Expose as individual per-skill tools (recommended - one tool per skill, lazy body):  
context.promptRunner()  
    .withReferences(skills.asIndividualReferences())  
    .createObject(request, Response::class.java)  
// Filter out skills that bundle scripts (e.g. in a sandboxed environment):  
val readOnly = skills.withFilter(SkillFilter.WITHOUT_SCRIPTS)  
// Attach a script execution engine so scripts become callable tools:  
val skills = Skills(name = "my-skills", description = "Available skills")  
    .withLocalSkills("/path/to/skills")  
    .withScriptExecutionEngine(NodeJsExecutionEngine())
```

### 20. Secure MCP

```
// Method-level - fine-grained authority per action:  
@SecureAgentTool("hasAuthority('payments:write')")  
@AchievesGoal(description = "Process a payment")  
@Action  
fun processPayment(request: PaymentRequest, context: OperationContext): PaymentResult { ... }  
// Class-level - all actions in the agent share the same guard:  
@SecureAgentTool("hasRole('ADMIN')")  
@Agent(description = "Admin operations")  
class AdminAgent {  
    @Action  
    fun purgeCache(): CacheResult { ... }  
}  
// Policy bean expression with method parameter binding:  
@SecureAgentTool("@paymentPolicy.canProcess(authentication, #request)")  
@Action  
fun submitTransfer(request: TransferRequest, context: OperationContext): TransferResult { ... }
```

```
# Activate JWT validation by enabling the secured Spring profile:  
spring:  
  profiles:  
    active: secured  
  security:  
    oauth2:  
      resourceserver:  
        jwt:  
          issuer-uri: https://your-auth-server/.well-known/openid-configuration
```

### 21. Chat Store Support

```
// Inject the provider; select storage type per chatbot:  
@Component  
class MyChatbot(private val provider: ConversationFactoryProvider) {  
    // In-memory: fast, ephemeral (no persistence across restarts):  
    fun ephemeralSession(id: String): Conversation =  
        provider.getFactory(ConversationStoreType.IN_MEMORY).create(id)  
    // Stored: persists across restarts, reloads by ID:  
    fun persistentSession(id: String, user: User, agent: User): Conversation {  
        val factory = provider.getFactory(ConversationStoreType.STORED)  
        return factory.load(id) ?: factory.createForParticipants(id, user, agent)  
    }  
}
```

```
<!-- Add embabel-chat-store to pom.xml for persistent storage: -->  
<dependency>  
    <groupId>com.embabel</groupId>  
    <artifactId>embabel-chat-store</artifactId>  
</dependency>
```

### 22. ONNX Embedding Models

```
# Model downloaded from HuggingFace and cached at ~/.embabel/models on first use:  
embabel:  
  agent:  
    platform:  
      models:  
        onnx:  
          embeddings:  
            enabled: true  
            model-name: all-MiniLM-L6-v2  
            dimensions: 384  
            cache-dir: ${user.home}/.embabel/models  
            model-uri: https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2/resolve/main/onnx/model.onnx  
            tokenizer-uri: https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2/resolve/main/tokenizer.json
```

```
# For air-gapped or pre-downloaded models:  
embabel:  
  agent:  
    platform:  
      models:  
        onnx:  
          embeddings:  
            model-uri: file:///opt/models/all-MiniLM-L6-v2/model.onnx  
            tokenizer-uri: file:///opt/models/all-MiniLM-L6-v2/tokenizer.json
```

*The Embabel Agent Framework is open source. Check out the* [*GitHub repository*](https://github.com/embabel/embabel-agent) *for the implementation.*
