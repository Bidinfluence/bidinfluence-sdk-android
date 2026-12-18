package com.bidinfluence.resilience

/**
 * Minimal MRAID 3.0 state machine used by the compliance harness.
 * `hidden` cannot move to `expanded`. `close()` drops listeners and pending events.
 */
class MraidStateMachine {
    enum class State { LOADING, DEFAULT, EXPANDED, RESIZED, HIDDEN }

    var state: State = State.LOADING
        private set

    private val listeners = mutableListOf<(String) -> Unit>()
    private var closed = false
    val events: List<String> get() = eventsInternal.toList()
    private val eventsInternal = mutableListOf<String>()

    fun addListener(listener: (String) -> Unit) {
        if (!closed) listeners += listener
    }

    fun transition(next: State): Boolean {
        if (closed) return false
        if (state == State.HIDDEN && next == State.EXPANDED) return false
        if (!allowed(state, next)) return false
        state = next
        emit("stateChange", next.name.lowercase())
        return true
    }

    fun setViewable(viewable: Boolean) {
        if (closed) return
        emit("viewableChange", viewable.toString())
    }

    fun close() {
        if (closed) return
        if (state != State.HIDDEN) {
            state = State.HIDDEN
            emit("stateChange", "hidden")
        }
        listeners.clear()
        closed = true
    }

    private fun allowed(from: State, to: State): Boolean = when (from) {
        State.LOADING -> to == State.DEFAULT
        State.DEFAULT -> to == State.EXPANDED || to == State.RESIZED || to == State.HIDDEN
        State.EXPANDED -> to == State.DEFAULT || to == State.HIDDEN
        State.RESIZED -> to == State.DEFAULT || to == State.HIDDEN
        State.HIDDEN -> false
    }

    private fun emit(name: String, value: String) {
        val event = "$name:$value"
        eventsInternal += event
        listeners.toList().forEach { it(event) }
    }
}
