#!/bin/bash
# =============================================================================
# DataShifter Docker Services Manager
# Usage: ./docker-services.sh {start|stop|restart|status|logs [service]}
# =============================================================================

set -e
BACKEND_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$BACKEND_DIR"

GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
BOLD='\033[1m'
NC='\033[0m'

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
      echo ""
      break
    fi
  done
}

case "$1" in
  start)
    printf "${CYAN}Starting all DataShifter Docker services...${NC}\n"
    docker compose up -d >/dev/null 2>&1
    printf "${GREEN}✓ All services started.${NC}\n"
    print_status
    open -a "Google Chrome" "http://localhost:3000/" 2>/dev/null || open "http://localhost:3000/" 2>/dev/null || true
    ;;
  stop)
    printf "${YELLOW}Stopping all DataShifter Docker services...${NC}\n"
    docker compose stop >/dev/null 2>&1
    printf "${GREEN}✓ All services stopped.${NC}\n"
    ;;
  restart)
    printf "${CYAN}Restarting all DataShifter Docker services...${NC}\n"
    docker compose up -d --force-recreate >/dev/null 2>&1
    printf "${GREEN}✓ All services restarted.${NC}\n"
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
