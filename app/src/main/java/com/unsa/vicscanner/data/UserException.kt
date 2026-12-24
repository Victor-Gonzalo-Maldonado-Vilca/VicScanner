package com.unsa.vicscanner.data

/** Fallo cuyo mensaje está escrito para el usuario; los demás se resumen sin detalles técnicos. */
class UserException(message: String) : IllegalArgumentException(message)
