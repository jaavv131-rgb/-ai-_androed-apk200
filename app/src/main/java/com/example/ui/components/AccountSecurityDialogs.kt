package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted

@Composable
fun SignOutOtherDevicesConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = ShamError) },
        title = { Text("تسجيل الخروج من الأجهزة الأخرى", color = ShamSilverBright) },
        text = {
            Text(
                "سيتم إنهاء جلسات حسابك المفتوحة على جميع الأجهزة الأخرى فوراً عبر تحديث بصمة الجلسة السحابية، بينما يبقى هذا الجهاز مسجلاً للدخول.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ShamError, contentColor = ShamSilverBright),
                modifier = Modifier.testTag("confirm_signout_other_devices_button")
            ) { Text("إنهاء الجلسات الأخرى") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun SignOutAllDevicesConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = ShamError) },
        title = { Text("تسجيل الخروج من جميع الأجهزة", color = ShamSilverBright) },
        text = {
            Text(
                "سيتم إنهاء جميع الجلسات المفتوحة على جميع الأجهزة بما فيها هذا الجهاز، وستحتاج لتسجيل الدخول بحساب Google مجدداً للمتابعة.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ShamError, contentColor = ShamSilverBright),
                modifier = Modifier.testTag("confirm_signout_all_devices_button")
            ) { Text("تسجيل الخروج من الكل") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
