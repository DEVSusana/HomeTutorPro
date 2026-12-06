package com.devsusana.hometutorpro.presentation.weekly_schedule

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devsusana.hometutorpro.R
import com.devsusana.hometutorpro.core.utils.NotificationHelper
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.entities.ScheduleException
import com.devsusana.hometutorpro.domain.usecases.IGetAllSchedulesUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetCurrentUserUseCase
import com.devsusana.hometutorpro.domain.usecases.IDeleteScheduleExceptionUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetAllScheduleExceptionsUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveScheduleExceptionUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetStudentsUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetStudentByIdUseCase
import com.devsusana.hometutorpro.domain.usecases.IGenerateCalendarOccurrencesUseCase
import com.devsusana.hometutorpro.domain.entities.ScheduleType
import com.devsusana.hometutorpro.domain.entities.ActiveSession
import com.devsusana.hometutorpro.domain.usecases.ICancelClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.ICleanupDuplicatesUseCase
import com.devsusana.hometutorpro.domain.usecases.IConsolidateActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IScheduleClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IStopActiveSessionUseCase
import com.devsusana.hometutorpro.presentation.common.ClassSessionHelper
import com.devsusana.hometutorpro.presentation.widget.ClassTimerWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import com.devsusana.hometutorpro.domain.usecases.IAddToBalanceUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class WeeklyScheduleViewModel @Inject constructor(
    private val getCurrentUserUseCase: IGetCurrentUserUseCase,
    private val getStudentsUseCase: IGetStudentsUseCase,
    private val getAllSchedulesUseCase: IGetAllSchedulesUseCase,
    private val getStudentByIdUseCase: IGetStudentByIdUseCase,
    private val getAllScheduleExceptionsUseCase: IGetAllScheduleExceptionsUseCase,
    private val saveScheduleExceptionUseCase: ISaveScheduleExceptionUseCase,
    private val deleteScheduleExceptionUseCase: IDeleteScheduleExceptionUseCase,
    private val addToBalanceUseCase: IAddToBalanceUseCase,
    private val generateCalendarOccurrencesUseCase: IGenerateCalendarOccurrencesUseCase,
    private val cleanupDuplicatesUseCase: ICleanupDuplicatesUseCase,
    private val scheduleClassEndNotificationUseCase: IScheduleClassEndNotificationUseCase,
    private val application: Application,
    private val startActiveSessionUseCase: IStartActiveSessionUseCase? = null,
    private val stopActiveSessionUseCase: IStopActiveSessionUseCase? = null,
    private val getActiveSessionUseCase: IGetActiveSessionUseCase? = null,
    private val consolidateActiveSessionUseCase: IConsolidateActiveSessionUseCase? = null,
    private val cancelClassEndNotificationUseCase: ICancelClassEndNotificationUseCase? = null
) : ViewModel() {

    private val _state = MutableStateFlow(WeeklyScheduleState())
    val state: StateFlow<WeeklyScheduleState> = _state.asStateFlow()

    init {
        loadWeeklySchedule()
    }

    private fun loadWeeklySchedule() {
        viewModelScope.launch {
            // Clean up existing duplicates first
            cleanupDuplicatesUseCase()
            
            _state.update { it.copy(isLoading = true) }
            
            val minDelayJob = launch { kotlinx.coroutines.delay(300) }
            
            getCurrentUserUseCase().filterNotNull().flatMapLatest { user ->
                combine(
                    getStudentsUseCase(user.uid),
                    getAllSchedulesUseCase(user.uid),
                    getAllScheduleExceptionsUseCase(user.uid)
                ) { students, schedules, allExceptions ->
                    Triple(students, schedules, allExceptions)
                }
            }.collect { (students, schedules, allExceptions) ->
                val today = LocalDate.now()
                val startOfWeek = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val endOfWeek = startOfWeek.plusDays(6)

                val occurrences = generateCalendarOccurrencesUseCase(
                    students = students,
                    schedules = schedules,
                    exceptions = allExceptions,
                    startDate = startOfWeek,
                    endDate = endOfWeek
                )

                val allRegularSchedules = occurrences.map { WeeklyScheduleItem.Regular(it) }
                
                val groupedByDay = allRegularSchedules
                    .groupBy { it.exception?.newDayOfWeek ?: it.schedule.dayOfWeek }
                    .mapValues { (_, items) -> items.sortedBy { it.startTime } }
                
                minDelayJob.join()

                val activeSession = ClassSessionHelper.getActiveSession(getActiveSessionUseCase)

                _state.update { 
                    it.copy(
                        schedulesByDay = groupedByDay,
                        activeSessionStudentId = activeSession?.studentId,
                        activeSessionStudentName = activeSession?.studentName,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun refreshSchedule() {
        loadWeeklySchedule()
    }

    fun onScheduleClick(scheduleItem: WeeklyScheduleItem.Regular) {
        _state.update { 
            it.copy(
                showExceptionDialog = true,
                selectedSchedule = scheduleItem
            )
        }
    }

    fun dismissDialog() {
        _state.update { it.copy(showExceptionDialog = false, selectedSchedule = null) }
    }

    fun saveException(exception: ScheduleException) {
        if (_state.value.isLoading) return
        viewModelScope.launch {
            val uid = getCurrentUserUseCase().value?.uid ?: return@launch
            val studentId = _state.value.selectedSchedule?.student?.id ?: return@launch
            _state.update { it.copy(isLoading = true) }
            when (val result = saveScheduleExceptionUseCase(uid, studentId, exception)) {
                is Result.Success -> {
                    dismissDialog()
                    loadWeeklySchedule()
                    _state.update { it.copy(successMessage = application.getString(R.string.weekly_schedule_success_exception_saved)) }
                }
                is Result.Error -> {
                    val errorMsg = when (val error = result.error) {
                        is DomainError.ScheduleConflict -> application.getString(R.string.weekly_schedule_error_schedule_conflict)
                        is DomainError.ConflictingStudent -> application.getString(R.string.weekly_schedule_error_conflicting_student_format, error.studentName, error.time)
                        else -> application.getString(R.string.weekly_schedule_error_exception_failed)
                    }
                    _state.update { it.copy(isLoading = false, errorMessage = errorMsg) }
                }
            }
        }
    }

    fun deleteException(exceptionId: String, studentId: String) {
        viewModelScope.launch {
            val uid = getCurrentUserUseCase().value?.uid ?: return@launch
            _state.update { it.copy(isLoading = true) }
            when (deleteScheduleExceptionUseCase(uid, studentId, exceptionId)) {
                is Result.Success -> {
                    loadWeeklySchedule()
                    _state.update { it.copy(successMessage = application.getString(R.string.weekly_schedule_success_exception_removed)) }
                }
                is Result.Error -> _state.update { it.copy(isLoading = false, errorMessage = application.getString(R.string.weekly_schedule_error_remove_exception_failed)) }
            }
        }
    }

    /** Starts an active class session for [studentId] lasting [durationMinutes]. */
    fun startClass(studentId: String, durationMinutes: Int) {
        viewModelScope.launch {
            val uid = getCurrentUserUseCase().value?.uid ?: return@launch
            _state.update { it.copy(isLoading = true) }
            val student = getStudentByIdUseCase(uid, studentId).first()
            if (student == null) {
                _state.update { it.copy(isLoading = false, errorMessage = application.getString(R.string.student_detail_error_unexpected)) }
                return@launch
            }
            val result = ClassSessionHelper.startClassSession(
                tutorId = uid,
                student = student,
                durationMinutes = durationMinutes,
                startActiveSessionUseCase = startActiveSessionUseCase,
                scheduleClassEndNotificationUseCase = scheduleClassEndNotificationUseCase,
                application = application,
                getActiveSessionUseCase = getActiveSessionUseCase
            )
            if (result.isSuccess) dismissDialog()
            _state.update {
                it.copy(
                    activeSessionStudentId = result.activeSessionStudentId ?: it.activeSessionStudentId,
                    activeSessionStudentName = result.activeSessionStudentName ?: it.activeSessionStudentName,
                    isLoading = false,
                    successMessage = if (result.isSuccess) result.message else null,
                    errorMessage = if (!result.isSuccess) result.message else null
                )
            }
        }
    }

    /**
     * Stops the ongoing class session, applying the 15-minute billing threshold.
     */
    fun stopClass(onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val result = ClassSessionHelper.stopClassSession(
                getActiveSessionUseCase = getActiveSessionUseCase,
                consolidateActiveSessionUseCase = consolidateActiveSessionUseCase,
                stopActiveSessionUseCase = stopActiveSessionUseCase,
                cancelClassEndNotificationUseCase = cancelClassEndNotificationUseCase,
                application = application
            )
            _state.update {
                it.copy(
                    activeSessionStudentId = if (result.isSuccess) null else it.activeSessionStudentId,
                    activeSessionStudentName = if (result.isSuccess) null else it.activeSessionStudentName,
                    isLoading = false,
                    successMessage = if (result.isSuccess) result.message else null,
                    errorMessage = if (!result.isSuccess) result.message else null
                )
            }
            if (result.isSuccess) onSuccess()
        }
    }

    /**
     * Refreshes the ongoing active session student ID from storage.
     */
    fun refreshActiveSession() {
        viewModelScope.launch {
            val activeSession = ClassSessionHelper.getActiveSession(getActiveSessionUseCase)
            _state.update {
                it.copy(
                    activeSessionStudentId = activeSession?.studentId,
                    activeSessionStudentName = activeSession?.studentName
                )
            }
        }
    }


    fun clearFeedback() {
        _state.update { it.copy(successMessage = null, errorMessage = null) }
    }
    
    fun openAddExtraClassDialog(studentId: String) {
        _state.update { it.copy(showExtraClassDialog = true, selectedStudentIdForExtraClass = studentId, showExceptionDialog = false) }
    }

    fun closeAddExtraClassDialog() {
        _state.update { it.copy(showExtraClassDialog = false, selectedStudentIdForExtraClass = null) }
    }

    fun saveExtraClass(date: Long, startTime: String, endTime: String, dayOfWeek: DayOfWeek) {
        viewModelScope.launch {
            val uid = getCurrentUserUseCase().value?.uid ?: return@launch
            val studentId = _state.value.selectedStudentIdForExtraClass ?: return@launch
            _state.update { it.copy(isLoading = true) }
            val extraClass = com.devsusana.hometutorpro.domain.entities.ScheduleException(
                id = java.util.UUID.randomUUID().toString(),
                studentId = studentId,
                date = date,
                type = com.devsusana.hometutorpro.domain.entities.ExceptionType.EXTRA,
                originalScheduleId = ScheduleType.EXTRA_ID,
                newStartTime = startTime,
                newEndTime = endTime,
                newDayOfWeek = dayOfWeek,
                reason = "Extra Class"
            )
            when (saveScheduleExceptionUseCase(uid, studentId, extraClass)) {
                is Result.Success -> {
                    closeAddExtraClassDialog()
                    loadWeeklySchedule()
                    _state.update { it.copy(successMessage = application.getString(R.string.student_detail_success_extra_class_added)) }
                }
                is Result.Error -> {
                    _state.update { it.copy(isLoading = false, errorMessage = application.getString(R.string.student_detail_error_save_failed)) }
                }
            }
        }
    }
}
