package io.github.youndie.petich

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * B-60: the line is a format other repositories grep for, so it is pinned here rather than
 * described. A change to it is a change to every consumer's log queries, and has to show up as a
 * failing test before it shows up as a query that quietly matches nothing.
 */
class LinePetichTracerTest {
    private data class Order(
        val id: String,
    ) : PetichPayload()

    private class Step(
        private val act: (PetichStepContext) -> Unit = {},
    ) : PetichStep<Order> {
        override suspend fun execute(
            ctx: PetichStepContext,
            payload: Order,
        ) = act(ctx)

        override suspend fun compensate(
            ctx: PetichStepContext,
            payload: Order,
        ) = Unit
    }

    private class Rows : PetichRepository {
        var row: Petich? = null

        override suspend fun findById(id: String): Petich? = row

        override suspend fun saveOrGet(petich: Petich): Petich = row ?: petich.also { row = it }

        override suspend fun update(petich: Petich): Boolean {
            val existing = row ?: return false
            if (petich.version != existing.version + 1) return false
            row = petich
            return true
        }
    }

    private val tracer = LinePetichTracer(replica = "api-1", clock = { 1727200000000 }, write = {})

    private companion object {
        const val SAGA = "order-1"
        const val TYPE = "order"
        const val PREFIX = "petich.trace ts=1727200000000 replica=api-1 saga=order-1 type=order"
    }

    @Test
    fun `a member event names the saga and the member`() {
        assertEquals(
            "petich.trace ts=1727200000000 replica=api-1 saga=order-1 type=order event=MemberEntered " +
                "phase=EXECUTION index=0 key=hold",
            tracer.line(PetichTraceEvent.MemberEntered("order-1", "order", PetichPhase.EXECUTION, 0, "hold")),
        )
    }

    @Test
    fun `a reason with spaces or quotes is quoted and escaped`() {
        assertEquals(
            "petich.trace ts=1727200000000 replica=api-1 saga=order-1 type=order event=RollbackStarted " +
                "phase=EXECUTION from=1 towards=REJECTED reason=\"the card is \\\"stolen\\\"\"",
            tracer.line(
                PetichTraceEvent.RollbackStarted(
                    "order-1",
                    "order",
                    PetichPhase.EXECUTION,
                    1,
                    PetichStatus.REJECTED,
                    "the card is \"stolen\"",
                ),
            ),
        )
    }

    @Test
    fun `every kind of event writes the fields it is grepped by`() {
        // B-68: of these, only the member events, RollbackStarted, PassStarted and Finished were
        // pinned, and each field name below could be emptied with the suite green.
        val member = "phase=EXECUTION index=1 key=hold"
        val expected =
            listOf(
                PetichTraceEvent.PassRetried(SAGA, TYPE, 2) to "PassRetried attempt=2",
                PetichTraceEvent.MemberRejected(SAGA, TYPE, PetichPhase.EXECUTION, 1, "hold", "no") to
                    "MemberRejected $member reason=no",
                PetichTraceEvent.MemberFailed(SAGA, TYPE, PetichPhase.EXECUTION, 1, "hold", "boom", true) to
                    "MemberFailed $member thrown=true reason=boom",
                PetichTraceEvent.MemberTimedOut(SAGA, TYPE, PetichPhase.EXECUTION, 1, "hold", "20ms") to
                    "MemberTimedOut $member reason=20ms",
                PetichTraceEvent.MemberSuspended(SAGA, TYPE, PetichPhase.EXECUTION, 1, "hold", "CONFIRM") to
                    "MemberSuspended $member action=CONFIRM",
                PetichTraceEvent.MemberResuspended(SAGA, TYPE, PetichPhase.EXECUTION, 1, "hold", "AGAIN") to
                    "MemberResuspended $member action=AGAIN",
                PetichTraceEvent.StepUndone(SAGA, TYPE, PetichPhase.EXECUTION, 1, "hold") to "StepUndone $member",
                PetichTraceEvent.AnnouncementFailed(SAGA, TYPE, "notify", "down") to
                    "AnnouncementFailed key=notify reason=down",
                PetichTraceEvent.ClaimWon(SAGA, TYPE, SweepQueue.EXPIRED) to "ClaimWon queue=EXPIRED",
                PetichTraceEvent.ClaimLost(SAGA, TYPE, SweepQueue.STUCK) to "ClaimLost queue=STUCK",
                PetichTraceEvent.RollbackGaveUp(SAGA, TYPE, "hold", 3, false) to
                    "RollbackGaveUp key=hold attempt=3 exhausted=false",
                PetichTraceEvent.RollbackGaveUp(SAGA, TYPE, null, 5, true) to
                    "RollbackGaveUp key=- attempt=5 exhausted=true",
                PetichTraceEvent.ChainRefused(SAGA, TYPE, PetichPhase.EXECUTION, 1) to
                    "ChainRefused phase=EXECUTION index=1",
            )
        for ((event, tail) in expected) {
            assertEquals("$PREFIX event=$tail", tracer.line(event))
        }
    }

    @Test
    fun `a value is quoted whenever a reader splitting the line would cut it`() {
        // Quoted: anything with a space, a quote, an `=` or other whitespace, and the empty value.
        // Inside quotes a backslash, a quote and a newline are escaped, so the line stays one line.
        val cases =
            listOf(
                "plain" to "plain",
                "" to "\"\"",
                "a=b" to "\"a=b\"",
                "say\"hi" to "\"say\\\"hi\"",
                "tab\there" to "\"tab\there\"",
                "two\nlines" to "\"two\\nlines\"",
                "C:\\tmp is full" to "\"C:\\\\tmp is full\"",
            )
        for ((reason, written) in cases) {
            assertEquals(
                "$PREFIX event=AnnouncementFailed key=notify reason=$written",
                tracer.line(PetichTraceEvent.AnnouncementFailed(SAGA, TYPE, "notify", reason)),
                "reason ${reason.encodeToByteArray().toList()}",
            )
        }
    }

    @Test
    fun `a saga run through the engine writes one line per event in order`() =
        runBlocking {
            val lines = mutableListOf<String>()
            PetichEngine(
                repository = Rows(),
                definitions = listOf(petichDefinition<Order>("order") { step("hold", Step()) }),
                tracer = LinePetichTracer("api-1", { 1 }) { lines.add(it) },
            ).process(Petich(id = "order-1", type = "order", status = PetichStatus.DRAFT, payload = Order("order-1")))

            assertEquals(
                listOf(
                    "petich.trace ts=1 replica=api-1 saga=order-1 type=order event=PassStarted attempt=1 " +
                        "status=PROCESSING phase=ENRICHMENT index=0",
                    "petich.trace ts=1 replica=api-1 saga=order-1 type=order event=MemberEntered " +
                        "phase=EXECUTION index=0 key=hold",
                    "petich.trace ts=1 replica=api-1 saga=order-1 type=order event=MemberProceeded " +
                        "phase=EXECUTION index=0 key=hold",
                    "petich.trace ts=1 replica=api-1 saga=order-1 type=order event=Finished status=COMPLETED",
                ),
                lines,
            )
        }
}
