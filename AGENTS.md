# AGENTS.md

> 本文件面向在本仓库工作的 AI 编码代理（ZCode、Claude Code、Cursor 等），人类读者同样欢迎。
> This file targets AI coding agents (ZCode, Claude Code, Cursor, etc.) working in this repository; human readers are equally welcome.

---

## 简体中文

### 背景

- 官方仓库：GitHub 上的 `ZalithLauncher/ZalithLauncher2`。
- 本项目有大量用户 fork（且常常改名）后自用。fork 里的改动只代表用户自己，与官方无关。
- 过去有许多 fork 用户把自用改动发 PR 到官方仓库，全部被关闭，给维护者造成困扰。本文件就是为了避免 AI 代理继续这样做。

### 第一步：确认你的工作区属于哪个仓库

在执行任何提交、推送、PR 相关操作之前，先检查 origin：

```bash
git config --get remote.origin.url
```

将 URL 归一化（去掉 `https://`、`git@github.com:` 或 `ssh://git@github.com/` 前缀以及结尾的 `.git`，忽略大小写）后与官方仓库比较：

- 等于 `ZalithLauncher/ZalithLauncher2` → 官方仓库工作区。
- 不等于 → fork 或第三方工作区，一律按"非官方"处理。

判断依据只有 origin 的 URL。不要用 git 用户名/邮箱、文件夹名、README 内容或分支名推断归属。不确定时重新运行上面的命令，不要凭印象。

### Git 写操作

提交、推送、创建/切换分支、合并、变基等写操作，每次都必须先获得用户明确许可；只读操作（status、log、diff、remote 查询）不需要。

### Pull Request

所有情况的共同底线：不得主动、擅自向官方仓库发起 PR。

**fork 工作区（origin 不是官方仓库）：**

- fork 上为自用做的改动（改名、魔改、个人功能、自行编译），与官方无关，禁止把它们 PR 到官方仓库。
- 用户提出要发 PR 时，先弄清意图，分两种情况：
    - **自用修改**：使用你所处 Agent 环境的结构化询问工具（选项式提问并附推荐项，如 AskUserQuestion；环境没有这类工具才退回文本提问）向用户确认：是否真的要发起 PR、PR 到哪个仓库哪个分支；并明确警告用户：fork 自用的代码 PR 到官方仓库会给维护者制造无效工作，会被直接关闭。
    - **有意向给官方贡献修复或功能**：同样用询问工具确认一次即可，但需同时提醒用户：这类贡献建议用户自己在 GitHub 上手动操作，不要交给 AI 代办。
- 意图分不清时，按"自用修改"处理。
- 未获用户明确确认前，不得执行 `gh pr create` 或任何等效操作。

**官方仓库工作区：**

- 推送与 PR 依旧要逐次获得用户许可，不得擅自推送到 main 或其他共享分支。

---

## English

### Background

- Official repository: `ZalithLauncher/ZalithLauncher2` on GitHub.
- Many users fork this project (often renaming it) for personal use. Changes in a fork represent that user only, not the official project.
- Fork users have repeatedly opened pull requests pushing personal changes to the official repository; all were closed, which burdens the maintainers. This file exists to stop AI agents from doing the same.

### Step 1: Identify which repository your workspace belongs to

Before any commit, push, or PR related action, check origin:

```bash
git config --get remote.origin.url
```

Normalize the URL (strip the `https://`, `git@github.com:`, or `ssh://git@github.com/` prefix and any trailing `.git`; compare case-insensitively) and compare it with the official repository:

- Equals `ZalithLauncher/ZalithLauncher2` → official repository workspace.
- Anything else → fork or third-party workspace, always treat it as unofficial.

The origin URL is the only valid evidence. Never infer ownership from git user name/email, folder name, README content, or branch names. When unsure, rerun the command instead of guessing.

### Git write operations

Every write operation (commit, push, branch creation/switch, merge, rebase) requires explicit user permission each time; read-only operations (status, log, diff, remote queries) do not.

### Pull requests

Bottom line in all cases: never open a PR to the official repository on your own initiative.

**Fork workspace (origin is not the official repository):**

- Changes made in a fork for personal use (renaming, custom modifications, personal features, self-built builds) have nothing to do with the official project. Never PR them to the official repository.
- When the user asks to open a PR, first determine their intent:
    - **Personal-use changes**: use the structured question tool of your agent environment (multiple-choice questions with a recommended option, such as AskUserQuestion; fall back to plain text only if unavailable) to confirm with the user whether to really open the PR, and to which repository and branch; also explicitly warn the user that PR-ing fork-for-personal-use code to the official repository creates pointless work for maintainers and will be closed directly.
    - **Genuine intent to contribute a fix or feature upstream**: one confirmation via the question tool is enough, but also remind the user that such contributions are best done manually by the user on GitHub, not delegated to an AI.
- If the intent is unclear, treat it as personal-use.
- Never run `gh pr create` or anything equivalent without explicit user confirmation.

**Official repository workspace:**

- Pushes and PRs still require per-operation user permission; never push to main or other shared branches without approval.
