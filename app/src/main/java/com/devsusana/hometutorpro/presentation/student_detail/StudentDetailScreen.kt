package com.devsusana.hometutorpro.presentation.student_detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.devsusana.hometutorpro.domain.entities.PaymentType
import com.devsusana.hometutorpro.presentation.components.ActiveSessionConflictDialog
import com.devsusana.hometutorpro.presentation.student_detail.components.StudentDetailContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Screen entry point for student details. Manages UI-only state and delegates events to the ViewModel.
 */
@Composable
fun StudentDetailScreen(
    viewModel: StudentDetailViewModel = hiltViewModel(),
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshActiveSession()
    }
    val student = state.student
    val isNewStudent = student?.id?.isEmpty() == true || student?.id == "new"

    var isLocalEditMode by rememberSaveable(student?.id) { mutableStateOf(isNewStudent) }
    val isEditMode = isLocalEditMode

    var showPaymentDialog by rememberSaveable { mutableStateOf(false) }
    var selectedPaymentType by rememberSaveable { mutableStateOf<PaymentType?>(null) }
    var showStartClassDialog by rememberSaveable { mutableStateOf(false) }
    var showActiveConflictDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.isStudentSaved) {
        if (state.isStudentSaved) {
            onBack()
        }
    }

    LaunchedEffect(state.isStudentDeleted) {
        if (state.isStudentDeleted) {
            onBack()
        }
    }

    StudentDetailContent(
        state = state,
        onEvent = viewModel::onEvent,
        onBack = onBack,
        isEditMode = isEditMode,
        onToggleEditMode = { isLocalEditMode = !isLocalEditMode },
        onSetEditMode = { isLocalEditMode = it },
        showPaymentDialog = showPaymentDialog,
        selectedPaymentType = selectedPaymentType,
        onPaymentClick = {
            selectedPaymentType = PaymentType.EFFECTIVE
            showPaymentDialog = true
        },
        onDismissPaymentDialog = {
            showPaymentDialog = false
            selectedPaymentType = null
        },
        showStartClassDialog = showStartClassDialog,
        onStartClassClick = {
            if (state.activeSessionStudentId != null && state.activeSessionStudentId != student?.id) {
                showActiveConflictDialog = true
            } else {
                showStartClassDialog = true
            }
        },
        onDismissStartClassDialog = { showStartClassDialog = false },
        showDeleteDialog = showDeleteDialog,
        onShowDeleteDialog = { showDeleteDialog = true },
        onDismissDeleteDialog = { showDeleteDialog = false }
    )

    if (showActiveConflictDialog) {
        ActiveSessionConflictDialog(
            activeStudentName = state.activeSessionStudentName ?: "",
            onConfirmStopAndStart = {
                viewModel.onEvent(StudentDetailEvent.StopClass)
                showActiveConflictDialog = false
                showStartClassDialog = true
            },
            onDismiss = { showActiveConflictDialog = false }
        )
    }
}