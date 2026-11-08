# Architecture Notes — Seed-Table Elimination Sweep and Beyond

**This doc covers the architecture and reasoning of the admin audit system.**
For related docs:
- **Reusable patterns** (cross-sweep themes): `PATTERN_CATALOGUE.md`
- **Rules reference** (what's allowed, what's blocked): `SystemsRulesAndDefinitions.md`
- **Testing checklists**: `TESTING_ADMIN_AUDIT.md`
- **Reason list** (authoritative source): `UserAuditReasonKey` enum
- **Availability model types**: `AssignableGroup`, `AvailableAction`, `GroupsAndActions` (Javadocs)

---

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
  entries — see the "informational entries carry empty validReasons" corollary
  in `PATTERN_CATALOGUE.md` P4).

Both are surfaced via:
- **Response DTOs** (`AdminUserDetailsDto.available`, `OperationResponse.available`)
- **Read-only inspection endpoints** (`GET /groups/assignable`,
  `GET /actions/available`) — see the "read-only inspection endpoints"
  corollary in `PATTERN_CATALOGUE.md` P4.

**Context derivation:** when a response is built for a pending user, the
`GroupContext` is derived from `OnboardingStage.toGroupContext()`, not
hardcoded. `AWAITING_VERIFICATION` users get `REISSUE` context (they can only
be reissued or revoked); other pending stages get `PENDING` context (full
management applies). See `PATTERN_CATALOGUE.md` P10 (derived properties
belong on the type).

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
sets overlap, and silently misfilters when they don't. See `PATTERN_CATALOGUE.md`
P7 (current-group and target-group constraints are distinct).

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

## 6. Deferred items

Items deliberately out of scope for the seed-table sweep, with priority notes.
These are tracked here so they don't get lost.

| # | Item | Why deferred | Priority            |
|---|---|---|---------------------|
| D1 | ~~`getGroupsForRevoke` returns empty; reasons not exposed via `getAvailableGroups`~~ | **Closed** — resolved by D2. Revoke reasons are now surfaced via `AvailableAction` in `getActionsForPending`, and `getGroupsForRevoke` was inlined as `Mono.just(List.of())` in `getAssignableGroups`'s switch. | Closed              |
| D2 | ~~`AvailableGroup` can't model enable/disable/revoke/reissue actions~~ | **Shipped.** `AvailableGroup` renamed to `AssignableGroup`. New `AvailableAction` list surfaces non-group operations (enable/disable/revoke) with per-context guards. Both wrapped in `GroupsAndActions`. Parallel read-only endpoints: `GET /groups/assignable` and `GET /actions/available`. See § 2a (Availability model). | Shipped             |
| D3 | ~~`forGroupChange` / `GROUP_CHANGED` correction endpoint~~ | **Shipped** as Model B. Superadmin-only endpoint `POST /admin/users/{userId}/administrative-correction` bypasses hierarchy progression only. See § 7 for the shipped state. | Shipped |
| D4 | `UserAuditReasonKey` class Javadoc | **Closed** — rewritten during D2. | Closed              |
| D5 | `ARCHITECTURE.md` sections | **Closed** — this document. | Closed              |
| D6 | `AuditEnumSchemaVerifier` startup check | **Documented only.** Deferred to app-wide sweep (see `PATTERN_CATALOGUE.md` prune candidate P6: DB native enums as second source of truth). | Cross-cutting sweep |
| D7+D8 | Documents: serving mechanism + frontend mapping | **Merged.** Both resolve when the frontend is built. Serving: classpath + controller. Mapping: frontend concern. See § 4. | Later               |
| D9 | `MENTORSHIP` / `LEADERSHIP_QUALITIES` constraints | Not role-specific; leave unconstrained (see `PATTERN_CATALOGUE.md` P6: focus on outliers, not symmetry). | Closed |
| D10 | `USER_NO_LONGER_INTERESTED` rename | Not worth the DB migration. | Closed              |
| D11 | ~~Multi-action `getValidReasons`~~ | **Closed** — superseded by D3's correction-endpoint approach. | Closed              |
| D12 | Reactive chain restructuring in `reissueAdminInvitation` | Only needed if a `REISSUE`/`REVOKE` reason gains a `validCurrentGroups` constraint. No such reason exists. | Later               |
| D13 | `getPendingInvites` / `getAllUsers` — optional `isEnabled` filter | Both paginated listings would benefit from an `isEnabled` filter. Discovered during D2/Model B verification. Not blocking; add when pagination UX needs it. | Future |
| D14 | Bulk administrative corrections (and preview-then-apply) | **Design explored, deferred indefinitely.** Three bulk shapes considered: batch of full requests, uniform operation on multiple targets, and preview-then-apply. Every safe version replicates the single-user flow per item — same dropdown, same per-item acknowledgment, same per-item validation — without saving meaningful round trips (corrections are rare). The frontend-orchestrated approach contradicts **P4** (backend computes, frontend renders): it moves the heavy lifting (availability fetching, selection caching, batch review) into the frontend. Preview-then-apply adds a step the dropdown already covers for admins; for API clients, the apply endpoint's error is the preview. **The single-user endpoint is the safe path.** Revisit only if corrections become high-frequency, or if a dedicated incident-recovery tool is warranted (which would be a different tool, not a bulk admin endpoint). | Deferred indefinitely |

## 7. Model A and Model B — the two correction paths

Two mechanisms allow corrections of synced users, distinguished by the level
of authority required and the operations they bypass.

### Model A — Relabeled transitions (any admin, standard endpoint)

Any admin can log a valid single-step transition as `GROUP_CHANGED` by
selecting a `GROUP_CHANGED`-typed reason (`ROLE_REALIGNMENT`,
`SYSTEM_MIGRATION`, `ERROR_CORRECTION`). The transition still obeys the
hierarchy — it's a legal promotion or demotion — only the audit label differs.

**How it works:** `forGroupChange` returns a set of applicable actions. For
synced promotions/demotions, the set is `{PROMOTED/DEMOTED, GROUP_CHANGED}`.
The dropdown shows reasons from both action types. When the admin selects a
`GROUP_CHANGED`-typed reason, the log records `GROUP_CHANGED` (the reason's
action type wins over the hierarchy action).

**Safety net:** the hierarchy still constrains — the transition must be valid
(single-step). Model A is a relabel, not a bypass.

### Model B — Administrative correction (superadmin only, dedicated endpoint)

Superadmins can correct an improperly-assigned synced user via
`POST /admin/users/{userId}/administrative-correction`. The endpoint bypasses
hierarchy progression — the user can be moved any number of levels down in a
single action.

**How it works:** the endpoint validates that the target is strictly below the
current group, is not an admin tier, and is not reachable via standard
transition. Then it applies the change and logs `GROUP_CHANGED` with the
selected reason. The dropdown exposes correction targets via
`AssignableGroup` entries with `ActionType.CORRECT` — a separate block from
the standard hierarchy-reachable groups.

**Safety net:** all other rules still apply — self-modification is blocked
(self-correction is not allowed), peer protection applies (a superadmin can't
correct another superadmin), the last-superadmin guard applies, group
assignment permissions apply, and the correction must be acknowledged
explicitly (`acknowledged: true`). Only hierarchy progression is bypassed.

### The deliberate asymmetry

Model A is available to any admin; Model B requires superadmin. This is
intentional:

- **Model A is a relabel.** The hierarchy still constrains what's possible.
  The admin is relabeling a legal transition. Low risk.
- **Model B is a bypass.** The hierarchy's single-step safety net (which
  forces multiple confirmations) doesn't apply. The superadmin commits to a
  multi-step move in one action. High risk, so higher authority.

### Known limitation

The audit log records `GROUP_CHANGED` + selected reason in both cases. The
actor's role (visible in `performed_by`) distinguishes the paths, but the log
alone can't tell whether a `GROUP_CHANGED` entry came from Model A (any admin,
standard endpoint) or Model B (superadmin, correction endpoint).

**If this becomes a compliance concern**, add a distinguishing reason key
(`ADMIN_OVERRIDE` for Model B) or a marker field. **Deferred until needed** —
the reason itself captures the "why," and the actor captures the "who."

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
  DTO Javadocs. Response richness analysis is deferred to frontend-build
  time, because field-level trimming requires knowing what the frontend
  actually renders.
- **Authorization rules.** The hierarchy progression rules
  (`AdminUserServiceImpl` class Javadoc) are separate. Rule 5.5 (revocation
  verification status irrelevant) and Rule 8 (administrative correction) are
  documented there, not here.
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
5. **Check for overlap** with existing reasons (see `PATTERN_CATALOGUE.md`
   P7's "overlap between reasons is a bug" corollary). If another reason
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