package com.devsusana.hometutorpro.domain.usecases.implementations

import com.devsusana.hometutorpro.domain.entities.SueOperationResult
import com.devsusana.hometutorpro.domain.usecases.IGetConflictFreeSlotsUseCase
import javax.inject.Inject

/**
 * Concrete implementation of [IGetConflictFreeSlotsUseCase], delegating to [ScheduleTools].
 */
class GetConflictFreeSlotsUseCase @Inject constructor(
    private val scheduleTools: ScheduleTools
) : IGetConflictFreeSlotsUseCase {

    /** @inheritDoc */
    override suspend operator fun invoke(dayOfWeek: Int?): SueOperationResult {
        return scheduleTools.getFreeSlots(dayOfWeek = dayOfWeek)
    }
}
