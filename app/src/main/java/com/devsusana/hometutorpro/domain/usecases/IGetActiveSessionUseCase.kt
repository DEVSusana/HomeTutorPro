package com.devsusana.hometutorpro.domain.usecases

import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.entities.ActiveSession

/**
 * Use case to retrieve the current active tutoring session.
 */
interface IGetActiveSessionUseCase {
    /**
     * Retrieves the active tutoring session if present.
     *
     * @return [Result.Success] with [ActiveSession] or null, or [Result.Error] on failure.
     */
    suspend operator fun invoke(): Result<ActiveSession?, DomainError>
}
