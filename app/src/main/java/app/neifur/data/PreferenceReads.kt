package app.neifur.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** Do not emit an empty store for a transient disk error: it looks like a fresh install. */
internal class PreferenceReads<T>(source: Flow<T>) {
    val failed = MutableStateFlow(false)
    private val retries = MutableStateFlow(0L)

    fun retry() { retries.value++ }

    val data = source.onEach { failed.value = false }.retryWhen { error, attempt ->
        if (error !is IOException) return@retryWhen false
        if (attempt < 2) {
            delay(150L shl attempt.toInt())
        } else {
            val before = retries.value
            failed.value = true
            withTimeoutOrNull(15_000) { retries.first { it != before } }
        }
        true
    }
}
