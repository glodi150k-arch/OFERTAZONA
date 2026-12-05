package com.ofertazona.app

/**
 * Configuração do servidor online (Firebase). Preencha as 2 linhas abaixo
 * seguindo o passo a passo do LEIA-ME.md (leva ~5 minutos, é grátis).
 */
object Cfg {
    const val PROJECT_ID = "ofertazona"
    const val API_KEY = "AIzaSyAp3uyWqiY-cx78oiB6PxSjYoRVJGmgCvI"

    /** E-mail do usuário ADM criado no Firebase (a senha dele é o "código" do ADM). */
    const val ADMIN_EMAIL = "admin@ofertazona.app"

    val configured: Boolean
        get() = !PROJECT_ID.startsWith("COLE_AQUI") && !API_KEY.startsWith("COLE_AQUI")
}
