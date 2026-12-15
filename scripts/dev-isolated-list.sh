#!/bin/bash
#
# Lists the DB containers created by `make dev-isolated` and the apps using them.
#
# Containers are found by the `biblivre.dev-isolated` label, or by the
# `biblivre-<name>-db` naming scheme for containers created before the label
# existed. Apps are Java processes listening on their SERVER_PORT and are
# matched to a container through their DATABASE_PORT environment variable, so
# an app shows up even when it holds no open database connection. Apps whose
# DATABASE_PORT matches no isolated container and has nothing listening on it
# are listed separately, since they hold their port without a usable database.

YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

# Prints the value of an environment variable of a process (own processes only).
proc_env() {
	local pid="$1" var="$2"
	ps eww -o command= -p "$pid" 2>/dev/null | tr ' ' '\n' | sed -n "s/^$var=//p" | tail -1
}

is_listening() {
	local port="$1"
	lsof -nP -iTCP:"$port" -sTCP:LISTEN >/dev/null 2>&1
}

# Apps: "<server port> <db port> <cwd>" for each Java process listening on its SERVER_PORT.
apps=""
for pid in $(ps -axo pid=,comm= | awk '$2 ~ /(^|\/)java$/ {print $1}'); do
	server_port=$(proc_env "$pid" SERVER_PORT)
	db_port=$(proc_env "$pid" DATABASE_PORT)
	[[ -n "$server_port" && -n "$db_port" ]] || continue
	lsof -nP -a -p "$pid" -iTCP:"$server_port" -sTCP:LISTEN >/dev/null 2>&1 || continue
	cwd=$(lsof -a -p "$pid" -d cwd -Fn 2>/dev/null | sed -n 's/^n//p')
	apps="$apps$server_port $db_port $pid $cwd
"
done

# Labelled containers, plus unlabelled ones following the naming scheme.
containers=$(
	{
		docker ps -a --filter label=biblivre.dev-isolated --format '{{.Names}}'
		docker ps -a --format '{{.Names}}' | grep -E '^biblivre-.+-db$' | grep -vxE 'biblivre-(dev|e2e)-db'
	} | sort -u
)

container_ports=" "
if [[ -z "$containers" ]]; then
	echo -e "${YELLOW}No dev-isolated instances found${NC}"
else
	printf "%-30s %-36s %-8s %-10s %s\n" NAME CONTAINER DB_PORT STATE APP
	for c in $containers; do
		name=$(docker inspect -f '{{index .Config.Labels "biblivre.dev-isolated"}}' "$c")
		[[ -z "$name" ]] && name="${c#biblivre-}" && name="${name%-db} (unlabelled)"
		state=$(docker inspect -f '{{.State.Status}}' "$c")
		port=$(docker inspect -f '{{with index .HostConfig.PortBindings "5432/tcp"}}{{(index . 0).HostPort}}{{end}}' "$c")
		container_ports="$container_ports$port "
		urls=$(printf '%s' "$apps" | awk -v p="$port" '$2 == p {printf "%shttp://localhost:%s", (n++ ? " " : ""), $1}')
		printf "%-30s %-36s %-8s %-10s %s\n" "$name" "$c" "$port" "$state" "${urls:--}"
	done
fi

# Apps pointing at a DB port with no isolated container and nothing listening.
orphans=""
while read -r server_port db_port pid cwd; do
	[[ -n "$server_port" ]] || continue
	case "$container_ports" in *" $db_port "*) continue ;; esac
	is_listening "$db_port" && continue
	orphans="$orphans$(printf "%-24s %-8s %-8s %s" "http://localhost:$server_port" "$db_port" "$pid" "$cwd")
"
done <<EOF
$apps
EOF

if [[ -n "$orphans" ]]; then
	echo
	echo -e "${RED}Apps whose database is not running (stop them with kill <PID>):${NC}"
	printf "%-24s %-8s %-8s %s\n" APP DB_PORT PID DIRECTORY
	printf '%s' "$orphans"
fi
