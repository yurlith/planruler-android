package com.planruler.isometric

import com.planruler.model.IsoNodeId
import com.planruler.model.IsometricSheet
import kotlin.math.round

/** A gesture is a preview until release. Its origin never changes as the finger moves. */
data class IsoNodeDrag(
    val nodeId: IsoNodeId,
    val origin: Vec3,
    val pointerOrigin: P2,
) {
    /** Move along one model axis, preserving the grip offset and snapping the displacement. */
    fun target(pointer: P2, projection: IsoProjection, stepMm: Double): Vec3 {
        if (!stepMm.isFinite() || stepMm <= 0.0) return origin
        val match = projection.matchRun(pointer - pointerOrigin, allowOffsets = false) ?: return origin
        val distance = round(match.modelLengthMm / stepMm) * stepMm
        return origin + match.run.direction * distance
    }

    /**
     * Stretch the pipes parallel to the drag. Every other run has to follow the joint
     * rigidly, otherwise an elbow turns into a pair of arbitrary slopes. The same
     * calculation drives the preview and the single undoable edit on release.
     */
    fun preview(sheet: IsometricSheet, target: Vec3): IsometricSheet {
        val shift = target - origin
        if (!shift.isFinite || shift.length < 1e-7) return sheet
        val network = IsoNetwork(sheet)
        if (network.position(nodeId) != origin) return sheet
        val axis = shift.normalized()
        val moved = linkedSetOf(nodeId)
        val queue = ArrayDeque(listOf(nodeId))
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            network.incident[id].orEmpty().forEach { pipe ->
                val other = network.other(pipe, id)
                val direction = network.directionFrom(pipe, id) ?: return sheet
                if (kotlin.math.abs(direction.dot(axis)) < 1.0 - 1e-10 && moved.add(other)) queue.addLast(other)
            }
        }
        var stretches = false
        sheet.pipes.forEach { pipe ->
            if ((pipe.from in moved) == (pipe.to in moved)) return@forEach
            val moving = if (pipe.from in moved) pipe.from else pipe.to
            val direction = network.directionFrom(pipe, moving) ?: return sheet
            if (network.length(pipe) - shift.dot(direction) < IsoNetwork.MIN_LENGTH_MM) return sheet
            stretches = true
        }
        // A drag perpendicular to the entire chain must not accidentally move the whole sketch.
        if (!stretches) return sheet
        return sheet.copy(nodes = sheet.nodes.map {
            if (it.id in moved) it.copy(position = (it.position.toVec() + shift).toIsoPoint()) else it
        })
    }
}
