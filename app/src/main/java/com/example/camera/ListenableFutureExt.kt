package com.example.camera

import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Lightweight coroutine bridge for CameraX ListenableFuture without requiring extra Guava artifacts.
 */
suspend fun <T> ListenableFuture<T>.awaitOn(executor: Executor): T =
  suspendCancellableCoroutine { continuation ->
    addListener(
      {
        if (!continuation.isActive) return@addListener
        try {
          continuation.resume(get())
        } catch (t: Throwable) {
          continuation.resumeWithException(t.cause ?: t)
        }
      },
      executor,
    )
  }
