---
name: start-task
description: Start a new task in a session of its own on the PC with the most free capacity, chosen by scripts/pick-pc.ps1; use when the user types /start-task or asks to start a task "wherever there is room".
---

# Start a task on the freer PC

The user gives a task. You choose the PC with one script call, start the session there and say in one line where it
runs and why. Do not measure load yourself and do not start on the task.

1. **Needs.** From the task text alone, list what it needs of: `browser` (research on websites that need the Browser
   pane), `games` (reads installed games or their extracted assets), `references` (other material that only exists on
   the main PC), `gametest` (starts a Minecraft client, server, bots or profiling). When unsure whether one applies, include it.
2. **Pick.** Run `powershell -NoProfile -File scripts/pick-pc.ps1 -Needs <list>` (without `-Needs` when the list is
   empty). It takes about six seconds and prints one line: `START HERE - <reason>. <figures>` or
   `START ON <name>, environment "<environment>", folder <folder> - <reason>. <figures>`.
3. **Brief.** Write the brief for the new session: the task in the user's words, the files or area if known, and what
   done looks like. Add nothing the user did not ask for.
4. **Start.**
   - `START HERE`: start the session on this PC with the session tool, as a task the user asked to start.
   - `START ON <name>`: try the session tool with that SSH host and folder. If the app refuses, as it does for Windows
     hosts at the time of writing, do not start it here instead: give the user the brief in one code block and tell
     them to open New session with the named environment and paste it.
5. **Report** in one line: the PC, the reason from the script, and the figures it printed.

The choice is made once, at the start. A running session is not moved when the load changes.
