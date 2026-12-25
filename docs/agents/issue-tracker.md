# Issue tracker: GitHub

Issues and specs for this repo live as GitHub issues. Use the `gh` CLI for all operations.

## Conventions

- **Create an issue**: `gh issue create --title "..." --body "..."`
- **Read an issue**: `gh issue view <number> --json number,title,body,labels,comments`
- **List issues**: `gh issue list --state open --json number,title,body,labels,comments`
- **Make an issue a sub-issue of a parent**: use GitHub sub-issues when available; otherwise put `Part of #<parent>` at the top of the child body.
- **Blocking**: use GitHub's native issue dependencies when available. Otherwise put `Blocked by: #<n>` at the top of the child body. A ticket is unblocked when every blocker is closed.
- **Comment on an issue**: `gh issue comment <number> --body "..."`
- **Apply / remove labels**: `gh issue edit <number> --add-label "..."` / `gh issue edit <number> --remove-label "..."`
- **Close**: comment with the explanation, then run `gh issue close <number>`.

Infer the repository from `git remote -v`; `gh` does this automatically inside this clone. File issues only into `chutian0610/ParseJet`.

If a Git or GitHub network operation fails with SSL or HTTP/2 framing errors, or hangs for about
30 seconds with no output, retry through the local proxy:

```bash
git -c http.proxy=http://127.0.0.1:13678 -c https.proxy=http://127.0.0.1:13678 fetch --prune origin
git -c http.proxy=http://127.0.0.1:13678 pull --ff-only origin main
git -c http.proxy=http://127.0.0.1:13678 -c https.proxy=http://127.0.0.1:13678 push -u origin "$(git branch --show-current)"
HTTPS_PROXY=http://127.0.0.1:13678 gh issue list
```

## Pull requests as a triage surface

**PRs as a request surface: no.**

## When a skill says "publish to the issue tracker"

Create a GitHub issue.

## When a skill says "fetch the relevant ticket"

Read it with `gh issue view <number>`.

## Wayfinding operations

- **Map**: a GitHub issue labelled `wayfinder:map`, holding the Notes / Decisions-so-far / Fog body.
- **Child ticket**: link it as a GitHub sub-issue when available. Otherwise add it to a task list in the map and put `Part of #<map>` at the top of the child body. Use `wayfinder:<type>` labels (`research`, `prototype`, `grilling`, `task`).
- **Blocking**: use native issue dependencies when available; otherwise use a `Blocked by: #<n>` line.
- **Frontier query**: list open child issues, then skip tickets with an open blocker or assignee; the first remaining ticket in map order is next.
- **Claim**: assign the ticket to the driving developer.
- **Resolve**: comment with the answer, close the issue, then append a context pointer to the map's Decisions-so-far.
