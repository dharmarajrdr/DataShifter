# Beetel AI Assistant

**Beetel AI** is DataShifter's built-in AI assistant for inspecting schemas, planning and building pipelines or workflows, and running guided actions.

## Key Capabilities

- **Schema Inspection & Diffs**: Inspect source and target schemas and review schema differences (`BeetelSchemaDiffModal`) before applying changes.
- **Pipeline & Workflow Generation**: Describe your desired data flow in natural language; Beetel generates structured execution plans (`BeetelPlanCard`) and pipeline specifications (`BeetelPipelineSpecCard`).
- **Guided Actions**: Execute validated actions directly from the chat workspace.
- **Session Management**: Switch between conversation sessions in the sidebar (`BeetelSessionSidebar`), or share sessions with teammates (`BeetelShareModal`).

## Workspace Modes

Beetel AI can be used in multiple layouts depending on your workflow:

- **Docked Button & Drawer**: Quick access from anywhere in the app (`BeetelDockedButton`, `BeetelDrawerPanel`).
- **Split Panel**: Side-by-side view alongside your pipeline or workflow canvas (`BeetelSplitPanel`).
- **Full Chat Workspace**: Dedicated workspace for multi-step planning and schema analysis (`BeetelChatWorkspace`).

## Supported AI Models & API Keys

Manage your AI provider keys in **AI Key Manager** (`AiKeyManagerSection`). Supported Groq models include:

- `openai/gpt-oss-120b`
- `openai/gpt-oss-20b`
- `qwen/qwen3.8-27b`
- `llama-3.3-70b-versatile`
- `llama-3.1-8b-instant`

Each key displays its live status:

| Status | Meaning |
| --- | --- |
| **Active** | Ready for requests |
| **Cooldown (Rate Limited)** | Temporarily throttled; will recover automatically |
| **Invalid / Expired** | Key rejected by provider; replace or update |
| **Failed** | Request failed; check key permissions or quota |

## Visual Preview

See how the Beetel AI Assistant workspace helps you inspect schemas and build pipelines in the following screenshot:

![Screenshot: Beetel AI Assistant workspace](/docs/images/beetel-ai.png)
