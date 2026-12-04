---
title: "The Personal Software Platform: Making User-Owned Applications Safe"
author: "Rod Johnson"
published: "Wed, 25 Nov 2026 11:09:18 GMT"
source: https://medium.com/@springrod/the-personal-software-platform-making-user-owned-applications-safe-9f79b88a1e6a
retrieved: "2026-12-04 from the RSS feed"
---

# The Personal Software Platform: Making User-Owned Applications Safe

My [blog](https://medium.com/@springrod/vibe-coding-meet-reality-0fb1e4e04053) on safe vibe coding hit a nerve. It prompted endorsements of the layered architecture I outlined, great conversations with folk at large companies, and assertions that it can never be safe to let agents write code without human oversight and review.

Discussion about the pros and cons of vibe coding is everywhere. Most of it assumes that the answer is binary. In fact, there is a middle ground. Vibe coding has an important place, even beyond prototypes.We should embrace it *within limits*, rather than dismiss it.

#### Don’t Fight a Losing Battle

Let’s be realistic. Organizations can’t stop non-technical users from vibe coding, because it promises real benefits. It’s something to manage, not seek to eliminate.

Consider the long history of shadow IT. Excel and Access still run much of the world. IT departments couldn’t stop that, and they can’t stop coding agents today. When tools exist that can provide a quick solution to a real problem, people will use them. And they’ll find creative ways to work around restrictions. Ineffective bans lead to the worst possible result, where IT doesn’t know what’s really happening and has no way to make it safe, secure or efficient. Given the power of coding agents, the 2027 version of this is far riskier than the 2007 version — especially as those vibe coding are often executives, with the power to demand access to critical systems.

> The solution is not to pretend we can stop vibe coding. We should learn from the energy it’s unlocked, and make it safe for business users to create applications that make them more productive.

The futile battle isn’t even a worthy cause. Engineers have no right to prevent business users from creating artifacts of value, or look down on them if they do. End users often understand their workflows better than developers. We should enable, not judge and hinder. It’s our job to make new ways of producing user interfaces safe.

#### It’s All About Architecture

Fortunately, there is a solution. Sound architecture can underpin the agentic future — including user-authored apps. That architecture should grow out of the business, not out of a chatbot, as with [Anthropic’s recently announced installable Artifacts](https://claude.com/resources/articles/install-as-app). (And no, a proliferation of MCP servers is not an adequate architecture. But that’s for another blog.)

The foundation should be the business’s own data, semantics, capabilities and governance — not the tooling of a particular model vendor. AI clients should be one consumer of that architecture, not the definer of it.

Code matters less than ever; architecture every bit as much.

If every app is built from the ground up, designed by a coding agent rather than growing from a solid, consistent foundation, we get a proliferation of stacks, difficulty in putting them into production, and guaranteed security, performance and other problems. Non-technical users aren’t equipped to judge the underlying architectural choices, and even the best coding agents will [duplicate](https://www.gitclear.com/the_ai_code_quality_maintainability_gap?utm_source=chatgpt.com), [cut corners](https://debugml.github.io/cheating-agents/?utm_source=chatgpt.com) and make [poor strategic decisions](https://arxiv.org/abs/2603.27745?utm_source=chatgpt.com).

If, instead, we see vibe coding as the last mile toward the user, we can make it safe, make business users even more productive, and still sleep at night. The solution requires two elements working hand in hand:

* A **context layer** that sits below the coding agent and generated applications, providing rich, actionable, context along with guardrails. Agents should be free to do whatever they like above the context layer.
* An **application deployment platform** that enables safe application authoring and secure deployment, ensuring that applications can only access underlying systems via the context layer.

Sprawl and duplication is avoided, and value compounds.

> We don’t need to trust generated code. We need to trust the boundaries within which it runs.

#### The Problem With the Term Vibe Coding

The term “vibe coding” captures the energy of this new era, but also makes people rightly concerned about the implications. It’s imprecise, and generally associated with lack of rigor. The humans doing the vibe coding may or may not look at the code; they may or may not have the skill to do so.

**What I’m advocating is both more radical and much safer.** **Radical** in that it advocates that humans should *not* look at the generated code, and welcomes completely non-technical users to develop and even publish applications. **Safer** in that the applications can’t do arbitrary things and are consistent and extensively validated.

Users get a personal software platform for **grounded** vibe coding, while no app poses risk.

#### Grounded Vibe Coding Can Be Safe

Assertions that it can never be safe for non-technical users to use coding agents ignore software architecture and history. It’s always been possible to design layers that reduce the risks of untrusted actors above them. REST, GraphQL and other APIs have done that for decades, accompanied by security, rate limiting and other safeguards. Middleware has long mediated access to systems of record.

> The job of a context layer is to provide a surface that AI agents can do whatever they like on, safely. While the client type is novel, the need for such a layer is not.

Where infrastructure is concerned, the role of coding agents is different. They provide *augmentation*, writing the code, while developers still drive design. But no professional developer should be building UIs in 2026, and with the right architecture, they don’t need to waste time looking at the code.

> UI code is disposable. Architecture is not.

#### The Future Is Evolving, Adaptive Software

There’s a bigger opportunity here than enabling business users to create and share applications without coding.

Personal software is bigger than the concept of vibe coding. It’s not about one prompting session with occasional follow ups, but embracing ongoing change, and potentially having that change driven by machines.

> Why should applications remain fixed — or slowly versioned — artifacts at all? Why should software come out of individual vendor siloes, versus individual user need?

We’re used to developers anticipating users’ needs, designing interfaces around those assumptions, and shipping periodic updates. Users must adapt to software.

What if software could adapt to users instead? What if users could intentionally evolve it; if it could evolve itself based on user behaviour; or if it could change shape in response to momentary user needs? Think of some possibilities:

* *A briefing app that appears before a meeting*. Not a document, but an interactive and engaging app, enabling the user to drill down wherever they wished.
* *A morning briefing going beyond text*. A sales rep turns on their phone to see an interactive app built around an important deal that is in trouble, enabling them to examine the issue the customer is frustrated about and a summary of the legal objections that is holding back expansion.

This isn’t science fiction. Recent research into [generative and malleable interfaces](https://doi.org/10.1145/3706598.3713285) demonstrates interfaces that users can continuously reshape through natural language and direct manipulation. [Google Research](https://research.google/pubs/self-evolving-systems-moving-beyond-deterministic-interfaces-to-adaptive-generative-interfaces/) has explored self-evolving interfaces that can create new capabilities and reorganize themselves in real time to meet users’ changing needs. Jules White calls this [living software](https://arxiv.org/html/2408.01768v1) in a provocative paper.

The distinction between building an application and using one begins to disappear.

All this strengthens the need for architectural layering. When interfaces are continuously created and modified, human review of their code becomes impractical. Security, permissions, business semantics and access to systems of record must reside in stable, governed infrastructure beneath them.

> **The more fluid the interface, the more solid the foundation must be.**

This is where a shared context layer becomes essential. Rather than generating isolated applications, we can evolve interfaces over a common understanding of the business.

> The future isn’t thousands of individually maintained applications, each on its own stack. It’s stable business capabilities exposed through UIs that are increasingly personal, dynamic and disposable.

With [Embabel Worlds](http://worlds.embabel.com), we’re building this future. We already have the most important part, a sophisticated [context layer](https://medium.com/@springrod/a-new-layer-for-a-new-client-introducing-embabel-worlds-616ccde93533) that [works on top of everything you care about](https://medium.com/@springrod/the-graph-is-a-view-not-a-database-cypher-over-everything-with-embabel-88e1053fd20d), allowing agents to use Cypher and TypeScript to query and act, safely. We offer a productive, focused vibe coding experience on top using your coding agent of choice via MCP. And we look forward to tackling the challenges of evolving and just-in-time interfaces.
