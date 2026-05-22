package com.cbd.bancopatitov1.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cbd.bancopatitov1.data.model.Transaccion
import com.cbd.bancopatitov1.ui.dashboard.formatMoney
import com.cbd.bancopatitov1.util.esIngreso
import com.cbd.bancopatitov1.ui.theme.BankBlue
import com.cbd.bancopatitov1.ui.theme.BankBlueDark
import com.cbd.bancopatitov1.ui.theme.BankGreen
import com.cbd.bancopatitov1.ui.theme.BankRed

/**
 * HistoryScreen — Pantalla del historial de transacciones.
 *
 * Muestra los movimientos bancarios de una cuenta específica en una lista
 * desplazable (LazyColumn) con color verde para ingresos y rojo para egresos.
 *
 * Estructura de estados:
 *   isLoading → CircularProgressIndicator centrado
 *   error     → ícono de advertencia + botón "Reintentar"
 *   vacío     → mensaje "Sin movimientos registrados"
 *   datos     → LazyColumn con una HistoryItem por transacción
 *
 * La pantalla observa `navigateToLogin` para detectar si el token expiró
 * mientras el usuario estaba revisando el historial y redirigir al Login.
 *
 * @param idCuenta      ID de la cuenta cuyo historial se muestra.
 *                      Viene de los argumentos de navegación (NavGraph).
 * @param onBack        Callback para volver al Dashboard (popBackStack).
 * @param onUnauthorized Callback para ir al Login si el servidor devuelve 401.
 * @param vm            ViewModel inyectado por Compose.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    idCuenta: Int,
    onBack: () -> Unit,
    onUnauthorized: () -> Unit,
    vm: HistoryViewModel = viewModel()
) {
    // Observar el estado del ViewModel reactivamente
    val state by vm.state.collectAsState()

    // LaunchedEffect(idCuenta): cargar el historial cuando la pantalla se monta.
    // La clave `idCuenta` garantiza que si el usuario navega a otra cuenta,
    // el efecto se vuelve a ejecutar con el nuevo ID.
    LaunchedEffect(idCuenta) {
        vm.loadHistory(idCuenta)
    }

    // Observar la bandera de navegación al Login (token expirado / 401)
    LaunchedEffect(state.navigateToLogin) {
        if (state.navigateToLogin) {
            onUnauthorized()           // Navegar al Login (goLogin en NavGraph)
            vm.onNavigationHandled()   // Resetear la bandera para evitar re-disparos
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Historial", fontWeight = FontWeight.Bold)
                        // Mostrar el total de movimientos cuando ya están cargados
                        if (state.total > 0) {
                            Text("${state.total} movimientos", fontSize = 12.sp)
                        }
                    }
                },
                navigationIcon = {
                    // Botón de regresar al Dashboard
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Regresar")
                    }
                },
                actions = {
                    // Botón de actualizar: vuelve a llamar al API /history.php
                    IconButton(onClick = { vm.loadHistory(idCuenta) }) {
                        Icon(Icons.Default.Refresh, "Actualizar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BankBlueDark,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        // Decisión de qué contenido mostrar según el estado actual
        when {
            // ── Cargando ──────────────────────────────────────────────────────
            state.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = BankBlue)
                }
            }

            // ── Error de red o servidor ───────────────────────────────────────
            state.error != null -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Warning, null, tint = BankRed, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(state.error!!, color = BankRed)
                        Spacer(Modifier.height(12.dp))
                        // Botón de reintento: llama al API de nuevo
                        Button(onClick = { vm.loadHistory(idCuenta) }) { Text("Reintentar") }
                    }
                }
            }

            // ── Sin movimientos ───────────────────────────────────────────────
            state.transacciones.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("📭", fontSize = 48.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Sin movimientos registrados", color = Color.Gray)
                    }
                }
            }

            // ── Lista de transacciones ────────────────────────────────────────
            else -> {
                // LazyColumn: renderiza solo los elementos visibles (eficiencia de memoria).
                // Es el equivalente de RecyclerView pero en Compose.
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFF0F4FF))
                        .padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // itemsIndexed itera sobre la lista de transacciones y crea un
                    // HistoryItem por cada elemento
                    itemsIndexed(state.transacciones) { _, tx ->
                        HistoryItem(tx)
                    }
                }
            }
        }
    }
}

/**
 * HistoryItem — Tarjeta de una transacción individual.
 *
 * Muestra:
 *   - Ícono del tipo de transacción (flecha arriba/abajo, intercambio, teléfono, etc.)
 *   - Tipo de transacción (Deposito, Retiro, Transferencia, etc.)
 *   - Descripción (concepto) de la transacción
 *   - Fecha y hora del movimiento
 *   - Monto con signo: "+$500.00" (verde) o "-$200.00" (rojo)
 *   - Saldo después de la transacción (si el servidor lo devuelve)
 *
 * La función esIngreso(tx) determina el color:
 *   Verde (BankGreen) → entrada de dinero (depósito, transferencia recibida)
 *   Rojo  (BankRed)   → salida de dinero (retiro, transferencia, pago)
 *
 * @param tx Objeto Transaccion del servidor con tipo, monto, fecha, descripción, etc.
 */
@Composable
private fun HistoryItem(tx: Transaccion) {
    // esIngreso() clasifica la transacción como ingreso o egreso según su tipo
    val ingreso = esIngreso(tx)
    val color = if (ingreso) BankGreen else BankRed  // Verde para entradas, rojo para salidas
    val signo = if (ingreso) "+" else "-"             // Signo del monto en la UI
    val bgIcon = color.copy(alpha = 0.12f)            // Fondo translúcido del ícono

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(2.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // ── Ícono circular del tipo de transacción ─────────────────────────
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(bgIcon),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = historyTipoIcon(tx.tipo), // Ícono según el tipo de operación
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            // ── Descripción textual de la transacción ──────────────────────────
            Column(modifier = Modifier.weight(1f)) {
                // Tipo formateado: "transferencia_recibida" → "Transferencia recibida"
                Text(
                    text = tx.tipo.replace("_", " ").replaceFirstChar { it.uppercaseChar() },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = Color(0xFF1A1A2E)
                )
                // Concepto de la transacción (puede ser null o vacío)
                Text(
                    text = tx.descripcion?.takeIf { it.isNotBlank() } ?: "Sin descripción",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    maxLines = 1
                )
                // Fecha y hora del movimiento (se toman los primeros 16 caracteres: "YYYY-MM-DD HH:MM")
                Text(
                    text = tx.fecha.take(16),
                    fontSize = 11.sp,
                    color = Color(0xFFAAAAAA)
                )
            }

            // ── Monto y saldo posterior ────────────────────────────────────────
            Column(horizontalAlignment = Alignment.End) {
                // Ejemplo: "+$1,500.00" en verde o "-$300.00" en rojo
                Text(
                    text = "$signo${formatMoney(tx.monto)}",
                    fontWeight = FontWeight.Bold,
                    color = color,
                    fontSize = 14.sp
                )
                // Saldo de la cuenta después de esta transacción (si el servidor lo incluye)
                if (tx.saldo_despues != null) {
                    Text(
                        text = "Saldo: ${formatMoney(tx.saldo_despues)}",
                        fontSize = 10.sp,
                        color = Color.Gray
                    )
                }
            }
        }
    }
}

/**
 * Devuelve el ícono de Material Design correspondiente al tipo de transacción.
 * Se usa en HistoryItem para el indicador visual de cada movimiento.
 *
 * Tipos posibles (definidos en el servidor PHP):
 *   deposito               → flecha hacia abajo (entra dinero)
 *   retiro                 → flecha hacia arriba (sale dinero)
 *   transferencia          → flechas horizontales (movimiento a otra cuenta)
 *   transferencia_recibida → flecha hacia abajo (dinero recibido de otra cuenta)
 *   tiempo_aire            → ícono de teléfono (recarga móvil)
 *   apartado               → ícono de alcancía (ahorro)
 *   pago                   → ícono de tarjeta de pago
 *   cualquier otro         → signo de dólar genérico
 */
private fun historyTipoIcon(tipo: String): ImageVector = when (tipo) {
    "deposito"               -> Icons.Default.ArrowDownward
    "retiro"                 -> Icons.Default.ArrowUpward
    "transferencia"          -> Icons.Default.SwapHoriz
    "transferencia_recibida" -> Icons.Default.ArrowDownward
    "tiempo_aire"            -> Icons.Default.PhoneAndroid
    "apartado"               -> Icons.Default.Savings
    "pago"                   -> Icons.Default.Payment
    else                     -> Icons.Default.AttachMoney
}
