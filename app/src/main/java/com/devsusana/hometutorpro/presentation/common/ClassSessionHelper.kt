package com.devsusana.hometutorpro.presentation.common

import android.app.Application
import com.devsusana.hometutorpro.R
import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.entities.ActiveSession
import com.devsusana.hometutorpro.domain.entities.Student
import com.devsusana.hometutorpro.domain.usecases.ICancelClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.IConsolidateActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IScheduleClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IStopActiveSessionUseCase
import com.devsusana.hometutorpro.presentation.widget.ClassTimerWidget

/**
 * Shared helper for starting, stopping, and querying active tutoring class sessions
 * from presentation ViewModels with uniform 15-minute deferred billing and widget sync.
 */
object ClassSessionHelper {

    data class SessionActionResult(
        val isSuccess: Boolean,
        val activeSessionStudentId: String?,
        val activeSessionStudentName: String?,
        val message: String
    )

    /**
     * Starts an active class session for [student] with deferred billing (`isBilled = false`),
     * updates the home screen widget, and schedules the end-of-class notification.
     * Re-checks any persisted ongoing session first so a stale start dialog never overwrites
     * a class started from another surface (e.g., widget).
     *
     * @param tutorId UID of the authenticated tutor.
     * @param student Target student for the class session.
     * @param durationMinutes Planned duration of the class in minutes.
     * @param startActiveSessionUseCase Optional use case to persist the active session.
     * @param scheduleClassEndNotificationUseCase Use case to schedule the end-of-class alarm.
     * @param application Application context for widget refresh and localized messages.
     * @param getActiveSessionUseCase Optional use case to re-verify no session is already ongoing.
     * @return [SessionActionResult] describing whether the session started and updated UI state.
     */
    suspend fun startClassSession(
        tutorId: String,
        student: Student,
        durationMinutes: Int,
        startActiveSessionUseCase: IStartActiveSessionUseCase?,
        scheduleClassEndNotificationUseCase: IScheduleClassEndNotificationUseCase,
        application: Application,
        getActiveSessionUseCase: IGetActiveSessionUseCase? = null
    ): SessionActionResult {
        if (getActiveSessionUseCase != null) {
            val activeSessionResult = getActiveSessionUseCase.invoke()
            if (activeSessionResult is Result.Error<*>) {
                return SessionActionResult(
                    isSuccess = false,
                    activeSessionStudentId = null,
                    activeSessionStudentName = null,
                    message = application.getString(R.string.student_detail_error_unexpected)
                )
            }
            val ongoingSession = (activeSessionResult as? Result.Success)?.data?.takeIf { it.isOngoing }
            if (ongoingSession != null) {
                return SessionActionResult(
                    isSuccess = false,
                    activeSessionStudentId = ongoingSession.studentId,
                    activeSessionStudentName = ongoingSession.studentName,
                    message = application.getString(
                        R.string.active_session_conflict_message,
                        ongoingSession.studentName
                    )
                )
            }
        }

        val sessionResult = startActiveSessionUseCase?.invoke(
            ActiveSession(
                studentId = student.id,
                studentName = student.name,
                startTimeMillis = System.currentTimeMillis(),
                durationMinutes = durationMinutes.toLong(),
                isOngoing = true,
                tutorId = tutorId,
                isBilled = false
            )
        )
        if (sessionResult is Result.Error<*>) {
            return SessionActionResult(
                isSuccess = false,
                activeSessionStudentId = null,
                activeSessionStudentName = null,
                message = application.getString(R.string.student_detail_error_unexpected)
            )
        }
        ClassTimerWidget.updateWidget(application)
        scheduleClassEndNotificationUseCase(student.name, durationMinutes.toLong())
        return SessionActionResult(
            isSuccess = true,
            activeSessionStudentId = student.id,
            activeSessionStudentName = student.name,
            message = application.getString(R.string.student_detail_success_class_started_deferred)
        )
    }

    /**
     * Stops the ongoing active class session, consolidating billing only if at least 15 minutes
     * have elapsed, cancelling pending notifications, and updating the home screen widget.
     *
     * @param getActiveSessionUseCase Optional use case to read the active session.
     * @param consolidateActiveSessionUseCase Optional use case to apply 15-minute deferred billing.
     * @param stopActiveSessionUseCase Optional use case to clear the persisted active session.
     * @param cancelClassEndNotificationUseCase Optional use case to cancel the scheduled notification.
     * @param application Application context for widget refresh and localized messages.
     * @return [SessionActionResult] indicating success/failure and localized feedback.
     */
    suspend fun stopClassSession(
        getActiveSessionUseCase: IGetActiveSessionUseCase?,
        consolidateActiveSessionUseCase: IConsolidateActiveSessionUseCase?,
        stopActiveSessionUseCase: IStopActiveSessionUseCase?,
        cancelClassEndNotificationUseCase: ICancelClassEndNotificationUseCase?,
        application: Application
    ): SessionActionResult {
        val activeSessionResult = getActiveSessionUseCase?.invoke()
        if (activeSessionResult is Result.Error<*>) {
            return SessionActionResult(
                isSuccess = false,
                activeSessionStudentId = null,
                activeSessionStudentName = null,
                message = application.getString(R.string.student_detail_error_unexpected)
            )
        }
        val activeSession = (activeSessionResult as? Result.Success)?.data
        val consolidationResult = consolidateActiveSessionUseCase?.invoke(activeSession)
            ?: Result.Success(false)

        if (consolidationResult is Result.Error<*>) {
            return SessionActionResult(
                isSuccess = false,
                activeSessionStudentId = activeSession?.studentId,
                activeSessionStudentName = activeSession?.studentName,
                message = application.getString(R.string.student_detail_error_update_balance_failed)
            )
        }

        val wasBilled = (consolidationResult as? Result.Success)?.data == true
        val stopResult = stopActiveSessionUseCase?.invoke()
        if (stopResult is Result.Error<*>) {
            return SessionActionResult(
                isSuccess = false,
                activeSessionStudentId = activeSession?.studentId,
                activeSessionStudentName = activeSession?.studentName,
                message = application.getString(R.string.student_detail_error_unexpected)
            )
        }
        cancelClassEndNotificationUseCase?.invoke()
        ClassTimerWidget.updateWidget(application)

        val messageRes = if (wasBilled) {
            R.string.student_detail_success_class_stopped_billed
        } else {
            R.string.student_detail_success_class_stopped_unbilled
        }
        return SessionActionResult(
            isSuccess = true,
            activeSessionStudentId = null,
            activeSessionStudentName = null,
            message = application.getString(messageRes)
        )
    }

    /**
     * Returns the currently ongoing active session, or null if none.
     *
     * @param getActiveSessionUseCase Optional use case to query the persisted session.
     * @return The active [ActiveSession] if ongoing, or `null` otherwise.
     */
    suspend fun getActiveSession(getActiveSessionUseCase: IGetActiveSessionUseCase?): ActiveSession? {
        return getActiveSessionUseCase?.invoke()?.getOrNull()?.takeIf { it.isOngoing }
    }
}
