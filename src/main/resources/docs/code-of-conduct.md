# Code of Conduct

**Status: Working draft.** This document is a living draft. Sections marked
`[PLACEHOLDER]` are pending the subsystems they reference (moderation actions,
content reports, moderator flagging). The document is intended to be edited as
those subsystems are built, not rewritten from scratch.

---

## 1. Scope and relationship to the Community Guidelines

This Code of Conduct governs **enforcement** of the
[Community Guidelines](./community-guidelines.md). It applies to all members,
including moderators and administrators. It is read together with the
Guidelines, which describe expected behaviour; this document describes
consequences.

**The two documents serve different readers.** The Guidelines are written for
members; this document is written for moderators and administrators. Neither
supersedes the other.

---

## 2. Definitions

- **Violation** — a confirmed breach of the Guidelines.
- **Severity Level** — one of {Minor, Moderate, Severe} (see § 3).
- **Enforcement Action** — one of {Warning, Restriction, Suspension, Removal,
  Ban} (see § 4).
- **Review** — a manual re-examination of an Enforcement Action by a moderator
  who was not involved in the original decision (see § 5).
- **Reason key** — the `UserAuditReasonKey` constant selected when logging an
  Enforcement Action (e.g. `POLICY_VIOLATION`,
  `CODE_OF_CONDUCT_VIOLATION`).

---

## 3. Severity levels

### 3.1 Minor

Single, non-repeated breach of a behavioural guideline that caused limited
harm. Examples: a heated reply that crossed into personal attack; a single
instance of unsolicited advice after being asked to stop.

**Typical reason key:** `POLICY_VIOLATION`.

### 3.2 Moderate

Repeated Minor breaches, OR a single breach of a safety-relevant guideline
(harassment, privacy, crisis boundaries). Examples: repeated unwanted DMs;
sharing someone's crisis post outside the thread.

**Typical reason keys:** `POLICY_VIOLATION`, `CODE_OF_CONDUCT_VIOLATION`,
`SAFETY_CONCERN`, `SECURITY_CONCERN`.

### 3.3 Severe

Conduct that creates immediate risk to a member or to the community. Examples:
promotion of self-harm methods; doxxing; coordinated harassment; threats of
violence.

**Typical reason keys:** `CODE_OF_CONDUCT_VIOLATION`, `SAFETY_CONCERN`.

`[PLACEHOLDER — content report severity mapping]`
*This section will map severity levels to the content-report categories and
flagging thresholds. Pending the content-reports subsystem.*

---

## 4. Enforcement actions

| Severity | First offense | Repeat offense |
|---|---|---|
| Minor | Warning (logged) | 7-day restriction |
| Moderate | 7-day suspension | 30-day suspension or removal |
| Severe | Immediate suspension pending review | Permanent removal |

### 4.1 Documentation

Every Enforcement Action is logged in `user_audit_log` with:

- The reason key (`UserAuditReasonKey` constant),
- The severity level,
- The admin's free-text rationale (required for Moderate and Severe).

The audit log is the evidentiary record. If a decision is later reviewed,
the log is what the reviewer reads.

`[PLACEHOLDER — moderator action logging]`
*This section will describe how moderators log actions (as distinct from
administrators), and what the distinction means for the audit trail. Pending
the moderation-service subsystem.*

---

## 5. Review of enforcement actions

We do not have a formal appeal system. Instead, any member affected by an
Enforcement Action may contact the administration and ask for a review. A
review is conducted by a moderator who was not involved in the original
decision.

### 5.1 What a review looks like

1. The reviewer reads the original audit log entry (reason, custom reason,
   admin's rationale).
2. The reviewer reads the member's request.
3. The reviewer may request context from the original moderator.
4. The reviewer decides: **upheld / modified / reversed**.

### 5.2 Outcomes

- **Upheld** — the action stands. The member is notified with a
  one-paragraph explanation. No new audit entry is created (the original
  entry stands as the record).
- **Modified** — the action is reduced. A new audit entry is logged with the
  updated action and a custom reason describing the modification.
- **Reversed** — the action is undone. A new audit entry is logged with
  reason key `ACTION_REVERSED` and a description of the reversal.

### 5.3 Why not a formal appeal system

A formal appeal system — with a filing step, a deadline, a structured review
process, and a written decision — implies a courtroom model. That model is
wrong for a mental health forum. It creates legal-like procedures that are
neither legally required nor emotionally appropriate for members in crisis.
Manual review is sufficient, and it is faster and more humane.

`[PLACEHOLDER — moderator conduct review]`
*This section will describe how reviews of actions taken by moderators are
handled differently from reviews of actions taken against ordinary members.
Pending the moderator-flagging subsystem.*

---

## 6. Moderator conduct

Moderators are held to the same Guidelines as members, and to an additional
standard: they must not use moderation tools for personal conflict.

Violations by moderators are escalated to administrators. The escalation path
is:

1. Report the moderator's conduct to an administrator.
2. An administrator reviews the report (as in § 5).
3. If the report is upheld, the administrator may apply one of: a warning to
   the moderator, a temporary removal of moderation privileges, or permanent
   removal from the moderator role.

`[PLACEHOLDER — moderator flagging mechanism]`
*This section will describe the in-app mechanism for flagging moderator
conduct, including anonymity guarantees and escalation routing. Pending the
moderator-flagging subsystem.*

---

## 7. Amendments

This Code may be amended by administrators. Material changes are announced to
the community with a 14-day comment period.

---

## Revision log

| Date | Change | Author |
|---|---|---|
| (draft v0.1) | Initial draft from seed-table sweep | — |

---

**This document is a working draft.** Sections marked `[PLACEHOLDER]` will be
filled in as the referenced subsystems are built. The document is not final
until those placeholders are resolved.