package com.luna.workoutjournal.ui.account

import com.luna.workoutjournal.data.cloud.AccountError

private const val PASSWORD_MINIMUM = 8

private val emailShape = Regex("""\S+@\S+\.\S+""")

enum class EmailError { EMPTY, INVALID, IN_USE }

enum class PasswordError { EMPTY, SHORT, EASY }

/** What goes above the main button. */
enum class FormError { WRONG_CREDENTIALS, TOO_MANY_TRIES, OFFLINE, GOOGLE, OTHER }

/** Spaces around the email don't count. */
internal fun checkEmail(email: String): EmailError? {
    val trimmed = email.trim()
    return when {
        trimmed.isEmpty() -> EmailError.EMPTY
        !emailShape.matches(trimmed) -> EmailError.INVALID
        else -> null
    }
}

/** Only a new password has a length to meet: the server says whether an old one is right. */
internal fun checkPassword(password: String, page: AccountPage): PasswordError? = when (page) {
    AccountPage.LOG_IN -> PasswordError.EMPTY.takeIf { password.isEmpty() }

    AccountPage.CREATE_ACCOUNT ->
        PasswordError.SHORT.takeIf { password.length < PASSWORD_MINIMUM }
}

/** The two errors that belong under a field show there instead. */
internal fun formError(error: AccountError) = when (error) {
    AccountError.WRONG_CREDENTIALS -> FormError.WRONG_CREDENTIALS
    AccountError.TOO_MANY_TRIES -> FormError.TOO_MANY_TRIES
    AccountError.OFFLINE -> FormError.OFFLINE
    AccountError.GOOGLE -> FormError.GOOGLE
    AccountError.EMAIL_IN_USE, AccountError.EASY_PASSWORD, AccountError.OTHER -> FormError.OTHER
}
