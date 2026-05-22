package com.cbd.bancopatitov1.ui.apartados

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import com.cbd.bancopatitov1.data.model.Apartado
import com.cbd.bancopatitov1.data.model.Cuenta
import com.cbd.bancopatitov1.ui.dashboard.formatMoney
import com.cbd.bancopatitov1.ui.theme.BankBlue
import com.cbd.bancopatitov1.ui.theme.BankBlueDark
import com.cbd.bancopatitov1.ui.theme.BankGreen
import com.cbd.bancopatitov1.ui.theme.BankRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApartadosScreen(
    idCuenta: Int,
    onBack: () -> Unit,
    onUnauthorized: () -> Unit,
    vm: ApartadosViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    var showCrearDialog by remember { mutableStateOf(false) }
    var selectedApartado by remember { mutableStateOf<Apartado?>(null) }

    LaunchedEffect(idCuenta) { vm.init(idCuenta) }
    LaunchedEffect(state.navigateToLogin) {
        if (state.navigateToLogin) { onUnauthorized(); vm.onNavigationHandled() }
    }

    if (showCrearDialog) {
        CrearApartadoDialog(
            onDismiss = { showCrearDialog = false },
            onCreate = { nombre, meta, fecha, inicial ->
                vm.crear(nombre, meta, fecha, inicial)
                showCrearDialog = false
            }
        )
    }

    selectedApartado?.let { ap ->
        ApartadoAccionDialog(
            apartado = ap,
            onDismiss = { selectedApartado = null },
            onAbonar = { monto -> vm.abonar(ap.id_apartado, monto); selectedApartado = null },
            onRetirar = { monto -> vm.retirar(ap.id_apartado, monto); selectedApartado = null },
            onCerrar = { vm.cerrar(ap.id_apartado); selectedApartado = null }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Apartados", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } },
                actions = {
                    IconButton(onClick = {
                        state.cuentaSeleccionada?.let { vm.load(it.id_cuenta) }
                    }) { Icon(Icons.Default.Refresh, null) }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BankBlueDark,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCrearDialog = true },
                containerColor = BankBlueDark
            ) {
                Icon(Icons.Default.Add, "Nuevo apartado", tint = Color.White)
            }
        }
    ) { padding ->
        when {
            state.isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BankBlue)
            }
            state.error != null -> {
                vm.clearMessages()
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.error ?: "", color = BankRed)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            state.cuentaSeleccionada?.let { vm.load(it.id_cuenta) } ?: vm.init(idCuenta)
                        }) { Text("Reintentar") }
                    }
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFF0F4FF))
                        .padding(padding)
                ) {
                    // ── Selector de cuenta (Ahorro/Corriente) ─────────────
                    if (state.cuentas.size > 1) {
                        CuentaSelector(
                            cuentas = state.cuentas,
                            seleccionada = state.cuentaSeleccionada,
                            onSeleccionar = { vm.seleccionarCuenta(it) }
                        )
                    } else if (state.cuentaSeleccionada != null) {
                        CuentaInfoBar(state.cuentaSeleccionada!!)
                    }

                    state.successMessage?.let { msg ->
                        LaunchedEffect(msg) { vm.clearMessages() }
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, null, tint = BankGreen, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(msg, color = BankGreen, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    if (state.apartados.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("🏦", fontSize = 48.sp)
                                Spacer(Modifier.height(8.dp))
                                Text("Sin apartados activos", color = Color.Gray)
                                Spacer(Modifier.height(4.dp))
                                Text("Toca + para crear uno", color = Color.Gray, fontSize = 13.sp)
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.apartados) { ap ->
                                ApartadoCard(ap, onClick = { selectedApartado = ap })
                            }
                            item { Spacer(Modifier.height(72.dp)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Selector horizontal de cuenta (Ahorro / Corriente).
 * Muestra el tipo y los últimos 4 dígitos para que el usuario identifique
 * de dónde se va a abonar/retirar al apartado.
 */
@Composable
private fun CuentaSelector(
    cuentas: List<Cuenta>,
    seleccionada: Cuenta?,
    onSeleccionar: (Cuenta) -> Unit
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            "Selecciona la cuenta",
            fontSize = 12.sp,
            color = Color.Gray,
            fontWeight = FontWeight.SemiBold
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

/**
 * Variante usada cuando el usuario solo tiene 1 cuenta: muestra la info
 * pero sin opciones para cambiar.
 */
@Composable
private fun CuentaInfoBar(cuenta: Cuenta) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    "Cuenta ${cuenta.tipo_cuenta}",
                    fontSize = 12.sp,
                    color = Color.Gray
                )
                Text(
                    "•••• ${cuenta.numero_cuenta.takeLast(4)}",
                    fontWeight = FontWeight.SemiBold,
                    color = BankBlueDark
                )
            }
            Text(
                formatMoney(cuenta.saldo),
                fontWeight = FontWeight.Bold,
                color = BankBlueDark
            )
        }
    }
}

@Composable
private fun ApartadoCard(ap: Apartado, onClick: () -> Unit) {
    val progreso = if (ap.monto_meta > 0) (ap.monto_actual / ap.monto_meta).coerceIn(0.0, 1.0).toFloat() else 0f

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(3.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Savings, null, tint = BankBlue, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(ap.nombre, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = BankBlueDark)
                }
                Badge(containerColor = if (ap.estado == "activo") BankGreen else Color.Gray) {
                    Text(ap.estado, color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            LinearProgressIndicator(
                progress = { progreso },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = BankBlue,
                trackColor = Color(0xFFE0E0E0)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${formatMoney(ap.monto_actual)} / ${formatMoney(ap.monto_meta)}", fontSize = 12.sp, color = Color.Gray)
                Text("${(progreso * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = BankBlue)
            }
            ap.fecha_meta?.let { Text("Meta: $it", fontSize = 11.sp, color = Color.Gray) }
            Text("Toca para gestionar", fontSize = 11.sp, color = BankBlue.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun CrearApartadoDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Double, String, Double?) -> Unit
) {
    var nombre by remember { mutableStateOf("") }
    var metaStr by remember { mutableStateOf("") }
    var fechaMeta by remember { mutableStateOf("") }
    var inicialStr by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo apartado", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = nombre, onValueChange = { nombre = it }, label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(8.dp))
                OutlinedTextField(value = metaStr, onValueChange = { metaStr = it }, label = { Text("Meta ($)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(8.dp), prefix = { Text("$") })
                OutlinedTextField(value = inicialStr, onValueChange = { inicialStr = it }, label = { Text("Monto inicial (opcional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(8.dp), prefix = { Text("$") })
                OutlinedTextField(value = fechaMeta, onValueChange = { fechaMeta = it }, label = { Text("Fecha meta (aaaa-mm-dd)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(8.dp), placeholder = { Text("2026-12-01") })
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(nombre, metaStr.toDoubleOrNull() ?: 0.0, fechaMeta, inicialStr.toDoubleOrNull()) }, colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark)) {
                Text("Crear")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ApartadoAccionDialog(
    apartado: Apartado,
    onDismiss: () -> Unit,
    onAbonar: (Double) -> Unit,
    onRetirar: (Double) -> Unit,
    onCerrar: () -> Unit
) {
    var montoStr by remember { mutableStateOf("") }
    var accion by remember { mutableStateOf("abonar") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(apartado.nombre, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Saldo: ${formatMoney(apartado.monto_actual)} / ${formatMoney(apartado.monto_meta)}", color = Color.Gray, fontSize = 13.sp)
                Row {
                    FilterChip(selected = accion == "abonar", onClick = { accion = "abonar" }, label = { Text("Abonar") }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = accion == "retirar", onClick = { accion = "retirar" }, label = { Text("Retirar") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = montoStr,
                    onValueChange = { montoStr = it },
                    label = { Text("Monto") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(8.dp),
                    prefix = { Text("$") }
                )
            }
        },
        confirmButton = {
            val monto = montoStr.toDoubleOrNull() ?: 0.0
            Button(
                onClick = { if (accion == "abonar") onAbonar(monto) else onRetirar(monto) },
                colors = ButtonDefaults.buttonColors(containerColor = BankBlueDark)
            ) { Text("Confirmar") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onCerrar, colors = ButtonDefaults.textButtonColors(contentColor = BankRed)) { Text("Cerrar apartado") }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        }
    )
}
