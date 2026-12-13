#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$ROOT_DIR/backend"
FRONTEND_DIR="$ROOT_DIR/frontend"
ZSHRC_FILE="${ZDOTDIR:-$HOME}/.zshrc"
ENV_EXAMPLE="$BACKEND_DIR/.env.example"
ENV_FILE="$BACKEND_DIR/.env"
DOCKER_SCRIPT="$BACKEND_DIR/docker-services.sh"

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
CYAN='\033[0;36m'
BOLD='\033[1m'
NC='\033[0m'

log_step() { printf "\n${BOLD}${CYAN}▶ %s${NC}\n" "$1"; }
log_ok()   { printf "  ${GREEN}✓${NC} %s\n" "$1"; }
log_warn() { printf "  ${YELLOW}!${NC} %s\n" "$1"; }
log_err()  { printf "  ${RED}✗${NC} %s\n" "$1"; }

# -----------------------------------------------------------------------------
# 1. Check prerequisites
# -----------------------------------------------------------------------------
step_prerequisites() {
  log_step "Checking prerequisites"
  local missing=0
  for cmd in docker node npm; do
    if command -v "$cmd" >/dev/null 2>&1; then
      log_ok "$cmd found ($(command -v "$cmd"))"
    else
      log_err "$cmd is not installed or not in PATH"
      missing=1
    fi
  done
  if [ "$missing" -ne 0 ]; then
    exit 1
  fi
}

# -----------------------------------------------------------------------------
# 2. Write or replace DataShifter aliases in ~/.zshrc
# -----------------------------------------------------------------------------
step_aliases() {
  log_step "Configuring DataShifter aliases in $ZSHRC_FILE"
  touch "$ZSHRC_FILE"

  local start_marker="# >>> DataShifter aliases >>>"
  local end_marker="# <<< DataShifter aliases <<<"
  local block
  block=$(cat <<EOF
$start_marker
alias datashifter-start='bash "$DOCKER_SCRIPT" start'
alias datashifter-stop='bash "$DOCKER_SCRIPT" stop'
alias datashifter-status='bash "$DOCKER_SCRIPT" status'
alias datashifter-logs='bash "$DOCKER_SCRIPT" logs'
alias datashifter-restart='bash "$DOCKER_SCRIPT" restart'
alias datashifter-restart-modified='bash "$DOCKER_SCRIPT" restart-modified'
$end_marker
EOF
)

  if grep -qF "$start_marker" "$ZSHRC_FILE"; then
    local tmp_file
    tmp_file=$(mktemp)
    awk -v start="$start_marker" -v end="$end_marker" '
      $0 == start { skip=1; next }
      $0 == end   { skip=0; next }
      !skip       { print }
    ' "$ZSHRC_FILE" > "$tmp_file"
    mv "$tmp_file" "$ZSHRC_FILE"
    log_ok "Replaced existing DataShifter aliases block"
  else
    log_ok "Added DataShifter aliases block"
  fi

  printf "\n%s\n" "$block" >> "$ZSHRC_FILE"
  log_warn "Run 'source $ZSHRC_FILE' or open a new terminal to use the aliases"
}

# -----------------------------------------------------------------------------
# 3. Install frontend npm dependencies if needed
# -----------------------------------------------------------------------------
step_frontend_deps() {
  log_step "Checking frontend dependencies"
  if [ ! -d "$FRONTEND_DIR" ]; then
    log_warn "Frontend directory not found at $FRONTEND_DIR, skipping"
    return 0
  fi

  if [ ! -d "$FRONTEND_DIR/node_modules" ] || \
     { [ -f "$FRONTEND_DIR/package-lock.json" ] && [ "$FRONTEND_DIR/package-lock.json" -nt "$FRONTEND_DIR/node_modules" ]; }; then
    log_warn "Installing npm packages in $FRONTEND_DIR..."
    (cd "$FRONTEND_DIR" && npm install --loglevel=error --no-audit --no-fund)
    log_ok "Frontend dependencies installed"
  else
    log_ok "Frontend dependencies are up to date"
  fi
}

# -----------------------------------------------------------------------------
# 4. Copy .env.example -> .env and set MDR (DB) username & password
# -----------------------------------------------------------------------------
step_env_setup() {
  log_step "Configuring backend environment ($ENV_FILE)"
  if [ ! -f "$ENV_EXAMPLE" ]; then
    log_err "Missing $ENV_EXAMPLE"
    exit 1
  fi

  if [ ! -f "$ENV_FILE" ]; then
    cp "$ENV_EXAMPLE" "$ENV_FILE"
    log_ok "Copied .env.example to .env"
  else
    log_ok ".env already exists"
  fi

  local current_user current_pass current_jwt new_user new_pass new_jwt
  current_user=$(grep -E '^DS_DB_USERNAME=' "$ENV_FILE" | head -n1 | cut -d'=' -f2- || true)
  current_pass=$(grep -E '^DS_DB_PASSWORD=' "$ENV_FILE" | head -n1 | cut -d'=' -f2- || true)
  current_jwt=$(grep -E '^DS_JWT_SECRET=' "$ENV_FILE" | head -n1 | cut -d'=' -f2- || true)

  read -r -p "  Enter MDR (DB) username [${current_user:-datashifter}]: " new_user
  new_user="${new_user:-${current_user:-datashifter}}"

  read -r -s -p "  Enter MDR (DB) password [keep current]: " new_pass
  echo ""
  new_pass="${new_pass:-$current_pass}"

  if [ -z "$current_jwt" ] || [ "$current_jwt" = "replace_with_a_256_bit_secret_key" ]; then
    if command -v openssl >/dev/null 2>&1; then
      new_jwt=$(openssl rand -hex 32)
    else
      new_jwt=$(LC_ALL=C tr -dc 'a-f0-9' < /dev/urandom | head -c 64)
    fi
    log_ok "Generated random 256-bit DS_JWT_SECRET"
  else
    new_jwt="$current_jwt"
    log_ok "Keeping existing DS_JWT_SECRET"
  fi

  local tmp_env
  tmp_env=$(mktemp)
  awk -v u="$new_user" -v p="$new_pass" -v j="$new_jwt" '
    /^DS_DB_USERNAME=/ { print "DS_DB_USERNAME=" u; found_u=1; next }
    /^DS_DB_PASSWORD=/ { print "DS_DB_PASSWORD=" p; found_p=1; next }
    /^DS_JWT_SECRET=/  { print "DS_JWT_SECRET=" j;  found_j=1; next }
    { print }
    END {
      if (!found_u) print "DS_DB_USERNAME=" u
      if (!found_p) print "DS_DB_PASSWORD=" p
      if (!found_j) print "DS_JWT_SECRET=" j
    }
  ' "$ENV_FILE" > "$tmp_env"
  mv "$tmp_env" "$ENV_FILE"
  log_ok "Updated DS_DB_USERNAME, DS_DB_PASSWORD, and DS_JWT_SECRET in $ENV_FILE"
}

# -----------------------------------------------------------------------------
# Checklist runner (add future steps here)
# -----------------------------------------------------------------------------
STEPS=(
  step_prerequisites
  step_aliases
  step_frontend_deps
  step_env_setup
)

printf "${BOLD}DataShifter Setup & Pre-flight Checklist${NC}\n"
for step in "${STEPS[@]}"; do
  "$step"
done

printf "\n${GREEN}${BOLD}✓ Setup complete!${NC} You can now run ${CYAN}datashifter-start${NC}.\n"
