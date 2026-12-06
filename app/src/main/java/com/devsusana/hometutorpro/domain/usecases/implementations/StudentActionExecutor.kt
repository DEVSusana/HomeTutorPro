package com.devsusana.hometutorpro.domain.usecases.implementations

import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.entities.ActiveSession
import com.devsusana.hometutorpro.domain.entities.Student
import com.devsusana.hometutorpro.domain.entities.SueOperationResult
import com.devsusana.hometutorpro.domain.entities.SuePendingAction
import com.devsusana.hometutorpro.domain.repository.AuthRepository
import com.devsusana.hometutorpro.domain.repository.DateTimeProvider
import com.devsusana.hometutorpro.domain.repository.IWidgetUpdater
import com.devsusana.hometutorpro.domain.usecases.IAddToBalanceUseCase
import com.devsusana.hometutorpro.domain.usecases.ICancelClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.IConsolidateActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IDeleteStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetStudentByIdUseCase
import com.devsusana.hometutorpro.domain.usecases.IRegisterPaymentUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IScheduleClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IStopActiveSessionUseCase
import kotlinx.coroutines.flow.first

/**
 * Internal executor for confirmed Sue student actions, extracted from [StudentTools]
 * to keep file sizes modular and eliminate duplicate student-update boilerplate.
 */
internal object StudentActionExecutor {

    /**
     * Executes a confirmed payment registration for a student.
     *
     * @param action Confirmed payment action details.
     * @param authRepository Authentication repository providing the current tutor ID.
     * @param registerPaymentUseCase Use case recording the payment.
     * @return Execution result indicating success, auth error, or domain failure.
     */
    suspend fun executeRegisterPayment(
        action: SuePendingAction.RegisterPayment,
        authRepository: AuthRepository,
        registerPaymentUseCase: IRegisterPaymentUseCase
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        return when (val result = registerPaymentUseCase(professorId, action.studentId, action.amount, action.paymentType)) {
            is Result.Success -> SueOperationResult.Execute.Success(action)
            is Result.Error -> SueOperationResult.Execute.Error(result.error)
        }
    }

    /**
     * Executes a confirmed balance addition for a student.
     *
     * @param action Confirmed add-balance action details.
     * @param authRepository Authentication repository providing the current tutor ID.
     * @param addToBalanceUseCase Use case atomically incrementing the pending balance.
     * @return Execution result indicating success, auth error, or domain failure.
     */
    suspend fun executeAddBalance(
        action: SuePendingAction.AddBalance,
        authRepository: AuthRepository,
        addToBalanceUseCase: IAddToBalanceUseCase
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        return when (val result = addToBalanceUseCase(professorId, action.studentId, action.amount)) {
            is Result.Success -> SueOperationResult.Execute.Success(action)
            is Result.Error -> SueOperationResult.Execute.Error(result.error)
        }
    }

    /**
     * Executes a confirmed start-class action with deferred billing and conflict verification.
     *
     * @param action Confirmed start-class action details.
     * @param authRepository Authentication repository providing the current tutor ID.
     * @param getStudentByIdUseCase Use case fetching the target student.
     * @param startActiveSessionUseCase Use case persisting the active session.
     * @param scheduleClassEndNotificationUseCase Use case scheduling the end-of-class notification.
     * @param dateTimeProvider Optional clock provider for deterministic timestamps.
     * @param widgetUpdater Optional widget updater to sync the home screen widget.
     * @param getActiveSessionUseCase Optional use case to verify concurrent active sessions.
     * @param consolidateActiveSessionUseCase Optional use case to consolidate a confirmed replaced session.
     * @param stopActiveSessionUseCase Optional use case to clear a confirmed replaced session.
     * @param cancelClassEndNotificationUseCase Optional use case to cancel the replaced session's notification.
     * @return Execution result indicating success, auth error, or domain failure.
     */
    suspend fun executeStartClass(
        action: SuePendingAction.StartClass,
        authRepository: AuthRepository,
        getStudentByIdUseCase: IGetStudentByIdUseCase,
        startActiveSessionUseCase: IStartActiveSessionUseCase?,
        scheduleClassEndNotificationUseCase: IScheduleClassEndNotificationUseCase,
        dateTimeProvider: DateTimeProvider?,
        widgetUpdater: IWidgetUpdater?,
        getActiveSessionUseCase: IGetActiveSessionUseCase? = null,
        consolidateActiveSessionUseCase: IConsolidateActiveSessionUseCase? = null,
        stopActiveSessionUseCase: IStopActiveSessionUseCase? = null,
        cancelClassEndNotificationUseCase: ICancelClassEndNotificationUseCase? = null
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        val student = getStudentByIdUseCase(professorId, action.studentId).first()
            ?: return SueOperationResult.Execute.Error(DomainError.StudentNotFound)

        val startUseCase = startActiveSessionUseCase
            ?: return SueOperationResult.Execute.Error(DomainError.Unknown)

        val activeSessionResult = getActiveSessionUseCase?.invoke()
        if (activeSessionResult is Result.Error) {
            return SueOperationResult.Execute.Error(activeSessionResult.error)
        }
        val existingSession = (activeSessionResult as? Result.Success)?.data?.takeIf { it.isOngoing }
        if (existingSession != null) {
            val isConfirmedReplacement =
                action.activeConflictStudentId != null && existingSession.studentId == action.activeConflictStudentId
            if (!isConfirmedReplacement) {
                // Another session became active (or changed identity) after preparation;
                // abort instead of silently replacing it without fresh confirmation.
                return SueOperationResult.Execute.Error(DomainError.Unknown)
            }
            val consolidationResult = consolidateActiveSessionUseCase?.invoke(existingSession)
            if (consolidationResult is Result.Error) {
                return SueOperationResult.Execute.Error(consolidationResult.error)
            }
            val stopUseCase = stopActiveSessionUseCase
                ?: return SueOperationResult.Execute.Error(DomainError.Unknown)
            val stopResult = stopUseCase()
            if (stopResult is Result.Error) {
                return SueOperationResult.Execute.Error(stopResult.error)
            }
            cancelClassEndNotificationUseCase?.invoke()
        }

        val sessionStartTime = dateTimeProvider?.currentTimeMillis() ?: System.currentTimeMillis()
        val sessionResult = startUseCase(
            ActiveSession(
                studentId = student.id,
                studentName = student.name,
                startTimeMillis = sessionStartTime,
                durationMinutes = action.durationMinutes.toLong(),
                isOngoing = true,
                tutorId = professorId,
                isBilled = false
            )
        )
        if (sessionResult is Result.Error) {
            return SueOperationResult.Execute.Error(sessionResult.error)
        }
        widgetUpdater?.updateWidget()
        scheduleClassEndNotificationUseCase(student.name, action.durationMinutes.toLong())
        return SueOperationResult.Execute.Success(action)
    }

    /**
     * Executes a confirmed stop-class action, consolidating billing if >= 15 minutes elapsed.
     *
     * @param action Confirmed stop-class action details.
     * @param getActiveSessionUseCase Use case retrieving the ongoing session.
     * @param consolidateActiveSessionUseCase Use case applying the 15-minute billing rule.
     * @param stopActiveSessionUseCase Use case clearing the persisted session.
     * @param cancelClassEndNotificationUseCase Use case cancelling pending end notifications.
     * @param widgetUpdater Optional widget updater to refresh the home screen widget.
     * @return Execution result indicating success or domain failure.
     */
    suspend fun executeStopClass(
        action: SuePendingAction.StopClass,
        getActiveSessionUseCase: IGetActiveSessionUseCase?,
        consolidateActiveSessionUseCase: IConsolidateActiveSessionUseCase?,
        stopActiveSessionUseCase: IStopActiveSessionUseCase?,
        cancelClassEndNotificationUseCase: ICancelClassEndNotificationUseCase?,
        widgetUpdater: IWidgetUpdater?
    ): SueOperationResult.Execute {
        val stopUseCase = stopActiveSessionUseCase
            ?: return SueOperationResult.Execute.Error(DomainError.Unknown)
        val activeSessionResult = getActiveSessionUseCase?.invoke()
        if (activeSessionResult is Result.Error) {
            return SueOperationResult.Execute.Error(activeSessionResult.error)
        }
        val activeSession = (activeSessionResult as? Result.Success)?.data
        if (activeSession != null && activeSession.isOngoing && activeSession.studentId != action.studentId) {
            // Active session belongs to a different student than the confirmed StopClass action
            return SueOperationResult.Execute.Error(DomainError.Unknown)
        }
        val consolidationResult = consolidateActiveSessionUseCase?.invoke(activeSession)
        if (consolidationResult is Result.Error) {
            return SueOperationResult.Execute.Error(consolidationResult.error)
        }
        val stopResult = stopUseCase()
        if (stopResult is Result.Error) {
            return SueOperationResult.Execute.Error(stopResult.error)
        }
        cancelClassEndNotificationUseCase?.invoke()
        widgetUpdater?.updateWidget()
        return SueOperationResult.Execute.Success(action)
    }

    /**
     * Executes a confirmed student profile creation.
     *
     * @param action Confirmed create-student action details.
     * @param authRepository Authentication repository providing the current tutor ID.
     * @param saveStudentUseCase Use case persisting the new student.
     * @return Execution result indicating success, auth error, or domain failure.
     */
    suspend fun executeCreateStudent(
        action: SuePendingAction.CreateStudent,
        authRepository: AuthRepository,
        saveStudentUseCase: ISaveStudentUseCase
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        val student = Student(
            professorId = professorId,
            name = action.name,
            course = action.course.trim(),
            subjects = action.subjects.trim(),
            pricePerHour = action.pricePerHour,
            address = "No address",
            studentEmail = "${action.name.lowercase().replace(" ", "")}@example.com",
            isActive = true
        )
        return when (val result = saveStudentUseCase(professorId, student)) {
            is Result.Success -> SueOperationResult.Execute.Success(action)
            is Result.Error -> SueOperationResult.Execute.Error(result.error)
        }
    }

    /**
     * Executes a confirmed student deletion.
     *
     * @param action Confirmed delete-student action details.
     * @param authRepository Authentication repository providing the current tutor ID.
     * @param deleteStudentUseCase Use case removing the student.
     * @return Execution result indicating success, auth error, or domain failure.
     */
    suspend fun executeDeleteStudent(
        action: SuePendingAction.DeleteStudent,
        authRepository: AuthRepository,
        deleteStudentUseCase: IDeleteStudentUseCase
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        return when (val result = deleteStudentUseCase(professorId, action.studentId)) {
            is Result.Success -> SueOperationResult.Execute.Success(action)
            is Result.Error -> SueOperationResult.Execute.Error(result.error)
        }
    }

    /**
     * Applies a field transformation to a student entity and persists the updated record.
     *
     * @param action Pending action being executed.
     * @param studentId Target student ID.
     * @param authRepository Authentication repository providing the current tutor ID.
     * @param getStudentByIdUseCase Use case fetching the student entity.
     * @param saveStudentUseCase Use case saving the updated student entity.
     * @param transform Transformation lambda returning the updated [Student].
     * @return Execution result indicating success, auth error, or domain failure.
     */
    suspend fun updateStudentField(
        action: SuePendingAction,
        studentId: String,
        authRepository: AuthRepository,
        getStudentByIdUseCase: IGetStudentByIdUseCase,
        saveStudentUseCase: ISaveStudentUseCase,
        transform: (Student) -> Student
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        val student = getStudentByIdUseCase(professorId, studentId).first()
            ?: return SueOperationResult.Execute.Error(DomainError.StudentNotFound)
        return when (val result = saveStudentUseCase(professorId, transform(student))) {
            is Result.Success -> SueOperationResult.Execute.Success(action)
            is Result.Error -> SueOperationResult.Execute.Error(result.error)
        }
    }
}
