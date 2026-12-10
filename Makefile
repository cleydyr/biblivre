# Biblivre Development Shortcuts
# Usage: make <command>

# Default target
.DEFAULT_GOAL := help

# Variables
MAVEN_OPTS := -XX:+UnlockExperimentalVMOptions --enable-preview
DEBUG_OPTS := -agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005
# spring-boot:run does not need tests. Skip testCompile (JDT stubs in
# target/test-classes). Main stubs are stripped in process-resources
# (see maven-antrun-plugin delete-jdt-stubs).
SPRING_BOOT_RUN_ARGS := -Dmaven.test.skip=true
DOCKER_COMPOSE_FILE := docker-compose.yml
E2E_COMPOSE_FILE := $(CURDIR)/docker-compose.e2e.yml
E2E_BASE_URL := http://localhost:8090
DOCKER_COMPOSE := docker compose
# Extra instance with its own DB container, volume, and ports (see dev-isolated).
# Defaults to the checkout's directory name, so each worktree gets its own database.
ISOLATED_NAME ?= $(notdir $(CURDIR))
ISOLATED_DB_PORT ?= 5434
ISOLATED_APP_PORT ?= 8093
ISOLATED_DB_CONTAINER = biblivre-$(ISOLATED_NAME)-db
ISOLATED_DB_VOLUME = biblivre_$(subst -,_,$(ISOLATED_NAME))_db_data

# Colors for output
RED := \033[0;31m
GREEN := \033[0;32m
YELLOW := \033[1;33m
NC := \033[0m # No Color

.PHONY: help dev dev-spa dev-isolated dev-isolated-db dev-isolated-db-stop dev-isolated-clean dev-isolated-list debug build test clean format check docker-up docker-down spa-dev spa-stop spa-setup frontend-dev frontend-stop frontend-build e2e e2e-build e2e-run e2e-up e2e-down e2e-wait e2e-test smoke

help: ## Show this help message
	@echo "$(GREEN)Biblivre Development Shortcuts$(NC)"
	@echo "================================"
	@grep -E '^[a-zA-Z0-9_-]+:.*?## .*$$' $(MAKEFILE_LIST) | sort | awk 'BEGIN {FS = ":.*?## "}; {printf "$(YELLOW)%-20s$(NC) %s\n", $$1, $$2}'

# Development Commands
dev: ## Run Spring Boot application with hot reload
	@$(MAKE) db-start
	@echo "$(GREEN)Starting Spring Boot application with hot reload...$(NC)"
	@set -a; [ -f .env.dev ] && . ./.env.dev; set +a; \
	export MAVEN_OPTS="$(MAVEN_OPTS)" BIBLIVRE_CORS_ENABLED=true && mvn spring-boot:run -Dspring-boot.run.profiles=developer $(SPRING_BOOT_RUN_ARGS)

debug: ## Run Spring Boot application with debug port 5005 exposed
	@$(MAKE) db-start
	@echo "$(GREEN)Starting Spring Boot application with debug on port 5005...$(NC)"
	@echo "$(YELLOW)Connect your IDE debugger to localhost:5005$(NC)"
	@set -a; [ -f .env.dev ] && . ./.env.dev; set +a; \
	export MAVEN_OPTS="$(MAVEN_OPTS) $(DEBUG_OPTS)" BIBLIVRE_CORS_ENABLED=true && mvn spring-boot:run -Dspring-boot.run.profiles=developer -Dskip.yarn=true $(SPRING_BOOT_RUN_ARGS)

debug-suspend: ## Run Spring Boot application with debug port 5005, suspend until debugger connects
	@$(MAKE) db-start
	@echo "$(GREEN)Starting Spring Boot application with debug (suspended) on port 5005...$(NC)"
	@echo "$(YELLOW)Application will wait for debugger connection on localhost:5005$(NC)"
	@set -a; [ -f .env.dev ] && . ./.env.dev; set +a; \
	export MAVEN_OPTS="$(MAVEN_OPTS) -agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=*:5005" BIBLIVRE_CORS_ENABLED=true && mvn spring-boot:run -Dspring-boot.run.profiles=developer $(SPRING_BOOT_RUN_ARGS)

# Build Commands
build: ## Clean build the entire project
	@echo "$(GREEN)Building project...$(NC)"
	@mvn clean package

build-fast: ## Fast build without tests and checks
	@echo "$(GREEN)Fast build without tests...$(NC)"
	@mvn clean package -DskipTests -Dspotless.check.skip=true -Dspotbugs.skip=true -Dpmd.skip=true -Dskip.yarn=true

build-docker: ## Build with Docker Compose profile
	@echo "$(GREEN)Building for Docker Compose...$(NC)"
	@mvn clean package -P docker-compose

# Testing Commands
test: ## Run all Java tests
	@echo "$(GREEN)Running Java tests...$(NC)"
	@mvn test -P developer

test-specific: ## Run specific test class (usage: make test-specific TEST=OrderDAOImplTest)
	@echo "$(GREEN)Running test: $(TEST)$(NC)"
	@mvn test -P developer -Dtest=$(TEST)

smoke: ## Boot developer-profile server against docker-compose.dev DB, then stop
	@echo "$(GREEN)Running developer-mode startup smoke...$(NC)"
	@./scripts/smoke-dev.sh

test-frontend: ## Run frontend tests
	@echo "$(GREEN)Running frontend tests...$(NC)"
	@cd src/main/frontend && yarn test

e2e: e2e-build e2e-run ## Build Biblivre, run it in Docker, and execute Playwright e2e tests

e2e-build: ## Build Biblivre WAR for the e2e Docker environment
	@echo "$(GREEN)Building Biblivre for e2e...$(NC)"
	@export NODE_ENV=production BABEL_ENV=production BUILD_PATH=../resources/META-INF/resources/static/ PUBLIC_URL=/static/ && \
	mvn clean package -DskipTests -Dspotless.check.skip=true -Dspotbugs.skip=true -Dpmd.skip=true

e2e-run: ## Start Biblivre in Docker and run Playwright e2e tests
	@set -e; \
	trap '$(DOCKER_COMPOSE) -f $(E2E_COMPOSE_FILE) down -v' EXIT; \
	echo "$(GREEN)Starting Biblivre e2e environment...$(NC)"; \
	$(DOCKER_COMPOSE) -f $(E2E_COMPOSE_FILE) up -d --pull missing; \
	$(MAKE) e2e-wait; \
	echo "$(GREEN)Running Playwright e2e tests...$(NC)"; \
	( cd e2e && yarn install --immutable && yarn install:browsers && \
	BIBLIVRE_BASE_URL=$(E2E_BASE_URL) CI=1 yarn test )

e2e-up: e2e-build ## Start Biblivre e2e Docker environment (without running tests)
	@echo "$(GREEN)Starting Biblivre e2e environment...$(NC)"
	@$(DOCKER_COMPOSE) -f $(E2E_COMPOSE_FILE) up -d --pull missing
	@$(MAKE) e2e-wait
	@echo "$(YELLOW)Run tests with: make e2e-test$(NC)"

e2e-down: ## Stop Biblivre e2e Docker environment
	@echo "$(GREEN)Stopping Biblivre e2e environment...$(NC)"
	@$(DOCKER_COMPOSE) -f $(E2E_COMPOSE_FILE) down -v

e2e-wait: ## Wait until the e2e Biblivre instance is ready
	@echo "$(YELLOW)Waiting for Biblivre at $(E2E_BASE_URL)...$(NC)"
	@timeout=240; \
	while [ $$timeout -gt 0 ]; do \
		if curl -sf $(E2E_BASE_URL)/spa/login > /dev/null 2>&1; then \
			echo "$(GREEN)Biblivre is ready at $(E2E_BASE_URL)$(NC)"; \
			exit 0; \
		fi; \
		sleep 2; \
		timeout=$$((timeout-2)); \
	done; \
	echo "$(RED)Biblivre did not become ready at $(E2E_BASE_URL)$(NC)"; \
	exit 1

e2e-test: ## Run Playwright e2e tests against a running e2e environment
	@echo "$(GREEN)Running Playwright e2e tests...$(NC)"
	@cd e2e && yarn install --immutable && yarn install:browsers && \
	BIBLIVRE_BASE_URL=$(E2E_BASE_URL) CI=1 yarn test

# Code Quality Commands
format: ## Format code using Spotless
	@echo "$(GREEN)Formatting code...$(NC)"
	@mvn spotless:apply

check: ## Run all code quality checks
	@echo "$(GREEN)Running code quality checks...$(NC)"
	@mvn verify

check-security: ## Run security audit
	@echo "$(GREEN)Running security audit...$(NC)"
	@mvn org.owasp:dependency-check-maven:check

# Frontend Commands
spa-setup: ## Install spa-frontend dependencies
	@echo "$(GREEN)Installing spa-frontend dependencies...$(NC)"
	@cd src/main/spa-frontend && yarn install

spa-dev: spa-setup ## Start Vite dev server for spa-frontend HMR (use with `make dev` or `make dev-spa`)
	@echo "$(GREEN)Starting spa-frontend Vite dev server on http://localhost:5173$(NC)"
	@echo "$(YELLOW)Browse the SPA at http://localhost:8090/spa/ (Spring Boot must be running with BIBLIVRE_VITE_DEV_SERVER set)$(NC)"
	@cd src/main/spa-frontend && yarn dev

spa-stop: ## Stop the spa-frontend Vite dev server listening on port 5173
	@port=5173; \
	pids=$$(lsof -t -nP -iTCP:$$port -sTCP:LISTEN 2>/dev/null || true); \
	if [ -z "$$pids" ]; then \
		echo "$(YELLOW)No process is listening on port $$port$(NC)"; \
		exit 0; \
	fi; \
	if ! curl -sf "http://127.0.0.1:$$port/@vite/client" >/dev/null 2>&1 \
		&& ! curl -sf "http://[::1]:$$port/@vite/client" >/dev/null 2>&1; then \
		echo "$(RED)Port $$port is in use, but it does not look like a Vite dev server (pid $$pids)$(NC)"; \
		exit 1; \
	fi; \
	echo "$(GREEN)Stopping Vite dev server on port $$port (pid $$pids)$(NC)"; \
	kill $$pids; \
	sleep 1; \
	still=$$(lsof -t -nP -iTCP:$$port -sTCP:LISTEN 2>/dev/null || true); \
	if [ -n "$$still" ]; then \
		echo "$(YELLOW)Process $$still did not exit; sending SIGKILL$(NC)"; \
		kill -9 $$still; \
	fi

dev-spa: spa-setup ## Run backend + spa-frontend Vite HMR together
	@$(MAKE) db-start
	@echo "$(GREEN)Starting Spring Boot and spa-frontend Vite dev server...$(NC)"
	@echo "$(YELLOW)Browse the SPA at http://localhost:8090/spa/$(NC)"
	@set -a; [ -f .env.dev ] && . ./.env.dev; set +a; \
	export BIBLIVRE_VITE_DEV_SERVER=$${BIBLIVRE_VITE_DEV_SERVER:-http://localhost:5173}; \
	SPA_STARTED_BY_US=0; \
	if curl -sf "$$BIBLIVRE_VITE_DEV_SERVER/@vite/client" >/dev/null 2>&1; then \
		echo "$(YELLOW)Vite dev server already running at $$BIBLIVRE_VITE_DEV_SERVER — reusing it$(NC)"; \
	else \
		(cd src/main/spa-frontend && yarn dev) & SPA_PID=$$!; \
		SPA_STARTED_BY_US=1; \
		echo "$(YELLOW)Waiting for Vite dev server...$(NC)"; \
		timeout=30; \
		while [ $$timeout -gt 0 ] && ! curl -sf "$$BIBLIVRE_VITE_DEV_SERVER/@vite/client" >/dev/null 2>&1; do \
			if ! kill -0 $$SPA_PID 2>/dev/null; then \
				echo "$(RED)Vite dev server failed to start$(NC)"; \
				exit 1; \
			fi; \
			sleep 1; \
			timeout=$$((timeout-1)); \
		done; \
		if [ $$timeout -le 0 ]; then \
			echo "$(RED)Vite dev server did not become ready at $$BIBLIVRE_VITE_DEV_SERVER$(NC)"; \
			kill $$SPA_PID 2>/dev/null || true; \
			exit 1; \
		fi; \
		echo "$(GREEN)Vite dev server is ready$(NC)"; \
	fi; \
	trap 'if [ "$$SPA_STARTED_BY_US" = "1" ]; then kill $$SPA_PID 2>/dev/null || true; fi' EXIT INT TERM; \
	export MAVEN_OPTS="$(MAVEN_OPTS)" BIBLIVRE_CORS_ENABLED=true BIBLIVRE_VITE_DEV_SERVER; \
	mvn spring-boot:run -Dspring-boot.run.profiles=developer $(SPRING_BOOT_RUN_ARGS)

frontend-setup: spa-setup ## Alias for spa-setup

frontend-dev: spa-dev ## Alias for spa-dev

frontend-stop: spa-stop ## Alias for spa-stop

frontend-build: spa-setup ## Build spa-frontend for production
	@echo "$(GREEN)Building spa-frontend...$(NC)"
	@cd src/main/spa-frontend && yarn build

# Docker Commands
docker-up: ## Start Docker Compose environment
	@echo "$(GREEN)Starting Docker Compose environment...$(NC)"
	@$(DOCKER_COMPOSE) -f $(DOCKER_COMPOSE_FILE) up -d

docker-down: ## Stop Docker Compose environment
	@echo "$(GREEN)Stopping Docker Compose environment...$(NC)"
	@$(DOCKER_COMPOSE) -f $(DOCKER_COMPOSE_FILE) down

docker-logs: ## View Docker Compose logs
	@$(DOCKER_COMPOSE) -f $(DOCKER_COMPOSE_FILE) logs -f

docker-rebuild: ## Rebuild and restart Docker Compose
	@echo "$(GREEN)Rebuilding Docker Compose environment...$(NC)"
	@$(DOCKER_COMPOSE) -f $(DOCKER_COMPOSE_FILE) down
	@$(DOCKER_COMPOSE) -f $(DOCKER_COMPOSE_FILE) build --no-cache
	@$(DOCKER_COMPOSE) -f $(DOCKER_COMPOSE_FILE) up -d

# Database Commands
db-start: ## Start PostgreSQL database container (called automatically by dev/debug)
	@echo "$(GREEN)Ensuring PostgreSQL database is running...$(NC)"
	@if ! docker ps --format '{{.Names}}' | grep -q biblivre-dev-db; then \
		echo "$(YELLOW)Starting PostgreSQL container...$(NC)"; \
		$(DOCKER_COMPOSE) -f docker-compose.dev.yml up -d database; \
		echo "$(YELLOW)Waiting for database to be ready...$(NC)"; \
		timeout=60; \
		while [ $$timeout -gt 0 ] && ! docker exec biblivre-dev-db pg_isready -U biblivre -d biblivre4 > /dev/null 2>&1; do \
			sleep 2; \
			timeout=$$((timeout-2)); \
		done; \
		if [ $$timeout -le 0 ]; then \
			echo "$(RED)Database failed to start within 60 seconds$(NC)"; \
			exit 1; \
		fi; \
		echo "$(GREEN)Database is ready!$(NC)"; \
	else \
		echo "$(YELLOW)Database container is already running$(NC)"; \
	fi

db-stop: ## Stop PostgreSQL database container
	@echo "$(GREEN)Stopping PostgreSQL database container...$(NC)"
	@$(DOCKER_COMPOSE) -f docker-compose.dev.yml down

db-logs: ## View database logs
	@echo "$(GREEN)Viewing database logs...$(NC)"
	@$(DOCKER_COMPOSE) -f docker-compose.dev.yml logs -f database

db-shell: ## Connect to database shell
	@echo "$(GREEN)Connecting to database shell...$(NC)"
	@docker exec -it biblivre-dev-db psql -U biblivre -d biblivre4

db-reset: ## Reset database to initial state
	@echo "$(RED)Resetting database...$(NC)"
	@$(DOCKER_COMPOSE) -f docker-compose.dev.yml down -v
	@$(DOCKER_COMPOSE) -f docker-compose.dev.yml up -d database
	@echo "$(YELLOW)Waiting for database to initialize...$(NC)"
	@timeout=60; \
	while [ $$timeout -gt 0 ] && ! docker exec biblivre-dev-db pg_isready -U biblivre -d biblivre4 > /dev/null 2>&1; do \
		sleep 2; \
		timeout=$$((timeout-2)); \
	done; \
	echo "$(GREEN)Database reset complete!$(NC)"

dev-isolated: ## Run an extra instance on its own DB container (vars: ISOLATED_NAME, ISOLATED_DB_PORT, ISOLATED_APP_PORT)
	@if lsof -nP -iTCP:$(ISOLATED_APP_PORT) -sTCP:LISTEN >/dev/null 2>&1; then \
		echo "$(RED)Port $(ISOLATED_APP_PORT) is already in use; pick another with ISOLATED_APP_PORT=<port>$(NC)"; \
		exit 1; \
	fi
	@$(MAKE) dev-isolated-db
	@echo "$(GREEN)Starting Biblivre at http://localhost:$(ISOLATED_APP_PORT) on database $(ISOLATED_DB_CONTAINER) (port $(ISOLATED_DB_PORT))...$(NC)"
	@set -a; [ -f .env.dev ] && . ./.env.dev; set +a; \
	export MAVEN_OPTS="$(MAVEN_OPTS)" BIBLIVRE_CORS_ENABLED=true \
		DATABASE_HOST_NAME=localhost DATABASE_PORT=$(ISOLATED_DB_PORT) \
		PGDATABASE=biblivre4 PGUSER=biblivre PGPASSWORD=abracadabra \
		SERVER_PORT=$(ISOLATED_APP_PORT) && \
	mvn spring-boot:run -Dspring-boot.run.profiles=developer $(SPRING_BOOT_RUN_ARGS)

dev-isolated-db: ## Start only the isolated instance's DB container (created on first run)
	@if docker ps --format '{{.Names}}' | grep -qx '$(ISOLATED_DB_CONTAINER)'; then \
		echo "$(YELLOW)Database container $(ISOLATED_DB_CONTAINER) is already running$(NC)"; \
	elif docker ps -a --format '{{.Names}}' | grep -qx '$(ISOLATED_DB_CONTAINER)'; then \
		echo "$(YELLOW)Starting existing container $(ISOLATED_DB_CONTAINER)...$(NC)"; \
		docker start $(ISOLATED_DB_CONTAINER) >/dev/null || exit 1; \
	else \
		if lsof -nP -iTCP:$(ISOLATED_DB_PORT) -sTCP:LISTEN >/dev/null 2>&1; then \
			echo "$(RED)Port $(ISOLATED_DB_PORT) is already in use; pick another with ISOLATED_DB_PORT=<port>$(NC)"; \
			exit 1; \
		fi; \
		echo "$(YELLOW)Creating container $(ISOLATED_DB_CONTAINER) on port $(ISOLATED_DB_PORT) (volume $(ISOLATED_DB_VOLUME))...$(NC)"; \
		docker run -d --name $(ISOLATED_DB_CONTAINER) -p $(ISOLATED_DB_PORT):5432 \
			--label biblivre.dev-isolated=$(ISOLATED_NAME) \
			-e POSTGRES_USER=biblivre -e POSTGRES_PASSWORD=abracadabra -e POSTGRES_DB=biblivre4 \
			-v "$(CURDIR)/sql/biblivre4.sql:/docker-entrypoint-initdb.d/populate-initial-data.sql:ro" \
			-v $(ISOLATED_DB_VOLUME):/var/lib/postgresql \
			$${BIBLIVRE_POSTGRES_IMAGE:-pgvector/pgvector:pg18} >/dev/null || exit 1; \
	fi; \
	echo "$(YELLOW)Waiting for database to be ready...$(NC)"; \
	timeout=120; \
	while [ $$timeout -gt 0 ] && ! docker exec $(ISOLATED_DB_CONTAINER) pg_isready -h 127.0.0.1 -U biblivre -d biblivre4 >/dev/null 2>&1; do \
		sleep 2; \
		timeout=$$((timeout-2)); \
	done; \
	if [ $$timeout -le 0 ]; then \
		echo "$(RED)Database failed to start within 120 seconds$(NC)"; \
		exit 1; \
	fi; \
	echo "$(GREEN)Database is ready on port $(ISOLATED_DB_PORT)$(NC)"

dev-isolated-list: ## List DB containers created by dev-isolated and the app using each
	@containers=$$(docker ps -a --filter label=biblivre.dev-isolated --format '{{.Names}}'); \
	if [ -z "$$containers" ]; then \
		echo "$(YELLOW)No dev-isolated instances found$(NC)"; \
		exit 0; \
	fi; \
	printf "%-24s %-36s %-8s %-10s %s\n" NAME CONTAINER DB_PORT STATE APP; \
	for c in $$containers; do \
		name=$$(docker inspect -f '{{index .Config.Labels "biblivre.dev-isolated"}}' $$c); \
		state=$$(docker inspect -f '{{.State.Status}}' $$c); \
		port=$$(docker inspect -f '{{with index .HostConfig.PortBindings "5432/tcp"}}{{(index . 0).HostPort}}{{end}}' $$c); \
		app="-"; \
		if [ "$$state" = running ] && [ -n "$$port" ]; then \
			urls=""; \
			for pid in $$(lsof -nP -a -c java -iTCP:$$port -sTCP:ESTABLISHED -t 2>/dev/null | sort -u); do \
				for p in $$(lsof -nP -a -p $$pid -iTCP -sTCP:LISTEN 2>/dev/null | awk 'NR>1 {sub(/.*:/, "", $$9); print $$9}' | sort -un); do \
					[ "$$p" = 35729 ] && continue; \
					urls="$$urls http://localhost:$$p"; \
				done; \
			done; \
			[ -n "$$urls" ] && app="$${urls# }"; \
		fi; \
		printf "%-24s %-36s %-8s %-10s %s\n" "$$name" "$$c" "$$port" "$$state" "$$app"; \
	done

dev-isolated-db-stop: ## Stop the isolated instance's DB container (keeps its data)
	@docker stop $(ISOLATED_DB_CONTAINER)

dev-isolated-clean: ## Remove the isolated instance's DB container and volume (deletes its data)
	@echo "$(RED)Removing $(ISOLATED_DB_CONTAINER) and volume $(ISOLATED_DB_VOLUME)...$(NC)"
	@docker rm -f $(ISOLATED_DB_CONTAINER) >/dev/null 2>&1 || true
	@docker volume rm $(ISOLATED_DB_VOLUME) >/dev/null 2>&1 || true

db-setup: ## Set up local PostgreSQL database (manual installation)
	@echo "$(GREEN)Setting up database...$(NC)"
	@sudo -u postgres psql < sql/createdatabase.sql
	@sudo -u postgres psql biblivre4 < sql/biblivre4.sql

# Utility Commands
clean: ## Clean all build artifacts
	@echo "$(GREEN)Cleaning build artifacts...$(NC)"
	@mvn clean
	@cd src/main/frontend && rm -rf node_modules dist build

logs: ## View application logs
	@echo "$(GREEN)Viewing application logs...$(NC)"
	@tail -f logs/biblivre-logger.log

full-setup: ## Complete development setup
	@echo "$(GREEN)Running complete development setup...$(NC)"
	@$(MAKE) clean
	@$(MAKE) frontend-setup
	@$(MAKE) build

# Development workflow shortcuts
quick-dev: ## Quick development start (build + debug)
	@echo "$(GREEN)Quick development start...$(NC)"
	@$(MAKE) build-fast
	@$(MAKE) debug

full-dev: ## Full development start (clean build + frontend + debug)
	@echo "$(GREEN)Full development start...$(NC)"
	@$(MAKE) clean
	@$(MAKE) frontend-setup
	@$(MAKE) build
	@$(MAKE) debug

prod: ## Run Spring Boot application in production mode (no CORS)
	@$(MAKE) db-start
	@echo "$(GREEN)Starting Spring Boot application in production mode...$(NC)"
	@echo "$(YELLOW)CORS is disabled for security$(NC)"
	@export MAVEN_OPTS="$(MAVEN_OPTS)" && mvn spring-boot:run $(SPRING_BOOT_RUN_ARGS)