package com.sim1222.opennc

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform