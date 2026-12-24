package io.github.janhurn9400.liquidy.ui.home

/**
 * Undo / redo of moves in one edit session. Only rearrangements can be taken back: once [content] changes (an app removed or
 * uninstalled, a widget added or resized) the older states are dropped, because restoring one would bring back something
 * that no longer exists or no longer fits.
 */
class LayoutHistory<S : Any>(private val content: (S) -> Any) {
    private val undoStack = ArrayDeque<S>()
    private val redoStack = ArrayDeque<S>()
    private var current: S? = null

    /** The state the next undo leaves (it carries what was done last), and the one the next redo goes to. */
    val undoing: S? get() = current.takeIf { canUndo }
    val redoing: S? get() = redoStack.lastOrNull()

    val canUndo get() = undoStack.isNotEmpty()
    val canRedo get() = redoStack.isNotEmpty()

    fun start(state: S) { clear(); current = state }
    fun clear() { undoStack.clear(); redoStack.clear(); current = null }

    fun record(state: S) {
        val before = current ?: return
        if (state == before) return
        if (content(state) != content(before)) undoStack.clear() else undoStack.addLast(before)
        if (undoStack.size > MAX) undoStack.removeFirst()
        redoStack.clear()
        current = state
    }

    fun undo(): S? = step(undoStack, redoStack)
    fun redo(): S? = step(redoStack, undoStack)

    private fun step(from: ArrayDeque<S>, to: ArrayDeque<S>): S? {
        val next = from.removeLastOrNull() ?: return null
        current?.let(to::addLast)
        current = next
        return next
    }

    private companion object { const val MAX = 50 }
}
