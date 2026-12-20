---
id: B-68
title: "What the first mutation run left alive is tested or named"
status: done
priority: P2
size: S
stage: stage-13-mutation
blocked_by: []
---

# B-68 — what the first mutation run left alive

The replay in [B-67](B-67-mutation-testing-of-a-change.md) left 28 of 76 mutants alive. Each is read
below; none was a defect in the engine.

- **The trace line's fields (about 18).** `LinePetichTracer` writes `reason=`, `action=`, `queue=`,
  `attempt=`, `key=`, `exhausted=`, `index=`, `phase=` for most events, and an `event=unknown` for a class
  with no simple name. No test reads them: each name can be emptied and the suite stays green. The line
  is what an operator greps; a renamed field is a broken query with nothing to say so.
- **`quoted`, lines 138 and 141.** Three `||` → `&&` and the removal of the `\\` and `\n`
  escapes survive. `a reason with spaces or quotes is quoted and escaped` covers a space and a quote;
  a value with `=`, a newline or a backslash is not tested, and each of those breaks the line for a
  reader that splits on them.
- **`key ?: "-"`, line 116.** `RollbackGaveUp` with no key is not tested.
- **`Petich.kt:806`.** The `"cancelled"` fallback of a cancellation with no message, and its two elvis
  branches.
- **`Petich.kt:1622`, the resume claim.** Dropping the `!` from
  `if (!repository.update(stamped)) throw OptimisticLockException()` leaves `jvmTest` green. This was
  checked by hand, because a single verdict is a hypothesis. A won claim then throws,
  `processWithRetry` runs the pass again, and the second pass reaches the same result. Only one extra
  `onOptimisticRetry` and a `PassRetried` event show it. No test says that an uncontested resume takes one
  pass.

## Done

Four tests, no change to the engine:

- **`LinePetichTracerTest`:**
  - `every kind of event writes the fields it is grepped by` pins the line of each event the suite did not pin, including a `RollbackGaveUp` with no key, written `key=-`.
  - `a value is quoted whenever a reader splitting the line would cut it` covers an empty value, `=`, a lone quote, a tab, a newline, and a backslash inside a quoted value.
- **`AnnouncementOwnTimeoutTest`:** `a cancellation from inside the body is named by its message or its class or a word` covers three cases: a message, no message, and an anonymous class with no message. An anonymous class has no simple name on the JVM or on `macosArm64`, so it gets `cancelled`.
- **`TracerTest`:** `a resume nobody contends takes one pass` asserts one `PassStarted` and no `PassRetried`. The `Petich.kt:1622` mutant, applied by hand, fails this test and no other.

The B-67 replay, on jvm and on `macosArm64`: **76 mutants, 75 killed**, about 23 s on jvm and 81 s on native,
link included. One survives, and it is equivalent:

- `LinePetichTracer.kt:40`, `"unknown"` → `""`. This is the fallback for an event class with no simple name.
  `PetichTraceEvent` is sealed, and every implementation is a named data class in this module, so
  the fallback cannot be reached.

## Acceptance

- A test for each group above. For `Petich.kt:1622`, the test asserts one pass and no `PassRetried`
  for an uncontested resume.
- The replay from B-67 leaves alive only the mutants this item names as equivalent, each with its reason
  written here.

- Anchors: `petich-core/src/commonMain/kotlin/LinePetichTracer.kt`,
  `petich-core/src/commonMain/kotlin/Petich.kt`, `petich-core/src/commonTest/kotlin/LinePetichTracerTest.kt`,
  `petich-core/src/commonTest/kotlin/WriteCountTest.kt`
