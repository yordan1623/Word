package com.example.domain.engine

import com.example.domain.model.DocumentModel

/**
 * Immutable command-history manager supporting bounded Undo/Redo operations.
 */
class UndoRedoManager(private val maxHistory: Int = 60) {
    private val undoStack = ArrayDeque<DocumentModel>()
    private val redoStack = ArrayDeque<DocumentModel>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun recordSnapshot(previousState: DocumentModel) {
        if (undoStack.lastOrNull() == previousState) return
        undoStack.addLast(previousState)
        if (undoStack.size > maxHistory) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(currentState: DocumentModel): DocumentModel? {
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeLast()
        redoStack.addLast(currentState)
        return previous
    }

    fun redo(currentState: DocumentModel): DocumentModel? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(currentState)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
