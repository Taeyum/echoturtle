#!/usr/bin/env bash

set -eo pipefail

usage() {
  cat <<'EOF'
Usage:
  rtabmap_multisession_merge_verify.sh OUTPUT_DB INPUT_DB [INPUT_DB ...]

Examples:
  # Reprocess one accumulated multi-session DB into a merged verification DB.
  bash edge/jetson/scripts/rtabmap_multisession_merge_verify.sh \
    ~/.ros/rtabmap/mari_multisession_merged.db \
    ~/.ros/rtabmap/mari_multisession.db

  # Append/reprocess multiple session DBs into one merged verification DB.
  bash edge/jetson/scripts/rtabmap_multisession_merge_verify.sh \
    ~/.ros/rtabmap/mari_multisession_merged.db \
    ~/.ros/rtabmap/session_a.db \
    ~/.ros/rtabmap/session_b.db

Environment:
  RTABMAP_MERGE_OVERWRITE=true   Replace OUTPUT_DB if it already exists.
  RTABMAP_ASSEMBLE_GRID=false    Skip "-g2 -db" occupancy-grid assembly.
  RTABMAP_REPROCESS_EXTRA_ARGS   Extra arguments appended to rtabmap-reprocess.
EOF
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  usage
  exit 0
fi

if (($# < 2)); then
  usage
  exit 1
fi

OUTPUT_DB="$1"
shift
INPUT_DBS=("$@")

if [[ -f /opt/ros/humble/setup.bash ]]; then
  # shellcheck disable=SC1091
  source /opt/ros/humble/setup.bash
fi

if ! command -v rtabmap-reprocess >/dev/null 2>&1; then
  echo "[ERROR] rtabmap-reprocess is not available."
  echo "[HINT] Install/source RTAB-Map ROS2 environment first."
  exit 1
fi

if ! command -v rtabmap-info >/dev/null 2>&1; then
  echo "[ERROR] rtabmap-info is not available."
  echo "[HINT] Install/source RTAB-Map ROS2 environment first."
  exit 1
fi

for db in "${INPUT_DBS[@]}"; do
  if [[ ! -f "${db}" ]]; then
    echo "[ERROR] Input DB does not exist: ${db}"
    exit 1
  fi
done

if [[ -e "${OUTPUT_DB}" && "${RTABMAP_MERGE_OVERWRITE:-false}" != "true" ]]; then
  echo "[ERROR] Output DB already exists: ${OUTPUT_DB}"
  echo "[HINT] Set RTABMAP_MERGE_OVERWRITE=true to replace it."
  exit 1
fi

mkdir -p "$(dirname "${OUTPUT_DB}")"

if [[ -e "${OUTPUT_DB}" ]]; then
  rm -f "${OUTPUT_DB}"
fi

REPORT_DIR="${OUTPUT_DB%.*}_merge_report"
mkdir -p "${REPORT_DIR}"

INPUT_SPEC="$(IFS=';'; echo "${INPUT_DBS[*]}")"
REPROCESS_ARGS=()

if ((${#INPUT_DBS[@]} > 1)); then
  REPROCESS_ARGS+=("-a")
fi

if [[ "${RTABMAP_ASSEMBLE_GRID:-true}" == "true" ]]; then
  REPROCESS_ARGS+=("-g2" "-db")
fi

echo "[INFO] RTAB-Map multi-session map merge verification"
echo "[INFO] output_db=${OUTPUT_DB}"
echo "[INFO] input_count=${#INPUT_DBS[@]}"
echo "[INFO] input_spec=${INPUT_SPEC}"
echo "[INFO] report_dir=${REPORT_DIR}"
echo "[INFO] assemble_grid=${RTABMAP_ASSEMBLE_GRID:-true}"

{
  echo "# RTAB-Map multi-session merge report"
  echo
  echo "output_db=${OUTPUT_DB}"
  echo "input_count=${#INPUT_DBS[@]}"
  echo "input_spec=${INPUT_SPEC}"
  echo "assemble_grid=${RTABMAP_ASSEMBLE_GRID:-true}"
  echo
  echo "## Input DB files"
  for db in "${INPUT_DBS[@]}"; do
    ls -lh "${db}"
  done
} >"${REPORT_DIR}/summary.txt"

for i in "${!INPUT_DBS[@]}"; do
  rtabmap-info "${INPUT_DBS[$i]}" >"${REPORT_DIR}/input_${i}_info.txt"
done

# shellcheck disable=SC2086
rtabmap-reprocess \
  "${REPROCESS_ARGS[@]}" \
  "${INPUT_SPEC}" \
  "${OUTPUT_DB}" \
  ${RTABMAP_REPROCESS_EXTRA_ARGS:-} \
  2>&1 | tee "${REPORT_DIR}/reprocess.log"

rtabmap-info "${OUTPUT_DB}" >"${REPORT_DIR}/output_info.txt"

{
  echo
  echo "## Output DB file"
  ls -lh "${OUTPUT_DB}"
  echo
  echo "## Generated files"
  find "${REPORT_DIR}" -maxdepth 1 -type f -printf '%f\n' | sort
} >>"${REPORT_DIR}/summary.txt"

echo "[OK] Merge verification DB generated: ${OUTPUT_DB}"
echo "[OK] Report generated: ${REPORT_DIR}"
echo "[NEXT] Open the result:"
echo "  rtabmap-databaseViewer ${OUTPUT_DB}"
