package com.bravo.warehouse.ui.components

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.bravo.warehouse.util.FingerprintLoginPreferences

@Composable
fun BiometricLoginSettingsDialog(
    hasPinFallback: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val biometricStatus = remember {
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG)
    }
    val biometricAvailable = biometricStatus == BiometricManager.BIOMETRIC_SUCCESS
    var enabled by remember {
        mutableStateOf(FingerprintLoginPreferences.isEnabled(context))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("الدخول ببصمة الإصبع") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = when {
                        !biometricAvailable -> "البصمة غير متاحة. تحقق من وجود مستشعر بصمة وتسجيل بصمة في إعدادات الجهاز. سيظل الدخول برمز PIN متاحاً."
                        !hasPinFallback -> "أضف رمز PIN للمستخدم الحالي أولاً حتى يبقى خيار الدخول الاحتياطي متاحاً."
                        else -> "يمكنك استخدام البصمة عند فتح التطبيق. رمز PIN الحالي يظل متاحاً كخيار احتياطي."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (enabled) "الدخول بالبصمة مفعّل" else "الدخول بالبصمة معطّل")
                    Switch(
                        checked = enabled,
                        enabled = (biometricAvailable && hasPinFallback) || enabled,
                        onCheckedChange = { requested ->
                            if (!requested || (biometricAvailable && hasPinFallback)) {
                                enabled = requested
                                FingerprintLoginPreferences.setEnabled(context, requested)
                            }
                        },
                        modifier = Modifier.testTag("fingerprint_login_switch")
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("تم") }
        }
    )
}
