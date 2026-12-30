# Commit Message Wording

The wording check in [SKILL.md](../SKILL.md) follows these rules. It reads every commit message the branch adds, the PR title, and the PR body. It flags a text that reveals a vulnerability the change fixes, and notes one that names a protection the change adds. The text of a security change reads like any other change to the same code, as **Security Changes** in [commit.md](../../../rules/commit.md) asks, and the details stay in the private ticket, because a commit message stays in Git history for good and is public once the branch is pushed, and a pull request is public once it is opened. [wording_gate.sh](../scripts/wording_gate.sh) enforces the result: it pushes the branch, creates the pull request, and changes its title or body only when every text has passed.

## Check

Run `bash .claude/skills/pr/scripts/wording_gate.sh list`, and read this file in the same response as a parallel call. It prints the message of every commit the branch adds that `origin` lacks, leaving out merges, the commits a merge brings in, and the commits that `master` or the forward target already holds. Each message follows a header line, `commit <SHA> <hash>`, which ends with `blocked: <words>` when the message holds a blocked word. Once `/pr` writes the PR title to `build/pr/title.txt` and the PR body to `build/pr/body.md`, `list` prints them as well, under `title <hash>` and `body <hash>`.

A flagged message stops the run until the commit is reworded. For a noted message, show the suggested wording and ask whether to reword it or to keep it. Reword before `pr-check`, so that `pr-check` runs once, on the final commits. After `pr-check`, run `list` again and check any message it added, such as a `<TICKET> SF` commit.

### Blocked Words

The gate blocks a text on its own, with no judgment, when it holds a word of the `git.commit.vulnerability.keywords` list in `${REPO_ROOT}/source-formatter.properties` or of [blocked-words.txt](../scripts/blocked-words.txt), or a CVE, CWE, GHSA, or LSV identifier. `wording_gate.sh scan <file>` checks any other text. A text with a blocked word is flagged, whatever the reading below finds.

### Reading

Outside security mode, read the texts yourself and record a verdict for each hash. In security mode, this session knows the vulnerability and cannot read a text as an outsider would, so give the texts instead to two subagents that see only them and this file, never the tickets, the diff, or this session, and have each return a verdict for each hash. One reads them against these rules, and the other reads them as an attacker looking for an unpatched defect, and asks which text tells it where to look or what to try. A text either one flags is flagged, and a text either one notes is noted. When your own reading flags or notes a text, security mode turns on, so have the two subagents read the same texts, and keep the more severe verdict for each.

Read each text as a whole, since a neutral title can carry a body that is not, but read the PR body only above **PR Check**, since `pr-check` writes the Results Summary below it. A text is flagged when any part of it describes:

- **How to exploit the defect**: steps, a request, a parameter value, a payload, a bypass, or code that reproduces it.
- **That it fixes a vulnerability**: a label such as security issue, vulnerability, exploit, or attack, even with no other detail, since the label alone marks the commit as a security fix.
- **What could reach it**: a path, endpoint, service, portlet, or role, stated as what could reach or call the defect.
- **What it allowed**: what someone could read, change, run, or become, including a class of vulnerability named together with where it was.

A text is not flagged, but noted, when it names a protection the change adds or an access rule it sets, without the details above: a permission or access check, a restriction or scope, input validation, or who may now do what, such as guests, roles, owners, or administrators. A blocked word, such as escaping or sanitizing, still blocks the text. Such wording does not explain the defect, but it tells a reader where to look when the change fixes a vulnerability, and only the developer knows whether it does. In security mode, a note in the PR title or the PR body counts as a flag, and so does a sentence there that says what was wrong before the change.

A text is neither flagged nor noted when it:

- Fixes an ordinary defect, or describes a change by the code it touches (its classes, methods, and calls) without naming a protection or an access rule.
- Names a product feature by its name only, such as the Security Settings tab or the Permissions screen.

These examples are fictional:

| Message | Result | Reason |
| --- | --- | --- |
| `LPD-12345 Add the Security Settings tab to the widget admin` | No | Names a product feature only |
| `LPD-12345 Add permission check to WidgetService` | Note | Names a protection |
| `LPD-12345 Allow guests to view public widgets` | Note | Says who may now do what |
| `LPD-12345 Fix a security issue in the widget preview` | Flag | That it fixes a vulnerability |
| `LPD-12345 Fix guests reading any widget by passing a crafted widget ID` | Flag | How to exploit it, and what could reach it |
| `LPD-12345 Validate the widget ID`, with the body `Calling WidgetService.getWidget with a negative ID returned the first widget of any company.` | Flag, the body | How to exploit it, and what it allowed |

### Verdicts

Record the verdict of every text in `${REPO_ROOT}/build/pr/wording.json`, keyed by its hash, with `jq` or a quoted heredoc that keeps the verdicts already there:

```json
{
	"<hash>": {
		"text": "<commit SHA, PR title, or PR body>",
		"verdict": "<accepted, flag, none, or note>"
	}
}
```

`none` is a text neither flagged nor noted, and `accepted` is a noted text the developer kept. The gate blocks any other verdict and a missing one, and an edited text gets a new hash, so it needs a new verdict.

## Suggestions

For each flagged or noted text, have a subagent suggest a wording that the rules above would neither flag nor note. For a commit message, it sees only the commit's diff, `git show --format= <SHA>`, and never the current message. For the PR title or the PR body, it sees only the branch's diff. It follows these rules:

- Avoid a stock verb, such as update or change, and never call a change in behavior a refactor.
- Drop a flagged body sentence, or keep only what the change does.
- Keep a title under 72 characters, with the ticket prefix, in sentence case, and with no trailing period.
- Leave out every blocked word.
- Name the classes and methods that changed rather than the protection the change adds.

Check each suggestion against the blocked words and the rules above before showing it.

## Rewording

Reword a commit only once the developer approves its new message. Write each message to a file and run:

```bash
bash .claude/skills/pr/scripts/wording_gate.sh reword <commit> <message file> [<commit> <message file> ...]
```

It refuses a commit that `origin` already holds, since its message is public, and a new message with a blocked word. It changes only the messages, and puts the branch back when anything else changes. Then run `list` again and record a verdict for each new hash.

## Report

When nothing is flagged or noted, continue without a word. Otherwise, show the developer the block below. Give the SHA of each commit as `list` prints it, and quote only the flagged or noted text rather than the whole message. The block is shown to the developer alone, so never copy any of it into the PR title, the PR body, its **PR Check** section, or a comment:

```markdown
**These texts may describe more than the change.** A flagged text says how a defect could be exploited, what could reach it, or what it allowed, or labels the change as a vulnerability fix. A noted text names a protection the change adds or who may now do what, which tells a reader where to look when the change fixes a vulnerability. A flagged text blocks the push and the pull request until it is reworded. Keep a noted text only when you judge it safe.

| Text | Kind | Excerpt | Reason | Suggested Wording |
| --- | --- | --- | --- | --- |
| <SHA, PR title, or PR body> | <Flag or Note> | <text> | <reason> | <suggested wording> |
```

Ask whether to reword each noted text or to keep it, and record `accepted` for each one the developer keeps.