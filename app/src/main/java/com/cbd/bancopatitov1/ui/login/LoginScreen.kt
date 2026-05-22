package com.cbd.bancopatitov1.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cbd.bancopatitov1.security.BiometricHelper
import com.cbd.bancopatitov1.security.SessionManager
import com.cbd.bancopatitov1.ui.theme.BankBlue
import com.cbd.bancopatitov1.ui.theme.BankBlueDark

/**
 * LoginScreen — Pantalla de inicio de sesión.
 *
 * Es el único punto de entrada para usuarios sin sesión activa.
 * Observa el estado del LoginViewModel y reacciona a cada cambio:
 *
 *   State.Idle     → formulario normal, botón habilitado
 *   State.Loading  → spinner en el botón, formulario deshabilitado
 *   State.Success  → ofrecer activar biometría → navegar al Dashboard
 *   State.Error    → mostrar mensaje y contador de intentos restantes
 *   State.Blocked  → cuenta regresiva visible, botón deshabilitado
 *
 * Flujo de activación de biometría (post-login):
 *   Si el hardware biométrico está disponible y el usuario no ha configurado
 *   la biometría antes, se muestra un AlertDialog preguntando si desea activarla.
 *   Independientemente de su elección, se navega al Dashboard.
 *
 * @param onLoginSuccess Callback que el NavGraph provee para navegar al Dashboard.
 * @param vm             Instancia del ViewModel (Compose la inyecta automáticamente).
 */
@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    vm: LoginViewModel = viewModel()
) {
    // Observar el estado del ViewModel de forma reactiva
    // Cada vez que _state cambia en el ViewModel, este composable se re-compone
    val state by vm.state.collectAsState()

    val context = LocalContext.current

    // Estados locales de la UI (campos del formulario y visibilidad de contraseña)
    var usuario by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }           // Alternar visibilidad de contraseña
    var showBiometricPrompt by remember { mutableStateOf(false) } // Controla el AlertDialog de biometría

    // LaunchedEffect se ejecuta cuando `state` cambia.
    // Es el lugar correcto para efectos secundarios como la navegación.
    LaunchedEffect(state) {
        if (state is LoginViewModel.State.Success) {
            // Login exitoso: antes de navegar, verificar si debemos ofrecer biometría
            val sm = SessionManager(context)
            val canUseBio = BiometricHelper.checkAvailability(context) ==
                    BiometricHelper.Status.Available
            if (canUseBio && !sm.isBiometricEnabled()) {
                // Hardware disponible y no configurado aún → mostrar diálogo de activación
                showBiometricPrompt = true
            } else {
                // Biometría no disponible o ya configurada → ir directo al Dashboard
                onLoginSuccess()
                vm.resetState() // Limpiar el estado para evitar efectos duplicados
            }
        }
    }

    // ── Diálogo de activación de biometría ───────────────────────────────────
    // Solo aparece una vez tras el primer login exitoso en el dispositivo.
    // La elección se guarda en SessionManager.setBiometricEnabled().
    if (showBiometricPrompt) {
        AlertDialog(
            onDismissRequest = { /* No permitir cerrar sin elegir */ },
            title = { Text("Acceso con huella") },
            text = {
                Text(
                    "¿Quieres usar tu huella para entrar más rápido la próxima vez? " +
                    "Tu sesión quedará protegida por biometría aunque alguien más use tu celular."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    // Activar biometría y guardar la preferencia en EncryptedSharedPreferences
                    SessionManager(context).setBiometricEnabled(true)
                    showBiometricPrompt = false
                    onLoginSuccess()   // Navegar al Dashboard
                    vm.resetState()
                }) { Text("Activar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    // El usuario prefiere no usar biometría en este momento
                    SessionManager(context).setBiometricEnabled(false)
                    showBiometricPrompt = false
                    onLoginSuccess()
                    vm.resetState()
                }) { Text("Ahora no") }
            }
        )
    }

    // ── Fondo con gradiente de azul oscuro a azul ─────────────────────────────
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BankBlueDark, BankBlue)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // ── Encabezado ────────────────────────────────────────────────────
            Text(text = "\uD83C\uDFE6", fontSize = 60.sp)  // Emoji de banco
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Banco Patito",
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Text(
                text = "Sistema Bancario Seguro",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.75f)
            )
            Spacer(Modifier.height(36.dp))

            // ── Tarjeta principal del formulario ──────────────────────────────
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Iniciar Sesión",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = BankBlueDark
                    )

                    // ── Campo de usuario ──────────────────────────────────────
                    // KeyboardType.Text: teclado alfanumérico sin sugerencias de contraseña
                    OutlinedTextField(
                        value = usuario,
                        onValueChange = { usuario = it },
                        label = { Text("Usuario") },
                        leadingIcon = { Icon(Icons.Default.Person, null, tint = BankBlue) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        shape = RoundedCornerShape(10.dp)
                    )

                    // ── Campo de contraseña ───────────────────────────────────
                    // PasswordVisualTransformation enmascara el texto con puntos (•••)
                    // El icono del ojo alterna entre mostrar y ocultar la contraseña
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña") },
                        leadingIcon = { Icon(Icons.Default.Lock, null, tint = BankBlue) },
                        trailingIcon = {
                            // Botón para alternar visibilidad de la contraseña
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(
                                    if (showPass) Icons.Default.VisibilityOff
                                    else Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = BankBlue
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        // Alternar entre texto plano y puntos según showPass
                        visualTransformation =
                            if (showPass) VisualTransformation.None
                            else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(10.dp)
                    )

                    // ── Mensaje de error con contador de intentos ─────────────
                    // Solo se muestra si el estado es Error
                    if (state is LoginViewModel.State.Error) {
                        val err = state as LoginViewModel.State.Error
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = err.message,
                                    color = Color(0xFFC62828),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Medium
                                )
                                // intentosRestantes es null para errores de red (no penaliza)
                                err.intentosRestantes?.let { r ->
                                    Text(
                                        text = "Intentos restantes: $r de 5",
                                        color = Color(0xFFC62828).copy(alpha = 0.8f),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    // ── Aviso de bloqueo temporal ─────────────────────────────
                    // Se muestra cuando el usuario agotó los 5 intentos permitidos.
                    // Muestra la cuenta regresiva en tiempo real (actualiza cada segundo).
                    if (state is LoginViewModel.State.Blocked) {
                        val seg = (state as LoginViewModel.State.Blocked).segundosRestantes
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("🔒", fontSize = 28.sp)
                                Text(
                                    "Cuenta bloqueada temporalmente",
                                    color = Color(0xFFE65100),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    "Demasiados intentos fallidos. Espera $seg segundos.",
                                    color = Color(0xFFE65100),
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // ── Botón de inicio de sesión ─────────────────────────────
                    // Se deshabilita en dos casos:
                    //   1. Estado Loading (petición HTTP en vuelo)
                    //   2. Estado Blocked (cuenta regresiva activa)
                    val bloqueado = state is LoginViewModel.State.Blocked
                    Button(
                        onClick = { vm.login(usuario, password) }, // Llamar al ViewModel
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        enabled = state !is LoginViewModel.State.Loading && !bloqueado,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark)
                    ) {
                        when {
                            state is LoginViewModel.State.Loading ->
                                // Mostrar spinner mientras la petición HTTP está en vuelo
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            bloqueado ->
                                // Mostrar la cuenta regresiva dentro del botón
                                Text(
                                    "Bloqueado (${(state as LoginViewModel.State.Blocked).segundosRestantes}s)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            else ->
                                Text(
                                    "Iniciar Sesión",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            // Indicadores de seguridad para el usuario (meramente informativos)
            Text(
                text = "🔒 JWT + AES-256 · Huella · Anti-root · Sin screenshots",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.6f),
                textAlign = TextAlign.Center
            )
        }
    }
}
