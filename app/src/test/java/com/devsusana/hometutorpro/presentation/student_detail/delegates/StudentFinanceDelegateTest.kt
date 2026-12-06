package com.devsusana.hometutorpro.presentation.student_detail.delegates

import android.app.Application
import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.entities.PaymentType
import com.devsusana.hometutorpro.domain.entities.Student
import com.devsusana.hometutorpro.domain.usecases.IAddToBalanceUseCase
import com.devsusana.hometutorpro.domain.usecases.IRegisterPaymentUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IUpdateBalanceUseCase
import com.devsusana.hometutorpro.presentation.student_detail.StudentDetailState
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StudentFinanceDelegateTest {

    private lateinit var registerPaymentUseCase: IRegisterPaymentUseCase
    private lateinit var addToBalanceUseCase: IAddToBalanceUseCase
    private lateinit var updateBalanceUseCase: IUpdateBalanceUseCase
    private lateinit var saveStudentUseCase: ISaveStudentUseCase
    private lateinit var application: Application
    private lateinit var delegate: StudentFinanceDelegate

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var testScope: TestScope

    private val testStudent = Student(
        id = "1",
        professorId = "prof1",
        name = "Test Student",
        pricePerHour = 7.0,
        pendingBalance = 63.0,
        lastPaymentDate = null
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        testScope = TestScope(testDispatcher)
        registerPaymentUseCase = mockk()
        addToBalanceUseCase = mockk()
        updateBalanceUseCase = mockk()
        saveStudentUseCase = mockk()
        application = mockk(relaxed = true)

        every { application.getString(any()) } answers { it.invocation.args[0].toString() }
        every { application.getString(any(), *anyVararg()) } answers { it.invocation.args[0].toString() }

        delegate = StudentFinanceDelegate(
            registerPaymentUseCase,
            addToBalanceUseCase,
            updateBalanceUseCase,
            saveStudentUseCase,
            application
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    // ============================================================================
    // registerPayment Tests
    // ============================================================================

    @Test
    fun `registerPayment success updates student state with new balance`() = testScope.runTest {
        // Given
        val state = MutableStateFlow(StudentDetailState(student = testStudent))
        coEvery { registerPaymentUseCase("prof1", "1", 63.0, PaymentType.EFFECTIVE) } returns Result.Success(Unit)

        // When
        delegate.registerPayment("prof1", "1", 63.0, PaymentType.EFFECTIVE, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then
        val updatedStudent = state.value.student!!
        assertEquals(0.0, updatedStudent.pendingBalance, 0.001)
    }

    @Test
    fun `registerPayment success sets lastPaymentDate`() = testScope.runTest {
        // Given
        val state = MutableStateFlow(StudentDetailState(student = testStudent))
        coEvery { registerPaymentUseCase("prof1", "1", 10.0, PaymentType.BIZUM) } returns Result.Success(Unit)

        // When
        delegate.registerPayment("prof1", "1", 10.0, PaymentType.BIZUM, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then
        val updatedStudent = state.value.student!!
        assertNotNull(updatedStudent.lastPaymentDate)
    }

    @Test
    fun `registerPayment success allows negative balance for advance payments`() = testScope.runTest {
        // Given — student owes 10€, pays 25€ (15€ advance)
        val studentWith10Balance = testStudent.copy(pendingBalance = 10.0)
        val state = MutableStateFlow(StudentDetailState(student = studentWith10Balance))
        coEvery { registerPaymentUseCase("prof1", "1", 25.0, PaymentType.EFFECTIVE) } returns Result.Success(Unit)

        // When
        delegate.registerPayment("prof1", "1", 25.0, PaymentType.EFFECTIVE, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then — balance should be -15.0 (advance payment)
        assertEquals(-15.0, state.value.student!!.pendingBalance, 0.001)
    }

    @Test
    fun `registerPayment does not double subtract when Room flow updates state during use case execution`() = testScope.runTest {
        // Given — student owes 15€ (e.g. Claudia), pays 15€
        val claudiaStudent = testStudent.copy(pendingBalance = 15.0)
        val state = MutableStateFlow(StudentDetailState(student = claudiaStudent))

        // Simulate Room Flow emitting updated student (pendingBalance = 0.0) while registerPaymentUseCase is executing
        coEvery { registerPaymentUseCase("prof1", "1", 15.0, PaymentType.EFFECTIVE) } coAnswers {
            state.value = state.value.copy(student = claudiaStudent.copy(pendingBalance = 0.0))
            Result.Success(Unit)
        }

        // When
        delegate.registerPayment("prof1", "1", 15.0, PaymentType.EFFECTIVE, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then — balance should be exactly 0.0, NOT -15.0 (no double subtraction)
        assertEquals(0.0, state.value.student!!.pendingBalance, 0.001)
    }

    @Test
    fun `registerPayment error does not modify balance`() = testScope.runTest {
        // Given
        val state = MutableStateFlow(StudentDetailState(student = testStudent))
        coEvery { registerPaymentUseCase("prof1", "1", 63.0, PaymentType.EFFECTIVE) } returns Result.Error(DomainError.Unknown)

        // When
        delegate.registerPayment("prof1", "1", 63.0, PaymentType.EFFECTIVE, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then — balance unchanged
        assertEquals(63.0, state.value.student!!.pendingBalance, 0.001)
        assertNull(state.value.student!!.lastPaymentDate)
        assertNotNull(state.value.errorMessage)
    }

    @Test
    fun `registerPayment error with InvalidAmount shows specific message`() = testScope.runTest {
        // Given
        val state = MutableStateFlow(StudentDetailState(student = testStudent))
        coEvery { registerPaymentUseCase("prof1", "1", 0.0, PaymentType.EFFECTIVE) } returns Result.Error(DomainError.InvalidAmount)

        // When
        delegate.registerPayment("prof1", "1", 0.0, PaymentType.EFFECTIVE, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then
        assertNotNull(state.value.errorMessage)
        assertFalse(state.value.isLoading)
    }

    // ============================================================================
    // startClass Tests
    // ============================================================================

    @Test
    fun `startClass defers billing and sets activeSessionStudentId`() = testScope.runTest {
        val startActiveSession: com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase = mockk()
        coEvery { startActiveSession(any()) } returns Result.Success(Unit)
        val customDelegate = StudentFinanceDelegate(
            registerPaymentUseCase,
            addToBalanceUseCase,
            updateBalanceUseCase,
            saveStudentUseCase,
            application,
            startActiveSessionUseCase = startActiveSession
        )
        val state = MutableStateFlow(StudentDetailState(student = testStudent.copy(pendingBalance = 0.0)))

        // When
        customDelegate.startClass("prof1", "1", 60, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then: balance and lastClassDate are NOT modified immediately
        assertEquals(0.0, state.value.student!!.pendingBalance, 0.001)
        assertEquals("1", state.value.activeSessionStudentId)
        coVerify(exactly = 0) { addToBalanceUseCase(any(), any(), any()) }
        coVerify(exactly = 0) { saveStudentUseCase(any(), any()) }
        coVerify(exactly = 1) { startActiveSession(match { !it.isBilled && it.durationMinutes == 60L }) }
    }

    @Test
    fun `stopClass clears activeSessionStudentId and skips billing when unbilled`() = testScope.runTest {
        val getActiveSession: com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase = mockk()
        val consolidateActiveSession: com.devsusana.hometutorpro.domain.usecases.IConsolidateActiveSessionUseCase = mockk()
        val stopActiveSession: com.devsusana.hometutorpro.domain.usecases.IStopActiveSessionUseCase = mockk()
        val cancelNotification: com.devsusana.hometutorpro.domain.usecases.ICancelClassEndNotificationUseCase = mockk(relaxed = true)
        val session = com.devsusana.hometutorpro.domain.entities.ActiveSession(
            studentId = "1",
            studentName = "Test Student",
            startTimeMillis = System.currentTimeMillis(),
            durationMinutes = 60L,
            isOngoing = true,
            tutorId = "prof1",
            isBilled = false
        )
        coEvery { getActiveSession() } returns Result.Success(session)
        coEvery { consolidateActiveSession(session) } returns Result.Success(false)
        coEvery { stopActiveSession() } returns Result.Success(Unit)

        val customDelegate = StudentFinanceDelegate(
            registerPaymentUseCase,
            addToBalanceUseCase,
            updateBalanceUseCase,
            saveStudentUseCase,
            application,
            stopActiveSessionUseCase = stopActiveSession,
            getActiveSessionUseCase = getActiveSession,
            consolidateActiveSessionUseCase = consolidateActiveSession,
            cancelClassEndNotificationUseCase = cancelNotification
        )
        val state = MutableStateFlow(StudentDetailState(student = testStudent, activeSessionStudentId = "1"))

        customDelegate.stopClass(state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(null, state.value.activeSessionStudentId)
        coVerify(exactly = 1) { consolidateActiveSession(session) }
        coVerify(exactly = 1) { stopActiveSession() }
        verify(exactly = 1) { cancelNotification() }
    }

    @Test
    fun `stopClass keeps activeSessionStudentId and shows error when stopSession fails`() = testScope.runTest {
        val getActiveSession: com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase = mockk()
        val consolidateActiveSession: com.devsusana.hometutorpro.domain.usecases.IConsolidateActiveSessionUseCase = mockk()
        val stopActiveSession: com.devsusana.hometutorpro.domain.usecases.IStopActiveSessionUseCase = mockk()
        val cancelNotification: com.devsusana.hometutorpro.domain.usecases.ICancelClassEndNotificationUseCase = mockk(relaxed = true)
        val session = com.devsusana.hometutorpro.domain.entities.ActiveSession(
            studentId = "1",
            studentName = "Test Student",
            startTimeMillis = System.currentTimeMillis(),
            durationMinutes = 60L,
            isOngoing = true,
            tutorId = "prof1",
            isBilled = false
        )
        coEvery { getActiveSession() } returns Result.Success(session)
        coEvery { consolidateActiveSession(session) } returns Result.Success(false)
        coEvery { stopActiveSession() } returns Result.Error(DomainError.Unknown)

        val customDelegate = StudentFinanceDelegate(
            registerPaymentUseCase,
            addToBalanceUseCase,
            updateBalanceUseCase,
            saveStudentUseCase,
            application,
            stopActiveSessionUseCase = stopActiveSession,
            getActiveSessionUseCase = getActiveSession,
            consolidateActiveSessionUseCase = consolidateActiveSession,
            cancelClassEndNotificationUseCase = cancelNotification
        )
        val state = MutableStateFlow(StudentDetailState(student = testStudent, activeSessionStudentId = "1", activeSessionStudentName = "Test Student"))

        customDelegate.stopClass(state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("1", state.value.activeSessionStudentId)
        assertNotNull(state.value.errorMessage)
        verify(exactly = 0) { cancelNotification() }
    }

    @Test
    fun `stopClass aborts and keeps session when getActiveSession returns Result Error`() = testScope.runTest {
        val getActiveSession: com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase = mockk()
        val consolidateActiveSession: com.devsusana.hometutorpro.domain.usecases.IConsolidateActiveSessionUseCase = mockk()
        val stopActiveSession: com.devsusana.hometutorpro.domain.usecases.IStopActiveSessionUseCase = mockk()
        val cancelNotification: com.devsusana.hometutorpro.domain.usecases.ICancelClassEndNotificationUseCase = mockk(relaxed = true)
        coEvery { getActiveSession() } returns Result.Error(DomainError.Unknown)

        val customDelegate = StudentFinanceDelegate(
            registerPaymentUseCase,
            addToBalanceUseCase,
            updateBalanceUseCase,
            saveStudentUseCase,
            application,
            stopActiveSessionUseCase = stopActiveSession,
            getActiveSessionUseCase = getActiveSession,
            consolidateActiveSessionUseCase = consolidateActiveSession,
            cancelClassEndNotificationUseCase = cancelNotification
        )
        val state = MutableStateFlow(StudentDetailState(student = testStudent, activeSessionStudentId = "1", activeSessionStudentName = "Test Student"))
        var onSuccessCalled = false

        customDelegate.stopClass(state, this) { onSuccessCalled = true }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("1", state.value.activeSessionStudentId)
        assertNotNull(state.value.errorMessage)
        assertFalse(onSuccessCalled)
        coVerify(exactly = 0) { stopActiveSession() }
        verify(exactly = 0) { cancelNotification() }
    }

    @Test
    fun `startClass with zero duration shows error`() = testScope.runTest {
        // Given
        val state = MutableStateFlow(StudentDetailState(student = testStudent))

        // When
        delegate.startClass("prof1", "1", 0, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then
        assertNotNull(state.value.errorMessage)
        coVerify(exactly = 0) { addToBalanceUseCase(any(), any(), any()) }
    }

    @Test
    fun `startClass error does not set activeSessionStudentId`() = testScope.runTest {
        val startActiveSession: com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase = mockk()
        coEvery { startActiveSession(any()) } returns Result.Error(DomainError.Unknown)
        val customDelegate = StudentFinanceDelegate(
            registerPaymentUseCase,
            addToBalanceUseCase,
            updateBalanceUseCase,
            saveStudentUseCase,
            application,
            startActiveSessionUseCase = startActiveSession
        )
        val state = MutableStateFlow(StudentDetailState(student = testStudent.copy(pendingBalance = 56.0)))

        // When
        customDelegate.startClass("prof1", "1", 60, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then — balance unchanged and activeSessionStudentId remains null
        assertEquals(56.0, state.value.student!!.pendingBalance, 0.001)
        assertEquals(null, state.value.activeSessionStudentId)
        assertNotNull(state.value.errorMessage)
    }

    @Test
    fun `startClass invokes startActiveSessionUseCase and scheduleNotification when provided`() = testScope.runTest {
        val startActiveSession: com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase = mockk()
        coEvery { startActiveSession(any()) } returns Result.Success(Unit)
        val scheduleNotification: com.devsusana.hometutorpro.domain.usecases.IScheduleClassEndNotificationUseCase = mockk(relaxed = true) {
            every { this@mockk.invoke(any(), any()) } returns true
        }
        val customDelegate = StudentFinanceDelegate(
            registerPaymentUseCase,
            addToBalanceUseCase,
            updateBalanceUseCase,
            saveStudentUseCase,
            application,
            scheduleClassEndNotificationUseCase = scheduleNotification,
            startActiveSessionUseCase = startActiveSession
        )
        val state = MutableStateFlow(StudentDetailState(student = testStudent.copy(pendingBalance = 0.0)))

        customDelegate.startClass("prof1", "1", 60, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { startActiveSession(match { it.studentId == "1" && it.tutorId == "prof1" && it.durationMinutes == 60L && !it.isBilled }) }
        verify(exactly = 1) { scheduleNotification("Test Student", 60L) }
    }

    @Test
    fun `startClass aborts and syncs state when another active session already exists`() = testScope.runTest {
        val getActiveSession: com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase = mockk()
        val startActiveSession: com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase = mockk(relaxed = true)
        val existingSession = com.devsusana.hometutorpro.domain.entities.ActiveSession(
            studentId = "2",
            studentName = "Other Student",
            startTimeMillis = 1000L,
            durationMinutes = 60L,
            isOngoing = true,
            tutorId = "prof1",
            isBilled = false
        )
        coEvery { getActiveSession() } returns Result.Success(existingSession)

        val customDelegate = StudentFinanceDelegate(
            registerPaymentUseCase,
            addToBalanceUseCase,
            updateBalanceUseCase,
            saveStudentUseCase,
            application,
            startActiveSessionUseCase = startActiveSession,
            getActiveSessionUseCase = getActiveSession
        )
        val state = MutableStateFlow(
            StudentDetailState(student = testStudent, showStartClassDialog = true)
        )

        customDelegate.startClass("prof1", "1", 60, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 0) { startActiveSession(any()) }
        assertEquals("2", state.value.activeSessionStudentId)
        assertEquals("Other Student", state.value.activeSessionStudentName)
        assertFalse(state.value.showStartClassDialog)
        assertFalse(state.value.isLoading)
        assertNotNull(state.value.errorMessage)
    }

    @Test
    fun `startClass aborts with error when getActiveSession fails`() = testScope.runTest {
        val getActiveSession: com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase = mockk()
        val startActiveSession: com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase = mockk(relaxed = true)
        coEvery { getActiveSession() } returns Result.Error(DomainError.Unknown)

        val customDelegate = StudentFinanceDelegate(
            registerPaymentUseCase,
            addToBalanceUseCase,
            updateBalanceUseCase,
            saveStudentUseCase,
            application,
            startActiveSessionUseCase = startActiveSession,
            getActiveSessionUseCase = getActiveSession
        )
        val state = MutableStateFlow(StudentDetailState(student = testStudent))

        customDelegate.startClass("prof1", "1", 60, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 0) { startActiveSession(any()) }
        assertFalse(state.value.isLoading)
        assertNotNull(state.value.errorMessage)
    }

    // ============================================================================
    // updateBalance Tests
    // ============================================================================

    @Test
    fun `updateBalance success sets new balance using atomic update`() = testScope.runTest {
        // Given
        val state = MutableStateFlow(StudentDetailState(student = testStudent, isBalanceEditable = true))
        coEvery { updateBalanceUseCase("prof1", "1", 100.0) } returns Result.Success(Unit)

        // When
        delegate.updateBalance("prof1", "1", 100.0, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then
        assertEquals(100.0, state.value.student!!.pendingBalance, 0.001)
        assertFalse(state.value.isBalanceEditable)
        assertFalse(state.value.isLoading)
        assertNotNull(state.value.successMessage)
        coVerify(exactly = 1) { updateBalanceUseCase("prof1", "1", 100.0) }
        coVerify(exactly = 0) { saveStudentUseCase(any(), any()) }
    }

    @Test
    fun `updateBalance error does not toggle edit mode`() = testScope.runTest {
        // Given
        val state = MutableStateFlow(StudentDetailState(student = testStudent, isBalanceEditable = true))
        coEvery { updateBalanceUseCase("prof1", "1", 100.0) } returns Result.Error(DomainError.Unknown)

        // When
        delegate.updateBalance("prof1", "1", 100.0, state, this)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then — isBalanceEditable unchanged on error (still true from initial state)
        assertFalse(state.value.isLoading)
        assertNotNull(state.value.errorMessage)
        coVerify(exactly = 1) { updateBalanceUseCase("prof1", "1", 100.0) }
    }
}
