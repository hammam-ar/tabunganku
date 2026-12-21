package com.tabungan.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.tabungan.app.AppLockManager

@Composable
fun AppLockScreen(
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricEnabled = remember {
        AppLockManager.isBiometricEnabled(context) && AppLockManager.canUseBiometric(context)
    }

    var pin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun triggerBiometric() {
        if (activity != null && biometricEnabled) {
            AppLockManager.showBiometricPrompt(
                activity = activity,
                onSuccess = onUnlocked,
                onError = { /* user bisa lanjut pakai PIN */ }
            )
        }
    }

    LaunchedEffect(Unit) {
        if (biometricEnabled) triggerBiometric()
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Aplikasi Terkunci".localized(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Masukkan PIN 6 digit untuk melanjutkan".localized(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = pin,
                onValueChange = {
                    if (it.length <= 6) {
                        pin = it.filter { c -> c.isDigit() }
                        errorText = null
                    }
                    if (pin.length == 6) {
                        if (AppLockManager.verifyPin(context, pin)) {
                            onUnlocked()
                        } else {
                            errorText = "PIN salah, coba lagi"
                            pin = ""
                        }
                    }
                },
                label = { Text("PIN (6 digit)".localized()) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                isError = errorText != null,
                supportingText = errorText?.let { msg -> { Text(msg.localized()) } },
                modifier = Modifier.fillMaxWidth()
            )

            if (biometricEnabled) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = { triggerBiometric() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Fingerprint, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Gunakan Biometrik".localized())
                }
            }
        }
    }
}

@Composable
fun SetupPinDialog(
    onDismiss: () -> Unit,
    onPinSaved: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Atur PIN (6 Digit)".localized()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        if (it.length <= 6) {
                            pin = it.filter { c -> c.isDigit() }
                            error = null
                        }
                    },
                    label = { Text("PIN Baru".localized()) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        if (it.length <= 6) {
                            confirmPin = it.filter { c -> c.isDigit() }
                            error = null
                        }
                    },
                    label = { Text("Ulangi PIN".localized()) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { msg -> { Text(msg.localized()) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin.length != 6 -> error = "PIN harus 6 digit"
                        pin != confirmPin -> error = "Konfirmasi PIN tidak cocok"
                        else -> onPinSaved(pin)
                    }
                }
            ) {
                Text("Simpan PIN".localized())
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal".localized()) }
        }
    )
}
