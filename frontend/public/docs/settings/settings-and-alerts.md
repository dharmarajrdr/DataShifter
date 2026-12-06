# Settings & Alerts

Manage your organization profile, team access, API keys, and real-time alert routing from **Settings** (`/settings/*`) and **NotifyHub** (`/notifyhub/*`).


## Required Permissions

| Action | Permission |
| :--- | :--- |
| Edit organization settings | `settings:edit` |
| Manage members & invites | `org:manage_members`, `org:manage_invites` |
| Manage RBAC roles | `org:manage_roles` |
| Edit pipeline settings | `pipeline:settings` |

## [Organization Settings ](/settings/org)

Navigate between settings tabs:

- [General Profile](/settings/org): Update your organization name and logo URL, and review member count and creation date.
- [Members](/settings/members): Invite new members, manage pending invitations, search existing members, change roles, or remove members.
- [Roles & RBAC](/settings/roles): Configure role-based access control permissions (e.g., `org:manage_members`, `org:manage_invites`, `org:manage_roles`).
- [API Keys](/settings/api-keys): Manage programmatic access keys.
- [Billing & Subscription](/settings/billing): Available to organization owners.

## [NotifyHub Alerting ](/notifyhub)

NotifyHub centralizes event-driven notifications across four tabs:

| Tab | Route | Purpose |
| --- | --- | --- |
| **Channels** | `/notifyhub/channels` | Configure destination channels and send test broadcasts |
| **Listeners** | `/notifyhub/listeners` | Bind pipeline or resource events to channels and templates |
| **Templates** | `/notifyhub/templates` | Create reusable message templates with custom subjects and bodies |
| **Logs** | `/notifyhub/logs` | Inspect delivery audit logs by event, resource, or channel |

```mermaid
flowchart LR
  E["Pipeline / Resource Event"] --> L["Event Listener"]
  L --> T["Message Template"]
  T --> C["Notification Channel"]
  C --> A["Audit Log"]
```

### Quick Setup

1. Create at least one **Channel** in `/notifyhub/channels`.
2. (Optional) Create a **Template** in `/notifyhub/templates`.
3. Add an **Event Listener** in `/notifyhub/listeners` linking your pipeline event to the channel and template.
4. Click **Send Test Alert** in the header to verify delivery.
