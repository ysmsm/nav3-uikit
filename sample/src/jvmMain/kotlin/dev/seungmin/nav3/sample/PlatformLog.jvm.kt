package dev.seungmin.nav3.sample

actual fun platformLog(message: String) {
    println(message)
}

actual fun launchFlag(name: String): String? = System.getenv(name)
