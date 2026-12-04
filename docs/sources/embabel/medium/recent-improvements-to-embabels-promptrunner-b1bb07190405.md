---
title: "Recent Improvements to Embabel’s PromptRunner"
author: "Arjen Poutsma"
published: "Fri, 06 Feb 2026 11:55:01 GMT"
source: https://medium.com/embabel/recent-improvements-to-embabels-promptrunner-b1bb07190405
retrieved: "2026-12-04 from the RSS feed"
---

# Recent Improvements to Embabel’s PromptRunner

As the [Embabel Agentic Framework](https://github.com/embabel/embabel-agent) approaches its 1.0 release, it becomes increasingly important to finalize its central APIs and ensure they are ready for the changes that inevitably follow.

One of these central APIs is PromptRunner, aptly named because it is used to run prompts against an LLM, typically using input from users, databases, or other services. This post describes a significant change to PromptRunner and related types, aimed at pruning this core API and preparing it for future growth.

PromptRunner serves as the main entry point and gateway for general LLM interaction. Specialized operations that are not available directly on PromptRunner are exposed through more focused APIs, accessed via factory methods.

For example, to create strongly typed objects, you use promptRunner.creating(Class). This returns an API dedicated to object creation, with support for examples, property filtering, and disabling validation.

Before the change described in this post, the following factory methods existed on PromptRunner, along with the interfaces they returned:

* creating(Class<T>), returning an ObjectCreator<T> for object creation,
* withTemplate(String), returning TemplateOperations for rendering templates,
* stream(), returning StreamingPromptRunnerOperations for reactive streams,
* withThinking(), returning ThinkingPromptRunnerOperations for thinking prompts.

Several issues became apparent when looking at this arrangement.

Some methods used the with prefix (withTemplate and withThinking), while others did not. Strictly speaking, a “with-er” creates a new instance of the same immutable type with one or more modified properties. Since these methods return different types (TemplateOperations and ThinkingPromptRunnerOperations respectively), they are not true with-ers and should therefore be named differently. Dropping the with prefix has an additional benefit: these factory methods are no longer buried among configuration with-ers when invoking [Ctrl-Space](https://poutsma-principles.com/blog/2025/05/15/designing-for-short-completion-menus/).

Some interfaces used theOperations suffix; others did not.

Overall, there was little overall consistency, both in the names of the factory methods and in the names of the interfaces they returned.

### The Revised API

When we [addressed these problems](https://github.com/embabel/embabel-agent/pull/1328), the team expressed a clear preference for the name creating. Based on that decision, we introduced gerund forms for the other factory methods as well:

* PromptRunner::creating remained unchanged
* withTemplate was renamed to rendering
* stream was renamed to streaming
* withThinking became thinking

Finding suitable names for the returned interfaces proved more challenging. Several naming schemes were considered, but in the end we chose to give the interfaces the same names as their corresponding factory methods.

We also nested these interfaces into PromptRunner itself. Since these types are not meant to be instantiated directly, but only obtained through a PromptRunner, this gives them a more appropriate scope and avoids adding more types to the global namespace. While inner types result in longer names, most users will rarely need to reference these types explicitly, as they move from PromptRunner to the appropriate sub-runner as part of the same method chain.

As a result, the names now follow a consistent and predictable pattern:

* creating(Class<T>) returns PromptRunner.Creating<T>
* rendering(String) returns PromptRunner.Rendering
* streaming() returns StreamingPromptRunner.Streaming
* thinking() returns PromptRunner.Thinking

To maintain backward compatibility, the original methods remain available but are now deprecated.

This structure makes the relationship between factory methods and their sub-runners explicit, removes unnecessary affixes, and applies a consistent naming scheme.

### Try Embabel’s Improved API

The changes described here are just one of many improvements underway as Embabel moves toward its 1.0 release. Please give the updated API a try and let us know how it works for you.

Feedback on this change, or any other aspect of Embabel, is always welcome on our [Discord](https://discord.gg/t6bjkyj93q).
