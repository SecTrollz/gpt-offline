#!/usr/bin/env bash
# Publish a new private repository using the user's existing GitHub CLI login.
# Never asks for or records a token. Never overwrites an existing repository.
set -euo pipefail
cd -- "$(dirname -- "$0")"
for tool in git gh sha256sum; do
  command -v "$tool" >/dev/null || { echo "Missing $tool" >&2; exit 1; }
done
if ! gh auth status --hostname github.com; then
  echo 'Authenticate in your own terminal with: gh auth login --hostname github.com --web' >&2
  exit 1
fi
account=$(gh api --hostname github.com user --jq .login)
uid=$(gh api --hostname github.com user --jq .id)
name=${1:-moto-local}
if [[ ! "$name" =~ ^[A-Za-z0-9._-]+$ || "$name" == "." || "$name" == ".." ]]; then
  echo 'Invalid repository name.' >&2; exit 1
fi
repo="$account/$name"
if [[ -e .git || -L .git ]]; then
  echo 'This folder is already a Git repository. Refusing to overwrite or republish.' >&2
  exit 1
fi
if git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo 'Move project out of its enclosing Git repository first.' >&2; exit 1
fi
if gh repo view "$repo" >/dev/null 2>&1; then
  echo "Repository already exists: $repo. Choose a different name." >&2; exit 1
fi
git init -b main
git add -- .gitignore COPYRIGHT APP-METADATA.json README.md DEVICE-CHECKS.md install.sh publish-and-build.sh android termux assets .github/workflows/android.yml
git -c user.name='Evan H Sausage' -c user.email="$uid+$account@users.noreply.github.com" commit -m 'Initial Moto Local companion release'
commit=$(git rev-parse HEAD)
gh repo create "$repo" --private --description 'Moto Local: independent offline-first Android assistant by Evan H Sausage'
git remote add origin "https://github.com/$repo.git"
git -c credential.helper= -c 'credential.helper=!gh auth git-credential' push -u origin main
echo "Repository: https://github.com/$repo"
echo 'Waiting for the build of this exact commit...'
run_id=''
for attempt in $(seq 1 36); do
  run_id=$(gh run list --repo "$repo" --workflow android.yml --commit "$commit" --event push --json databaseId --jq '.[0].databaseId // empty' 2>/dev/null || true)
  [[ "$run_id" =~ ^[0-9]+$ ]] && break
  sleep 5
done
if [[ ! "$run_id" =~ ^[0-9]+$ ]]; then
  echo "Build not found yet. Check https://github.com/$repo/actions" >&2; exit 1
fi
echo "Build: https://github.com/$repo/actions/runs/$run_id"
gh run watch "$run_id" --repo "$repo" --exit-status
mkdir -p dist
gh run download "$run_id" --repo "$repo" --name moto-local-android-16 --dir dist
(cd dist && sha256sum -c SHA256SUMS)
echo "APK: $(pwd)/dist/moto-local-offline-debug.apk"
