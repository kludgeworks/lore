---
title: "The Tool Loop: Where Agentic AI Actually Happens"
author: "Igor Dayen"
published: "Thu, 23 Apr 2026 04:50:54 GMT"
source: https://medium.com/embabel/the-tool-loop-where-agentic-ai-actually-happens-e4127908209e
retrieved: "2026-12-04 from the RSS feed"
---

# The Tool Loop: Where Agentic AI Actually Happens

### Acknowledgements

*This blog is co-authored with* [*Rod Johnson*](https://medium.com/@springrod)*, founder of Spring Framework and Embabel Agentic AI Framework.*

*Authors would like to express deep gratitude to Embabel Core Team for thorough content review.*

Tool calling is critical part of agentic AI applications. We identify useful capabilities — for example, Java methods or MCP server operations — and expose them as tools to the LLM.

In fact, as LLMs are stateless, there is a tool calling dance underneath performed by whatever framework we use. The LLM says “I want to call this tool with these arguments”. The framework executes the tool, gets the result, adds it to the conversation history, and calls the LLM again. This loop continues until the LLM produces a final answer instead of more tool calls.

This innocent-looking loop is where the magic happens. It’s also where things can get messy in production.

What happens when:

* Your tool returns 50KB of JSON and you’re burning through your context window?
* You need to log every tool call for debugging a production issue at 2 AM?
* You want to run three independent API calls in parallel instead of waiting 9 seconds sequentially?

> *The tool loop is at the heart of agentic AI. Yet most frameworks treat it as an implementation detail, giving you little control over what happens inside.*

### What’s Actually Inside the Loop?

Let’s break Tool Loop Iteration down:

1. Prepare messages for LLM

2. Call LLM

3. Process response

4. For each tool call

4.1. Execute tool → Get results

4.2 Add results to history

5. Tool calls remaining?

5.1. Yes, Loop back to 1

5.2. No, Final answer → Exit

Each step is an opportunity to observe or transform. However, most frameworks provide only limited support — often little more than basic logging hooks.

### Tool Loop JVM Landscape Today

Consider the two most popular JVM frameworks:

**Spring AI** recently added a ToolCallAdvisor with recursive advisors. But advisors are a single type that can both observe *and* modify - you never know what a given advisor does without reading its code. And although, being familiar from Spring AOP, the "advisor" mechanism is a questionable conceptual fit for this problem. Please refer to Jettro Coenradie's blog [Reliable AI with Spring AI: Guardrails, Observability, and Evaluations](https://medium.com/@jettro.coenradie/reliable-ai-with-spring-ai-guardrails-observability-and-evaluations-f1fa08e67a4b), which illustrates both the usage and limitations of the Spring AI advisory API.

**LangChain4j** has tool callbacks in streaming mode such as onPartialToolCall, onCompleteToolCall and onToolExecuted(), and even parallel execution with executeToolsConcurrently(). However, framework does not provide with out-of-box **transformers**, which can unlock valuable possibilities for conversational history transformation. Below is a sample LangChain4j-based Transformer:

```
class TransformingChatModel implements ChatModel {  
  
    private final ChatModel delegate;  
    private final ResponseTransformer transformer;  
  
    TransformingChatModel(ChatModel delegate,  
                          ResponseTransformer transformer) {  
        this.delegate = delegate;  
        this.transformer = transformer;  
    }  
  
    @Override  
    public Response<AiMessage> generate(ChatRequest request) {  
  
        Response<AiMessage> response = delegate.generate(request);  
  
        String original = response.content().text();  
  
        String transformed = transformer.transform(original);  
  
        return Response.from(AiMessage.from(transformed));  
    }  
}
```

### A Different Approach: Embabel’s Tool Loop

Embabel manages its own tool loop. When you configure a prompt runner (see Arjen Poutsma’s blog [Recent Improvements to Embabel’s PromptRunner](https://medium.com/embabel/recent-improvements-to-embabels-promptrunner-b1bb07190405)) to run with tools, you get a fully managed loop that handles LLM calls, tool execution, and history management. This tool loop is highly customizable, offering clear extension points with a separation between observation (inspectors) and transformation (transformers).

**Inspectors** observe the loop without modifying it. Implement any or all of beforeLlmCall, afterLlmCall, afterToolResult, afterIteration. Inspectors are perfect for logging, metrics, debugging, and are read-only by design.

**Transformers** *modify* data flowing through the loop. Use them to truncate large tool results, apply sliding window to conversation history, redact sensitive content. They change what the LLM sees.

One observes, one transforms. There’s no ambiguity about what a callback does.

```
| Type        | Can observe | Can modify | Safe to add many |  
|-------------|:-----------:|:----------:|:----------------:|  
| Inspector   |      ✓      |     ✗      |        ✓         |  
| Transformer |      ✓      |     ✓      |  Order matters   |
```

Here are the two interfaces:

```
public interface ToolLoopInspector {  
    default void beforeLlmCall(BeforeLlmCallContext context) {  
    }  
  
    default void afterLlmCall(AfterLlmCallContext context) {  
    }  
  
    default void afterToolResult(AfterToolResultContext context) {  
    }  
  
    default void afterIteration(AfterIterationContext context) {  
    }  
}  
  
public interface ToolLoopTransformer {  
    List<Message> transformBeforeLlmCall(BeforeLlmCallContext context);  
  
    String transformAfterToolResult(AfterToolResultContext context);  
    // ...  
}
```

### Putting It Together

Here’s the complete picture — tools, inspectors, and transformers working together, via Embabel’s elegant fluent API:

```
// Execute with tools and callbacks  
var result = ai.withDefaultLlm()  
                .withTools(tools)  
                .withToolLoopInspectors(callbackTracker, loggingInspector)  
                .withToolLoopTransformers(truncatingTransformer, slidingWindowTransformer)  
                .creating(RestaurantRecommendation.class)  
                .fromPrompt("""  
                        I'm looking for an Italian restaurant near the Upper East Side in NYC.  
                          
                        You have access to these tools to fetch restaurant menus:  
                        %s  
                          
                        Please fetch the menus and recommend the best restaurant for a romantic dinner.  
                        """.formatted(String.join(", ", toolNames)));
```

Tools are executed in a managed loop. Inspectors observe every call. Transformers shape the data, while the developer can focus on business logic. Framework provides with simple out-of-box callbacks:

* ToolLoopLoggingInspector — logs calls details before and after LLM invocations, after Tool Execution, and after Tool Loop Iteration
* ToolResultTruncatingTransformer — truncates tool call results
* SlidingWindowTransformer — maintains a sliding window of messages to manage context size, while preserving conversation context system messages

#### Practical Example: Truncating Giant Results

Suppose that your web scraping tool returns 30KB of HTML. Your LLM doesn’t need all of it. Here’s a transformer to help with that:

```
var truncator = new ToolResultTruncatingTransformer(5000);
```

Every tool result over 5KB is truncated, without scattered if statements in your tool code. (Of course you could apply different strategies for truncation.)

### Practical Example: LLM and Tools Invocations Counter

Inspector below maintains counters of LLM and Tools invocations, and also maintains the list of invoked tool names.

```
 // Custom inspector that tracks callback invocations  
      
    static class CallbackTracker implements ToolLoopInspector {  
        final AtomicInteger beforeLlmCallCount = new AtomicInteger();  
        final AtomicInteger afterLlmCallCount = new AtomicInteger();  
        final AtomicInteger afterToolResultCount = new AtomicInteger();  
        final List<String> toolsInvoked = new ArrayList<>();  
  
        protected final Logger logger = LoggerFactory.getLogger(getClass());  
  
        @Override  
        public void beforeLlmCall(@NotNull BeforeLlmCallContext context) {  
            beforeLlmCallCount.incrementAndGet();  
            var threadName = Thread.currentThread().getName();  
            logger.info("Before LLM Call Thread {}", threadName);  
        }  
  
        @Override  
        public void afterLlmCall(@NotNull AfterLlmCallContext context) {  
            afterLlmCallCount.incrementAndGet();  
        }  
  
        @Override  
        public void afterToolResult(@NotNull AfterToolResultContext context) {  
            afterToolResultCount.incrementAndGet();  
            synchronized (toolsInvoked) {  
                toolsInvoked.add(context.getToolCall().getName());  
            }  
        }  
    }
```

Tracking calls Inspector got designed for parallel excution environment, which can be configured via:

```
embabel.agent.platform.toolloop.type=parallel
```

### Benefits of the Embabel Tool Loop

Embabel’s control of the tool loop not only lets you inspect and modify the tool calling history: It allows features such as unfolding tools, introducing progressive disclosure to tools and allowing a larger number of tools to be exposed than in other frameworks. See [Rod Johnson’s blog on Unfolding Tools](https://medium.com/@springrod/the-power-of-russian-dolls-rethinking-tool-discovery-1e79eba1543a).

The tool loop is agnostic to the LLM framework you use. You can use your choice of lower level frameworks, such as Spring AI or LangChain4j. This would be a subject of a separate blog, though.

### When Would You Use This?

**Production observability**: Log every LLM call and tool execution. Track token usage. Debug issues without adding println statements everywhere.

**Context management**: Compress old messages. Truncate verbose tool results. Stay within token limits without manual intervention.

**Performance**: Run independent tools in parallel. Set timeouts so one slow API doesn’t block everything.

**Migration**: Moving from Spring AI to LangChain4j? Change one adapter class, keep everything else.

### Try It

Working examples can be found in [embabel-agent-experimental repository](https://github.com/embabel/embabel-agent-experimental/tree/main/embabel-experimental-integration-tests):

* Basic Default tool loop with logging inspector, and history transformation
* Parallel tool loop with the same (mentioned above) callbacks
* LangChain4j and OpenAI integrations showing framework independence

For the full tool programming model, see [Rod Johnson’s blog Domain Tools: Direct Access, Zero Ceremony](https://medium.com/@springrod/domain-tools-direct-access-zero-ceremony-9a3e8d4cf550).

### The Bigger Picture

The tool loop is where your agent actually *does things*. It deserves first-class treatment:

* Clear extension points, not mysterious internals
* Separation between observation and transformation
* Parallel execution that handles real-world complexity
* Independence from any specific LLM

We believe that Embabel provides the clearest, most powerful abstractions to empower you to control tool calling without writing error-prone low level code.

Please join Embabel community on [Discord](https://discord.com/invite/t6bjkyj93q) for updates, contributions are welcome.

*The Embabel Agent Framework is open source. Check out the* [*GitHub repository*](https://github.com/embabel/embabel-agent) *for the implementation.*
