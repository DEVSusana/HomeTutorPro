package com.devsusana.hometutorpro.presentation.dashboard

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devsusana.hometutorpro.R
import kotlin.OptIn
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.entities.ExceptionType
import com.devsusana.hometutorpro.domain.entities.ScheduleException
import com.devsusana.hometutorpro.domain.usecases.IDeleteScheduleExceptionUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetAllSchedulesUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetCurrentUserUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetAllScheduleExceptionsUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetStudentByIdUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetStudentsUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveScheduleExceptionUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IGenerateCalendarOccurrencesUseCase
import com.devsusana.hometutorpro.domain.entities.ScheduleType
import com.devsusana.hometutorpro.presentation.weekly_schedule.WeeklyScheduleItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

import com.devsusana.hometutorpro.domain.usecases.ICancelClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.IConsolidateActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IScheduleClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IStopActiveSessionUseCase
import com.devsusana.hometutorpro.domain.entities.ActiveSession
import com.devsusana.hometutorpro.presentation.common.ClassSessionHelper
import com.devsusana.hometutorpro.presentation.widget.ClassTimerWidget
import androidx.compose.runtime.Immutable

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val getCurrentUserUseCase: IGetCurrentUserUseCase,
    private val getStudentsUseCase: IGetStudentsUseCase,
    private val getAllSchedulesUseCase: IGetAllSchedulesUseCase,
    private val getAllScheduleExceptionsUseCase: IGetAllScheduleExceptionsUseCase,
    private val saveScheduleExceptionUseCase: ISaveScheduleExceptionUseCase,
    private val deleteScheduleExceptionUseCase: IDeleteScheduleExceptionUseCase,
    private val getStudentByIdUseCase: IGetStudentByIdUseCase,
    private val saveStudentUseCase: ISaveStudentUseCase,
    private val generateCalendarOccurrencesUseCase: IGenerateCalendarOccurrencesUseCase,
    private val scheduleClassEndNotificationUseCase: IScheduleClassEndNotificationUseCase,
    private val startActiveSessionUseCase: IStartActiveSessionUseCase,
    private val application: Application,
    private val stopActiveSessionUseCase: IStopActiveSessionUseCase? = null,
    private val getActiveSessionUseCase: IGetActiveSessionUseCase? = null,
    private val consolidateActiveSessionUseCase: IConsolidateActiveSessionUseCase? = null,
    private val cancelClassEndNotificationUseCase: ICancelClassEndNotificationUseCase? = null
) : ViewModel() {

    private val _state = MutableStateFlow(DashboardState())
    val state: StateFlow<DashboardState> = _state.asStateFlow()

    init {
        loadDashboardData()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun loadDashboardData() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            
            getCurrentUserUseCase().filterNotNull().flatMapLatest { user ->
                _state.update { it.copy(userName = user.displayName ?: application.getString(R.string.dashboard_default_user_name)) }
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
                val endOfWeek = startOfWeek.plusDays(13)

                val occurrences = generateCalendarOccurrencesUseCase(
                    students = students,
                    schedules = schedules,
                    exceptions = allExceptions,
                    startDate = startOfWeek,
                    endDate = endOfWeek
                )

                val allOccurrences = occurrences.map { WeeklyScheduleItem.Regular(it) }

                val activeCount = students.count { it.isActive }
                val pendingIncome = students.sumOf { it.pendingBalance }
                val classesThisWeekCount = schedules.size

                val nextClass = DashboardScheduleHelper.findNextClass(allOccurrences)
                val todayPendingClassesCount = DashboardScheduleHelper.countTodayPendingClasses(allOccurrences, today)
                val activeSession = ClassSessionHelper.getActiveSession(getActiveSessionUseCase)

                _state.update {
                    it.copy(
                        activeStudentsCount = activeCount,
                        todayPendingClassesCount = todayPendingClassesCount,
                        totalPendingIncome = pendingIncome,
                        classesThisWeek = classesThisWeekCount,
                        nextClass = nextClass,
                        allSchedules = allOccurrences,
                        activeSessionStudentId = activeSession?.studentId,
                        activeSessionStudentName = activeSession?.studentName,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun onScheduleClick(item: WeeklyScheduleItem.Regular) {
        _state.update { 
            it.copy(
                showExceptionDialog = true,
                selectedSchedule = item
            )
        }
    }

    fun dismissDialog() {
        _state.update { it.copy(showExceptionDialog = false, selectedSchedule = null) }
    }

    fun saveException(exception: ScheduleException) {
        viewModelScope.launch {
            val uid = getCurrentUserUseCase().value?.uid ?: return@launch
            val studentId = _state.value.selectedSchedule?.student?.id ?: return@launch
            
            _state.update { it.copy(isLoading = true) }
            when (val result = saveScheduleExceptionUseCase(uid, studentId, exception)) {
                is Result.Success -> {
                    dismissDialog()
                    loadDashboardData() 
                    _state.update { it.copy(successMessage = application.getString(R.string.weekly_schedule_success_exception_saved)) }
                }
                is Result.Error -> {
                    val errorMsg = when (result.error) {
                        DomainError.ScheduleConflict -> application.getString(R.string.weekly_schedule_error_schedule_conflict)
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
                     loadDashboardData()
                     _state.update { it.copy(successMessage = application.getString(R.string.weekly_schedule_success_exception_removed)) }
                 }
                 is Result.Error -> {
                     _state.update { it.copy(isLoading = false, errorMessage = application.getString(R.string.weekly_schedule_error_remove_exception_failed)) }
                 }
             }
        }
    }

    /**
     * Starts an active class session with deferred billing for [studentId].
     *
     * @param studentId Identifier of the student whose class is starting.
     * @param durationMinutes Planned duration of the class in minutes.
     */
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
     *
     * @param onSuccess Callback invoked only after the active session stops cleanly.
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

    
    fun addExtraClass(studentId: String, dateMillis: Long, startTime: String, endTime: String, dayOfWeek: DayOfWeek) {
        viewModelScope.launch {
            val uid = getCurrentUserUseCase().value?.uid ?: return@launch
            _state.update { it.copy(isLoading = true) }
            val errorRes = DashboardScheduleHelper.addExtraClass(
                uid, studentId, dateMillis, startTime, endTime, dayOfWeek,
                getStudentByIdUseCase, saveScheduleExceptionUseCase, saveStudentUseCase
            )
            if (errorRes == null) {
                dismissDialog()
                loadDashboardData()
                _state.update { it.copy(isLoading = false, successMessage = application.getString(R.string.student_detail_success_extra_class_added)) }
            } else {
                _state.update { it.copy(isLoading = false, errorMessage = application.getString(errorRes)) }
            }
        }
    }
    
    fun clearFeedback() {
        _state.update { it.copy(successMessage = null, errorMessage = null) }
    }
}
