package com.luna.workoutjournal.ui.account

/**
 * Where the content of an account page starts: centered between the top of the screen
 * and [lineTop], where the bottom line starts, but never above [highest].
 */
internal fun accountTop(lineTop: Int, height: Int, highest: Int): Int =
    maxOf(highest, (lineTop - height) / 2)

/**
 * The height the content is centered by: the one it had with no error showing, so
 * that an error moves what is below it and nothing above.
 */
internal class RestingHeight {
    private var resting: Int? = null

    fun of(height: Int, errorShown: Boolean): Int {
        if (!errorShown) resting = height
        return resting ?: height
    }
}
