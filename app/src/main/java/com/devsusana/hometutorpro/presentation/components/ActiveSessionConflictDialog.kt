package com.devsusana.hometutorpro.presentation.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.devsusana.hometutorpro.R

/**
 * Confirmation dialog shown when starting a class while another student's session is already active.
 *
 * @param activeStudentName Display name of the student whose class is currently running.
 * @param onConfirmStopAndStart Callback invoked when the user chooses to stop the ongoing class and start the new one.
 * @param onDismiss Callback invoked when the user cancels and keeps the current class running.
 */
@Composable
fun ActiveSessionConflictDialog(
    activeStudentName: String,
    onConfirmStopAndStart: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.active_session_conflict_title)) },
        text = { Text(stringResource(R.string.active_session_conflict_message, activeStudentName)) },
        confirmButton = {
            Button(
                onClick = onConfirmStopAndStart,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.active_session_conflict_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.student_detail_cancel))
            }
        }
    )
}
