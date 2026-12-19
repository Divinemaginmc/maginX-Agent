package me.rerere.rikkahub.maginid

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Holds a just-received email callback only in process memory; never persisted or logged. */
internal object MaginAuthCallback {
    private val state = MutableStateFlow<String?>(null)
    val pending = state.asStateFlow()

    fun publish(uri: String) {
        if (MaginEmailProof.callbackProof(uri) != null) state.value = uri
    }

    fun consume(uri: String) {
        if (state.value == uri) state.value = null
    }
}
