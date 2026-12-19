package me.rerere.rikkahub

// Bound strong bitmap references by the process heap, not nominal device RAM.
internal fun imageCacheBudget(heapBytes: Long): Long = minOf(heapBytes / 8, 32L * 1024 * 1024)
