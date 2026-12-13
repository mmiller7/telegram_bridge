# Fresh VM / share setup

The repository lives on the vboxsf share, so its `.git` history persists across VM resets.
The VM's home directory does **not** persist, which means `~/.gitconfig` is lost. Git will
then refuse to operate on the share with:

```
fatal: detected dubious ownership in repository at '...'
```

That is Git's ownership guard, not a repository problem. vboxsf reports the files as owned
by `root`, which does not match the VM user.

## After a fresh VM boot

```bash
cd /mnt/ai-temp-transfers/telegram_bridge
bash tools/setup-git.sh
```

The script:

- adds `/mnt/ai-temp-transfers/telegram_bridge` to the user's global
  `safe.directory` list (only that exact path)
- sets the repository-local `core.filemode=false`, because vboxsf reports all files as
  executable
- prints `git status --short --ignored`

Expected status: source/docs/APK are tracked; only these are ignored:

```
!! keystore.properties
!! keystore/
```

## Manual equivalent

```bash
git config --global --add safe.directory /mnt/ai-temp-transfers/telegram_bridge
git -C /mnt/ai-temp-transfers/telegram_bridge config core.filemode false
git -C /mnt/ai-temp-transfers/telegram_bridge status --short --ignored
```

## Persist Git's global config on the share (optional)

If you want the trust setting to survive VM resets without running the script, point
Git's global config at a file on the share:

```bash
mkdir -p /mnt/ai-temp-transfers/git
export GIT_CONFIG_GLOBAL=/mnt/ai-temp-transfers/git/.gitconfig
git config --global --add safe.directory /mnt/ai-temp-transfers/telegram_bridge
```

You must export `GIT_CONFIG_GLOBAL` in each new shell (for example from a shell profile or
a wrapper script). This affects Git globally for that shell session.

## Notes

- `safe.directory` is path-specific. If the repo moves, rerun the script or update the
  entry.
- Do not use `safe.directory = *`; it disables the ownership guard for every repository.
- This only affects Git trust and file-mode handling. It does not change `.gitignore`,
  commits, remotes, or the repository contents.
- The private `keystore/` and `keystore.properties` remain ignored and must not be
  committed.
