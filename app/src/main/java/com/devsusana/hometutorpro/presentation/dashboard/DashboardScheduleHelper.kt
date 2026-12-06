package com.devsusana.hometutorpro.presentation.dashboard

import com.devsusana.hometutorpro.R
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.entities.ExceptionType
import com.devsusana.hometutorpro.domain.entities.ScheduleException
import com.devsusana.hometutorpro.domain.entities.ScheduleType
import com.devsusana.hometutorpro.domain.usecases.IGetStudentByIdUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveScheduleExceptionUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveStudentUseCase
import com.devsusana.hometutorpro.presentation.weekly_schedule.WeeklyScheduleItem
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/**
 * Pure schedule filtering and counting helpers for [DashboardViewModel].
 */
internal object DashboardScheduleHelper {

    fun findNextClass(occurrences: List<WeeklyScheduleItem.Regular>): WeeklyScheduleItem.Regular? {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val timeNow = now.toLocalTime()

        val validOccurrences = occurrences.filter { item ->
            val exc = item.exception ?: return@filter true
            if (exc.type == ExceptionType.CANCELLED) return@filter false
            if (exc.type == ExceptionType.RESCHEDULED) {
                val isSourceSlotRescheduledToOtherDay = exc.newDayOfWeek != null && exc.newDayOfWeek != item.date.dayOfWeek
                val hasNoStartTime = exc.newStartTime.isBlank()
                if (isSourceSlotRescheduledToOtherDay || hasNoStartTime) {
                    return@filter false
                }
            }
            true
        }

        val sorted = validOccurrences.sortedWith(
            compareBy<WeeklyScheduleItem.Regular> { it.date }.thenBy { it.startTime }
        )

        val nextToday = sorted.filter { it.date == today }.find {
            try {
                LocalTime.parse(it.startTime).isAfter(timeNow)
            } catch (_: Exception) {
                false
            }
        }
        if (nextToday != null) return nextToday

        return sorted.firstOrNull { it.date.isAfter(today) }
    }

    fun countTodayPendingClasses(
        occurrences: List<WeeklyScheduleItem.Regular>,
        today: LocalDate,
        timeNow: LocalTime = LocalTime.now()
    ): Int {
        return occurrences.count { occurrence ->
            val isToday = occurrence.date == today
            val isPending = try {
                LocalTime.parse(occurrence.startTime).isAfter(timeNow)
            } catch (_: Exception) {
                false
            }
            isToday && isPending && (occurrence.exception?.type != ExceptionType.CANCELLED)
        }
    }

    suspend fun addExtraClass(
        uid: String,
        studentId: String,
        dateMillis: Long,
        startTime: String,
        endTime: String,
        dayOfWeek: DayOfWeek,
        getStudentByIdUseCase: IGetStudentByIdUseCase,
        saveScheduleExceptionUseCase: ISaveScheduleExceptionUseCase,
        saveStudentUseCase: ISaveStudentUseCase
    ): Int? {
        val student = getStudentByIdUseCase(uid, studentId).first()
            ?: return R.string.student_detail_error_unexpected
        val durationMinutes = Duration.between(LocalTime.parse(startTime), LocalTime.parse(endTime)).toMinutes().toInt()
        if (durationMinutes <= 0) return R.string.student_detail_error_unexpected

        val extraClass = ScheduleException(
            id = UUID.randomUUID().toString(),
            studentId = student.id,
            date = dateMillis,
            type = ExceptionType.EXTRA,
            originalScheduleId = ScheduleType.EXTRA_ID,
            newStartTime = startTime,
            newEndTime = endTime,
            newDayOfWeek = dayOfWeek,
            reason = "Extra Class"
        )
        if (saveScheduleExceptionUseCase(uid, studentId, extraClass) is Result.Error) {
            return R.string.student_detail_error_save_failed
        }
        val priceToAdd = (durationMinutes / 60.0) * student.pricePerHour
        val updatedStudent = student.copy(pendingBalance = student.pendingBalance + priceToAdd)
        return if (saveStudentUseCase(uid, updatedStudent) is Result.Success<*>) {
            null
        } else {
            R.string.student_detail_error_update_balance_failed
        }
    }
}
