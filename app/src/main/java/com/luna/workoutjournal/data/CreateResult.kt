package com.luna.workoutjournal.data

import com.luna.workoutjournal.domain.NameCheck

/** What came of creating a playlist or an exercise. */
sealed interface CreateResult {
    data class Created(val id: String) : CreateResult

    /** [problem] is never [NameCheck.Ok]. */
    data class Refused(val problem: NameCheck) : CreateResult
}
