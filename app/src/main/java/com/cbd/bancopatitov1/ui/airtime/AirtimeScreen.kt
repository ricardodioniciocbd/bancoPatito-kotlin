package com.cbd.bancopatitov1.ui.airtime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhoneAndroid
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
import com.cbd.bancopatitov1.data.model.Cuenta
import com.cbd.bancopatitov1.ui.dashboard.formatMoney
import com.cbd.bancopatitov1.ui.theme.BankBlue
import com.cbd.bancopatitov1.ui.theme.BankBlueDark
import com.cbd.bancopatitov1.ui.theme.BankGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AirtimeScreen(
    idCuenta: Int,
    onBack: () -> Unit,
    onUnauthorized: () -> Unit,
    vm: AirtimeViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    var operadorSeleccionado by remember { mutableStateOf("") }
    var telefono by remember { mutableStateOf("") }
    var montoSeleccionado by remember { mutableStateOf(0) }

    LaunchedEffect(idCuenta) { vm.initCuentas(idCuenta) }
    LaunchedEffect(state.navigateToLogin) {
        if (state.navigateToLogin) { onUnauthorized(); vm.onNavigationHandled() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tiempo Aire", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BankBlueDark,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        when {
            state.isLoadingCatalog -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BankBlue)
            }
            state.result != null -> {
                val r = state.result!!
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.CheckCircle, null, tint = BankGreen, modifier = Modifier.size(64.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("¡Recarga exitosa!", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = BankGreen)
                    Spacer(Modifier.height(8.dp))
                    r.referencia?.let { Text("Referencia: $it", color = Color.Gray, fontSize = 13.sp) }
                    Text("Folio: #${r.id_transaccion}", color = Color.Gray, fontSize = 13.sp)
                    Text("Nuevo saldo: ${formatMoney(r.nuevo_saldo)}", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = BankBlueDark)
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Volver") }
                        Button(onClick = { vm.reset(); telefono = ""; montoSeleccionado = 0 }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark)) { Text("Nueva") }
                    }
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFF0F4FF))
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // ── Selector de cuenta (Ahorro / Corriente) ───────────
                    CuentaSelectorAirtime(
                        cuentas = state.cuentas,
                        seleccionada = state.cuentaSeleccionada,
                        onSeleccionar = { vm.seleccionarCuenta(it) }
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(4.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {

                            // Operador
                            Text("Operador", fontWeight = FontWeight.SemiBold, color = BankBlueDark)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(state.operadores) { op ->
                                    val selected = op == operadorSeleccionado
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                if (selected) BankBlueDark else Color.White,
                                                RoundedCornerShape(20.dp)
                                            )
                                            .border(1.dp, if (selected) BankBlueDark else Color.LightGray, RoundedCornerShape(20.dp))
                                            .clickable { operadorSeleccionado = op }
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text(op, color = if (selected) Color.White else BankBlueDark, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }

                            // Número de teléfono
                            OutlinedTextField(
                                value = telefono,
                                onValueChange = { if (it.length <= 10) telefono = it },
                                label = { Text("Número de teléfono") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(10.dp),
                                leadingIcon = { Icon(Icons.Default.PhoneAndroid, null, tint = BankBlue) },
                                placeholder = { Text("10 dígitos") }
                            )

                            // Montos
                            Text("Monto de recarga", fontWeight = FontWeight.SemiBold, color = BankBlueDark)
                            val rows = state.montos.chunked(4)
                            rows.forEach { fila ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    fila.forEach { mDouble ->
                                        val m = mDouble.toInt()
                                        val selected = m == montoSeleccionado
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .background(if (selected) BankBlueDark else Color.White, RoundedCornerShape(8.dp))
                                                .border(1.dp, if (selected) BankBlueDark else Color.LightGray, RoundedCornerShape(8.dp))
                                                .clickable { montoSeleccionado = m }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("$$m", color = if (selected) Color.White else BankBlueDark, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp)
                                        }
                                    }
                                    repeat(4 - fila.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }

                            if (state.error != null)
                                Text(state.error!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)

                            Button(
                                onClick = { vm.buy(operadorSeleccionado, telefono, montoSeleccionado) },
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                enabled = !state.isLoading && state.cuentaSeleccionada != null,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark)
                            ) {
                                if (state.isLoading) CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                                else Text("Comprar tiempo aire", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Selector horizontal de cuenta de pago. Si el usuario solo tiene una,
 * muestra una tarjeta informativa para que sepa de dónde se descontará.
 */
@Composable
private fun CuentaSelectorAirtime(
    cuentas: List<Cuenta>,
    seleccionada: Cuenta?,
    onSeleccionar: (Cuenta) -> Unit
) {
    if (cuentas.isEmpty()) return

    Column {
        Text(
            "Pagar desde",
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = BankBlueDark
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            cuentas.forEach { cuenta ->
                val isSelected = cuenta.id_cuenta == seleccionada?.id_cuenta
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSeleccionar(cuenta) },
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(if (isSelected) 4.dp else 1.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) BankBlueDark else Color.White
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            cuenta.tipo_cuenta.replaceFirstChar { it.uppercaseChar() },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (isSelected) Color.White else BankBlueDark
                        )
                        Text(
                            "•••• ${cuenta.numero_cuenta.takeLast(4)}",
                            fontSize = 11.sp,
                            color = if (isSelected) Color.White.copy(alpha = 0.85f) else Color.Gray
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            formatMoney(cuenta.saldo),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = if (isSelected) Color.White else BankBlueDark
                        )
                    }
                }
            }
        }
    }
}
