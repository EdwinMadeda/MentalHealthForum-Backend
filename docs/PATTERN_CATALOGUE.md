# PATTERN CATALOGUE

Reusable themes from the admin audit sweep and beyond. This document captures
the architectural principles that emerged during the seed-table elimination
sweep and the Model A/Model B administrative correction work. It is a living
document — future sweeps will extend it.

**Structure:**

- **Top-level themes (P0–P10)** — the overarching principles that recur
  across problem classes. Future sweeps should reference these.
- **Prune candidates** — patterns that may be sweep-specific observations,
  one-time techniques, or to-dos. Preserved here with rationale for why they
  might be pruned or kept. **The decision is deferred.** When a future sweep
  uses a prune candidate, it can be promoted. When it goes unused across
  multiple sweeps, it can be deleted with confidence.

**Why the deferral:** pruning is irreversible (the information is lost). The
criterion for pruning ("is this a theme or an observation?") requires judgment
that may change with more context. Today's prune candidate might be tomorrow's
theme. Structuring the uncertainty is more honest than pretending to have
certainty.

---

## Top-level themes

These 11 themes are the patterns most likely to apply to future structural
changes in the codebase. Each has: the theme, why it matters, an example from
the admin audit sweep, and corollaries where applicable.

### P0 — Never write "intentional" into a benchmark without the owner's confirmation

**The theme:** An observed pattern is evidence, not intent. When documenting
*why* code is shaped the way it is, distinguish between "this is what the code
does" and "this is what the owner decided."

**Why it matters:** A benchmark that records an assumption as a decision is
worse than no benchmark, because it propagates the error to every future
reader. Future readers trust the benchmark; if it lies, they act on the lie.

**Example from this sweep:** The sort-order gaps and duplicates in the original
seed data were initially labeled "intentional, load-bearing." They were
oversights. Recording them as decisions would have taught future readers to
preserve bugs.

**Corollary — ask, don't assume.** When a pattern looks deliberate, ask. When
it looks like an oversight, ask. When it looks obvious, ask anyway.

### P1 — Fat, self-describing enums are the single source of truth

**The theme:** For static, compile-time data (lookup tables, config tables,
enum-backed classifications), the code is the source of truth. Enums carry
identity, presentation, classification, and constraints. No backing table; no
seed script; no migration to forget.

**Why it matters:** If a lookup table's rows are only ever mutated by a code
deployment, it's a fat enum in disguise. Keeping it in the DB creates
split-brain source of truth — the keys live in code, the descriptions and
ordering live in DB. Adding a new key requires both a code change and a
migration, and environments drift when migrations don't run.

**Example from this sweep:** `UserAuditReasonKey` replaced the
`user_audit_reason_definitions` table. Each reason carries its own identity,
description, sort order, action type, and three constraint dimensions. Adding
a reason is adding an enum constant + one `ALTER TYPE ADD VALUE`.

**Corollary — uniform wire format.** Every enum that reaches the frontend
goes through `.toDetail()` → `{name, displayName, description}`. Uniform shape,
cheap to allocate. This is what makes "self-describing" real on the wire.

### P2 — Enum identity is the wire identity

**The theme:** An enum's `name()` is its stable identity — in the DB (as a
VARCHAR or native enum label), in the API (as a `key` in DTOs), and on the
wire. Renames are breaking; additions are safe. Retirement is a separate
mechanism.

**Why it matters:** When the same enum appears in multiple layers (DB, API,
frontend), using different identity representations (UUID in DB, name in API,
ordinal in frontend) creates translation layers and drift. Using the same
identity everywhere eliminates translation.

**Example from this sweep:** `user_audit_log.reason_key` is a native Postgres
enum type `user_audit_reason_key_enum` whose labels match `UserAuditReasonKey`
enum names exactly. The API serializes the enum name directly. The frontend
sees the same string as the DB.

### P3 — Sort order gaps and duplicates are anomalies to be fixed in the same sweep

**The theme:** Gaps and duplicates in numeric ordering fields are almost always
oversights from successive manual edits, not intentional reservations. Fix
them in the sweep that finds them.

**Why it matters:** A gap makes insertion ambiguous. A duplicate makes ordering
non-deterministic. Both are technical debt that compounds — future developers
see the anomaly and assume it's intentional (see P0), preserving the bug.

**Example from this sweep:** The original seed data had gaps
(`TEMPORARY_STEP_DOWN` at 80 instead of 60, `READY_TO_RETURN` at 70 instead of
50) and a duplicate (`SAFETY_CONCERN` and `ANONYMIZED_RETAINED` both at 50).
    All were fixed to contiguous 10-intervals within each section.

**Corollary — renumber the tail, not the fraction.** When inserting a new
entry mid-section, renumber the tail rather than using a fractional or
inconsistent interval. The whole section stays contiguous.

### P4 — Context-rich response wrappers (backend computes, frontend renders)

**The theme:** The backend computes what the frontend needs and sends it as a
complete, context-aware payload. The frontend renders it, it doesn't derive it.
This applies to availability (what actions are possible), status (what's the
current state), and next-step guidance (what the user can do next).

**Why it matters:** If the frontend has to compute business logic (which
transitions are valid, which reasons apply, which actions are available), the
logic is duplicated in two places and will drift. If the backend computes it
once and sends it, the frontend is a pure renderer.

**Example from this sweep:** `AdminUserDetailsDto.available: GroupsAndActions`
carries the current group, all assignable groups (with per-group reasons),
all available actions (with per-action reasons), and a guidance message. The
frontend renders a dropdown and a set of buttons. It doesn't compute
`isValidTransition`, doesn't look up reason sets, doesn't filter by context.

**Corollary — informational entries carry empty `validReasons`.** When an
`AssignableGroup` entry is informational (a warning, a terminal state, the
current group), `validReasons` is empty. A non-empty list would suggest the
admin could assign *to* this group, contradicting the entry's purpose.

**Corollary — parallel DTOs for parallel concepts.** When two concepts are
genuinely distinct but often used together (`AssignableGroup` for assignment,
`AvailableAction` for operations), give each its own DTO. The wrapper
(`GroupsAndActions`) is a response-shape concern, not a service-level one.
The service has two methods; the wrapper assembles them at the response layer.

**Corollary — read-only inspection endpoints.** Every computed availability
dimension gets its own read-only endpoint (`GET /groups/assignable`,
`GET /actions/available`). These let the frontend inspect what's available
without performing a mutation. Useful for testing and for the frontend's
"what can I do?" queries.

### P5 — Description is a product contract, not a code comment

**The theme:** Every `description` in an enum that reaches the frontend is
user-facing copy. It must be written for the user, not the developer. It must
not leak implementation details. It must be consistent across paired concepts.
It must be unambiguous against near-siblings.

**Why it matters:** The description is what the end user reads. It's part of
the API contract. A description that leaks vendor names ("Keycloak") or
developer jargon ("intentional" vs. "oversight") is a bug, not a cosmetic
issue.

**Example from this sweep:** `ANONYMIZED_RETAINED`'s original description said
"Account deleted in Keycloak; local data anonymized." The vendor name is a
leak. Rewritten to "Account removed; local data retained in anonymized form
for safety records."

**Corollary — describe authority, not the current holder.** "By an authorized
administrator" names the authority, not who holds it. Survives rule changes
("superadmins only" → "admins and superadmins") without a copy update.

**Corollary — length is new information, not new words.** Target 5–12 words.
Add one clause of context (why/how), not one clause of restatement (what). If
a second clause is needed to disambiguate from a sibling, add exactly one.

### P6 — Focus on outliers, not symmetry

**The theme:** When the number of items is large, focus attention on the
outliers, not on standardizing everything for the sake of symmetry.
Constraints, special cases, and customizations should exist where they're
semantically justified, not uniformly applied.

**Why it matters:** Over-constraining is worse than under-constraining. A
constraint that doesn't match the semantics forces the user to pick a
near-miss, which is worse than no constraint. Uniformity for its own sake
creates false precision.

**Example from this sweep:** 5 of 47 reasons have `validTargetGroups`
constraints; 2 have `validCurrentGroups`; 5 have `validContexts`. The rest are
unconstrained. The ratio is correct — constraints exist where the reason is
semantically tied to a specific dimension. Forcing every reason to have a
constraint would be wrong.

### P7 — Current-group and target-group constraints are distinct, and both must be checked

**The theme:** A constraint model may have multiple dimensions (current state,
target state, context, etc.). These are distinct — a constraint on one doesn't
imply a constraint on another. All relevant constraints must be checked for a
valid transition.

**Why it matters:** Using a target constraint for a reason that semantically
describes the current state is a silent bug — it accidentally works when the
sets overlap, and silently misfilters when they don't. The bug is invisible
until you add a reason where current and target don't overlap.

**Example from this sweep:** `TRUSTED_ESTABLISHED` ("Demonstrated consistent
trust over time") was originally a target constraint (`{MEMBERS_ACTIVE,
MEMBERS_TRUSTED}` on target). It's actually a current constraint — the user
must *currently be* in a trust-reflecting group. The sets happened to overlap
for the common promotions, so the bug was invisible. Reclassified to
`validCurrentGroups`.

**Corollary — overlap between reasons is a bug.** When two reasons could apply
to the same `(current, target)` transition, their constraint pairs must be
disjoint. Overlap forces the admin to choose between near-synonyms, which is a
symptom of an ambiguous reason set. Resolve by narrowing one or both
constraints. Example: `ADMIN_APPOINTMENT` (target = `ADMINISTRATORS`) vs.
`ADMIN_PROMOTION` (current = `ADMINISTRATORS`, target = `SUPER_ADMINISTRATORS`).

### P8 — Nullable constraint arguments are the honest contract for "this dimension doesn't apply"

**The theme:** When a constraint dimension is optional (the caller might not
have the data), represent absence as `null`, not as a sentinel value. Constraint
checks handle `null` explicitly: constrained reasons return `false` (invalid),
unconstrained reasons return `true` (valid).

**Why it matters:** Using empty set for "unconstrained" plus a separate flag
for "N/A" adds complexity without clarity. `null` is the standard representation
of "no value," and the semantics are clear: a constrained reason with `null`
fails closed (can't be validated), an unconstrained reason with `null` is fine.

**Example from this sweep:** `getValidReasons(actionType, currentGroup,
targetGroup, context)` accepts `null` for `currentGroup` and `targetGroup`.
When a context doesn't have one of these dimensions (revocation has neither,
reissue has target-only), the caller passes `null`. Constrained reasons are
filtered out; unconstrained reasons pass.

### P9 — Don't abstract over differences you want visible

**The theme:** When two methods look similar but their *rules differ*,
extracting a shared helper hides the difference. Abstraction is for *identical*
logic, not *similar-looking* logic. Duplicate the small logic, comment the
difference, and let the reader see both rules side by side.

**Why it matters:** A shared abstraction invites future "helpful" edits that
fix one case and silently break the other. The difference was the point — the
duplication was documentation.

**Example from this sweep:** `getActionsForPending` and `getActionsForSynced`
look similar (both toggle enable/disable). But `getActionsForSynced` checks
`isSelfModification` (self-disable blocked); `getActionsForPending` doesn't
(pending users can't be the viewer). Extracting a shared `buildEnabledToggleAction`
would hide this. The duplication is intentional.

**Corollary — validation rules are contracts with the reason set.** If the
reason set describes scenarios the validation rules forbid, one of them is
wrong. The reason set is authoritative; validation rules must permit all of
them. (Revoke case: `USER_REQUEST_REVOKE` etc. described post-verification
revocations; `isEmailVerified` forbade them. Rule was wrong; reason set was
correct.)

**Corollary — DTO names should match endpoint names.** `/groups/assignable`
returns `AssignableGroup`, not `AvailableGroup`. Align names when the
opportunity arises; IDE rename makes it mechanical.

**Corollary — discovery mirrors rules, not guards.** Availability methods
reflect the *rules* of the operation (conditions checked against data in hand)
but not the *guards* (state validations the caller already performed). Trust
the caller's state checks.

### P10 — Derived properties belong on the type they're derived from, not the caller

**The theme:** When a value is computed from an enum's identity (which context
applies, which endpoint to call, which UI section to show), the method that
computes it belongs on the enum. The caller asks "what's your X?", not "here's
your identity, let me compute your X for you."

**Why it matters:** Encapsulates the mapping in one place. Makes the mapping's
completeness a compile-time concern (exhaustive switch). Prevents duplication
when other callers need the same derivation. Keeps callers focused on their
actual job.

**Example from this sweep:** `OnboardingStage.toGroupContext()` returns the
`GroupContext` that governs which operations are available at that stage.
`getPendingInviteDetails` calls
`pendingAdminInviteResponse.getCurrentStageEnum().toGroupContext()` instead of
embedding a switch on the stage.

**Corollary — derive from the most specific state available.** "Pending" is a
*category* of stages; the stage determines which operations are valid. Deriving
context from a category instead of the specific state produces wrong results
for edge cases in the category.

**Corollary — backend logic fields and wire fields can coexist; hide the
former from the wire.** When you need a value as its raw type (for switches,
enum comparisons) but the frontend needs it as a display-ready detail object,
keep both. `@JsonIgnore` on the raw-typed field hides it from serialization
while leaving it accessible to Java code.

---

## Prune candidates

These patterns are preserved here because their reasoning was valid at the
time, but they may be sweep-specific observations, one-time techniques, or
to-dos rather than overarching themes. **The decision to prune is deferred.**

When a future sweep uses a prune candidate, promote it to top-level. When a
prune candidate goes unused across multiple sweeps, delete it with confidence.

### Prune candidate — P5: Leaf DTOs are named only at construction/consumption

**Original:** `UserAuditReasonDefinitionDto` is embedded inside five wrapper
types, but none of them name it in their signatures. Removing a leaf field was
a 4-file change regardless of the fact that 10 endpoints embed it.

**Why it might be pruned:** This is an observation about the current wrapper
design, not a recurring theme. A future subsystem might have a different
structure. The "benchmark" (endpoint count is irrelevant; files that name the
type matters) is a property of *this* design, not a general principle.

**Why it might be kept:** If a future sweep has a similar wrapper design, the
observation applies. It's a useful reminder that wrapper design controls blast
radius.

**Proposed:** prune unless a future sweep has a similar structure.

### Prune candidate — P6: DB native enums are the second source of truth

**Original:** Drift between Java enum constants and DB enum labels fails
loudly at the boundary (insert/read time). A startup verifier
(`AuditEnumSchemaVerifier`) is deferred.

**Why it might be pruned:** This is a *decision* about how to handle drift,
captured in D6 (the deferred verifier item). Re-expressing it as a "pattern"
duplicates the deferred item.

**Why it might be kept:** The "fail loudly at the boundary" principle is real
and applies beyond this sweep. But it's a consequence of using native DB enums,
not a pattern in its own right.

**Proposed:** prune (decision preserved in D6).

### Prune candidate — P7: Validators that are pure-enum become synchronous

**Original:** `validateReasonMatchesAction` converted from `Mono<Void>` to
`void` (throwing directly). The reactive wrapper was a seed-table artifact.

**Why it might be pruned:** A one-time technique applied to one method.
"Remove reactive wrappers when the async dependency is gone" is a specific
refactor, not a theme.

**Why it might be kept:** If future sweeps regularly remove async dependencies,
this becomes a recurring pattern.

**Proposed:** prune unless async-removal becomes a recurring task.

### Prune candidate — P8: Batch-fetch elimination is the payoff

**Original:** `enrichedHistoryWithBatchData` collapsed from `Mono.zip(usersMap,
reasonsMap)` to `usersMap.map(...)`. `EnrichedHistoryData` from 4 fields to 3.

**Why it might be pruned:** Specific to one method. The theme (eliminate N+1 /
batch fetches) is real but P8 is about a specific case.

**Why it might be kept:** N+1 elimination is a recurring concern in any
read-heavy system.

**Proposed:** prune (the theme is generic; P8 is the specific case).

### Prune candidate — P9: Input DTOs mirror the storage type

**Original:** `GroupChange`, `EnabledChange`, `ReissueInvitationRequest`,
`RevokeInvitationRequest` flipped `UUID reasonDefinitionId` →
`UserAuditReasonKey reasonKey`.

**Why it might be pruned:** Specific to reason keys. The theme (input types
should match storage types) is real but narrow.

**Why it might be kept:** If future sweeps change storage types, the input
DTOs must follow.

**Proposed:** prune unless storage-type changes recur.

### Prune candidate — P10: Pre-filtering in-memory replaces SQL-side filtering

**Original:** `getMatchingReasons.apply(targetGroup)` replaces the old
`findByActionTypeAndIsActiveTrueOrderBySortOrderAsc(group)` call.

**Why it might be pruned:** Specific to `getMatchingReasons`. The theme
(in-memory filtering is faster than DB filtering for static data) is real but
narrow.

**Why it might be kept:** If future sweeps move static data into enums,
in-memory filtering becomes the standard approach.

**Proposed:** prune (subsumed by P1's "fat enum" theme).

### Prune candidate — P11: `EnumDetailResponse` is the uniform enum wire format

**Original:** Every enum that reaches the frontend goes through `.toDetail()`
→ `{name, displayName, description}`. Uniform shape, `@SuperBuilder`, cheap
to allocate.

**Why it might be pruned:** Specific to the `EnumDetailResponse` class in this
codebase. Already captured by P1's "fat enums" theme + the "uniform wire
format" corollary.

**Why it might be kept:** If future sweeps introduce different enum wire
formats, uniformity is worth preserving.

**Proposed:** prune (subsumed by P1's corollary).

### Prune candidate — P12: The condiments principle (pending analysis)

**Original:** Rich responses are correct when they remove a frontend decision.
Three redundancy candidates identified, pending field-by-field analysis.

**Why it might be pruned:** A to-do, not a pattern. The analysis was never
completed.

**Why it might be kept:** If future sweeps analyze response richness, this is
the starting point.

**Proposed:** prune (subsumed by P4's theme; complete the analysis if needed,
then extract a pattern if one emerges).

### Prune candidate — P14: `validTargetGroups` and context constraints are separate concerns

**Original:** `validTargetGroups` constrains *which target group*; context
constraints constrain *which operation*. They're distinct dimensions.

**Why it might be pruned:** Specific to `UserAuditReasonKey`'s two constraint
dimensions. Already captured by P17 ("constraint dimensions are distinct").

**Why it might be kept:** If future sweeps have multiple constraint dimensions,
the separation is worth preserving.

**Proposed:** prune (subsumed by P17).

### Prune candidate — P15: Description length = new information, not new words

**Original:** Target 5–12 words. Include one clause of *context* (why/how),
not *restatement* (what).

**Why it might be pruned:** Specific to description writing in this enum.
Already captured by P13's corollary ("length is new information, not new
words").

**Why it might be kept:** If future sweeps have user-facing copy, the length
guideline is useful.

**Proposed:** prune (subsumed by P13's corollary).

### Prune candidate — P17a: Overlapping constraint pairs between reasons must be disjoint

**Original:** When two reasons could apply to the same transition, their
constraint pairs must be disjoint. Overlap is a symptom of ambiguity.

**Why it might be pruned:** Specific application of P17. Already captured by
P17's "overlap between reasons is a bug" corollary.

**Why it might be kept:** If future constraint models have complex overlap
issues, a dedicated pattern may be useful.

**Proposed:** prune (subsumed by P17's corollary).

### Prune candidate — P19: `validReasons` belongs to assignment options, not informational entries

**Original:** `AssignableGroup` serves two roles (assignment vs. informational).
For informational entries, `validReasons` is empty.

**Why it might be pruned:** Specific to `AssignableGroup`'s two roles. Already
captured by P4's "informational entries carry empty validReasons" corollary.

**Why it might be kept:** If future sweeps have similar dual-role DTOs, the
principle applies.

**Proposed:** prune (subsumed by P4's corollary).

### Prune candidate — P20: Parallel DTOs for parallel concepts

**Original:** Distinct concepts get distinct DTOs, not one overloaded DTO.
`GroupsAndActions` wraps them at the response layer.

**Why it might be pruned:** Specific to `AssignableGroup` + `AvailableAction`.
Already captured by P4's "parallel DTOs" corollary.

**Why it might be kept:** The theme (distinct concepts get distinct shapes) is
general and applies wherever multiple availability dimensions exist.

**Proposed:** prune (subsumed by P4's corollary).

### Prune candidate — P21: Availability mirrors rules, not guards

**Original:** Discovery methods reflect the *rules* of the operation (checked
against data in hand) but not the *guards* (state validations the caller
already performed).

**Why it might be pruned:** Specific to availability models. Already captured
by P22's "discovery mirrors rules, not guards" corollary.

**Why it might be kept:** The theme (discovery doesn't duplicate validation)
is general and applies to any availability/discovery layer.

**Proposed:** prune (subsumed by P22's corollary).

### Prune candidate — Wording principle: describe authority, not the current holder

**Original:** "By an authorized administrator" names the authority, not who
holds it.

**Why it might be pruned:** Specific to reason descriptions. Already captured
by P13's corollary.

**Why it might be kept:** The principle applies to any user-facing copy that
references a permission gate.

**Proposed:** prune (subsumed by P13's corollary).

---

## The sweep log

This section tracks which patterns came from which sweep. Future sweeps will
add their own patterns, and the log will grow.

### Sweep 1 — Seed-table elimination (admin audit reasons)

**Duration:** Multi-week sweep covering:
- Migration from `user_audit_reason_definitions` table to `UserAuditReasonKey`
  enum.
- Model A (relabeled transitions via standard endpoint).
- Model B (administrative correction endpoint).
- Availability model (`AssignableGroup` + `AvailableAction` + `GroupsAndActions`).
- Rule 5.5 (revocation verification status irrelevant).
- Rule 8 (administrative correction).

**Patterns that emerged:** P0–P23 (the original 24, before pruning).

**Decisions made:**
- Fat enums as the source of truth for static data.
- Constraint dimensions (action, current group, target group, context) as
  distinct checks.
- Availability models that compute what's possible, so the frontend renders.
- Model A (relabeled transitions) for any admin; Model B (hierarchy bypass)
  for superadmins only.
- Appeals are deliberately absent; `ACTION_REVERSED` captures the outcome.

**Deferred items:** See `ADMIN_AUDIT_ARCHITECTURE.md` § 7.

### Sweep 2 — (Future)

**Placeholder.** When the next sweep happens (moderation, content reports, or
flagging), add its patterns here and re-evaluate the prune candidates.

---

*End of document.*