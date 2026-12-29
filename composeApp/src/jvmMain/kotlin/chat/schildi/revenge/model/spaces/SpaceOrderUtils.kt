/*
 * Copyright 2021 The Matrix.org Foundation C.I.C.
 * Copyright 2026 SchildiChat
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/*
 * This file comes originally from Element Android (the RiotX one)
 */

package chat.schildi.revenge.model.spaces

import chat.schildi.revenge.model.StringOrderUtils
import co.touchlab.kermit.Logger

/**
 * Adds some utilities to compute correct string orders when ordering spaces.
 * After moving a space (e.g via DnD), client should limit the number of room account data update.
 * For example if the space is moved between two other spaces with orders, just update the moved space order by computing
 * a mid point between the surrounding orders.
 * If the space is moved after a space with no order, all the previous spaces should be then ordered,
 * and the computed orders should be chosen so that there is enough gaps in between them to facilitate future re-order.
 * Re numbering (i.e change all spaces m.space.order account data) should be avoided as much as possible,
 * as the updates might not be atomic for other clients and would makes spaces jump around.
 */
object SpaceOrderUtils {

    private val log = Logger.withTag("SpaceOrderUtils")

    /** Maximum length for space order fields as per Matrix spec. */
    const val MAX_ORDER_LENGTH = 50

    data class SpaceReOrderCommand<T>(
        val spaceId: T,
        val order: String
    )

    /**
     * Returns a minimal list of order change in order to re-order the space list as per given move.
     */
    fun <T>orderCommandsForMove(
        orderedSpacesToOrderMap: List<Pair<T, String?>>,
        movedSpaceId: T,
        delta: Int,
    ): List<SpaceReOrderCommand<T>> {
        val movedIndex = orderedSpacesToOrderMap.indexOfFirst { it.first == movedSpaceId }
        if (movedIndex == -1) return emptyList()
        if (delta == 0) return emptyList()

        val targetIndex = if (delta > 0) movedIndex + delta else (movedIndex + delta - 1)

        val nodesToReNumber = mutableListOf<T>()
        var lowerBondOrder: String? = null
        var index = targetIndex
        while (index >= 0 && lowerBondOrder == null) {
            val node = orderedSpacesToOrderMap.getOrNull(index)
            if (node != null /*null when adding at the end*/) {
                val nodeOrder = node.second
                if (node.first == movedSpaceId) break
                if (nodeOrder == null) {
                    nodesToReNumber.add(0, node.first)
                } else {
                    lowerBondOrder = nodeOrder
                }
            }
            index--
        }
        nodesToReNumber.add(movedSpaceId)
        val afterSpace: Pair<T, String?>? = if (orderedSpacesToOrderMap.indices.contains(targetIndex + 1)) {
            orderedSpacesToOrderMap[targetIndex + 1]
        } else null

        val defaultMaxOrder = CharArray(4) { StringOrderUtils.DEFAULT_ALPHABET.last() }
            .joinToString("")

        val defaultMinOrder = CharArray(4) { StringOrderUtils.DEFAULT_ALPHABET.first() }
            .joinToString("")

        val afterOrder = afterSpace?.second ?: defaultMaxOrder

        val beforeOrder = lowerBondOrder ?: defaultMinOrder

        val newOrder = if (maxOf(beforeOrder.length, afterOrder.length) > MAX_ORDER_LENGTH) {
            // Prefer re-numbering everything over growing order too high
            null
        } else {
            StringOrderUtils.midPoints(beforeOrder, afterOrder, nodesToReNumber.size)
        }

        if (newOrder.isNullOrEmpty()) {
            // re order all?
            val expectedList = orderedSpacesToOrderMap.toMutableList()
            expectedList.removeAt(movedIndex).let {
                expectedList.add(movedIndex + delta, it)
            }

            return StringOrderUtils.midPoints(defaultMinOrder, defaultMaxOrder, orderedSpacesToOrderMap.size)?.let { orders ->
                expectedList.mapIndexed { index, pair ->
                    SpaceReOrderCommand(
                        pair.first,
                        orders[index]
                    )
                }
            } ?: emptyList()
        } else {
            return nodesToReNumber.mapIndexed { i, s ->
                SpaceReOrderCommand(
                    s,
                    newOrder[i]
                )
            }
        }
    }

    fun <T>orderCommandsForMoves(
        orderedSpacesToOrderMap: List<Pair<T, String?>>,
        changes: List<Pair<T, Int>>,
    ): Map<T, String> {
        val commands = mutableListOf<SpaceReOrderCommand<T>>()
        val movedSpaceEcho = orderedSpacesToOrderMap.toMutableList()
        changes.forEach { [roomId, delta] ->
            if (delta == 0) {
                log.i("Skip zero diff move for space $roomId")
                return@forEach
            }
            val from = movedSpaceEcho.indexOfFirst { it.first == roomId }
            if (from == -1) {
                log.e("Ignore move for unknown space $roomId")
                return@forEach
            }
            val to = from + delta
            if (to !in movedSpaceEcho.indices) {
                log.e("Ignore invalid space move $from -> $to for $roomId")
                return@forEach
            }
            val newCommands = orderCommandsForMove(movedSpaceEcho, roomId, delta)
            commands += newCommands
            movedSpaceEcho.add(to, movedSpaceEcho.removeAt(from))
            newCommands.forEach { command ->
                val commandIndex = movedSpaceEcho.indexOfFirst { it.first == command.spaceId }
                movedSpaceEcho.add(commandIndex, movedSpaceEcho.removeAt(commandIndex).copy(second = command.order))
            }
        }
        val flattenedCommands = buildMap {
            commands.forEach {
                this[it.spaceId] = it.order
            }
        }
        if (flattenedCommands.size == changes.size) {
            log.d { "Reorder spaces: ${flattenedCommands.toList().joinToString()}" }
        } else {
            log.i { "Reorder spaces: ${flattenedCommands.toList().joinToString()} (flattened from ${commands.joinToString()})" }
        }
        return flattenedCommands
    }
}
