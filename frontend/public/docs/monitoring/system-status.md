# System Status

The **System Status** page (`/status`) provides real-time observability across all DataShifter microservices and infrastructure containers.

## Accessing System Status

- **Header Icon**: Click the **System Status** (`Activity`) icon in the top-right header bar from anywhere in the platform.
- **Direct URL**: Navigate to `/status` (publicly accessible without logging in).
- **Deep Link**: Open a specific service's logs directly via `/status?service=<container-name>`.

## Service States

Each service reports one of five states in real time via Server-Sent Events (SSE):

| Status | Meaning |
| --- | --- |
| `running` | Container is up and healthy |
| `started` | Container has started |
| `starting` | Container is initializing |
| `stopped` | Container exited cleanly |
| `crashed` | Container exited with a non-zero code |

## Inspect & Live Logs

Click **Inspect** on any service card to open the logs drawer:

- **Real-Time Log Streaming**: Streams container logs live over SSE with level filtering (`ALL`, `ERROR`, `WARN`, `INFO`).
- **Service Restart**: For `stopped` or `crashed` services, authenticated users see a **Restart** button to restart the container directly from the drawer.

## Architecture

System Status is powered by a dedicated `status-service` (port `8091`) that runs independently of the core application services so status and logs remain available even if other services are down.

## Visual Preview

See how the System Status page looks in the following screenshots:

![System Status Dashboard](/docs/images/status-page.png)

![Live Service Logs Drawer](/docs/images/system-logs.png)
