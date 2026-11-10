# JVEngine

**The Jazari–Vinci Prototyping Engine** — a planned, privacy-first tool for taking an invention from an initial idea through design, prototyping, and patent-document preparation.

> **Status:** Product concept. The platform, implementation stack, and feature scope have not yet been finalized.
>
> **domain:** [jvengine.com](https://dash.cloudflare.com/ac7d978f9c19c152b3f191bc2597e533/jvengine.com)

## Product direction

JVEngine is envisioned as a personal engineering companion. It helps makers organize projects, explore designs, and prepare useful documentation while learning from the user's own project history over time.

The guiding principles are:

- **Keep ideas private by default.** Store projects and their knowledge base locally. Do not send project data to a cloud AI provider unless the user chooses that feature.
- **Keep creative work uninterrupted.** Do not show ads while users are creating, editing, generating content, or preparing patent documents.
- **Make AI optional.** Support useful on-device assistance, with the option to connect a cloud provider for tasks that benefit from it.

## Proposed capabilities

- **Project workspace:** Organize invention concepts, notes, materials, dimensions, tools, techniques, and design iterations.
- **Personal knowledge base:** Index project notes locally so future answers can use relevant details from the user's past work. Users should be able to understand and manage what the app has learned.
- **AI assistance:** Use local models for private, routine tasks. Offer a per-project choice to use a connected cloud model for more demanding tasks.
- **Bring your own key:** Let users connect supported AI providers with credentials stored in the device's secure storage and sent directly to the selected provider.
- **Design-to-documentation workflow:** Help turn project details into design outputs and patent-document drafts. These drafts are assistance, not legal advice or a guarantee of patentability.
- **Responsive generation:** Stream longer answers where possible and retrieve only relevant project context to keep responses focused.

## Privacy and trust

Local project storage and retrieval are the default direction. Cloud AI, if implemented, must be opt-in and limited to the information needed for the requested task; the complete project library should not be sent by default. Explain data flows before users connect a provider, and provide controls to inspect and remove stored project knowledge.

## Business and product experience

The proposal favors non-intrusive monetization: small banner placements on passive screens and clearly labeled sponsored items in a template gallery. Ads should never appear during active project work or on patent-drafting and export screens. A one-time ad-removal purchase is a proposed option; pricing and availability remain undecided.

Update notices should be polite and non-blocking, with urgent update flows reserved for critical security fixes. Exact update mechanisms depend on the target platforms.

## Suggested exploration roadmap

1. **Validate the foundation:** Choose an initial platform and test whether on-device project search and embeddings are fast enough for a useful prototype.
2. **Design the project experience:** Sketch the project workspace and a transparent “AI Memory” view that explains what has been indexed.
3. **Prototype retrieval:** Demonstrate local search over a user's project notes and use only the most relevant results in an AI response.
4. **Evaluate AI choices:** Compare local models with optional provider integrations, including secure key storage and clear per-project controls.
5. **Build the workflow:** Develop project templates, design assistance, and patent-document drafting only after validating the core experience.

## Name

**JVEngine** stands for **Jazari–Vinci Engine**. Use the full name or tagline in product materials to make the intended meaning clear.

## Current status

This repository currently contains the product direction only. Platform selection, technical architecture, supported providers, monetization details, and implementation milestones still need validation.
