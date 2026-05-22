package com.cbd.bancopatitov1.util

/**
 * Constants — Configuración global de la aplicación.
 *
 * Centraliza valores que se usan en múltiples archivos para que un cambio
 * de entorno (emulador → celular físico → producción) se haga en UN solo lugar.
 */
object Constants {

    /**
     * BASE_URL — Dirección raíz de la API REST del backend PHP (XAMPP).
     *
     * Retrofit usa esta URL como prefijo para TODOS los endpoints de ApiService.
     * Ejemplo: BASE_URL + "login.php" = "https://172.20.10.3/practica-login/api/login.php"
     *
    
     */
    const val BASE_URL = "https://172.20.10.3/practica-login/api/"
}
