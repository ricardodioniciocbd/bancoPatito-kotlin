package com.cbd.bancopatitov1.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cbd.bancopatitov1.data.model.CuentaSync
import com.cbd.bancopatitov1.data.model.Transaccion
import com.cbd.bancopatitov1.util.esIngreso
import com.cbd.bancopatitov1.ui.theme.BankBlue
import com.cbd.bancopatitov1.ui.theme.BankBlueDark
import com.cbd.bancopatitov1.ui.theme.BankGreen
import com.cbd.bancopatitov1.ui.theme.BankRed

@Composable
fun DashboardScreen(
    onNavigateToTransfer: (Int) -> Unit,
    onNavigateToHistory: (Int) -> Unit,
    onNavigateToDeposit: (Int) -> Unit,
    onNavigateToWithdraw: (Int) -> Unit,
    onNavigateToApartados: (Int) -> Unit,
    onNavigateToAirtime: (Int) -> Unit,
    onNavigateToCards: () -> Unit,
    onNavigateToChangePassword: () -> Unit,
    onLogout: () -> Unit,
    vm: DashboardViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(state.navigateToLogin) {
        if (state.navigateToLogin) { onLogout(); vm.onNavigationHandled() }
    }

    // ── Auto-refresh al volver al dashboard ────────────────────────
    // Cuando el usuario regresa de Apartados, Tiempo Aire, Transferir, etc.
    // se relanza sync.php para que los saldos siempre estén al día.
    // Sin esto, retirar de un apartado no se "veía" en la tarjeta de la cuenta.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.sync()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            DashboardTopBar(
                nombre = vm.nombreCompleto,
                onRefresh = { vm.sync() },
                onChangePassword = onNavigateToChangePassword,
                onLogout = { vm.logout() }
            )
        }
    ) { padding ->
        when {
            state.isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = BankBlue)
                    Spacer(Modifier.height(12.dp))
                    Text("Sincronizando datos…", color = BankBlue)
                }
            }

            state.error != null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Default.Warning, null, tint = BankRed, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(state.error!!, color = BankRed, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { vm.sync() }) { Text("Reintentar") }
                }
            }

            state.syncData != null -> {
                val data = state.syncData!!
                val primeraCuenta = data.cuentas.firstOrNull()

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).background(Color(0xFFF0F4FF)),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { SaldoTotalCard(saldoTotal = data.saldo_total) }

                    // Tarjeta por cada cuenta con 4 acciones
                    items(data.cuentas) { cuenta ->
                        CuentaCard(
                            cuenta = cuenta,
                            onTransferir = { onNavigateToTransfer(cuenta.id_cuenta) },
                            onDepositar = { onNavigateToDeposit(cuenta.id_cuenta) },
                            onRetirar = { onNavigateToWithdraw(cuenta.id_cuenta) },
                            onHistorial = { onNavigateToHistory(cuenta.id_cuenta) }
                        )
                    }

                    // Sección Servicios (globales)
                    item {
                        Text("Servicios", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BankBlueDark)
                    }
                    item {
                        ServiciosGrid(
                            idCuentaPrincipal = primeraCuenta?.id_cuenta ?: 0,
                            onApartados = { id -> onNavigateToApartados(id) },
                            onAirtime = { id -> onNavigateToAirtime(id) },
                            onCards = onNavigateToCards
                        )
                    }

                    // Últimos movimientos
                    if (primeraCuenta != null && primeraCuenta.ultimas_transacciones.isNotEmpty()) {
                        item {
                            Text("Últimos movimientos", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BankBlueDark)
                        }
                        items(primeraCuenta.ultimas_transacciones) { tx -> TransaccionItem(tx) }
                    }

                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}

// ── Top Bar ────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardTopBar(
    nombre: String,
    onRefresh: () -> Unit,
    onChangePassword: () -> Unit,
    onLogout: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Column {
                Text("Banco Patito", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Hola, ${nombre.split(" ").firstOrNull() ?: nombre}", fontSize = 12.sp)
            }
        },
        actions = {
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Actualizar") }
            Box {
                IconButton(onClick = { showMenu = true }) { Icon(Icons.Default.MoreVert, "Más") }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Cambiar contraseña") },
                        leadingIcon = { Icon(Icons.Default.Lock, null) },
                        onClick = { showMenu = false; onChangePassword() }
                    )
                    DropdownMenuItem(
                        text = { Text("Cerrar sesión") },
                        leadingIcon = { Icon(Icons.Default.Logout, null) },
                        onClick = { showMenu = false; onLogout() }
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = BankBlueDark,
            titleContentColor = Color.White,
            actionIconContentColor = Color.White
        )
    )
}

// ── Saldo Total ────────────────────────────────────────────────

@Composable
private fun SaldoTotalCard(saldoTotal: Double) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.Transparent)) {
        Box(modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(BankBlueDark, BankBlue))).padding(20.dp)) {
            Column {
                Text("Saldo Total", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text(text = formatMoney(saldoTotal), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

// ── Tarjeta de cuenta con 4 acciones ──────────────────────────

@Composable
private fun CuentaCard(
    cuenta: CuentaSync,
    onTransferir: () -> Unit,
    onDepositar: () -> Unit,
    onRetirar: () -> Unit,
    onHistorial: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(4.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(cuenta.tipo_cuenta?.replaceFirstChar { it.uppercaseChar() } ?: "Cuenta", fontSize = 12.sp, color = Color.Gray)
                    Text(
                        cuenta.numero_cuenta?.let { "•••• ${it.takeLast(4)}" } ?: "Cuenta #${cuenta.id_cuenta}",
                        fontWeight = FontWeight.SemiBold, color = BankBlueDark
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Saldo", fontSize = 12.sp, color = Color.Gray)
                    Text(formatMoney(cuenta.saldo), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = BankBlueDark)
                }
            }

            if (cuenta.total_apartado > 0) {
                Spacer(Modifier.height(4.dp))
                Text("Disponible: ${formatMoney(cuenta.saldo_disponible)}  •  Apartado: ${formatMoney(cuenta.total_apartado)}", fontSize = 12.sp, color = Color.Gray)
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))

            // Fila 1: Transferir | Depositar
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccionBtn(Icons.Default.SwapHoriz, "Transferir", onTransferir, Modifier.weight(1f))
                AccionBtn(Icons.Default.ArrowDownward, "Depositar", onDepositar, Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            // Fila 2: Retirar | Historial
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccionBtn(Icons.Default.ArrowUpward, "Retirar", onRetirar, Modifier.weight(1f))
                AccionBtn(Icons.Default.History, "Historial", onHistorial, Modifier.weight(1f))
            }
        }
    }
}

// ── Servicios Grid ─────────────────────────────────────────────

@Composable
private fun ServiciosGrid(
    idCuentaPrincipal: Int,
    onApartados: (Int) -> Unit,
    onAirtime: (Int) -> Unit,
    onCards: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ServicioCard("🏦", "Apartados", "Ahorra por metas", BankBlue, Modifier.weight(1f)) { onApartados(idCuentaPrincipal) }
            ServicioCard("📱", "Tiempo Aire", "Recarga tu celular", Color(0xFF6A1B9A), Modifier.weight(1f)) { onAirtime(idCuentaPrincipal) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ServicioCard("💳", "Mis Tarjetas", "Detalles de tus cuentas", Color(0xFF1565C0), Modifier.weight(1f)) { onCards() }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ServicioCard(emoji: String, titulo: String, subtitulo: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(3.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(emoji, fontSize = 28.sp)
            Text(titulo, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = color)
            Text(subtitulo, fontSize = 11.sp, color = Color.Gray)
        }
    }
}

// ── Botón de acción ────────────────────────────────────────────

@Composable
private fun AccionBtn(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = BankBlue),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Icon(icon, null, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 12.sp)
    }
}

// ── Ítem de transacción ────────────────────────────────────────

@Composable
private fun TransaccionItem(tx: Transaccion) {
    val ingreso = esIngreso(tx)
    val color = if (ingreso) BankGreen else BankRed
    val signo = if (ingreso) "+" else "-"

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), elevation = CardDefaults.cardElevation(1.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(tipoIcon(tx.tipo), null, tint = color, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(tx.tipo.replace("_", " ").replaceFirstChar { it.uppercaseChar() }, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    Text(tx.descripcion ?: tx.fecha.take(10), fontSize = 11.sp, color = Color.Gray)
                }
            }
            Text("$signo${formatMoney(tx.monto)}", fontWeight = FontWeight.Bold, color = color, fontSize = 14.sp)
        }
    }
}

private fun tipoIcon(tipo: String): ImageVector = when (tipo) {
    "deposito" -> Icons.Default.ArrowDownward
    "retiro" -> Icons.Default.ArrowUpward
    "transferencia" -> Icons.Default.SwapHoriz
    "tiempo_aire" -> Icons.Default.PhoneAndroid
    "apartado" -> Icons.Default.Savings
    else -> Icons.Default.AttachMoney
}

fun formatMoney(amount: Double): String = "$%,.2f".format(amount)
