---
name: jj
description: Use Jujutsu (jj) for local version control workflows including status, diff review, creating changes, describing commits, and conflict resolution. Use when the user mentions jj, jujutsu, revision history, commit stacks, or asks for VCS actions with jj.
---

# Jujutsu (jj) Workflow

## Quick Start

Use `jj` as the default VCS interface when available.

1. Check state:
   - `jj st`
   - `jj log -r "@"`
2. Review edits:
   - `jj diff`
3. Record intent:
   - `jj describe -m "<message>"`
4. Create a new change when needed:
   - `jj new`

## Common Commands

- Inspect working copy: `jj st`
- Show history graph: `jj log`
- Show patch: `jj diff`
- Split changes interactively: `jj split`
- Squash into parent: `jj squash`
- Abandon change: `jj abandon @`
- Resolve conflicts status: `jj resolve --list`
- Edit repo metadata safely: `jj describe -m "..."`

## Safe Defaults

- Prefer non-destructive operations first (`jj st`, `jj log`, `jj diff`).
- Before rewriting history (`jj squash`, `jj split`, `jj rebase`), confirm user intent.
- If conflicts exist, run `jj resolve --list` and present resolution options.
- Keep commit/change descriptions focused on intent and impact.

## Suggested Agent Behavior

When asked to do VCS work with jj:

1. Inspect current state with `jj st` and `jj log -r "@"`.
2. Explain planned change briefly before mutating history.
3. Execute the minimum required jj commands.
4. Re-check status and summarize resulting change IDs.

## Notes

- If `jj` is not installed, report that clearly and suggest installation first.
- If the project also has Git, prefer jj commands unless the user explicitly asks for Git.
