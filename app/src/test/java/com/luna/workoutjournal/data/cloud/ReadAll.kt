package com.luna.workoutjournal.data.cloud

/** Every document there is, as [DocumentReader.read] gives each. */
suspend fun DocumentReader.readAll(): List<CloudDocument> = items().map { it.toDocument() }
