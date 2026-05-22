package com.cbd.bancopatitov1.ui.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cbd.bancopatitov1.data.model.Cuenta
import com.cbd.bancopatitov1.ui.dashboard.formatMoney
import com.cbd.bancopatitov1.ui.theme.BankBlue
import com.cbd.bancopatitov1.ui.theme.BankBlueDark
import com.cbd.bancopatitov1.ui.theme.BankGold
import com.cbd.bancopatitov1.ui.theme.BankRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardsScreen(
    onBack: () -> Unit,
    onUnauthorized: () -> Unit,
    vm: CardsViewModel = viewModel()
) {
    val state by vm.state.collectAsState()

    LaunchedEffect(state.navigateToLogin) {
        if (state.navigateToLogin) { onUnauthorized(); vm.onNavigationHandled() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mis Tarjetas", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } },
                actions = {
                    IconButton(onClick = { vm.load() }) { Icon(Icons.Default.Refresh, "Actualizar") }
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
        when {
            state.isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BankBlue)
            }

            state.error != null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("⚠️", fontSize = 40.sp)
                    Text(state.error!!, color = BankRed, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
                    Button(onClick = { vm.load() }) { Text("Reintentar") }
                }
            }

            state.cuentas.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("💳", fontSize = 56.sp)
                    Text("No tienes tarjetas activas", color = Color.Gray)
                }
            }

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF0F4FF))
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Resumen de saldo total
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        elevation = CardDefaults.cardElevation(2.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Saldo combinado", color = Color.Gray, fontSize = 12.sp)
                                Text(
                                    formatMoney(state.saldoTotal),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BankBlueDark,
                                    fontSize = 22.sp
                                )
                            }
                            Icon(
                                Icons.Default.CreditCard,
                                null,
                                tint = BankBlue,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                }

                // Cada cuenta como tarjeta visual
                items(state.cuentas) { cuenta ->
                    TarjetaBancaria(cuenta = cuenta, titular = state.nombreTitular)
                }

                // Información de seguridad
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFE3F2FD))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("🔒 Protección de tus tarjetas", fontWeight = FontWeight.Bold, color = BankBlueDark, fontSize = 14.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "• Los números completos solo se almacenan cifrados en el servidor.\n" +
                                "• Tus operaciones requieren autenticación JWT.\n" +
                                "• En caso de pérdida o robo, cambia tu contraseña.",
                                fontSize = 12.sp,
                                color = Color(0xFF37474F)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TarjetaBancaria(cuenta: Cuenta, titular: String) {
    val clipboard = LocalClipboardManager.current
    // Colores según tipo de cuenta
    val (colorIni, colorFin) = when (cuenta.tipo_cuenta.lowercase()) {
        "ahorro"    -> Pair(Color(0xFF1A237E), Color(0xFF3949AB))    // Azul profundo
        "corriente" -> Pair(Color(0xFF004D40), Color(0xFF00897B))    // Verde corporativo
        else        -> Pair(BankBlueDark, BankBlue)
    }
    val numeroFormateado = formatearNumeroTarjeta(cuenta.numero_cuenta)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(colorIni, colorFin)))
                .padding(20.dp)
        ) {
            // Logo del banco - esquina superior izquierda
            Column {
                Text("🏦", fontSize = 24.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    "BANCO PATITO",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.5.sp
                )
            }

            // Tipo de tarjeta - esquina superior derecha
            Text(
                text = cuenta.tipo_cuenta.uppercase(),
                color = BankGold,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 1.sp,
                modifier = Modifier.align(Alignment.TopEnd)
            )

            // Chip y número (centro)
            Column(
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Chip simulado
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 26.dp)
                        .background(BankGold, RoundedCornerShape(4.dp))
                        .padding(2.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFD4A017), RoundedCornerShape(2.dp)))
                }
                Spacer(Modifier.height(8.dp))
                // Número de tarjeta clickeable para copiar
                Text(
                    text = numeroFormateado,
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    letterSpacing = 2.sp,
                    modifier = Modifier
                        .padding(top = 4.dp)
                )
            }

            // Footer: titular y saldo
            Row(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        "TITULAR",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 9.sp,
                        letterSpacing = 1.sp
                    )
                    Text(
                        titular.uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 0.5.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("SALDO", color = Color.White.copy(alpha = 0.7f), fontSize = 9.sp, letterSpacing = 1.sp)
                    Text(
                        formatMoney(cuenta.saldo),
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }

    // Botón debajo de la tarjeta para copiar número
    OutlinedButton(
        onClick = {
            clipboard.setText(AnnotatedString(cuenta.numero_cuenta))
        },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text("Copiar número de cuenta", fontSize = 12.sp)
    }
}

/**
 * Formatea el número de cuenta como una tarjeta: XXXX XXXX XX
 * Si tiene menos de 10 dígitos lo deja como está.
 */
private fun formatearNumeroTarjeta(numero: String): String {
    if (numero.length < 8) return numero
    return numero.chunked(4).joinToString(" ")
}
