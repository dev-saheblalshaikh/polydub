# AGENTS.md (read this first, every task)

Project: PolyDub. Dubs the owner's own interview screen recordings into English, Hindi and Marathi with per-speaker voices.
Full context: `docs/PROJECT_CONTEXT.md`. Read it before coding and update it after every step.

## Rules
- Do only the scope of the current step. No extra features, no refactors outside the step.
- Python 3.10+, type hints, small functions, `logging` not `print`.
- Never use `shell=True`. Pass subprocess args as lists.
- Tests must not need the network, a GPU, or real ffmpeg unless marked `integration`.
- Free tools only: no paid APIs or keys committed. Secrets come from env vars; keep `.env.example` current.
- No new dependency without adding it to requirements and noting why in PROJECT_CONTEXT.md.
- Do not rename or move existing files unless the step says so.

## End of every step
1. Run the tests and paste the exact commands and results in your reply.
2. Update `docs/PROJECT_CONTEXT.md`: step status, build log entry, any decision made, any open issue.
3. List the files you changed.
4. Run `ruff format --check .` in `worker/` and `mvn spotless:check` in `api/`.
