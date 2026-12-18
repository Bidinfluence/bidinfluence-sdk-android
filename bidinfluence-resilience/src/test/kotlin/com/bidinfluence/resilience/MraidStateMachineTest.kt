package com.bidinfluence.resilience

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MraidStateMachineTest {

    @Test
    fun hiddenCannotExpand() {
        val machine = MraidStateMachine()
        assertTrue(machine.transition(MraidStateMachine.State.DEFAULT))
        assertTrue(machine.transition(MraidStateMachine.State.HIDDEN))

        assertFalse(machine.transition(MraidStateMachine.State.EXPANDED))
        assertEquals(MraidStateMachine.State.HIDDEN, machine.state)
        assertFalse(machine.events.any { it == "stateChange:expanded" })
    }

    @Test
    fun stateAndViewableEventsUseMraidNames() {
        val machine = MraidStateMachine()
        val seen = mutableListOf<String>()
        machine.addListener { seen += it }

        machine.transition(MraidStateMachine.State.DEFAULT)
        machine.setViewable(true)
        machine.transition(MraidStateMachine.State.EXPANDED)

        assertEquals(
            listOf("stateChange:default", "viewableChange:true", "stateChange:expanded"),
            seen,
        )
    }

    @Test
    fun closeClearsListenersAndIgnoresFurtherTransitions() {
        val machine = MraidStateMachine()
        var calls = 0
        machine.addListener { calls += 1 }
        machine.transition(MraidStateMachine.State.DEFAULT)
        machine.close()

        val callsAfterClose = calls
        machine.setViewable(false)
        machine.transition(MraidStateMachine.State.EXPANDED)
        machine.close()

        assertEquals(MraidStateMachine.State.HIDDEN, machine.state)
        assertEquals(callsAfterClose, calls)
        assertTrue(machine.events.last() == "stateChange:hidden")
    }
}
