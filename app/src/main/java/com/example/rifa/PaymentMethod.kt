package com.example.rifa

enum class PaymentMethod(val label: String) {
    BANCOLOMBIA("Bancolombia"),
    NEQUI("Nequi"),
    EFECTIVO("Efectivo")
}

const val TICKET_PRICE = 20_000