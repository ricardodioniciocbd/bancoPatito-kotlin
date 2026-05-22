package com.cbd.bancopatitov1.ui.deposit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
fun DepositScreen(
    idCuenta: Int,
    onBack: () -> Unit,
    onUnauthorized: () -> Unit,
    vm: DepositViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    var cuentaDestino by remember { mutableStateOf("") }
    var montoStr by remember { mutableStateOf("") }
    var descripcion by remember { mutableStateOf("") }

    LaunchedEffect(state.navigateToLogin) {
        if (state.navigateToLogin) { onUnauthorized(); vm.onNavigationHandled() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Depositar a otra cuenta", fontWeight = FontWeight.Bold) },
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
                SuccessCard(
                    titulo = "¡Depósito realizado!",
                    nuevoSaldo = state.result!!.nuevo_saldo,
                    idTransaccion = state.result!!.id_transaccion,
                    onNueva = { vm.reset(); cuentaDestino = ""; montoStr = ""; descripcion = "" },
                    onVolver = onBack
                )
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(4.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Datos del depósito", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = BankBlueDark)

                        OutlinedTextField(
                            value = cuentaDestino,
                            onValueChange = { cuentaDestino = it },
                            label = { Text("Cuenta destino") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(10.dp),
                            placeholder = { Text("Ej: 1002345678") }
                        )
                        OutlinedTextField(
                            value = montoStr,
                            onValueChange = { montoStr = it },
                            label = { Text("Monto ($)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            prefix = { Text("$") }
                        )
                        OutlinedTextField(
                            value = descripcion,
                            onValueChange = { descripcion = it },
                            label = { Text("Descripción (opcional)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )

                        if (state.error != null)
                            Text(state.error!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)

                        Button(
                            onClick = { vm.deposit(idCuenta, cuentaDestino, montoStr.toDoubleOrNull() ?: 0.0, descripcion) },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            enabled = !state.isLoading,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark)
                        ) {
                            if (state.isLoading) CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                            else Text("Depositar", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SuccessCard(titulo: String, nuevoSaldo: Double, idTransaccion: Int, onNueva: () -> Unit, onVolver: () -> Unit) {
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
            Text(titulo, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = BankGreen)
            Text("Folio: #$idTransaccion", color = Color.Gray, fontSize = 13.sp)
            Text("Nuevo saldo: ${formatMoney(nuevoSaldo)}", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = BankBlueDark)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onVolver, modifier = Modifier.weight(1f)) { Text("Volver") }
                Button(onClick = onNueva, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark)) { Text("Nueva") }
            }
        }
    }
}
