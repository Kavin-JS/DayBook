package com.example.financeapp

enum class TransactionType { DEBIT, CREDIT }

/** A transaction as read from a statement, before categorisation / storage. */
data class ParsedRow(
    val date: Long,
    val description: String,
    val amount: Double,
    val type: TransactionType
)

/** Thrown for problems the user can understand and act on. */
class StatementException(message: String) : Exception(message)

/** Thrown when a PDF needs (or rejected) a password. */
class PasswordRequiredException(val wrongPassword: Boolean) : Exception()

/** Thrown when a backup password does not unlock the file. */
class WrongPasswordException : Exception()

/** Intent actions used by the launcher shortcuts. */
object Actions {
    const val ADD_PAYMENT = "com.example.financeapp.ADD_PAYMENT"
    const val IMPORT = "com.example.financeapp.IMPORT"
}
