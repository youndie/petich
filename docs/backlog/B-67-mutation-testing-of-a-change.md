---
id: B-67
title: "A change to petich-core can be checked by mutation on its own lines"
status: done
priority: P2
size: S
stage: stage-13-mutation
blocked_by: []
---

# B-67 — mutation testing of a change

Every review round so far checked its own tests by mutation by hand: "delete `ctx.record(Held(…))`
and two tests fail" ([B-32](B-32-migrate-the-two-consumers.md)), "putting `failTerminally` back
fails it alone" ([B-51](B-51-failed-without-being-undone.md)). One mutation per item, chosen by the
person who wrote the code, is a check of what that person thought could break.

- **kaputt on `:petich-core`, limited to the lines a branch changed.** `./gradlew
  :petich-core:mutationTest` mutates the lines changed since `origin/main` and reports each survivor
  by line and substitution. The fork (youndie/kaputt, snapshots) mutates the Kotlin IR of
  `commonMain` once, so a mutant is the same on every target.
- **The jvm target verifies by default; native is opt-in.** In the trial, the jvm and the native
  verdicts were the same on all 76 mutants. The native target was `macosArm64`, added in the trial
  only, because `linuxX64` does not run on a Mac.
- **Not pitest.** It mutates bytecode, so it cannot verify `commonMain` on native. On bochka it placed 17 % of
  its mutants on lines past the end of the file (bochka M-323).
- Not covered: the other modules. `petich-core` is where the engine is; the rest is storage and HTTP
  with their own suites against real servers.

## Measured

Replay of the five `commonMain` fixes since `c78d6d7~1` (#116, #117, #118, #120, #121), Mac M1, one run
per row:

| target | tests | baseline | wall | killed / survived |
|---|---|---|---|---|
| jvm | all | 5 513 ms | 38 s | 48 / 28 |
| jvm | `LinePetichTracerTest` | 313 ms | 6 s | 40 / 36 |
| macosArm64 | all | 4 832 ms | 84 s, link included | 48 / 28 |
| macosArm64 | `LinePetichTracerTest` | 27 ms | 9 s | 40 / 36 |

The trial found one defect in kaputt itself: `-Pmutation.tests` was ignored on a native target, and
the run reported the whole suite's verdicts under a filter (youndie/kaputt#3, fixed in `0.1.0.5`).
The 28 survivors are [B-68](B-68-what-the-first-mutation-run-left-alive.md).

## Acceptance

- `./gradlew :petich-core:mutationTest` on a branch with no change to `commonMain` says
  `No mutations to run for :petich-core.`
- The README's Building section has the commands.

- Anchors: `petich-core/build.gradle.kts`, `gradle/libs.versions.toml`, `settings.gradle.kts`,
  `README.md`
