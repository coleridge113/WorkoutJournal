package com.luna.workoutjournal.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RotationTest {
    private val push = RotationItem("1", "push")
    private val pull = RotationItem("2", "pull")
    private val legs = RotationItem("3", "legs")
    private val items = listOf(push, pull, legs)

    @Test
    fun `finishing what is next moves on`() {
        assertEquals("3", nextAfterFinish(items, "2", "pull"))
    }

    @Test
    fun `finishing out of order changes nothing`() {
        assertEquals("2", nextAfterFinish(items, "2", "legs"))
    }

    @Test
    fun `finishing a playlist outside the rotation changes nothing`() {
        assertEquals("2", nextAfterFinish(items, "2", "arms"))
    }

    @Test
    fun `a repeated playlist moves on from the item that is next`() {
        val repeated = listOf(push, pull, RotationItem("4", "push"), legs)

        assertEquals("2", nextAfterFinish(repeated, "1", "push"))
        assertEquals("3", nextAfterFinish(repeated, "4", "push"))
    }

    @Test
    fun `wraps to the first item`() {
        assertEquals("1", nextAfterFinish(items, "3", "legs"))
    }

    @Test
    fun `one item stays next`() {
        assertEquals("1", nextAfterFinish(listOf(push), "1", "push"))
    }

    @Test
    fun `an empty rotation has nothing next`() {
        assertNull(nextAfterFinish(emptyList(), null, "push"))
    }

    @Test
    fun `removing the next item makes the one after it next`() {
        assertEquals("3", nextAfterRemoving(items, "2", "2"))
        assertEquals("1", nextAfterRemoving(items, "3", "3"))
    }

    @Test
    fun `removing another item keeps what is next`() {
        assertEquals("2", nextAfterRemoving(items, "2", "1"))
    }

    @Test
    fun `removing the last item leaves nothing next`() {
        assertNull(nextAfterRemoving(listOf(push), "1", "1"))
    }

    @Test
    fun `removing the next playlist makes the one after it next`() {
        assertEquals("3", nextAfterRemovingPlaylist(items, "2", "pull"))
    }

    @Test
    fun `removing a playlist that isn't next keeps what is next`() {
        assertEquals("2", nextAfterRemovingPlaylist(items, "2", "push"))
    }

    @Test
    fun `removing a repeated playlist skips all its places`() {
        val repeated = listOf(push, RotationItem("4", "push"), pull, RotationItem("5", "push"))

        assertEquals("2", nextAfterRemovingPlaylist(repeated, "1", "push"))
        assertEquals("2", nextAfterRemovingPlaylist(repeated, "5", "push"))
    }

    @Test
    fun `removing the only playlist leaves nothing next`() {
        assertNull(nextAfterRemovingPlaylist(listOf(push), "1", "push"))
        assertNull(
            nextAfterRemovingPlaylist(listOf(push, RotationItem("4", "push")), "4", "push")
        )
    }

    @Test
    fun `removing the last playlist wraps to the first`() {
        assertEquals("1", nextAfterRemovingPlaylist(items, "3", "legs"))
    }
}
