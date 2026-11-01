# ADMIN AUDIT — TESTING CHECKLIST

**This is a testing checklist, not an architecture doc.**
For architecture, see `ADMIN_AUDIT_ARCHITECTURE.md`. For the authoritative
reason list, see `UserAuditReasonKey`. For validation logic, see
`AdminUserServiceImpl` class Javadoc.

The checklists below verify that the current implementation matches the
intended behavior. Update them when behavior changes.

---

## 1. Validation flow

| # | Check | Expected | Notes |
|---|---|---|---|
| 1 | Reason provided (template or custom) | Rejected if both missing when `REQUIRE_REASON_FOR_ADMIN_CHANGES=true` | `validateReasonProvided` |
| 2 | Reason key resolves to a valid enum constant | Impossible to fail at runtime (Java type) | `UserAuditReasonKey` |
| 3 | Reason's action type matches expected action | `ApiException: "Selected reason 'X' is for action type 'Y', but the operation is 'Z'"` | `validateReasonMatchesAction` |
| 4 | Reason's current-group constraint satisfied (or unconstrained) | `ApiException: "Selected reason 'X' is not valid from current group 'Y'"` | `isValidForCurrentGroup` |
| 5 | Reason's target-group constraint satisfied (or unconstrained) | `ApiException: "Selected reason 'X' is not valid for target group 'Y'"` | `isValidForTargetGroup` |
| 6 | Reason's context constraint satisfied (or unconstrained) | `ApiException: "Selected reason 'X' is not valid for the 'Y' operation context"` | `isValidForContext` |
| 7 | Audit log stores the reason key | `user_audit_log.reason_key = 'X'` (nullable) | `logAction(...)` |

---

## 2. Edge cases

| Scenario | Action type | Reason required? | Reason set |
|---|---|---|---|
| Multi-change: promote + disable | `PROMOTED` + `DISABLED` | Both | Promotion + Disabled reasons |
| Multi-change: demote + enable | `DEMOTED` + `ENABLED` | Both | Demotion + Enabled reasons |
| Reissue with email change | `INVITE_REISSUED` | Optional | `EMAIL_UPDATED` among valid |
| Reissue after bounce | `INVITE_REISSUED` | Optional | `EMAIL_BOUNCED` among valid |
| Revoke after email verified | `INVITE_REVOKED` | Yes | `USER_REQUEST_REVOKE`, etc. (Rule 5.5) |
| System action (create) | `CREATED` | No | N/A |
| System action (sync) | `SYNCED` | No | N/A |

---

## 3. Database verification

**No seed table exists.** The Postgres enum type `user_audit_reason_key_enum`
is the only DB-side representation, and it must match the Java enum exactly.

**Verify label set matches:**

```sql
SELECT e.enumlabel
FROM pg_enum e
JOIN pg_type t ON t.oid = e.enumtypid
WHERE t.typname = 'user_audit_reason_key_enum'
ORDER BY e.enumsortorder;