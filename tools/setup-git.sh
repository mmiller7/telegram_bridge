#!/usr/bin/env bash
set -euo pipefail

# Restore the Git settings that live outside the repository. The VM's home
# directory (and therefore ~/.gitconfig) does not persist, but this share does.
#
# Run after a fresh VM boot:
#   cd /mnt/ai-temp-transfers/telegram_bridge
#   bash tools/setup-git.sh

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# vboxsf reports files as owned by root. Git's "dubious ownership" guard rejects
# that unless this exact path is explicitly trusted in the user's global config.
if git config --global --get-all safe.directory 2>/dev/null | grep -Fxq "$repo_root"; then
    echo "safe.directory already configured: $repo_root"
else
    git config --global --add safe.directory "$repo_root"
    echo "Added safe.directory: $repo_root"
fi

if ! git -C "$repo_root" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    echo "No git repository at $repo_root; run 'git init' there first." >&2
    exit 1
fi

# vboxsf reports every file as executable; don't let Git treat mode bits as changes.
git -C "$repo_root" config core.filemode false
echo "Set core.filemode=false in $repo_root/.git/config"

echo
echo "Git status:"
git -C "$repo_root" status --short --ignored
