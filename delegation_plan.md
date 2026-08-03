# Delegation Plan — Cheap-Model Implementation

Goal: build the 17 phases in `development_plan.md` as real code, with a cheaper model doing the
mechanical implementation and Sonnet (this session) reserved for architecture judgment, review,
and the tutorial. Haiku 4.5 is the cheap-tier model available via the `Agent` tool's `model`
param.

---

## 1. Split of responsibility

| Task | Model | Why |
|---|---|---|
| Phase implementation (writing the Kotlin/Gradle files for a given phase) | **Haiku** | Each phase in `development_plan.md` already has bounded scope, exact files to touch, and an explicit "Done when" checklist — low ambiguity, good fit for a cheaper model. |
| Code review of each phase's diff before it's accepted | **Sonnet (me)** | Catch violations of the rules the spec is strict about: `domain/` must stay `android.*`-free, `GameEffect`-out discipline, no `NavController` below `TempestNavHost`, the `depth` sign convention, closed/open web wraparound. These are exactly the mistakes a cheaper model is likeliest to make under time/token pressure, and they're expensive to find later. |
| Tutorial chapter writing | **Sonnet (me)** | Needs judgment about what's teachable and why — not mechanically derivable from a diff. |
| Phase 0 (project setup) | **Sonnet (me)**, not delegated | Foundational — a mistake here (wrong min SDK, missing plugin) taxes every later phase. One-time cost, not worth delegating. |
| Phase 11 (full 4-enemy roster) | **Haiku, but split into 4 sub-delegations** (one enemy per agent call) | It's flagged in the dev plan as the largest phase already recommended to split into sub-PRs — same logic applies to delegation: one Fuseball-sized task per call, not one call for all four enemies. |
| Phase 14 (polish/feel) | **Sonnet (me)** or held back entirely | "Feels good to play" isn't a checklist item a cheap model can self-verify — needs a human or a stronger model actually playing it. |

Everything else (Phases 1–10, 12, 13, 15, 16) delegates to Haiku under the workflow below.

---

## 2. Prerequisite — git init

The project directory isn't a git repo yet (only the three doc files exist). Before delegating
any phase:

```
git init
git add spec.md development_plan.md tutorial.html
git commit -m "Docs: spec, development plan, tutorial shell"
```

This matters specifically *because* we're delegating: each delegated phase becomes a reviewable
diff instead of a blind overwrite, and a bad phase can be reverted without losing the others —
directly enabling the "one branch per phase" workflow the dev plan already recommends.

---

## 3. Per-phase delegation workflow

1. Confirm the previous phase is committed and its "Done when" checklist is true.
2. Spawn a Haiku agent (`Agent` tool, `model: "haiku"`) with a **self-contained** prompt containing:
   - The exact `development_plan.md` phase section (goal, tasks, "Done when").
   - The exact `spec.md` sections it references (e.g. Phase 6 → spec §3, §9.3, §13).
   - File paths to create/touch, and an explicit instruction to **not** touch files outside that
     phase's scope (mirrors the "one branch per phase" rule).
   - The relevant row(s) from the dev plan's own Risks table as hard constraints — e.g. for Phase
     3: "lock the `depth` convention as a comment before writing enemy/projectile code."
   - Instruction to run `./gradlew build` (and relevant tests) itself and report pass/fail, not
     just report "done."
3. Agent implements, self-verifies build/tests, reports back.
4. **I review the diff** (`git diff`) specifically against the constraints in step 2 — this is
   the step that justifies keeping a stronger model in the loop at all.
5. Accept → commit → I write that phase's tutorial chapter from the real code, flip its sidebar
   status in `tutorial.html`.
   Reject → send corrections back to the *same* agent via `SendMessage` (resumes with context)
   rather than a cold respawn.

---

## 4. Guardrails baked into every delegation prompt

- Read-only pointers to `spec.md`/`development_plan.md` as source of truth — the agent should
  quote/follow them, not re-derive architecture.
- Explicit "don't touch" boundary: only the files listed for this phase.
- The phase's exact "Done when" checklist, verbatim — that's the acceptance test, not my judgment
  call after the fact.
- A short "known failure modes" list per phase pulled from the dev plan's Risks table, since
  that table was written precisely to flag where this project is easy to get subtly wrong.

---

## 5. Decisions (confirmed)

- **Isolation:** direct in the project directory, no worktrees — git history is the safety net.
- **Kickoff:** Sonnet (me) does Phase 0 now; Phase 1 queues to Haiku immediately after, no
  per-phase greenlight needed going forward.
- **Phase 2 (navigation shell):** stays on Sonnet, added to the §1 "not delegated" row alongside
  Phase 0/11/14 — nav ownership/back-stack rules are worth getting right the first time.
