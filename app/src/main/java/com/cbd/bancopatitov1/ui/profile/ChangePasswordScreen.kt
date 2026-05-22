package com.cbd.bancopatitov1.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cbd.bancopatitov1.security.BiometricHelper
import com.cbd.bancopatitov1.security.SessionManager
import com.cbd.bancopatitov1.ui.theme.BankBlue
import com.cbd.bancopatitov1.ui.theme.BankBlueDark
import com.cbd.bancopatitov1.ui.theme.BankGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangePasswordScreen(
    onBack: () -> Unit,
    onUnauthorized: () -> Unit,
    vm: ChangePasswordViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    var actual by remember { mutableStateOf("") }
    var nuevo by remember { mutableStateOf("") }
    var confirmar by remember { mutableStateOf("") }
    var showActual by remember { mutableStateOf(false) }
    var showNuevo by remember { mutableStateOf(false) }
    var showConfirmar by remember { mutableStateOf(false) }

    LaunchedEffect(state.navigateToLogin) {
        if (state.navigateToLogin) { onUnauthorized(); vm.onNavigationHandled() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cambiar contraseña", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BankBlueDark,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF0F4FF))
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (state.success) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(4.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, null, tint = BankGreen, modifier = Modifier.size(56.dp))
                        Text("¡Contraseña actualizada!", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = BankGreen)
                        Text(
                            "Tu nueva contraseña está guardada con bcrypt en el servidor. Úsala en tu próximo inicio de sesión.",
                            color = Color.Gray, fontSize = 13.sp
                        )
                        Button(
                            onClick = { vm.reset(); actual = ""; nuevo = ""; confirmar = "" },
                            colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Aceptar") }
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(4.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Cambiar contraseña", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = BankBlueDark)

                        PasswordField(value = actual, onValueChange = { actual = it }, label = "Contraseña actual", show = showActual, onToggle = { showActual = !showActual })
                        PasswordField(value = nuevo, onValueChange = { nuevo = it }, label = "Nueva contraseña", show = showNuevo, onToggle = { showNuevo = !showNuevo })
                        PasswordField(value = confirmar, onValueChange = { confirmar = it }, label = "Confirmar nueva contraseña", show = showConfirmar, onToggle = { showConfirmar = !showConfirmar })

                        if (state.error != null)
                            Text(state.error!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)

                        Button(
                            onClick = { vm.changePassword(actual, nuevo, confirmar) },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            enabled = !state.isLoading,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark)
                        ) {
                            if (state.isLoading) CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                            else Text("Cambiar contraseña", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                }

                // ── Opciones de seguridad — Biometría ───────────────
                BiometricToggleCard()

                // Nota OWASP
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE3F2FD))
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Text("🔒", fontSize = 20.sp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Almacenamiento seguro", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = BankBlueDark)
                            Text("La contraseña nunca viaja en texto plano. Se valida en el servidor y se guarda con bcrypt (hash de una vía). No existe forma de recuperarla, solo cambiarla.", fontSize = 12.sp, color = Color(0xFF37474F))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BiometricToggleCard() {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val bioStatus = remember { BiometricHelper.checkAvailability(context) }
    var enabled by remember { mutableStateOf(sessionManager.isBiometricEnabled()) }

    val disponible = bioStatus == BiometricHelper.Status.Available

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Fingerprint,
                contentDescription = null,
                tint = BankBlueDark,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Acceso con huella",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = BankBlueDark
                )
                Text(
                    when (bioStatus) {
                        BiometricHelper.Status.Available ->
                            "Te pedirá huella al abrir la app"
                        BiometricHelper.Status.NoneEnrolled ->
                            "Registra una huella en Ajustes del sistema"
                        BiometricHelper.Status.NotSupported ->
                            "Tu dispositivo no tiene sensor compatible"
                        BiometricHelper.Status.Unavailable ->
                            "Sensor no disponible en este momento"
                    },
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }
            Switch(
                checked = enabled && disponible,
                enabled = disponible,
                onCheckedChange = {
                    enabled = it
                    sessionManager.setBiometricEnabled(it)
                }
            )
        }
    }
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    show: Boolean,
    onToggle: () -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        shape = RoundedCornerShape(10.dp),
        leadingIcon = { Icon(Icons.Default.Lock, null, tint = BankBlue) },
        trailingIcon = {
            IconButton(onClick = onToggle) {
                Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, null, tint = BankBlue)
            }
        }
    )
}
