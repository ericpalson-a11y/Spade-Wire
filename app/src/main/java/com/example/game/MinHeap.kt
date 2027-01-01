package com.example.game

/** Binary min-heap for path searches, usable on every platform (java.util is JVM-only). */
internal class MinHeap<T>(private val comparator: Comparator<T>) {
    private val items = ArrayList<T>()

    fun isNotEmpty(): Boolean = items.isNotEmpty()

    fun add(item: T) {
        items.add(item)
        var k = items.lastIndex
        while (k > 0) {
            val parent = (k - 1) / 2
            if (comparator.compare(item, items[parent]) >= 0) break
            items[k] = items[parent]
            k = parent
        }
        items[k] = item
    }

    fun poll(): T? {
        if (items.isEmpty()) return null
        val top = items[0]
        val moved = items.removeAt(items.lastIndex)
        if (items.isNotEmpty()) {
            var k = 0
            while (2 * k + 1 < items.size) {
                var child = 2 * k + 1
                if (child + 1 < items.size && comparator.compare(items[child], items[child + 1]) > 0) child++
                if (comparator.compare(moved, items[child]) <= 0) break
                items[k] = items[child]
                k = child
            }
            items[k] = moved
        }
        return top
    }
}
