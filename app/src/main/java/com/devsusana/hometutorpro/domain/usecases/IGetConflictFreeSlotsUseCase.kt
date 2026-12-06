package com.devsusana.hometutorpro.domain.usecases

import com.devsusana.hometutorpro.domain.entities.SueOperationResult

/**
 * Use case retrieving conflict-free time slots when scheduling or rescheduling fails due to a conflict.
 */
interface IGetConflictFreeSlotsUseCase {

    /**
     * Queries available conflict-free slots, optionally filtered by [dayOfWeek] (ISO 1..7).
     *
     * @param dayOfWeek Optional ISO weekday number to prioritize.
     * @return [SueOperationResult] containing available free slots.
     */
    suspend operator fun invoke(dayOfWeek: Int?): SueOperationResult
}
