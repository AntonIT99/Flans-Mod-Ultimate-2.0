# Running games on a second PC

`scripts/run-on.ps1` runs a Gradle task, usually a client or test server, on another Windows PC in the LAN. The rule for
when to use it is in the root `AGENTS.md` ("On-demand game testing").

```powershell
powershell -NoProfile -File scripts/run-on.ps1 -Status
powershell -NoProfile -File scripts/run-on.ps1 auto :forge-1.20.1:runClientBridge
powershell -NoProfile -File scripts/run-on.ps1 panther -Stop <job id>
```

`auto` takes the other PC when it is usable and this one otherwise. The command lasts as long as the game, so run it in
the background. Its first lines name the job id and the forwarded ports.

- **This PC:** `local` runs the task here, but is refused while the other PC is usable. If a test needs this PC, such as a
  helper that posts clicks to a local window, state it: `run-on.ps1 local -Reason '<why>' <Gradle task>`.
- **Code:** the job gets this working tree with its uncommitted changes and all nested pack repositories, as it is when
  the command starts. Start a new job after an edit.
  If an unfinished edit of another session does not compile, start the script from a temporary `git worktree` of `HEAD`
  that also has a worktree of each needed pack repository in its `src/`.
- **Slots:** each job has a worktree of its own next to the clone (`<checkout>-run1`, `-run2`, up to `Slots`). Slots keep build output
  and game directories, so only their first start is slow. Their contents belong to the script: do not edit there.
  A restart may get another slot, whose fixture world holds other leftovers: arrange the scene again, away from the spawn.
  Do not skip `compileTestJava` with `-x`: the texture index generator is a test class that a fresh slot has not built.
- **Checks:** `validate.ps1` uses a free PC by itself when all check slots of this one are taken, and always leaves one slot for
  games. See "Slots, landing queue and other PCs" in `docs/validation.md`.
- **Test tools:** the ports of `runClientBridge`, `-PwithTestBridge` and `-PwithMineflayer` are
  forwarded through SSH. MCP tools and `http://127.0.0.1:<port>` therefore work as for a local game. `-Ports 1234`
  forwards more.
- **Same version twice:** a port can be forwarded once per PC. For a second client use `runClient2 -PwithTestBridge`, or give any client its own `-PbridgePort=`.
- **Files:** captures, logs and spark profiles are written on the other PC. `-Fetch <job id> <path in the slot>` copies
  one, a whole folder or every match of a pattern (`…/captures/<scene>_*.png`) at once, to `build/run-on/<job id>/`. A call
  takes up to a minute or two, so number the pictures of a scene and fetch them together. `-Log <job id>` prints the end of the job's output. Both
  need the PC's name first, like `-Stop`. From Git Bash, add `</dev/null`, or they may wait for input.
  `ui_capture` and `take_picture` show their picture in the answer; fetch the file, below `screenshots` in the game directory, only for the full size.
- **Mineflayer on 1.21.1** reads a file of the running server and checks its process, so run server and bots on the same PC.
- **End:** close the game, use `-Stop`, or end the command. A game whose caller is gone stops by itself, every
  job after two hours (`-TimeoutSeconds`).
- **Restart:** after `-Stop`, wait until the old command has ended. Until then its forwarded ports are taken and the new job is refused.
  A job that failed early can leave its `ssh` tunnel behind while MCP tools are connected to it. End that process, a child of your own job, or use another `-PbridgePort=`.

## Setting up a PC

1. Run the OpenSSH server there with key login. Check it with `ssh -o BatchMode=yes <user>@<PC> hostname`.
2. Install Git, JDK 17 and JDK 21, and clone this repository with the nested pack repositories to a path without spaces. Set
   `core.autocrlf false` and `core.longpaths true` in each clone, and list the packs in the main clone's
   `.git/info/exclude`, as in this one.
3. Stay logged in at its desktop. A program started over SSH cannot open a window, so the script starts the game through a
   temporary scheduled task of the logged-in user.
4. Describe it on the calling PC in `%USERPROFILE%\.fmu\hosts.json`:

```json
{ "Hosts": [ { "Name": "pc2", "Ssh": "user@PC2", "Checkout": "D:/Flans-Mod-Ultimate-2.0", "Slots": 2,
               "JavaHome": "C:/Program Files/Java/jdk-21", "BusyFile": "%USERPROFILE%/pc-mode" } ] }
```

`JavaHome` starts Gradle; the versions' own JDKs are found by Gradle. `BusyFile` is optional: while that file on the other
PC contains `busy`, `auto` leaves the PC alone. It also does so without a free slot, with less than 8 GB of free memory, or
while the GPU is busy with something else.
