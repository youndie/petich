rootProject.name = "petich"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        // First, and filtered: an error from any repository in front of it (Central answers GitHub
        // runners 429) fails the plugin lookup as "was not found", with no status code, though the
        // plugin is right here. See sborka's docs/migration.md.
        // Written out by hand, and it has to be: `pluginManagement` is evaluated before any settings
        // plugin is applied — including the sborka one, which is fetched through it.
        maven("https://reposilite.kotlin.website/snapshots") {
            name = "wip-snapshots"
            content {
                // One group, and it is the only one there can be. The portfolio's move to
                // `io.github.youndie` is finished: nothing this build resolves is under
                // `ru.workinprogress` any more, and a filter naming a group the server is never asked
                // about reads as a dependency that is still there.
                includeGroupByRegex("io\\.github\\.youndie.*")
                // kaputt's plugin marker (B-67): a marker's group is the plugin id, and the fork
                // kept the original's.
                includeGroup("dev.pott.kaputt")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    // Repositories with content filters, the shared `wip` catalog, and the check that this
    // repository's `.editorconfig` is the one the rest of them use.
    id("io.github.youndie.sborka.settings") version "0.5.0.142"
}

// The engine core: the saga itself, the interceptor pipeline, compensation, suspend/resume.
// Depends on nothing else in this repository.
include(":petich-core")

// The Ktor bridge: REST endpoints for creating and resuming a saga.
include(":petich-ktor")

// Storage on Exposed. The only module that knows about SQL, and the only one that depends on
// all the others at once.
include(":petich-postgres")

// The outbox mechanism. Deliberately does NOT depend on :petich-core: it knows only about a row
// of id/type/payload that must be delivered at least once.
include(":petich-outbox-core")

// Protection against reusing a key with a different request. Also independent of :petich-core:
// replaying the result of a genuine retry is the engine's own job.
include(":petich-idempotency")

// Scheduling: a saga that starts with no HTTP initiator. It knows only "it is time" and
// "here is the payload".
include(":petich-scheduler")

// The rules every storage implementation has to satisfy, as cases that can be run against one.
// Written while there is a single implementation on purpose: a corpus written after the second one
// describes the intersection of the two rather than the contract.
include(":petich-conformance")

// The second storage implementation, and the first one a Kotlin/Native service can take: the four
// contracts over sqlx4k, speaking Postgres. It carries no driver — the application opens one and
// hands it in — because a native binary that links two sqlx4k drivers does not link at all.
include(":petich-sqlx4k-postgres")

// The bridge to chronik: a fired timer wakes a suspended saga. A module of its own so that the
// engine does not gain a dependency on a timer library that most applications will not use.
include(":petich-chronik")
