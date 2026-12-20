#!/bin/bash
# =============================================================================
# DataShifter Docker Services Manager
# Usage: ./docker-services.sh {start|stop|restart|status|logs [service]}
# =============================================================================

set -e
BACKEND_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$BACKEND_DIR/.." && pwd)"
FRONTEND_DIR="$ROOT_DIR/frontend"
LOG_DIR="$BACKEND_DIR/.logs"
FRONTEND_PID_FILE="$LOG_DIR/frontend.pid"
FRONTEND_LOG_FILE="$LOG_DIR/frontend.log"
cd "$BACKEND_DIR"

GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
BOLD='\033[1m'
NC='\033[0m'

is_frontend_running() {
  lsof -i :3000 -sTCP:LISTEN >/dev/null 2>&1
}

start_frontend() {
  mkdir -p "$LOG_DIR"
  if is_frontend_running; then
    return 0
  fi
  (cd "$FRONTEND_DIR" && BROWSER=none PORT=3000 nohup npm start > "$FRONTEND_LOG_FILE" 2>&1 & echo $! > "$FRONTEND_PID_FILE")
  for _ in $(seq 1 30); do
    if is_frontend_running; then
      return 0
    fi
    sleep 1
  done
  printf "${RED}✗ Frontend failed to start on port 3000 (check %s)${NC}\n" "$FRONTEND_LOG_FILE"
  return 1
}

stop_frontend() {
  if [ -f "$FRONTEND_PID_FILE" ]; then
    local pid
    pid=$(cat "$FRONTEND_PID_FILE")
    kill "$pid" 2>/dev/null || true
    rm -f "$FRONTEND_PID_FILE"
  fi
  local port_pids
  port_pids=$(lsof -ti :3000 2>/dev/null || true)
  if [ -n "$port_pids" ]; then
    echo "$port_pids" | xargs kill 2>/dev/null || true
  fi
}

print_status() {
  echo ""
  printf "${BOLD}%-24s %-8s %-14s${NC}\n" "SERVICE" "PORT" "STATUS"
  printf "%-24s %-8s %-14s\n" "-------" "----" "------"

  local rows=(
    "gateway-service:8080"
    "auth-service:8086"
    "connector-service:8081"
    "pipeline-service:8082"
    "monitor-service:8083"
    "execution-engine:8084"
    "notification-service:8085"
    "payment-service:8087"
    "udf-service:8088"
    "ai-service:8089"
    "status-service:8091"
    "postgres:5432"
    "redis:6379"
    "kafka:9092"
    "spanner-emulator:9010"
  )

  for entry in "${rows[@]}"; do
    local svc="${entry%%:*}"
    local port="${entry##*:}"
    local state
    state=$(docker compose ps --status running --services 2>/dev/null | grep -x "$svc" || true)
    if [ -n "$state" ]; then
      printf "%-24s %-8s ${GREEN}● RUNNING${NC}\n" "$svc" "$port"
    else
      printf "%-24s %-8s ${RED}● STOPPED${NC}\n" "$svc" "$port"
    fi
  done
  if is_frontend_running; then
    printf "%-24s %-8s ${GREEN}● RUNNING${NC}\n" "frontend" "3000"
  else
    printf "%-24s %-8s ${RED}● STOPPED${NC}\n" "frontend" "3000"
  fi
  echo ""
}

select_service_for_logs() {
  local services=(
    "gateway-service"
    "auth-service"
    "connector-service"
    "pipeline-service"
    "monitor-service"
    "execution-engine"
    "notification-service"
    "payment-service"
    "udf-service"
    "ai-service"
    "status-service"
    "postgres"
    "redis"
    "kafka"
    "spanner-emulator"
  )
  local selected=0
  local count=${#services[@]}

  tput civis 2>/dev/null || true
  trap 'tput cnorm 2>/dev/null || true' RETURN

  while true; do
    clear
    printf "${BOLD}${CYAN}Select a service to view logs${NC} (↑/↓ to move, Enter to select, q to quit):\n\n"
    for i in "${!services[@]}"; do
      if [ "$i" -eq "$selected" ]; then
        printf "  ${GREEN}❯ %-24s${NC}\n" "${services[$i]}"
      else
        printf "    %-24s\n" "${services[$i]}"
      fi
    done

    IFS= read -rsn1 key
    if [[ "$key" == $'\x1b' ]]; then
      read -rsn2 rest || true
      key+="$rest"
      case "$key" in
        $'\x1b[A') selected=$(( (selected - 1 + count) % count )) ;;
        $'\x1b[B') selected=$(( (selected + 1) % count )) ;;
      esac
    elif [[ "$key" == "" ]]; then
      tput cnorm 2>/dev/null || true
      printf "\n${CYAN}Showing logs for ${BOLD}${services[$selected]}${NC}${CYAN}...${NC}\n\n"
      docker compose logs -f --tail=100 "${services[$selected]}"
      break
    elif [[ "$key" == "q" || "$key" == "Q" ]]; then
      tput cnorm 2>/dev/null || true
      if is_frontend_running; then
    printf "%-24s %-8s ${GREEN}● RUNNING${NC}\n" "frontend" "3000"
  else
    printf "%-24s %-8s ${RED}● STOPPED${NC}\n" "frontend" "3000"
  fi
  echo ""
      break
    fi
  done
}

require_docker() {
  if docker info >/dev/null 2>&1; then
    return 0
  fi

  if [ -d "/Applications/Docker.app" ] || open -Ra "Docker" >/dev/null 2>&1; then
    printf "${YELLOW}Docker is not running. Starting Docker Desktop...${NC}\n"
    open -a Docker >/dev/null 2>&1 || true
    for _ in $(seq 1 60); do
      if docker info >/dev/null 2>&1; then
        printf "${GREEN}✓ Docker Desktop is ready.${NC}\n"
        return 0
      fi
      sleep 1
    done
    printf "\n${RED}${BOLD}╔══════════════════════════════════════════════════════════════╗${NC}\n"
    printf "${RED}${BOLD}║  ✗ Docker Desktop did not become ready in time               ║${NC}\n"
    printf "${RED}${BOLD}║  Please check Docker Desktop and try again.                  ║${NC}\n"
    printf "${RED}${BOLD}╚══════════════════════════════════════════════════════════════╝${NC}\n\n"
    exit 1
  fi

  printf "\n${RED}${BOLD}╔══════════════════════════════════════════════════════════════╗${NC}\n"
  printf "${RED}${BOLD}║  ✗ Docker Desktop is not installed                           ║${NC}\n"
  printf "${RED}${BOLD}║  Please install Docker Desktop, start it, and try again.     ║${NC}\n"
  printf "${RED}${BOLD}╚══════════════════════════════════════════════════════════════╝${NC}\n\n"
  exit 1
}

case "$1" in
  start)
    require_docker
    printf "${CYAN}Starting all DataShifter Docker services & frontend...${NC}\n"
    docker compose up -d status-service >/dev/null 2>&1 || true
    if ! docker compose up -d >/dev/null 2>&1; then
      printf "${RED}${BOLD}✗ Failed to start Docker services. Run 'docker compose up -d' in backend/ to inspect.${NC}\n"
      exit 1
    fi
    # TODO: Remove following line later
    "$BACKEND_DIR/scripts/init-spanner-emulator.sh"
    start_frontend
    printf "${GREEN}✓ All services started.${NC}\n"
    print_status
    open -a "Google Chrome" "http://localhost:3000/" 2>/dev/null || open "http://localhost:3000/" 2>/dev/null || true
    ;;
  stop)
    printf "${YELLOW}Stopping all DataShifter Docker services & frontend...${NC}\n"
    stop_frontend
    docker compose stop >/dev/null 2>&1
    printf "${GREEN}✓ All services stopped.${NC}\n"
    ;;
  restart)
    printf "${CYAN}Restarting all DataShifter Docker services & frontend...${NC}\n"
    stop_frontend
    docker compose up -d --force-recreate status-service >/dev/null 2>&1 || true
    docker compose up -d --force-recreate >/dev/null 2>&1
    # TODO: Remove following line later
    "$BACKEND_DIR/scripts/init-spanner-emulator.sh"
    start_frontend
    printf "${GREEN}✓ All services restarted.${NC}\n"
    print_status
    ;;
  restart-modified)
    require_docker
    REPO_ROOT="$(cd "$BACKEND_DIR/.." && pwd)"
    ALL_BACKEND_SERVICES="ai-service auth-service connector-service execution-engine gateway-service monitor-service notification-service payment-service pipeline-service status-service udf-service"
    SERVICES_TO_REBUILD=""
    RESTART_FRONTEND=false

    is_dir_newer_than_container() {
      local dir="$1"
      local container="$2"
      local created_iso
      created_iso=$(docker inspect -f '{{.Created}}' "$container" 2>/dev/null)
      if [ -z "$created_iso" ]; then
        return 0
      fi
      local created_epoch
      created_epoch=$(python3 -c "import datetime,sys; s=sys.argv[1].split('.')[0].rstrip('Z'); print(int(datetime.datetime.fromisoformat(s).replace(tzinfo=datetime.timezone.utc).timestamp()))" "$created_iso" 2>/dev/null || echo 0)
      local newest_epoch
      newest_epoch=$(find "$dir" -type f \( -name "*.java" -o -name "*.properties" -o -name "*.yml" -o -name "*.yaml" -o -name "pom.xml" \) -exec stat -f '%m' {} + 2>/dev/null | sort -nr | head -n 1)
      [ -n "$newest_epoch" ] && [ "$newest_epoch" -gt "$created_epoch" ]
    }

    for svc in $ALL_BACKEND_SERVICES; do
      if is_dir_newer_than_container "$REPO_ROOT/backend/$svc" "backend-${svc}-1" || is_dir_newer_than_container "$REPO_ROOT/backend/datashifter-common" "backend-${svc}-1"; then
        SERVICES_TO_REBUILD="$SERVICES_TO_REBUILD $svc"
      fi
    done
    SERVICES_TO_REBUILD=$(echo "$SERVICES_TO_REBUILD" | xargs)

    if [ -f "$FRONTEND_PID_FILE" ]; then
      fe_pid=$(cat "$FRONTEND_PID_FILE" 2>/dev/null)
      if [ -n "$fe_pid" ]; then
        fe_newest=$(find "$REPO_ROOT/frontend/src" -type f -newer "$FRONTEND_PID_FILE" 2>/dev/null | head -n 1)
        [ -n "$fe_newest" ] && RESTART_FRONTEND=true
      fi
    fi

    if [ -z "$SERVICES_TO_REBUILD" ] && [ "$RESTART_FRONTEND" = false ]; then
      printf "${YELLOW}No modified backend or frontend services detected.${NC}\n"
      exit 0
    fi

    if [ -n "$SERVICES_TO_REBUILD" ]; then
      printf "${CYAN}Rebuilding & restarting modified backend services: ${BOLD}$SERVICES_TO_REBUILD${NC}\n"
      docker compose up -d --build $SERVICES_TO_REBUILD
      if echo "$SERVICES_TO_REBUILD" | grep -q "spanner-emulator"; then
        "$BACKEND_DIR/scripts/init-spanner-emulator.sh"
      fi
    fi

    if [ "$RESTART_FRONTEND" = true ]; then
      printf "${CYAN}Restarting modified frontend...${NC}\n"
      stop_frontend
      start_frontend
    fi

    printf "${GREEN}✓ Modified services restarted.${NC}\n"
    print_status
    ;;
  status)
    print_status
    ;;
  logs)
    if [ -n "$2" ]; then
      docker compose logs -f --tail=100 "$2"
    else
      select_service_for_logs
    fi
    ;;
  *)
    echo "Usage: $0 {start|stop|restart|status|logs [service]}"
    exit 1
    ;;
esac
