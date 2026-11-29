package com.devsusana.hometutorpro.domain.core

sealed class Result<out T, out E> {
    data class Success<out T>(val data: T) : Result<T, Nothing>()
    data class Error<out E>(val error: E) : Result<Nothing, E>()

    /** Returns the encapsulated data if this instance represents [Success] or `null` otherwise. */
    fun getOrNull(): T? = (this as? Success)?.data
}
