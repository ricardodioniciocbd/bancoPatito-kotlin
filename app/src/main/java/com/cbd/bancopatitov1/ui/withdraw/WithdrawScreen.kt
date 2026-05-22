package com.cbd.bancopatitov1.ui.withdraw

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cbd.bancopatitov1.ui.dashboard.formatMoney
import com.cbd.bancopatitov1.ui.theme.BankBlueDark
import com.cbd.bancopatitov1.ui.theme.BankGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WithdrawScreen(
    idCuenta: Int,
    onBack: () -> Unit,
    onUnauthorized: () -> Unit,
    vm: WithdrawViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    var montoStr by remember { mutableStateOf("") }
    var descripcion by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(state.navigateToLogin) {
        if (state.navigateToLogin) { onUnauthorized(); vm.onNavigationHandled() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Retiro virtual", fontWeight = FontWeight.Bold) },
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
            if (state.result != null) {
                val r = state.result!!
                // ── Pantalla de éxito con código de cajero ─────────────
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
                        Text("¡Retiro autorizado!", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = BankGreen)
                        Text("Folio: #${r.operationData.id_transaccion}", color = Color.Gray, fontSize = 13.sp)
                        Text(
                            "Nuevo saldo: ${formatMoney(r.operationData.nuevo_saldo)}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = BankBlueDark
                        )

                        HorizontalDivider()

                        // Código de referencia cajero
                        Text("Código de retiro en cajero", fontWeight = FontWeight.Bold, color = BankBlueDark, fontSize = 14.sp)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF3F8FF))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = r.codigoRetiro,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BankBlueDark,
                                    letterSpacing = 3.sp
                                )
                                IconButton(onClick = {
                                    clipboard.setText(AnnotatedString(r.codigoRetiro))
                                }) {
                                    Icon(Icons.Default.ContentCopy, "Copiar", tint = BankBlueDark)
                                }
                            }
                        }
                        Text(
                            "⚠️ Este código es de uso único y expira en 24 horas. Preséntalo en cualquier cajero Banco Patito.",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Volver") }
                            Button(
                                onClick = { vm.reset(); montoStr = ""; descripcion = "" },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark)
                            ) { Text("Nuevo") }
                        }
                    }
                }
            } else {
                // ── Formulario de retiro ────────────────────────────────
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(4.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Datos del retiro", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = BankBlueDark)

                        OutlinedTextField(
                            value = montoStr,
                            onValueChange = { montoStr = it },
                            label = { Text("Monto a retirar ($)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            prefix = { Text("$") },
                            supportingText = { Text("Ingresa solo el monto disponible en tu cuenta") }
                        )
                        OutlinedTextField(
                            value = descripcion,
                            onValueChange = { descripcion = it },
                            label = { Text("Descripción (opcional)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            placeholder = { Text("Ej: Gastos del día") }
                        )

                        if (state.error != null) {
                            Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))) {
                                Text(state.error!!, modifier = Modifier.padding(12.dp), color = Color(0xFFC62828), fontSize = 13.sp)
                            }
                        }

                        Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1))) {
                            Text(
                                "⚠️ Al confirmar se generará un código único para retirar efectivo en cajero. Solo retira lo que tengas disponible.",
                                modifier = Modifier.padding(12.dp),
                                fontSize = 12.sp,
                                color = Color(0xFF5D4037)
                            )
                        }

                        Button(
                            onClick = { vm.withdraw(idCuenta, montoStr.toDoubleOrNull() ?: 0.0, descripcion) },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            enabled = !state.isLoading,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark)
                        ) {
                            if (state.isLoading) CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                            else Text("Confirmar retiro", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}
