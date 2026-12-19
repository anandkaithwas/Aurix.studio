#!/usr/bin/env bash
set -euo pipefail

# AURIX Studio documentation-only progress checkpoint script.
# - Stages ONLY the four designated documentation files.
# - Never stages the whole repo, never force-pushes, never resets/discards changes.
# - Never commits secrets/build artifacts.

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

EXPECTED_BRANCH="${1:-docs/project-progress-checkpoint}"
REMOTE="${REMOTE:-origin}"
DOCS=(
  "docs/PROJECT_STATUS.md"
  "docs/DEVELOPMENT_LOG.md"
  "docs/NEXT_STEPS.md"
  "docs/AGENT_HANDOFF.md"
)

die() { echo "ERROR: $*" >&2; exit 1; }
info() { echo "==> $*"; }

command -v git >/dev/null 2>&1 || die "git is not available on PATH."

git rev-parse --is-inside-work-tree >/dev/null 2>&1 || die "Not inside a Git repository: $REPO_ROOT"

CURRENT_BRANCH="$(git branch --show-current || true)"
[ -n "$CURRENT_BRANCH" ] || die "Detached HEAD detected. Check out the correct branch before saving progress."
[ "$CURRENT_BRANCH" = "$EXPECTED_BRANCH" ] || die "Current branch is '$CURRENT_BRANCH' but expected '$EXPECTED_BRANCH'. Pass the expected branch as arg1 to override intentionally."

git remote get-url "$REMOTE" >/dev/null 2>&1 || die "Remote '$REMOTE' is not configured."

for f in "${DOCS[@]}"; do
  [ -f "$f" ] || die "Required documentation file missing: $f"
done

info "Repository: $REPO_ROOT"
info "Branch: $CURRENT_BRANCH"
info "Remote: $REMOTE ($(git remote get-url "$REMOTE"))"
info "Current git status:"
git status --short || true

# Refuse if staged changes already exist (avoid accidental mixed commits).
if ! git diff --cached --quiet; then
  die "Index already has staged changes. Unstage or commit them separately; this script only stages the four documentation files."
fi

# Ensure there is something to commit in the designated docs.
CHANGED=()
for f in "${DOCS[@]}"; do
  if ! git diff --quiet -- "$f" || ! git diff --cached --quiet -- "$f" || [ -n "$(git ls-files --others --exclude-standard -- "$f")" ]; then
    CHANGED+=("$f")
  fi
done

if [ ${#CHANGED[@]} -eq 0 ]; then
  info "No documentation changes detected in designated files. Nothing to commit."
  exit 0
fi

# Secret/sensitive-content guard (basic patterns). Also block common artifact names.
SECRET_PATTERN='(AKIA[0-9A-Z]{16}|-----BEGIN (RSA|EC|OPENSSH|PGP) PRIVATE KEY-----|ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|xox[baprs]-[A-Za-z0-9-]{10,}|AIza[0-9A-Za-z\-_]{20,}|KEYSTORE_BASE64=|storePassword=|keyPassword=|ANDROID_KEYSTORE|AURIX_KEYSTORE|CLIENT_SECRET|API_KEY\s*=|PASSWORD\s*=|TOKEN\s*=)'
for f in "${DOCS[@]}"; do
  if grep -nE "$SECRET_PATTERN" "$f" >/tmp/aurix_save_progress_secret_scan.txt 2>/dev/null; then
    echo "Potential secret/sensitive value detected in $f:" >&2
    cat /tmp/aurix_save_progress_secret_scan.txt >&2
    rm -f /tmp/aurix_save_progress_secret_scan.txt
    die "Refusing to stage/commit possible secret material."
  fi
  rm -f /tmp/aurix_save_progress_secret_scan.txt
  case "$f" in
    *.apk|*.aab|*.jks|*.keystore|*local.properties*|*.pem|*.p12) die "Refusing to handle sensitive/build artifact file: $f" ;;
  esac
done

info "Staging designated documentation files only:"
for f in "${DOCS[@]}"; do
  git add -- "$f"
  echo "  - $f"
done

# Verify only designated files are staged.
STAGED="$(git diff --cached --name-only)"
[ -n "$STAGED" ] || die "Nothing staged after git add (unexpected)."
while IFS= read -r staged; do
  [ -n "$staged" ] || continue
  allowed=false
  for f in "${DOCS[@]}"; do
    if [ "$staged" = "$f" ]; then allowed=true; break; fi
  done
  [ "$allowed" = true ] || die "Unexpected staged file: $staged (this script only allows the four documentation files)."
done <<< "$STAGED"

TS="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
MSG="docs: checkpoint AURIX Studio project status ($TS)"
info "Creating commit: $MSG"
git commit -m "$MSG"

git rev-parse --verify HEAD >/dev/null 2>&1 || die "Commit verification failed (HEAD missing)."
info "Commit created: $(git rev-parse --short HEAD)"

info "Pushing $CURRENT_BRANCH to $REMOTE/$CURRENT_BRANCH (no force)..."
git push -u "$REMOTE" "$CURRENT_BRANCH"

info "Push complete."
info "Final status:"
git status --short || true
