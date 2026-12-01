package com.example

import com.example.data.model.GameLevels
import com.example.game.EngineEvent
import com.example.game.GameStatus
import com.example.game.RunnerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunnerEngineTest {
    @Test
    fun jumpAndDoubleJumpElevateRunnerAndLandSafely() {
        val engine = RunnerEngine(GameLevels.stages.first())
        val events = mutableListOf<EngineEvent>()

        engine.requestJump(events)
        assertTrue(events.any { it is EngineEvent.Jumped && !it.isDouble })

        repeat(8) { engine.step(0.016f) }
        val midAir = engine.snapshot()
        assertFalse(midAir.isGrounded)
        assertTrue(midAir.runnerY > 0.5f)

        events.clear()
        engine.requestJump(events)
        assertTrue(events.any { it is EngineEvent.Jumped && it.isDouble })
        assertEquals(2, engine.snapshot().jumpsUsed)

        repeat(120) { engine.step(0.016f) }
        val landed = engine.snapshot()
        assertTrue(landed.isGrounded)
        assertEquals(0, landed.jumpsUsed)
    }

    @Test
    fun laneSwitchingMovesBetweenLeftCenterRightLanes() {
        val engine = RunnerEngine(GameLevels.stages.first())
        val events = mutableListOf<EngineEvent>()

        engine.requestMoveLane(-1, events)
        repeat(20) { engine.step(0.016f) }
        assertEquals(-1, engine.snapshot().targetLane)
        assertTrue(engine.snapshot().runnerX < -1.0f)

        engine.requestMoveLane(1, events)
        engine.requestMoveLane(1, events)
        repeat(25) { engine.step(0.016f) }
        assertEquals(1, engine.snapshot().targetLane)
        assertTrue(engine.snapshot().runnerX > 1.0f)
    }

    @Test
    fun slideDropsHitboxAndExpiresCleanly() {
        val engine = RunnerEngine(GameLevels.stages[1])
        val events = mutableListOf<EngineEvent>()

        engine.requestSlideTap(events)
        engine.step(0.016f)
        assertTrue(engine.snapshot().isSliding)
        assertTrue(events.any { it is EngineEvent.Slid })

        repeat(45) { engine.step(0.016f) }
        assertFalse(engine.snapshot().isSliding)
    }

    @Test
    fun level1AdvancesAlong3DMapUntilCompletionOrFinish() {
        val level1 = GameLevels.stages.first()
        val engine = RunnerEngine(level1)
        val events = mutableListOf<EngineEvent>()

        var steps = 0
        while (engine.snapshot().status == GameStatus.RUNNING && steps < 4000) {
            if (steps % 45 == 0) {
                engine.requestJump(events)
            }
            engine.step(0.016f)
            steps++
        }

        val snap = engine.snapshot()
        assertTrue(snap.distanceMeters > 0)
        assertTrue(snap.status == GameStatus.VICTORY || snap.status == GameStatus.GAME_OVER)
    }
}
