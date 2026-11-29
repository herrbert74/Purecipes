#!/usr/bin/env bash
set -euo pipefail

MAX_ATTEMPTS="${GRADLE_RETRY_ATTEMPTS:-3}"
BASE_DELAY_SECONDS="${GRADLE_RETRY_DELAY_SECONDS:-15}"
KILL_CRASHPAD="${GRADLE_KILL_CRASHPAD:-false}"

log_file="$(mktemp)"
cleanup() {
	rm -f "${log_file}"
	if [[ "${KILL_CRASHPAD}" == "true" ]]; then
		killall -INT crashpad_handler || true
	fi
}
trap cleanup EXIT

attempt=1
while true; do
	: > "${log_file}"
	set +e
	./gradlew "$@" 2>&1 | tee "${log_file}"
	status="${PIPESTATUS[0]}"
	set -e

	if [[ "${status}" -eq 0 ]]; then
		exit 0
	fi

	if [[ "${attempt}" -lt "${MAX_ATTEMPTS}" ]] && grep -Eqi 'Received status code 429|Too Many Requests|Received status code 50[234]|Connection reset|Read timed out' "${log_file}"; then
		delay=$((BASE_DELAY_SECONDS * attempt))
		echo "::warning::Gradle failed with a transient network/rate-limit error (attempt ${attempt}/${MAX_ATTEMPTS}); retrying in ${delay}s..."
		sleep "${delay}"
		attempt=$((attempt + 1))
		continue
	fi

	exit "${status}"
done
