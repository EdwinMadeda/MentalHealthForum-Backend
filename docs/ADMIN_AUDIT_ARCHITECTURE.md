# Architecture Notes — Seed-Table Elimination Sweep and Beyond

**This doc covers the architecture and reasoning of the admin audit system.**
For related docs:
- **Rules reference** (what's allowed, what's blocked): `SystemsRulesAndDefinitions.md`
- **Testing checklists**: `TESTING_ADMIN_AUDIT.md`
- **Reason list** (authoritative source): `UserAuditReasonKey` enum
- **Availability model types**: `AssignableGroup`, `AvailableAction`, `GroupsAndActions` (Javadocs)

---

This document captures the architectural decisions made during the sweep...

This document captures the architectural decisions made during the sweep that
moved predefined audit reasons out of a database seed table
(`user_audit_reason_definitions`) and into a self-describing Java enum
(`UserAuditReasonKey`). It also records the patterns that emerged during the
sweep, so they can be reused for the same class of refactor elsewhere in the
codebase.

The document is deliberately verbose. It exists to survive the conversation
that produced it — so a future reader (or a future you, six months from now)
can understand *why* the code looks the way it does, not just *what* it does.

---

## 1. The seed-table antipattern

### What it looked like

A table called `user_audit_reason_definitions` with:

- A UUID primary key
- A unique `key` column constrained to match `UserAuditReasonKey` enum names
- A `description` column with the human-facing copy
- A `sort_order` column
- An `is_active` flag
- `created_at` and `updated_at` timestamps
- An `action_type` column constrained to match `UserAuditAction`
- Triggers and indexes for search, uniqueness, and audit

### Why it was toxic

1. **Split-brain source of truth.** The keys lived in a Java enum; the copy
   and ordering lived in a database table. If a developer added a new key in
   Java but forgot the migration, queries returned empty and the UI broke in
   environments where the seed had not run.

2. **Artificial query overhead.** Reading audit history required a batch
   fetch of reason definitions (`findAuditReasonDefinitionByIds`) and a
   `Mono.zip` to stitch descriptions back onto log rows. Every history read
   paid the cost of a second query for text that never changes.

3. **False extensibility.** The `is_active` flag implied an admin could
   disable a reason without a deploy. In practice nothing in the application
   did that — the flag was always `true`, and toggling it would have required
   backend code to handle the new behavior anyway.

4. **Deployment friction.** Every environment needed the seed script. Adding
   a key meant updating the enum, writing a migration, and hoping nothing
   forgot to run it. The migration is not part of the feature; it's a
   side-effect of the wrong storage model.

### What replaced it

A single enum — `UserAuditReasonKey` — carrying identity, presentation
(`description`, `sortOrder`), classification (`actionType`), and three
constraint dimensions (`validCurrentGroups`, `validTargetGroups`,
`validContexts`). The Postgres enum type `user_audit_reason_key_enum` still
exists (so `user_audit_log.reason_key` can be a typed column), but it carries
only the label set. Description and ordering live exclusively in Java.

When a reason is added:

- Add the enum constant.
- Run `ALTER TYPE user_audit_reason_key_enum ADD VALUE 'NEW_KEY';`.
- No seed script; no description migration; no ordering migration.

---

## 2. The `UserAuditReasonKey` model

### Fields

| Field | Purpose | Storage |
|---|---|---|
| `actionType` | Which `UserAuditAction` this reason belongs to | Java |
| `description` | Human-facing copy — user-visible via the API | Java |
| `sortOrder` | Display order within the action group (10-interval, contiguous) | Java |
| `validCurrentGroups` | Optional constraint on the user's *current* group | Java |
| `validTargetGroups` | Optional constraint on the user's *target* group | Java |
| `validContexts` | Optional constraint on the operation context | Java |

### The three constraint dimensions

**`validCurrentGroups`** constrains the group the user is *leaving*. Use it
when the reason describes the user's *history* — their demonstrated state.
Example: "Demonstrated consistent trust over time" only applies to users
currently in `MEMBERS_ACTIVE` or `MEMBERS_TRUSTED`, because that's where trust
has been established. It does *not* apply to a `MEMBERS_NEW` user being
promoted to `MEMBERS_ACTIVE` — they haven't demonstrated anything yet.

**`validTargetGroups`** constrains the group the user is *moving to*. Use it
when the reason describes the *destination's requirements*. Example: "Verified
professional credentials" only applies when promoting *into*
`MODERATORS_PROFESSIONAL`. The current group doesn't matter.

**`validContexts`** constrains the *operation*. Use it when the reason is only
meaningful at a specific lifecycle stage. Example: "Pending user moved between
onboarding tracks" is meaningless for a synced user, so it's constrained to
`{PENDING}`.

**All three checks must pass.** A reason with a current constraint, a target
constraint, and a context constraint is only valid when *all three* match the
actual call. Empty set on any dimension = no constraint.

### Nullable dimension arguments

`getValidReasons(actionType, currentGroup, targetGroup, context)` accepts
`null` for `currentGroup` and `targetGroup`. The semantics are:

- If the reason has a constraint on that dimension and the caller passes
  `null`, the reason is **invalid** (filtered out).
- If the reason has no constraint on that dimension, `null` is fine.

This is deliberate: a constrained reason with a missing dimension cannot be
validated, so it fails closed. Passing `null` when you *do* have a value is a
bug — pass the actual value.

**Which contexts pass what:**

| Context | `currentGroup` | `targetGroup` | Reason |
|---|---|---|---|
| `CREATE` | n/a (no groups path) | n/a | No group change |
| `REISSUE` | `null` (not computed at validation time) | `request.group()` | Reissue reasons have no current constraint |
| `PENDING` | Pending user's current group | Target group | Available at the point of dropdown build |
| `SYNCED` | Synced user's current group | Target group | Available at the point of dropdown build |
| `REVOKE` | `null` | `null` | Revocation has no groups |

## 2a. The availability model

The admin's "what can I do with this user?" question is answered by two
parallel dimensions, wrapped in `GroupsAndActions`:

- **`AssignableGroup`** — groups the admin can assign the user to. Each entry
  carries the target group (with path, display name, description), whether
  it's the current group, the recommended action
  (`PROMOTE`/`DEMOTE`/`CORRECT`/`SAME`), the expected audit action,
  pre-filtered valid reasons, and an optional warning.
- **`AvailableAction`** — non-group operations: enable, disable, revoke. Each
  entry carries the action type and pre-filtered valid reasons. Only
  currently-applicable actions are included (no "unavailable with warning"
  entries — see P19's corollary on `validReasons`).

Both are surfaced via:
- **Response DTOs** (`AdminUserDetailsDto.available`, `OperationResponse.available`)
- **Read-only inspection endpoints** (`GET /groups/assignable`,
  `GET /actions/available`) — see P20 corollary.

**Context derivation:** when a response is built for a pending user, the
`GroupContext` is derived from `OnboardingStage.toGroupContext()`, not
hardcoded. `AWAITING_VERIFICATION` users get `REISSUE` context (they can only
be reissued or revoked); other pending stages get `PENDING` context (full
management applies). See P23.

---

## 3. The three-way separation: action vs. current group vs. target group vs. context

Four concepts that look similar and are routinely confused:

| Concept | What it constrains | Where it's enforced |
|---|---|---|
| **Action type** | Which reason category a reason belongs to | `reasonKey.getActionType() == expectedAction` |
| **Current group** | Which group the user is *leaving* | `reasonKey.isValidForCurrentGroup(currentGroup)` |
| **Target group** | Which group the user is *moving to* | `reasonKey.isValidForTargetGroup(targetGroup)` |
| **Context** | Which operation the reason is used in | `reasonKey.isValidForContext(context)` |

A reason must pass all four checks to be valid for a transition. Each
constraint has a distinct purpose:

- **Action type** distinguishes "why did this happen" categories. A
  `PROMOTED` reason cannot be used for a `DEMOTED` action, even if the target
  group is the same.
- **Current group** captures historical state. "Demonstrated consistent trust"
  is about what the user *has been*, not what they're *becoming*.
- **Target group** captures destination requirements. "Professional
  credentials" is about what the *target tier* requires.
- **Context** captures lifecycle stage. "Pending track changed" is meaningful
  in the lobby, not after onboarding.

**Common mistake:** using a target constraint for a reason that semantically
describes the current state. This accidentally works when current and target
sets overlap, and silently misfilters when they don't. See P17.

---

## 4. Two-document model: Community Guidelines vs. Code of Conduct

The forum uses two distinct documents, both currently WIP:

### Community Guidelines (member-facing)

- Tone: warm, direct, second person.
- Content: how we treat each other. Behavioral expectations, not enforcement.
- Audience: members, especially those in vulnerable states.
- Structure: numbered principles with brief explanations.
- No severity tiers, no due process, no legal framing.

### Code of Conduct (enforcement-facing)

- Tone: formal, precise, third person.
- Content: how violations are classified and enforced. Severity levels,
  enforcement actions, documentation requirements.
- Audience: moderators and administrators.
- Structure: numbered sections with cross-references, severity table,
  appeal clause (if applicable — see § 5).
- Invoked when a Guidelines breach reaches a formal decision point.

### Why both, not one

A mental health forum needs both tones. Merging them produces a document that
is either too legalistic for the vulnerable member or too soft for the
enforcement team. The two documents serve different readers.

### How the reason set reflects the distinction

| Reason key | Document referenced |
|---|---|
| `POLICY_VIOLATION` (DEMOTED) | Community Guidelines |
| `CODE_OF_CONDUCT_VIOLATION` (DEMOTED) | Code of Conduct |
| `POLICY_VIOLATION_INVITE` (INVITE_REVOKED) | Community Guidelines (lobby users have not agreed to the Code) |

This distinction is why the reasons exist as separate keys. Merging the
documents would require merging the reasons, which would lose the enforcement
nuance.

### Storage and serving

The documents are stored as Markdown in `src/main/resources/docs/` and served
via a controller endpoint (`GET /api/docs/{slug}`). This is Option B from the
original analysis: classpath resource plus controller.

Alternatives considered:

- **Static resource (src/main/resources/static/docs/)** — rejected: static
  resources are for CSS/JS/images, not documents that need a stable API
  contract.
- **Database-backed** — rejected: reintroduces the seed-table antipattern we
  just eliminated. The right time for a DB-backed document is when admins need
  to edit without a deploy; not now.

**Rendering:** the backend serves raw Markdown (`text/markdown; charset=utf-8`)
or rendered HTML (via `commonmark-java`). This decision is deferred to
frontend-build time. Both options are viable; the frontend's preference
determines which is implemented.

**Document references in reason descriptions:** the enum does not carry a
`documentUrl` field. The reason description says "Violated community
guidelines" — the frontend decides whether to render that as a link to the
relevant document. HATEOAS-style links in an enum are the wrong shape; links
belong in the response wrapper, not the domain enum.

### Where the documents live

Both documents are drafted in `docs/`:

- `docs/community-guidelines.md` — member-facing document, WIP with 3 placeholders.
- `docs/code-of-conduct.md` — enforcement-facing document, WIP with 3 placeholders.

Placeholders mark sections that depend on subsystems not yet built
(content reports, moderation actions, moderator flagging). When those
subsystems are built, the placeholders are resolved in place — the documents
are edited, not rewritten.

---

## 5. Appeals are deliberately absent

This forum does not have a formal appeal system. Users may contact
administrators to contest an action; a moderator who was not involved in the
original decision reviews it manually. There is no appeal workflow, no formal
filing step, no due-process UI.

### Why not

1. **The audit log already supports the evidence.** Every action carries a
   reason key, a custom reason, a performer, and a timestamp. A moderator can
   look at the log and decide manually. The appeal process would be a UI around
   data that's already there.

2. **Appeals add a second workflow that must stay in sync with the first.**
   Every new reason key, every change to enforcement, would need a matching
   change to the appeal process. Two sources of truth for "what counts as a
   valid enforcement action."

3. **"Court hearing" tone is a real concern.** An appeal system implies due
   process, which implies legal-like procedures, which implies a tone that's
   wrong for a mental health forum.

4. **The escape hatch is already there.** If a moderator makes a mistake, an
   admin can reverse it manually. The audit log preserves both the original
   action and the reversal.

### What exists instead

- `ACTION_REVERSED` (ENABLED) — logged when a prior action is reversed after
  review. This is the outcome, not the process.
- Manual review is expected to happen; it's just not formalized into a
  workflow.

If a real need emerges, an appeal system can be added later. The reason set
already covers the *outcome* (`ACTION_REVERSED`), which is the important part
for the audit trail.

---

## 6. Pattern catalogue (P0–P19)

These patterns emerged during the sweep. They are reusable for the same class
of refactor elsewhere in the codebase.

### P0 — Never write "intentional" into a benchmark without the owner's confirmation

An observed pattern is evidence, not intent. The benchmark documents *decisions*,
and only the owner makes decisions. When a pattern looks deliberate, ask. When
it looks like an oversight, ask. When it looks obvious, ask anyway. A benchmark
that records an assumption as a decision is worse than no benchmark, because it
propagates the error to every future reader.

### P1 — Fat, self-describing enums are the single source of truth

Enums carry identity (`name()`), classification (`actionType`,
`validCurrentGroups`, `validTargetGroups`, `validContexts`), presentation
(`description`, `sortOrder`, `displayName`), and a uniform `toDetail()` /
`toDto()` projection. No backing table, no seed script, no migration to forget.

**Rule:** if a lookup table's rows are only ever mutated by a code deployment,
it's a fat enum in disguise. Inline it.

### P2 — Enum identity is the wire identity

The enum's `name()` is what goes to the DB (as VARCHAR or native enum label)
and what goes to the frontend (as `key` in DTOs). Renames are breaking;
additions are safe. Retirement is deferred (no mechanism yet; current posture
is "crash loudly on drift").

### P3 — Sort order gaps and duplicates are anomalies to be fixed in the same sweep

Renumber each section contiguously at 10-intervals. When inserting a new entry
mid-section, renumber the tail rather than using a fractional or inconsistent
interval — the whole section stays contiguous, every value is a multiple of
10, and no value is skipped. A duplicate sort value is never acceptable.

The only legitimate reason for a non-contiguous sort order is a documented,
owner-confirmed reservation for a future insertion point — not "it looks that
way in the DB."

### P4 — Context-rich response wrappers

Wrappers (`OperationResponse<T>`, `AdminUserDetailsDto<T>`, `AssignableGroup`,
`UserAuditReasonDefinitionGroupedDto`) carry backend-computed state the
frontend can't derive: available next-step groups, warnings, guidelines,
reason pre-filters.

Richness earns its weight when it removes a decision from the client. It's
dead weight when it duplicates a scalar the client already has.

### P5 — Leaf DTOs are named only at construction/consumption, never in wrappers

`UserAuditReasonDefinitionDto` is embedded inside five wrapper types, but none
of them name it in their signatures. The controller never names it. Removing a
leaf field was a 4-file change regardless of the fact that 10 endpoints embed
it.

**Benchmark:** the wrapper design means endpoint count is irrelevant; only
"files that name the type" matters, and that number is deliberately small.

### P6 — DB native enums are the second source of truth

Drift between Java enum constants and DB enum labels fails loudly at the
boundary (insert/read time), which is the correct posture given no automated
tests. A startup verifier (`AuditEnumSchemaVerifier`) is deferred — not
because it's wrong, but because the audit enums are not the only types with
this concern, and building a one-off verifier for them would set a precedent
that doesn't generalize. If drift becomes a recurring failure mode, address it
in a dedicated cross-cutting sweep.

### P7 — Validators that are pure-enum become synchronous

`validateReasonMatchesAction` converted from `Mono<Void>` to `void` (throwing
`ApiException` directly). The reactive wrapper was a seed-table artifact — it
existed because the old version did `auditReasonDefinitionRepository.findById(...)`.

**Rule:** keeping a reactive wrapper after removing the async dependency is
the same antipattern we're removing elsewhere. The compiler is the verifier:
any remaining `.then(...)` call site fails to compile, which is the loud
failure we want.

### P8 — Batch-fetch elimination is the payoff

`enrichedHistoryWithBatchData` collapsed from `Mono.zip(usersMap, reasonsMap)`
to `usersMap.map(...)`. `EnrichedHistoryData` from 4 fields to 3. `reasonIds`
+ `findAuditReasonDefinitionByIds` + `defaultIfEmpty(Map.of())` + map stitching
  — all gone.

**Rule:** when a wrapper record carries a `Map<UUID, DefinitionDto>` field and
the only producer of that map is a batch-fetch of a lookup table, the entire
chain is the target.

### P9 — Input DTOs mirror the storage type

`GroupChange`, `EnabledChange`, `ReissueInvitationRequest`,
`RevokeInvitationRequest` all flipped `UUID reasonDefinitionId` →
`UserAuditReasonKey reasonKey`. The request record's type now *is* the entity's
type — no translation layer, no `reasonDefinitionRepository.findById()` at
validation time.

**Rule:** when the write path's input DTO and the entity disagree on type, the
DTO is holding a legacy identity that should be replaced.

### P10 — Pre-filtering in-memory replaces SQL-side filtering

`getMatchingReasons.apply(targetGroup)` replaces the old
`findByActionTypeAndIsActiveTrueOrderBySortOrderAsc(group)` call. The
`AssignableGroup.validReasons` list is now populated from an in-memory stream at
construction time.

### P11 — `EnumDetailResponse` is the uniform enum wire format

Every enum that reaches the frontend goes through `.toDetail()` →
`{name, displayName, description}`. Uniform shape, `@SuperBuilder`, cheap to
allocate.

### P12 — The condiments principle (pending analysis)

Rich responses are correct when they remove a frontend decision. Three concrete
redundancy candidates identified, pending field-by-field analysis:

1. `AssignableGroup.expectedAuditAction` vs `AssignableGroup.validReasons[].actionType`
2. `UserHistoryEntry.suggestedReason.actionType` vs `UserHistoryEntry.action`
3. `AdminUserDetailsDto.currentGroup` vs `assignableGroups[].isCurrent`

### P13 — Description is a product contract, not a code comment

Every `description` in a fat enum that reaches the frontend is user-facing copy.
It must be written for the user, not the developer. It must not leak
implementation details (vendor names, internal system names, DB column names).
It must be consistent across paired concepts (disable/enable, suspend/lift).
It must be unambiguous against near-siblings.

### P14 — `validTargetGroups` and context constraints are separate concerns

`validTargetGroups` constrains *which target group* a reason can be used for.
Context constraints (pending vs. synced) are a *separate* dimension, enforced
by the caller (`validateAuditReasons` based on `GroupContext`), not encoded in
the enum.

Do not add `Set<GroupContext>` to the enum's `validTargetGroups` field. They
are distinct dimensions, both of which must be checked.

### P15 — Description length = new information, not new words

Target 5–12 words. Include one clause of *context* (why/how), not one clause
of *restatement* (what). If the description can be shortened without losing
information, shorten it. If it needs a second clause to disambiguate from a
sibling, add exactly one.

### P16 — Focus on outliers, not symmetry

When the number of items is large, focus attention on the outliers, not on
standardizing everything for the sake of symmetry. 5 of 47 reasons have
`validTargetGroups` constraints; 2 have `validCurrentGroups` constraints; 5 have
`validContexts` constraints. That ratio is correct: constraints exist where the
reason is semantically tied to a specific dimension. Over-constraining is worse
than under-constraining.

### P17 — Current-group and target-group constraints are distinct, and both must be checked

`validCurrentGroups` constrains the group a user is *leaving* (their history,
their demonstrated role). `validTargetGroups` constrains the group they're
*moving to* (the destination's requirements). A reason may be constrained by
one, both, or neither. Both checks must pass for the reason to be valid for a
transition.

**Using a target constraint for a reason that semantically describes the
current state is a silent bug** — it accidentally works when current and target
sets overlap, and silently misfilters when they don't. The reclassification of
`TRUSTED_ESTABLISHED` and `PEER_SUPPORT_EXCELLENCE` from target to current
during the sweep was a semantic fix, not a refactor.

### P17a — Overlapping constraint pairs between reasons must be disjoint

When two reasons could apply to the same transition, their
`(current, target)` constraint pairs must be disjoint. Overlap forces the admin
to choose between near-synonyms, which is a symptom of an ambiguous reason set.

**Resolve by narrowing one or both constraints** so each transition maps to
exactly one reason. Example: `ADMIN_APPOINTMENT` targets only `ADMINISTRATORS`;
`ADMIN_PROMOTION` is `ADMINISTRATORS → SUPER_ADMINISTRATORS`. Disjoint on
target.

### P18 — Nullable constraint arguments are the honest contract for "this dimension doesn't apply"

Passing `null` for `currentGroup` or `targetGroup` means "this caller doesn't
have this dimension available." The constraint check methods handle `null`
explicitly: constrained reasons return `false` (invalid), unconstrained reasons
return `true` (valid).

The alternative — empty set for "unconstrained," plus a separate flag for
"N/A" — adds complexity without clarity. The `null`-returns-`false` semantics
is what makes a constrained reason fail loudly when the caller forgot to supply
a dimension, rather than passing silently.

### P19 — `validReasons` belongs to assignment options, not to informational entries

`AssignableGroup` serves two roles: (a) a real group the admin can assign *to*
(has `validReasons` because it's a target), and (b) an informational entry
(current group shown for context, correction warning, terminal-state marker).

For role (b), `validReasons` must be empty — because there is no assignment to
justify. Passing a non-empty list here is a subtle lie: it suggests the admin
could assign *to* this group, which contradicts the entry's purpose.

Two examples in the codebase:

- `needsCorrection` block in `getGroupsForPendingOperation` — the current
  (invalid) group is shown with a warning; `validReasons = List.of()`.
- `getGroupsForRevoke` — revocation is a terminal action; `validReasons =
  List.of()`.

### Wording principle — describe authority, not the current holder

When a description says "by an authorized administrator," it names the
*authority* without naming *who currently holds it*. This survives rule changes
("superadmins only" → "admins and superadmins") without a copy update.

Apply to any future reason that references a permission gate.

### P20 — Parallel DTOs for parallel concepts

When two concepts are genuinely distinct but often used together, give each
its own DTO rather than overloading one. `AssignableGroup` (groups you can
assign) and `AvailableAction` (operations you can perform) are parallel but
distinct. Merging them into one DTO with nullable fields forces every consumer
to disambiguate; two DTOs with clean shapes let each consumer handle only what
it needs.

The wrapper (`GroupsAndActions`) is a *response-shape* concern, not a
service-level one. The service has two methods (`getAssignableGroups`,
`getAvailableActions`); the wrapper assembles them at the response layer.

**Corollary — read-only endpoints for availability inspection.** Every
computed availability dimension should have a read-only inspection endpoint,
parallel to the response DTO: `GET /groups/assignable` and
`GET /actions/available`. These let the frontend (and manual testers) inspect
what's available without performing a mutation.

### P21 — Availability mirrors the *rules* of the operation, not its *guards*

When computing availability (e.g., "is the disable action available for this
user?"), the method must reflect the *rules* the operation enforces — the
conditions that determine whether the action is possible. Rules that can be
checked synchronously with data already in hand (self-modification, current
enabled state) belong in the discovery method.

But *guards* — state validations that the caller has already performed and
that are not needed to compute the options — do not. If
`updatePendingAdminInvite` has already verified the user is not synced before
calling `getActionsForPending`, the discovery method trusts that guarantee and
does not duplicate the check.

This mirrors the pattern used by `AssignableGroup` methods, which are
deliberately dumb about caller state and focus only on computing which groups
are assignable from the current group.

**Corollary — availability is per-operation, not per-context.** A context may
allow multiple operations (PENDING allows: group change, enable/disable,
revoke). Each operation gets its own `AvailableAction` entry. The context
determines *which* operations are available; each operation's entry carries
the reasons scoped to *that operation's* context (which may differ from the
discovery context — e.g., revoke is `REVOKE`-context even when discovered in
`PENDING`).

**Corollary — availability is about "what's next," not "what's this."** The
`AvailableAction` and `AssignableGroup` lists tell the frontend what the
admin can do *next*, not what the current endpoint does. After any operation
that leaves the user pending, revoke is available. After any operation that
leaves the user synced, enable/disable is available.

### P22 — Don't abstract over differences you want visible

When two methods look similar but their *rules differ* (self-check applies to
synced, doesn't apply to pending), extracting a shared helper hides the
difference and invites future "helpful" edits that break one case. Duplicate
the small logic, comment the difference, and let the reader see both rules
side by side. Abstraction is for *identical* logic, not for *similar-looking*
logic.

**Corollary — validation rules are contracts with the reason set.** If the
reason set describes scenarios that the validation rules forbid, one of them
is wrong. The reason set is the authoritative description of what scenarios
exist; the validation rules must permit all of them (subject to the actual
security model, not leftover conservatism). In the revoke case, the reason set
(`USER_REQUEST_REVOKE`, `USER_NO_LONGER_INTERESTED`, etc.) described
revocations that can happen after verification, but `isEmailVerified` forbade
them. The rule was a leftover; the reason set was correct.

**Corollary — DTO names should match their endpoint names.**
`/groups/assignable` returns `AssignableGroup`, not `AvailableGroup`. Align
the names when the opportunity arises; IntelliJ rename makes it mechanical.

### P23 — Derived properties belong on the type they're derived from, not the caller

When a value is computed from an enum's identity (which context applies,
which endpoint to call, which UI section to show), the method that computes it
belongs on the enum. The caller asks "what's your X?", not "here's your
identity, let me compute your X for you."

- Encapsulates the mapping in one place.
- Makes the mapping's completeness a compile-time concern (exhaustive switch).
- Prevents duplication when other callers need the same derivation.
- Keeps callers focused on their actual job (coordinating between services,
  not encoding domain mappings).

Example: `OnboardingStage.toGroupContext()` returns the `GroupContext` that
governs which operations are available at that stage.
`getPendingInviteDetails` calls `pendingAdminInviteResponse.getCurrentStageEnum().toGroupContext()`
instead of embedding a switch on the stage.

**Corollary — when deriving a context, use all available state.** "Pending"
is a *category* of stages, and the stage determines which operations are
valid. Deriving context from a category instead of the specific state produces
wrong results for edge cases in the category. Derive from the most specific
state available.

**Corollary — backend logic fields and wire fields can coexist; hide the
former from the wire.** When you need a value as its raw type (for switches,
enum comparisons) but the frontend needs it as a display-ready detail object,
keep both. `@JsonIgnore` on the raw-typed field hides it from serialization
while leaving it accessible to Java code. The alternative — removing the wire
field and having the frontend re-derive display text from the enum name —
pushes display logic into the frontend, which is the same antipattern as seed
tables in the DB.

---

## 7. Deferred items

Items deliberately out of scope for the seed-table sweep, with priority notes.
These are tracked here so they don't get lost.

| # | Item | Why deferred | Priority |
|---|---|---|---|
| D1 | ~~`getGroupsForRevoke` returns empty; reasons not exposed via `getAvailableGroups`~~ | **Closed** — resolved by D2. Revoke reasons are now surfaced via `AvailableAction` in `getActionsForPending`, and `getGroupsForRevoke` was inlined as `Mono.just(List.of())` in `getAssignableGroups`'s switch. | Closed |
| D2 | ~~`AvailableGroup` can't model enable/disable/revoke/reissue actions~~ | **Shipped.** `AvailableGroup` renamed to `AssignableGroup`. New `AvailableAction` list surfaces non-group operations (enable/disable/revoke) with per-context guards. Both wrapped in `GroupsAndActions`. Parallel read-only endpoints: `GET /groups/assignable` and `GET /actions/available`. See § 2a (Availability model). | Shipped |
| D3 | `forGroupChange` / `GROUP_CHANGED` correction endpoint | **Design resolved, deferred to implementation.** Solution: new superadmin-only endpoint `POST /{userId}/administrative-correction` that bypasses `forGroupChange` and hierarchy validation, logs `GROUP_CHANGED` explicitly with `ADMIN_CORRECTION` reason (extended to `{PENDING, SYNCED}` context). `GROUP_CHANGED` description expands to cover pending track changes + synced administrative corrections. `forGroupChange` fallback removed (returns `null` for synced non-promotion/non-demotion — fails loudly). See § 7a. | Next architectural item |
| D4 | `UserAuditReasonKey` class Javadoc | **Closed** — rewritten during D2. | Closed |
| D5 | `ARCHITECTURE.md` sections | **Closed** — this document. | Closed |
| D6 | `AuditEnumSchemaVerifier` startup check | **Documented only.** Deferred to app-wide sweep (see P6). | Cross-cutting sweep |
| D7+D8 | Documents: serving mechanism + frontend mapping | **Merged.** Both resolve when the frontend is built. Serving: classpath + controller. Mapping: frontend concern. See § 4. | Later |
| D9 | `MENTORSHIP` / `LEADERSHIP_QUALITIES` constraints | Not role-specific; leave unconstrained (see P16). | Closed |
| D10 | `USER_NO_LONGER_INTERESTED` rename | Not worth the DB migration. | Closed |
| D11 | ~~Multi-action `getValidReasons`~~ | **Closed** — superseded by D3's correction-endpoint approach. | Closed |
| D12 | Reactive chain restructuring in `reissueAdminInvitation` | Only needed if a `REISSUE`/`REVOKE` reason gains a `validCurrentGroups` constraint. No such reason exists. | Later |
| D13 | `getPendingInvites` — optional `isEnabled` filter | Discovered during D2 verification. Not blocking; add when pagination UX needs it. | Future |

### 7a. D3 — The `forGroupChange` / `GROUP_CHANGED` correction endpoint

**The problem.** `GROUP_CHANGED` is documented as pending-only in
`UserAuditAction`'s Javadoc, but `forGroupChange` uses it as a fallback for
synced users whose transition is neither promotion nor demotion. In the
current linear hierarchy, this fallback is dead code (every synced group
change is promotion, demotion, or no-op). But it contradicts the
documentation, and the correction case (`ADMINISTRATORS → MEMBERS_NEW` for a
synced user) has no fitting reason in the `DEMOTED` set.

**The resolved design (deferred to implementation).**

1. **New endpoint:** `POST /{userId}/administrative-correction` —
   superadmin-only. Bypasses `forGroupChange`, bypasses hierarchy validation
   (the current group is, by definition, improper), logs `GROUP_CHANGED`
   explicitly with `ADMIN_CORRECTION` reason.

2. **`GROUP_CHANGED` description expands:** "The user was reassigned between
   groups outside the standard promotion/demotion flow — either a pending
   track change or an administrative correction of an improperly-assigned
   synced user."

3. **`ADMIN_CORRECTION` context expands:** from `{PENDING}` to
   `{PENDING, SYNCED}`.

4. **`forGroupChange` fallback removed:** returns `null` for synced
   non-promotion/non-demotion transitions. Fails loudly at the validation
   boundary. (Assumption: no lateral moves exist in the current linear
   hierarchy. Documented, not defended against — if lateral moves are ever
   added, this decision is revisited.)

**Why a separate endpoint, not a reason-level tie-breaker.** Multiple
approaches were considered (`Set<UserAuditAction>` at `forGroupChange` with
reason-driven resolution, two-entry dropdowns, hierarchy bypass in
`validateSyncedUserModification`). A separate endpoint is the cleanest: it
makes the correction operation explicit at the API surface, bypasses the
ambiguous machinery entirely, and establishes the pattern for future
operations that don't fit the group-assignment model.

### Model A vs Model B — the deliberate asymmetry

**Model A** (relabeled transitions via the standard endpoint) is available to
any admin. A regular admin promoting a user can pick a `GROUP_CHANGED`-typed
reason (`ROLE_REALIGNMENT`, `SYSTEM_MIGRATION`, `ERROR_CORRECTION`) instead of
a `PROMOTED`-typed reason. The transition is still a valid single-step
promotion; only the audit label differs. Low-risk: hierarchy still constrains.

**Model B** (administrative correction via `POST /administrative-correction`)
is superadmin-only. Bypasses hierarchy progression, allowing multi-step
downward moves. High-risk: hierarchy's safety net is bypassed.

**The asymmetry is deliberate.** Relabeling a legal transition is a lower-risk
operation than bypassing the hierarchy. The audit log records `GROUP_CHANGED`
+ selected reason in both cases; the actor's role (visible in `performed_by`)
  distinguishes the paths.

**Known limitation:** the audit log alone can't distinguish Model A from Model
B corrections. If this becomes a compliance concern, add a distinguishing
reason key (`ADMIN_OVERRIDE`) or a marker field. Deferred until needed.

---

## 8. Reason category quick reference

For the enum's internal grouping (see `UserAuditReasonKey` for full details):

| Action | Purpose | Key constraints |
|---|---|---|
| `PROMOTED` | Why a user was elevated | Mixed: current-history (2), target-destination (2), admin-split (2) |
| `DEMOTED` | Why a user was lowered | None |
| `DISABLED` | Why account access was restricted | None |
| `ENABLED` | Why account access was restored | None |
| `GROUP_CHANGED` | Lateral / administrative reassignment | Context-scoped (4 of 5) |
| `INVITE_REISSUED` | Why a fresh invite was sent | None |
| `INVITE_REVOKED` | Why an invite was cancelled | None |
| `CREATED` | System-created account | None |

---

## 9. What this document does not cover

- **Frontend contract details.** The response shapes (`OperationResponse`,
  `AdminUserDetailsDto`, `AssignableGroup`, `AvailableAction`,
  `GroupsAndActions`, `UserHistoryEntry`) are documented in their respective
  DTO Javadocs. The condiments analysis (P12) is deferred to frontend-build
  time, because field-level trimming requires knowing what the frontend
  actually renders.
- **Authorization rules.** The hierarchy progression rules
  (`AdminUserServiceImpl` class Javadoc) are separate. Rule 5.5 (revocation
  verification status irrelevant) is documented there, not here.
- **Content moderation and reporting.** The reason set here is for
  *administrative* actions on users. Content moderation and report handling
  have their own reason sets (TBD) that will follow the same pattern.
- **Keycloak / Novu integration.** Documented in their respective service
  classes.

---

## 10. How to add a new reason key

1. **Decide the action type** (`PROMOTED`, `DEMOTED`, `DISABLED`, `ENABLED`,
   `GROUP_CHANGED`, `INVITE_REISSUED`, `INVITE_REVOKED`, `CREATED`).
2. **Write the description** — user-facing, 5–12 words, no vendor leaks, no
   developer jargon. Ask: "would a member reading this understand it?"
3. **Determine the sort order** — contiguous within the group, 10-interval,
   renumber the tail if inserting mid-section.
4. **Determine the constraints** — start with `Set.of()` on all three
   dimensions. Add constraints only if the reason is *semantically tied* to a
   specific dimension.
    - Is it tied to the user's history? → `validCurrentGroups`.
    - Is it tied to the destination's requirements? → `validTargetGroups`.
    - Is it meaningful only in a specific lifecycle stage? → `validContexts`.
5. **Check for overlap** with existing reasons (§ P17a). If another reason
   could apply to the same `(current, target)` transition, narrow one or both
   constraints until they're disjoint.
6. **Add the enum constant** with the six constructor arguments.
7. **Run the SQL migration:**
   ```sql
   ALTER TYPE user_audit_reason_key_enum ADD VALUE 'NEW_KEY';
   ```
8. **Test via Postman** — regenerate the Swagger collection, hit
   `/api/admin/users/groups/assignable` across the affected contexts, confirm
   the new reason appears only where it should.

---

*End of document.*