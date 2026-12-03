package com.example.rifa

/** "00".."99" calculados una sola vez: evita String.format (lento) cada vez que se dibuja una fila o una boleta. */
val NUMBER_LABELS: Array<String> = Array(100) { "%02d".format(it) }
