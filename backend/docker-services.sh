#!/bin/bash
# =============================================================================
# DataShifter Docker Services Manager
# Usage: ./docker-services.sh {start|stop|restart|status|logs [service]}
# =============================================================================

set -e
BACKEND_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$BACKEND_DIR"

case "$1" in
  start)
    echo "Starting all Docker services..."
    docker compose up -d
    docker compose ps
    ;;
  stop)
    echo "Stopping all Docker services..."
    docker compose stop
    ;;
  restart)
    echo "Restarting all Docker services..."
    docker compose up -d --force-recreate
    docker compose ps
    ;;
  status)
    docker compose ps
    ;;
  logs)
    if [ -n "$2" ]; then
      docker compose logs -f "$2"
    else
      docker compose logs -f --tail=50
    fi
    ;;
  *)
    echo "Usage: $0 {start|stop|restart|status|logs [service]}"
    exit 1
    ;;
esac
