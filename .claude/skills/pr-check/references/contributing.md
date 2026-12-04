# Contributing to PR Check

Read this before you add or change a validation, a script, or a rule in `SKILL.md`. It says how a run works, how a validation is written, how the scripts select the validations a branch fires, and how to prove a change works before you send it. `SKILL.md` is read on every run, so anything only a contributor needs belongs here rather than there.

## How a Run Works

A run takes four steps, which **Steps** in `SKILL.md` lists:

1. [set_up_branch.sh](../set_up_branch.sh) checks that the branch is a clean feature branch, rebases it onto the latest base branch, checks that `ci:forward` can merge it, and prints the commit messages for the wording check.

1. [set_up_validations.sh](../set_up_validations.sh) selects the validations the diff fires, writes the sections each one runs, and runs the shared builds they need.

1. Each validation that fired runs in a `pr-check-validation` subagent, defined in [pr-check-validation.md](../../../agents/pr-check-validation.md), apart from the static validations that [run_static_validations.sh](../run_static_validations.sh) decides alone.

1. The runner writes the Results Summary, and [record_run.sh](../record_run.sh) records what the run cost for the hidden marker the `pr` and `pr-check-publish` skills write.

Every script but `record_run.sh` exits 0 to continue and 1 to stop. On 1, it prints a message that says what to do next, and the runner stops the run and relays it. Keep that contract when you change a script, so the runner never has to read an exit code for its meaning.

A run keeps its working files under `${REPO_ROOT}/build/pr-check`, which `.gitignore` covers:

- `ledger.txt` is the selection: a line for every validation, fired or not, and the **Preconditions** and **Time Estimate** sections of each one that fired.

- `pr-reviewer` holds PR Reviewer's verdicts, which `record_run.sh` reads for its token count.

- `run.json` holds what `record_run.sh` recorded: the tested SHA, the minutes, the model, a hash of the skill, and the tokens of the runner, the subagents, and PR Reviewer.

- `sections/<folder>/<validation file name>` holds the **Command** and **Autocommit** sections of each validation, which is all its subagent reads.

- `shared-preconditions` holds one log per shared build.

- `static-validations` holds the script and the error output of each static validation that `run_static_validations.sh` ran.

- `<validation>` holds the logs of each validation that builds, as **Logs** in `pr-check-validation.md` describes.

## Writing a Validation

### Where It Goes

Put each validation in its own Markdown file. The folder decides what the validation sees, as **Routing** below describes:

- `validations/branch` sees every changed path and checks the branch as a whole.

- `validations/portal` sees every changed path outside a workspace.

- `validations/workspaces` runs once for each workspace the branch changed and sees that workspace's paths.

Add the file to the numbered list under **Expected Output** in `SKILL.md`. The list is the order the validations run in, so place it by what it depends on: drift first, then formatting, then build, then tests. A validation that is not in the list never runs.

Mark the entry `(static)` when the validation needs no build, no shared precondition, and no commit. `run_static_validations.sh` then runs its **Command** without a model when the **Command** is a single block that sets `${FINDINGS}`, and otherwise hands it to the one subagent that every static validation shares. Either way it costs far less than a subagent of its own.

### Sections

Start the file with a `# <Name>` heading and one paragraph saying what the validation catches and why it matters. Then add these sections, in this order:

- **`## Match`** (required) is the regex that decides which changed paths select the validation. ` &! ` splits it into an include side and an exclude side. Keep it as narrow as the check needs, since every path it matches costs a run.

- **`## Preconditions`** names the shared builds the validation needs, one per line as `- <Name>`. The names are **Portal Classpath**, **Portal Snapshots**, and **SDK**, which **Shared Preconditions** in `SKILL.md` describes. `set_up_validations.sh` runs each one once before any validation starts and stops the run on a name it does not know, so the **Command** never performs that setup itself. A new shared build needs a change to `set_up_validations.sh` as well.

- **`## Command`** (required) is what the subagent runs and how it judges the result. It is all the subagent sees besides **Autocommit**, so it must say which result to report in each case and what note to return. Build paths, modules, and projects with `select_paths.sh` and `find_modules.sh` rather than from lists of your own.

- **`## Autocommit`** says what to stage and the commit title to use when the validation repairs the tree. Leave it out when the validation only reads, and `set_up_validations.sh` writes one saying that no commit is made.

- **`## Notes`** holds what a reader of the file needs and no run reads, such as why the validation sits where it does in the list. The runner never opens a validation file, and the subagent sees only **Command** and **Autocommit**.

- **`## Time Estimate`** (required) is how long a run takes, such as `~1 min.` or `~10-30 sec (static, no build).`, which Pass 1 sums to decide whether to ask the developer before starting.

### Writing the Command

The subagent sees the **Command** and **Autocommit** sections and nothing else from the file, so write them to stand alone. The runner gives it these values, and a **Command** uses no other:

- `${BASE_BRANCH}`, the branch the pull request targets, such as `master`.

- `${BUILD_ROOT}`, for a workspace validation, the absolute path of its workspace directory, which its commands run from.

- `${MERGE_BASE}`, the commit the diff is taken from.

- `${REPO_ROOT}`, the root of the checkout.

- `${SKILL_DIR}` and `${VALIDATION_FILE}`, for a branch or portal validation, the absolute paths of the skill and of the validation file, which `select_paths.sh` needs.

- `${SOURCE_SHA}`, the **Rules Commit** setting, which is the commit the skill and its validations were read from.

- `<TICKET>`, the ticket from the branch name, which the **Autocommit** section writes into its commit title.

The subagent follows the rules in `pr-check-validation.md`, so a **Command** does not repeat them. In short, it runs every command in the foreground, keeps a log per build under `${REPO_ROOT}/build/pr-check/<validation>`, judges from the whole log rather than its tail, returns the decisive lines verbatim, and reports a nonzero exit as `FAIL` unless the log shows that the run could not proceed. Say in the **Command** when one of its own cases calls for something else, such as a `NOT VERIFIED` on a known message.

A static **Command** that `run_static_validations.sh` can run alone is one fenced `bash` block holding a line that is exactly `FINDINGS=$(`, which ends by printing the findings with `printf '%s' "${FINDINGS}"`. The script prints `PASS` when the output is empty and hands the validation to the subagent otherwise, so say after the block how to judge each finding. Judge from `${FINDINGS}` and never from an exit status, since a loop's status is whatever its last iteration left behind.

Run the commands from `${REPO_ROOT}`, or from `${BUILD_ROOT}` in a workspace, since `select_paths.sh` prints paths relative to it. Use `command grep` rather than `grep`, since some shells route `grep` to a function with its own defaults. Write nothing outside the log directory, and restore any tracked file a build rewrote as a side effect.

### Results

A **Command** reports one of the five results that `pr-check-validation.md` defines. Choose with care, because only `FAIL` blocks:

- `FAIL` means the change has a real defect.

- `NO COVERAGE` means nothing could ever check the change. Report it rather than `PASS` when the command cannot fail on any content of the diff.

- `NOT APPLICABLE` means the work set came out empty.

- `NOT VERIFIED` means the check could have run and this run did not.

- `PASS` means the validation examined the change and found nothing wrong.

Every result other than `PASS` carries a note of one short sentence naming what failed or what went unexamined. A `PASS` carries one only when the run left something unexamined. The note is published verbatim on the pull request, so leave out why a gap is acceptable and how the run went.

A validation that fired and never ran stays in the table as `NOT RUN` and fails the run, so a validation cannot drop out of a run unnoticed.

### Autocommits

A subagent commits only where the **Autocommit** section says to, and only on a `FAIL` or a `PASS`, so a formatter's repairs are kept even when an unfixable violation blocks the branch. The commit title is the whole message, with no body and no attribution.

A validation that autocommits runs with nothing else writing to the working tree, since `git add --all` cannot tell its repair from another validation's. A commit can widen the diff, as Baseline's `packageinfo` and `bnd.bnd` repairs do, and the runner then selects again and runs whatever newly fires and has not already run. When a new validation's commit can add a path the branch did not change, name it beside Baseline in that rule in **Pass 2** of `SKILL.md`, since the runner never reads the validation file.

### Ownership

Some validations need an owner's approval to change. Shuyang Zhou approves every change to **Baseline**, as its file says. Check the top of a validation for such a line before you change it.

## How Selection Works

The scripts beside [SKILL.md](../SKILL.md) apply these rules, so a run never reads them.

### Diff

```bash
MERGE_BASE=$(git merge-base HEAD "${BASE_REF}")

git diff --name-only --no-renames "${MERGE_BASE}...HEAD"
```

Keep `--no-renames`. A detected rename collapses to its new path alone and hides the old one from every validation.

### Routing

The folder a validation file sits in decides its scope. A validation sees only the changed paths its scope covers.

- **Branch.** A file in `validations/branch` checks the branch as a whole and sees every changed path.

- **Portal.** A file in `validations/portal` sees every changed path that belongs to no workspace.

- **Workspaces.** A file in `validations/workspaces` runs once for each workspace the branch changed. A workspace is a directory named `workspaces/<name>-workspace`, and every path beneath it belongs to that workspace. The validation sees those paths relative to the workspace directory.

Paths directly under `workspaces` that sit in no workspace, such as the refresh scripts, belong to the portal scope.

In every workspace other than `liferay-sample-workspace`, a changed path that `workspaces/refresh_other_workspaces.sh` regenerates is seen only by [Generated Workspace File](../validations/workspaces/generated-file.md). Such a path may change only through a refresh, and building it would only repeat what the sample workspace already checks. A path is regenerated when it does not match the regex that validation builds from the script's `--exclude` patterns. A workspace whose changed paths are all regenerated therefore runs no other workspace validation. Generated Workspace File in turn sees only regenerated paths, so it runs only for a workspace where the branch changed a regenerated path. A checkout without `workspaces/refresh_other_workspaces.sh`, such as `liferay-portal-ee`, regenerates nothing, so every changed path of a workspace goes to the other workspace validations and Generated Workspace File never runs.

In `liferay-portal-ee`, `set_up_validations.sh` also skips every validation under `validations/portal` and the branch Source Format, and runs the workspace Source Format in their place.

### Match

Each validation in the branch and portal scopes fires on the changed paths, relative to the repository root, that match the regex under its `## Match`. ` &! ` splits a regex into an include side and an exclude side, and a path has to match the first and not the second.

The script [select_paths.sh](../select_paths.sh) beside SKILL.md applies the routing and the regex. Given the merge base, a validation file, and, for a workspace validation, the workspace directory name, it prints the paths that the validation selects and exits 1 when it selects none. It prints a workspace validation's paths relative to the workspace.

### Module

The script [find_modules.sh](../find_modules.sh) beside SKILL.md reads paths relative to the repository root on standard input and runs from any directory inside it. For each path, it finds the module and writes one line, `<module> <path>`, such as `modules/apps/blogs/blogs-api modules/apps/blogs/blogs-api/src/main/java/Foo.java`. A **Command** that works on modules pipes its paths through it.

- **Module** is the outermost directory above the path that the path's build root builds as a project. In a workspace, that is a directory holding `bnd.bnd` or `client-extension.yaml`, the rule the workspace Gradle plugin uses. The plugin also builds themes, wars, and JavaScript portlets, which no validation selects yet. Everywhere else, it is a directory holding `bnd.bnd`, `build.xml`, `gulpfile.js`, `src/main/resources/application.properties`, or a `package.json` with a `liferayTheme` key, not counting `modules` itself, the rule the Gradle settings plugin uses. It is `-` when there is none. A module under `modules` also has a Gradle project path, the directory without `modules/` and with `:` for `/`, such as `apps:blogs:blogs-api`.

### Build Root

The build root of a changed path is its workspace directory when it belongs to a workspace, and `${REPO_ROOT}` otherwise. A validation that needs a place to search, such as a sweep for references, searches the build root of the path it is examining. Every workspace validation runs its commands from `${BUILD_ROOT}`, which is the absolute path of its workspace directory.

## Testing a Change

A change to this skill is prose, so reading it proves nothing. Test it by running the text against changes planted for the purpose on a branch that is never pushed. Judge the result from git and from the logs rather than from the summary a run prints.

Work in a directory of your own, and keep there a copy of the skill as it stands on the base branch, so that every check runs once with the base rules and once with the change:

```bash
WORK_DIR=$(mktemp -d)

mkdir -p "${WORK_DIR}/base"

git archive "${MERGE_BASE}" .claude | tar --directory "${WORK_DIR}/base" --extract
```

Make every throwaway repository with `git init` under `${WORK_DIR}` and commit with `git -c commit.gpgsign=false commit`.

### Selection

When a change touches a `## Match` section, the routing, the list in `SKILL.md`, a validation's folder, or `select_paths.sh`, compare what the base rules and the change select over the paths of recent commits:

1. Collect the paths that the last 200 commits of the base branch changed:

	```bash
	git log --format= --max-count=200 --name-only --no-renames "${MERGE_BASE}" | sort --unique > "${WORK_DIR}/paths.txt"
	```

1. Add a path the change must now select and a path it must not select, so that a comparison that broke reads as a difference rather than as agreement.

1. Plant every path as an empty file in a throwaway repository, in a commit after an empty first commit. Copy in `workspaces/refresh_other_workspaces.sh` as well, since `select_paths.sh` reads it.

1. From inside that repository, run `set_up_validations.sh` once from the base copy and once from the change, with the first commit as the merge base, and keep a copy of the `build/pr-check/ledger.txt` each run writes. Each run stops at the shared builds, which the repository cannot run, after it writes the ledger. For every validation that fires in either ledger, run `select_paths.sh` from both and compare the paths it prints.

Account for every validation that selects differently. A difference in a validation whose `## Match` and folder the change leaves alone is a defect. Running `select_paths.sh` on a single validation is the quickest check of what it selects, and piping a single path into `find_modules.sh` the quickest check of its module.

### Scripts

When a change touches a script, test it in a throwaway repository that plants the marker files each case needs, and compare every line the script prints, from the base copy and from the change, with the line you expect. None of the scripts carries committed test cases. Run each under the macOS `/bin/bash`, which is 3.2, as well as a current one, since a developer may have no other.

For `find_modules.sh`, cover:

- A file at the repository root.

- A module deleted on the branch, which resolves through the merge base.

- A nested module, which resolves to the outermost.

- A path under `src/main`, `src/test`, `src/testIntegration`, and `src/jmh`.

- A `.groovy` resource and a path with a space.

- In a workspace, a client extension, a module, and a theme, which is no module there.

- `modules/.releng`.

- `modules/test/playwright`, which is no module.

- Poshi and `portal-web/test`.

For `record_run.sh`, run it with `CLAUDE_CODE_SESSION_ID` set to a finished session, and confirm that the token counts it writes to `build/pr-check/run.json` match a sum of the same transcripts made another way. Run it again with no session, and confirm that it writes `null` rather than a count.

For `run_static_validations.sh`, run it after `set_up_validations.sh` on a branch that fires every static validation and on one that plants a finding for one of them. Confirm that it prints a line for every fired validation marked static in `SKILL.md`: `PASS` for each clean one, `CHECK` for the planted one, and `CHECK` for one whose **Command** it cannot run. Confirm too that it stops on a merge base that does not resolve and when no ledger exists. When a change touches a static validation's **Command**, run it on the same branches, since a block that stops setting `${FINDINGS}` drops out of the script and goes back to a subagent.

For `select_paths.sh`, cover:

- A branch, a portal, and a workspace validation.

- A `## Match` with an ` &! ` exclude side.

- A portal validation, which must not see workspace paths.

- The regenerated and owned paths of a workspace other than `liferay-sample-workspace`.

- The three errors: a file with no `## Match`, an unknown folder, and a workspace validation without a workspace name.

For `set_up_branch.sh`, cover a detached `HEAD`, a dirty working tree, a branch behind the base, a rebase that conflicts, a branch that `ci:forward` would refuse, a branch that changes nothing, and a source file hidden by an ignore rule outside the repository. Point the forward target at a local repository with `git config url.<path>.insteadOf https://github.com/brianchandotcom/liferay-portal.git`, or every case fetches the real one. Confirm that each stop exits 1 with a message that says what to do next.

For `set_up_validations.sh`, cover a validation that fires, one that does not, a workspace validation in a branch that changed two workspaces, a remote that points at `liferay-portal-ee`, and a precondition name it does not know. To reach the shared builds without running them, put a directory first on the `PATH` holding an `ant` that exits 0, or one that fails, and compare the ledger and the messages it prints.

Add a case for whatever the change does that the lists do not cover. Then break the changed rule in a copy of the script and confirm that a case fails, since a case that can never fail does not read as coverage.

### Commands

When a change touches a `## Command` or `## Autocommit` section, or `pr-check-validation.md`, test what a subagent makes of it:

1. Extract each changed section whole, from its heading to the next `## ` heading, from the change and from the base copy, the way `set_up_validations.sh` writes it for a subagent. Confirm that the extract carries the change and nothing else from the file. A validation the change adds has no base, so use an empty section in its place.

1. Write a planted diff on which the two texts should reach different verdicts, from what the change is meant to do. Write a second, on which they should agree.

1. Give each text to a reader that knows nothing about the change, with the same planted diff, from an empty directory, so that it cannot read the branch:

	```bash
	(cd "${WORK_DIR}/blind" && claude --disallowedTools Bash Edit Write --print "<prompt>")
	```

	The prompt holds the agent definition from `pr-check-validation.md`, the extracted sections, the values the runner gives a subagent, the planted diff, and the output each command would print on it. Ask for the verdict and the sentence that decided it, quoted verbatim, and say that nothing is to be run.

A change that works splits the verdicts on the first diff and not on the second. Identical verdicts on the first mean the change made no difference where it is read.

When a command reimplements a rule another tool enforces, run both against the same planted cases and require them to agree, including a case that must fail on both sides. A command that crashes prints nothing, which reads as a pass, so check its exit status as well as its output.

Run every shell command in a validation under both zsh and bash. The Bash tool runs zsh on macOS, and zsh does not split an unquoted variable or command substitution into words, so under zsh a command that builds its arguments in a variable passes them to the tool as a single argument.

### Whole Runs

The checks above cannot reach a change to `SKILL.md` outside the list under **Expected Output**, such as a precondition, a rule for Pass 2, or the Results Summary, since only a whole run reads that text.

Run `/pr-check` from the root of a worktree that holds the planted changes, for example with `claude --print "/pr-check"`. A headless session cannot answer the question Pass 1 asks when the estimate exceeds 20 minutes, so say in the prompt to proceed without asking, and to continue past the commit message check. Plant one change for each outcome to prove, each in its own commit, and check the verdicts against git, for example against the `<TICKET> SF` commit a formatter makes. Keep a clean branch and a branch with a planted failure, such as a failing unit test, since only a failing run reaches PR Reviewer's fixes, its second review, and Baseline's recompute.

A branch in this repository always carries the rule change in its own diff, so a test run here also reports on the `.claude` files the change touched. That is expected. To test the change against a branch that does not carry it, copy the skill into a frozen clone of another branch without committing it, and mark the copies with `git update-index --skip-worktree` so that `set_up_branch.sh` still sees a clean working tree.

To test the rules as the private repository runs them, copy `pr`, `pr-check`, and `pr-check-publish` from the branch holding the change into a worktree of `liferay-portal-ee` on `master-private`. The copies do not come from local `master`, so name the rules commit in the prompt.

### Measurements

A change that can alter how long a run takes or how many tokens it uses, such as a new precondition, a narrower `## Match`, a different **Command**, or a change to a script, the runner's steps, or `pr-reviewer`, comes with numbers. Run `/pr-check` twice on each reference case below, once with the rules on the base branch and once with the change, and put both sets of numbers side by side in the pull request description. A number without its base run says nothing about the change.

The reference cases keep every contributor's numbers comparable. Each is the commits of a merged ticket, cherry-picked onto `d62339a47ed32`, and each reaches a different part of a run:

| Ticket | What It Reaches |
| --- | --- |
| LPD-109441 | A compile failure, which Per-Module Compile reports |
| LPD-110360 | REST Builder, and PR Reviewer fixes that Source Format can reject |
| LPD-113834 | A `portal.properties` change that the formatter undoes |
| LPD-115154 | A JavaScript only diff, which PR Reviewer skips |
| LPD-116161 | Service Builder and its regeneration |

Make each one as its own branch, and copy the skill onto it as **Whole Runs** describes:

```bash
git switch --create <ticket> d62339a47ed32

git cherry-pick $(git log --format=%H --grep="^<ticket> " --reverse master)
```

Report, for every case and both sides, the total tokens from `build/pr-check/run.json`, the wall time, and the verdict of each validation. Explain in the pull request description any case whose total tokens rise by more than 10% and any verdict that changes. A verdict that changes is a regression unless the base run had it wrong, so name the case and say why.

For each run, record the wall time of the whole run and of each shared precondition, and the tokens the runner, the subagents, and PR Reviewer used. `build/pr-check/run.json` holds those counts for the run that wrote it. To count them another way, a headless session writes its transcript to `~/.claude/projects/<project>/<session>.jsonl` and each subagent's to `~/.claude/projects/<project>/<session>/subagents`, and the sum of the input, cache write, and cache read tokens of each distinct request across those files is the total. PR Reviewer's `review.sh` sessions keep no transcript, and its `--json` output carries their tokens instead.

Identical runs differ, mostly in how many requests the subagents make, so a difference of a few hundred thousand tokens in the subagents can be noise. Run each side more than once when the difference you claim is that small.

Run both on an idle machine and record its load average, since a build under load can take several times as long and reads as a slower change. Start both from the same Gradle build cache, empty or full, and say which, since a full cache hides most of what a build costs.