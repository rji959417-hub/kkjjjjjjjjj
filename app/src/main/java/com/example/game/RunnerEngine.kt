package com.example.game

import com.example.data.model.GameLevel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class ObstacleKind {
    HURDLE_LOW,
    BARRIER_TALL,
    OVERHEAD_BEAM,
    MOVING_DRONE,
    SPRING_PAD
}

enum class CollectibleKind {
    ENERGY_ORB,
    SHIELD_CORE
}

enum class LandmarkKind {
    NEON_TOWER,
    METRO_PYLON,
    ARCH_GATE
}

data class MapLandmark(
    val id: Int,
    val kind: LandmarkKind,
    val worldZ: Float,
    val side: Int, // -1 = left of road, +1 = right of road
    val width: Float,
    val height: Float,
    val depth: Float
)

data class WorldObstacle(
    val id: Int,
    val kind: ObstacleKind,
    val worldZ: Float,
    val lane: Int, // -1, 0, +1
    val laneSpan: Int = 1, // 1..3 lanes wide starting at lane (or centered if 3)
    val baseY: Float = 0f,
    val height: Float,
    val depth: Float = 0.85f,
    val swayAmplitude: Float = 0f,
    val swaySpeed: Float = 0f,
    val phaseOffset: Float = 0f,
    var clearedAwarded: Boolean = false,
    var hitConsumed: Boolean = false
) {
    fun centerX(timeSec: Float, laneSpacing: Float): Float {
        val baseCenter = if (laneSpan >= 3) {
            0f
        } else {
            (lane + (laneSpan - 1) * 0.5f) * laneSpacing
        }
        return if (swayAmplitude == 0f) baseCenter else baseCenter + sin(timeSec * swaySpeed + phaseOffset) * swayAmplitude
    }

    fun halfWidth(laneSpacing: Float): Float {
        return when {
            laneSpan >= 3 -> laneSpacing * 1.48f
            laneSpan == 2 -> laneSpacing * 0.96f
            else -> laneSpacing * 0.42f
        }
    }
}

data class WorldCollectible(
    val id: Int,
    val kind: CollectibleKind,
    val worldZ: Float,
    val lane: Int,
    val heightY: Float,
    val radius: Float = 0.28f,
    var collected: Boolean = false
)

data class SparkParticle3D(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var life: Float,
    var maxLife: Float,
    var size: Float,
    var isAccent: Boolean = false
)

enum class GameStatus {
    READY,
    RUNNING,
    PAUSED,
    VICTORY,
    GAME_OVER
}

sealed interface EngineEvent {
    data class Jumped(val isDouble: Boolean) : EngineEvent
    data object LaneChanged : EngineEvent
    data object Slid : EngineEvent
    data object CollectedOrb : EngineEvent
    data object ActivatedTurbo : EngineEvent
    data object HitObstacle : EngineEvent
    data object StageCleared : EngineEvent
}

data class RunnerSnapshot(
    val status: GameStatus,
    val worldZ: Float,
    val distanceMeters: Int,
    val targetMeters: Int?,
    val score: Int,
    val combo: Int,
    val maxCombo: Int,
    val orbsCollected: Int,
    val hearts: Int,
    val maxHearts: Int,
    val hasShield: Boolean,
    val speed: Float,
    val targetLane: Int,
    val runnerX: Float,
    val runnerY: Float,
    val runnerVelocityY: Float,
    val laneBankTilt: Float,
    val isGrounded: Boolean,
    val isSliding: Boolean,
    val jumpsUsed: Int,
    val stridePhase: Float,
    val squashFactor: Float,
    val turboEnergy: Float,
    val isTurboActive: Boolean,
    val hitInvulnTimer: Float,
    val elapsedTimeSec: Float,
    val obstacles: List<WorldObstacle>,
    val collectibles: List<WorldCollectible>,
    val landmarks: List<MapLandmark>,
    val particles: List<SparkParticle3D>,
    val finishLineWorldZ: Float?,
    val starsEarned: Int
)

class RunnerEngine(private val level: GameLevel) {
    companion object {
        const val LANE_SPACING = 1.55f
        const val TRACK_HALF_WIDTH = 2.55f
        const val RUNNER_Z_OFFSET = 3.6f // Distance ahead of camera
        const val DRAW_DISTANCE_Z = 66f

        const val GRAVITY = 26.5f
        const val JUMP_VELOCITY = 10.6f
        const val DOUBLE_JUMP_VELOCITY = 9.5f
        const val SPRING_VELOCITY = 14.2f
        const val SLIDE_DURATION = 0.62f
        const val TURBO_DURATION = 2.2f
        const val HIT_INVULN_DURATION = 1.25f

        const val STAND_HEIGHT = 1.65f
        const val SLIDE_HEIGHT = 0.72f
        const val RUNNER_HALF_WIDTH = 0.34f

        // Converts existing GameLevel pixel speeds (420..880) into crisp 3D m/s speeds (12..25 m/s)
        fun to3dSpeed(pixelSpeed: Float): Float = pixelSpeed / 34f

        // Smooth 3D map curvature and gentle hill elevation at world Z
        fun mapCurveX(worldZ: Float): Float =
            sin(worldZ * 0.042f) * 2.4f + sin(worldZ * 0.017f) * 1.5f

        fun mapHillY(worldZ: Float): Float =
            sin(worldZ * 0.055f) * 0.55f
    }

    private var status: GameStatus = GameStatus.RUNNING
    private var worldZ: Float = 0f
    private var speed: Float = to3dSpeed(level.baseSpeed)
    private var elapsedSec: Float = 0f

    private var targetLane: Int = 0 // -1, 0, +1
    private var runnerX: Float = 0f
    private var laneBankTilt: Float = 0f
    private var elevationY: Float = 0f
    private var velocityY: Float = 0f
    private var isGrounded: Boolean = true
    private var jumpsUsed: Int = 0
    private var coyoteTimer: Float = 0f
    private var jumpBufferTimer: Float = 0f
    private var slideTimer: Float = 0f
    private var isSlideHeld: Boolean = false
    private var stridePhase: Float = 0f
    private var squashFactor: Float = 1f

    private var scoreAccumulator: Float = 0f
    private var bonusScore: Int = 0
    private var combo: Int = 0
    private var maxCombo: Int = 0
    private var orbsCollected: Int = 0
    private var hearts: Int = 3
    private val maxHearts: Int = 3
    private var hasShield: Boolean = false
    private var turboEnergy: Float = 25f
    private var turboTimer: Float = 0f
    private var hitInvulnTimer: Float = 0f

    private var nextEntityId: Int = 1
    private var generatedUntilZ: Float = 18f
    private var landmarksUntilZ: Float = 6f
    private val finishWorldZ: Float? = level.targetMeters?.toFloat()

    private val obstacles = mutableListOf<WorldObstacle>()
    private val collectibles = mutableListOf<WorldCollectible>()
    private val landmarks = mutableListOf<MapLandmark>()
    private val particles = mutableListOf<SparkParticle3D>()

    private val rng = Random((level.id.hashCode() * 31) + 91)
    private var chunkCounter = 0

    init {
        generateAhead(DRAW_DISTANCE_Z + 18f)
    }

    fun setPaused(paused: Boolean) {
        if (status == GameStatus.VICTORY || status == GameStatus.GAME_OVER) return
        status = if (paused) GameStatus.PAUSED else GameStatus.RUNNING
    }

    fun requestMoveLane(delta: Int, events: MutableList<EngineEvent>) {
        if (status != GameStatus.RUNNING) return
        val next = (targetLane + delta).coerceIn(-1, 1)
        if (next != targetLane) {
            targetLane = next
            events.add(EngineEvent.LaneChanged)
            spawnBurst(runnerX, elevationY + 0.25f, worldZ + RUNNER_Z_OFFSET, count = 4, isAccent = false)
        }
    }

    fun requestJump(events: MutableList<EngineEvent>) {
        if (status != GameStatus.RUNNING) return
        jumpBufferTimer = 0.13f
        tryConsumeJump(events)
    }

    fun requestSlideTap(events: MutableList<EngineEvent>) {
        if (status != GameStatus.RUNNING) return
        if (slideTimer <= 0.1f) {
            events.add(EngineEvent.Slid)
        }
        slideTimer = SLIDE_DURATION
        if (!isGrounded && velocityY > -7f) {
            velocityY = -10.5f
        }
    }

    fun setSlideHeld(held: Boolean, events: MutableList<EngineEvent>) {
        isSlideHeld = held
        if (held && status == GameStatus.RUNNING) {
            if (slideTimer <= 0.05f) {
                events.add(EngineEvent.Slid)
            }
            slideTimer = max(slideTimer, 0.22f)
            if (!isGrounded && velocityY > -7f) {
                velocityY = -10.5f
            }
        }
    }

    fun requestTurbo(events: MutableList<EngineEvent>) {
        if (status != GameStatus.RUNNING) return
        if (turboEnergy >= 100f && turboTimer <= 0f) {
            turboEnergy = 0f
            turboTimer = TURBO_DURATION
            events.add(EngineEvent.ActivatedTurbo)
            spawnBurst(runnerX, elevationY + 0.8f, worldZ + RUNNER_Z_OFFSET, count = 14, isAccent = true)
        }
    }

    private fun tryConsumeJump(events: MutableList<EngineEvent>) {
        if (jumpBufferTimer <= 0f) return
        val canGroundJump = isGrounded || coyoteTimer > 0f
        if (canGroundJump) {
            isGrounded = false
            coyoteTimer = 0f
            jumpBufferTimer = 0f
            slideTimer = 0f
            isSlideHeld = false
            jumpsUsed = 1
            velocityY = JUMP_VELOCITY
            squashFactor = 1.18f
            events.add(EngineEvent.Jumped(isDouble = false))
            spawnBurst(runnerX, 0.1f, worldZ + RUNNER_Z_OFFSET, count = 5, isAccent = false)
        } else if (jumpsUsed < 2) {
            jumpBufferTimer = 0f
            slideTimer = 0f
            jumpsUsed = 2
            velocityY = DOUBLE_JUMP_VELOCITY
            squashFactor = 1.14f
            events.add(EngineEvent.Jumped(isDouble = true))
            spawnBurst(runnerX, elevationY + 0.2f, worldZ + RUNNER_Z_OFFSET, count = 8, isAccent = true)
        }
    }

    fun step(rawDt: Float): Pair<RunnerSnapshot, List<EngineEvent>> {
        val events = mutableListOf<EngineEvent>()
        if (status != GameStatus.RUNNING) {
            return snapshot() to events
        }

        val dt = rawDt.coerceIn(0.001f, 0.035f)
        elapsedSec += dt

        if (coyoteTimer > 0f) coyoteTimer = max(0f, coyoteTimer - dt)
        if (jumpBufferTimer > 0f) jumpBufferTimer = max(0f, jumpBufferTimer - dt)
        if (hitInvulnTimer > 0f) hitInvulnTimer = max(0f, hitInvulnTimer - dt)
        if (turboTimer > 0f) turboTimer = max(0f, turboTimer - dt)

        if (isSlideHeld && slideTimer < 0.18f) {
            slideTimer = 0.18f
        } else if (slideTimer > 0f) {
            slideTimer = max(0f, slideTimer - dt)
        }

        // Smooth speed progression
        val progressRatio = if (finishWorldZ != null && finishWorldZ > 0f) {
            (worldZ / finishWorldZ).coerceIn(0f, 1f)
        } else {
            (worldZ / 2200f).coerceIn(0f, 1f)
        }
        val minSpd = to3dSpeed(level.baseSpeed)
        val maxSpd = to3dSpeed(level.maxSpeed)
        val baseTargetSpeed = minSpd + (maxSpd - minSpd) * progressRatio
        val activeTargetSpeed = if (turboTimer > 0f) baseTargetSpeed * 1.45f else baseTargetSpeed
        speed += (activeTargetSpeed - speed) * min(1f, dt * 4.5f)

        // Advance forward along 3D map
        val dz = speed * dt
        worldZ += dz
        scoreAccumulator += dz * (10f + min(combo, 20) * 0.5f)

        // Smooth lane glide + lean tilt
        val desiredX = targetLane * LANE_SPACING
        val diffX = desiredX - runnerX
        runnerX += diffX * min(1f, dt * 15f)
        laneBankTilt = (diffX / LANE_SPACING).coerceIn(-1f, 1f)

        // Vertical jump physics
        if (!isGrounded) {
            val prevY = elevationY
            velocityY -= GRAVITY * dt
            elevationY += velocityY * dt
            if (elevationY <= 0f) {
                elevationY = 0f
                velocityY = 0f
                isGrounded = true
                jumpsUsed = 0
                coyoteTimer = 0f
                if (prevY > 0.45f) {
                    squashFactor = 0.80f
                    spawnBurst(runnerX, 0.08f, worldZ + RUNNER_Z_OFFSET, count = 5, isAccent = false)
                }
                tryConsumeJump(events)
            }
        } else {
            coyoteTimer = 0.09f
            if (slideTimer <= 0f) {
                val prevSin = sin(stridePhase)
                stridePhase += speed * 0.92f * dt
                val currSin = sin(stridePhase)
                if ((prevSin < 0f && currSin >= 0f) || (prevSin > 0f && currSin <= 0f)) {
                    spawnBurst(runnerX, 0.05f, worldZ + RUNNER_Z_OFFSET - 0.1f, count = 2, isAccent = false)
                }
            } else if (rng.nextFloat() < dt * 26f) {
                spawnBurst(runnerX, 0.1f, worldZ + RUNNER_Z_OFFSET - 0.2f, count = 1, isAccent = true)
            }
        }

        squashFactor += (1f - squashFactor) * min(1f, dt * 11f)

        if (turboTimer > 0f && rng.nextFloat() < dt * 42f) {
            spawnBurst(runnerX + (rng.nextFloat() - 0.5f) * 0.5f, elevationY + 0.7f, worldZ + RUNNER_Z_OFFSET - 0.3f, count = 1, isAccent = true)
        }

        // Update 3D particles
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.life -= dt
            if (p.life <= 0f) {
                pIter.remove()
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.z += p.vz * dt
                p.vy -= 5.5f * dt
            }
        }

        // Generate upcoming 3D map chunks & landmarks
        generateAhead(worldZ + DRAW_DISTANCE_Z + 18f)

        val runnerWorldZ = worldZ + RUNNER_Z_OFFSET
        val isCurrentlySliding = isGrounded && slideTimer > 0f
        val rHeight = if (isCurrentlySliding) SLIDE_HEIGHT else STAND_HEIGHT
        val rBottom = elevationY
        val rTop = elevationY + rHeight

        // Collectibles collision
        for (c in collectibles) {
            if (c.collected) continue
            val cx = c.lane * LANE_SPACING
            val dx = abs(runnerX - cx)
            val dzDist = abs(runnerWorldZ - c.worldZ)
            val overlapsY = rTop >= (c.heightY - c.radius - 0.25f) && rBottom <= (c.heightY + c.radius + 0.25f)
            if (dx <= RUNNER_HALF_WIDTH + c.radius + 0.22f && dzDist <= 0.75f && overlapsY) {
                c.collected = true
                when (c.kind) {
                    CollectibleKind.ENERGY_ORB -> {
                        orbsCollected += 1
                        combo += 1
                        if (combo > maxCombo) maxCombo = combo
                        bonusScore += 35 + min(combo, 15) * 5
                        turboEnergy = min(100f, turboEnergy + 14f)
                    }
                    CollectibleKind.SHIELD_CORE -> {
                        hasShield = true
                        bonusScore += 100
                        combo += 2
                        if (combo > maxCombo) maxCombo = combo
                    }
                }
                events.add(EngineEvent.CollectedOrb)
                spawnBurst(cx, c.heightY, c.worldZ, count = 7, isAccent = true)
            }
        }

        // Obstacles collision
        for (obs in obstacles) {
            if (!obs.clearedAwarded && obs.worldZ + obs.depth * 0.5f < runnerWorldZ - 0.45f) {
                obs.clearedAwarded = true
                if (!obs.hitConsumed && obs.kind != ObstacleKind.SPRING_PAD) {
                    combo += 1
                    if (combo > maxCombo) maxCombo = combo
                    bonusScore += 45
                    turboEnergy = min(100f, turboEnergy + 6f)
                }
            }

            if (obs.hitConsumed) continue

            val oCenterX = obs.centerX(elapsedSec, LANE_SPACING)
            val oHalfW = obs.halfWidth(LANE_SPACING)
            val overlapsX = abs(runnerX - oCenterX) <= (RUNNER_HALF_WIDTH + oHalfW - 0.08f)
            val overlapsZ = abs(runnerWorldZ - obs.worldZ) <= (obs.depth * 0.5f + 0.28f)
            val overlapsY = rTop >= (obs.baseY + 0.05f) && rBottom <= (obs.baseY + obs.height - 0.05f)

            if (overlapsX && overlapsZ && overlapsY) {
                if (obs.kind == ObstacleKind.SPRING_PAD) {
                    obs.hitConsumed = true
                    isGrounded = false
                    elevationY = max(elevationY, 0.3f)
                    velocityY = SPRING_VELOCITY
                    jumpsUsed = 1
                    slideTimer = 0f
                    squashFactor = 1.24f
                    bonusScore += 80
                    events.add(EngineEvent.Jumped(isDouble = true))
                    spawnBurst(oCenterX, 0.35f, obs.worldZ, count = 10, isAccent = true)
                } else if (turboTimer > 0f) {
                    obs.hitConsumed = true
                    obs.clearedAwarded = true
                    bonusScore += 150
                    combo += 2
                    if (combo > maxCombo) maxCombo = combo
                    spawnBurst(oCenterX, obs.baseY + obs.height * 0.5f, obs.worldZ, count = 12, isAccent = true)
                } else if (hitInvulnTimer <= 0f) {
                    obs.hitConsumed = true
                    if (hasShield) {
                        hasShield = false
                        hitInvulnTimer = HIT_INVULN_DURATION * 0.7f
                        events.add(EngineEvent.HitObstacle)
                        spawnBurst(runnerX, elevationY + 0.8f, runnerWorldZ, count = 10, isAccent = true)
                    } else {
                        hearts = max(0, hearts - 1)
                        combo = 0
                        speed *= 0.76f
                        hitInvulnTimer = HIT_INVULN_DURATION
                        events.add(EngineEvent.HitObstacle)
                        spawnBurst(runnerX, elevationY + 0.8f, runnerWorldZ, count = 10, isAccent = false)
                        if (hearts <= 0) {
                            status = GameStatus.GAME_OVER
                            break
                        }
                    }
                }
            }
        }

        // Cull entities passed behind camera
        obstacles.removeAll { it.worldZ < worldZ - 3f }
        collectibles.removeAll { it.collected || it.worldZ < worldZ - 3f }
        landmarks.removeAll { it.worldZ + it.depth < worldZ - 4f }

        // Victory check for Stages 1..5
        if (status == GameStatus.RUNNING && finishWorldZ != null && runnerWorldZ >= finishWorldZ) {
            bonusScore += hearts * 250
            status = GameStatus.VICTORY
            events.add(EngineEvent.StageCleared)
        }

        return snapshot() to events
    }

    private fun generateAhead(limitWorldZ: Float) {
        // Generate roadside 3D map scenery
        while (landmarksUntilZ < limitWorldZ) {
            val stageNum = level.number ?: 6
            val kind = when (stageNum) {
                2 -> LandmarkKind.METRO_PYLON
                3, 5 -> if (rng.nextFloat() < 0.25f) LandmarkKind.ARCH_GATE else LandmarkKind.NEON_TOWER
                else -> LandmarkKind.NEON_TOWER
            }
            if (kind == LandmarkKind.ARCH_GATE) {
                landmarks.add(
                    MapLandmark(
                        id = nextEntityId++,
                        kind = LandmarkKind.ARCH_GATE,
                        worldZ = landmarksUntilZ,
                        side = 0,
                        width = TRACK_HALF_WIDTH * 2f + 1.2f,
                        height = 6.2f,
                        depth = 1.4f
                    )
                )
            } else {
                for (side in listOf(-1, 1)) {
                    landmarks.add(
                        MapLandmark(
                            id = nextEntityId++,
                            kind = kind,
                            worldZ = landmarksUntilZ + rng.nextFloat() * 1.5f,
                            side = side,
                            width = 2.4f + rng.nextFloat() * 1.6f,
                            height = 5.5f + rng.nextFloat() * 8.5f,
                            depth = 3.2f + rng.nextFloat() * 2.4f
                        )
                    )
                }
            }
            landmarksUntilZ += 8.5f
        }

        // Generate 3-lane obstacle patterns
        val stopBefore = finishWorldZ?.let { it - 12f } ?: Float.MAX_VALUE
        while (generatedUntilZ < limitWorldZ && generatedUntilZ < stopBefore) {
            val patternDepth = spawnPatternChunk(generatedUntilZ)
            val baseGap = when (level.number) {
                1 -> 13.5f
                2 -> 12.2f
                3 -> 11.2f
                4 -> 10.4f
                5 -> 9.6f
                else -> (12.0f - (worldZ / 450f) * 2.5f).coerceAtLeast(8.8f)
            }
            generatedUntilZ += patternDepth + baseGap + rng.nextFloat() * 2.6f
        }
    }

    private fun spawnPatternChunk(startZ: Float): Float {
        chunkCounter += 1
        val stage = level.number ?: 6
        val pick = when (stage) {
            1 -> chunkCounter % 4
            2 -> chunkCounter % 5
            3 -> chunkCounter % 6
            else -> rng.nextInt(0, 7)
        }

        return when (pick) {
            0 -> {
                // Single or 2-lane Hurdle + orb line on jump or open lane
                val lane = rng.nextInt(-1, 2)
                obstacles.add(
                    WorldObstacle(
                        id = nextEntityId++,
                        kind = ObstacleKind.HURDLE_LOW,
                        worldZ = startZ,
                        lane = lane,
                        laneSpan = 1,
                        baseY = 0f,
                        height = 1.05f
                    )
                )
                spawnOrbArc(startZ, lane, baseH = 1.85f, count = 3, spacingZ = 1.6f)
                2.5f
            }
            1 -> {
                // Overhead laser gate across 2 lanes (Slide under OR dodge to open lane!)
                if (stage >= 2) {
                    val startLane = if (rng.nextBoolean()) -1 else 0
                    obstacles.add(
                        WorldObstacle(
                            id = nextEntityId++,
                            kind = ObstacleKind.OVERHEAD_BEAM,
                            worldZ = startZ,
                            lane = startLane,
                            laneSpan = 2,
                            baseY = 1.02f,
                            height = 1.35f,
                            depth = 1.1f
                        )
                    )
                    spawnOrbLine(startZ - 1.4f, startLane, heightY = 0.45f, count = 3, spacingZ = 1.6f)
                    3.2f
                } else {
                    val laneA = -1 + (chunkCounter % 2)
                    obstacles.add(WorldObstacle(nextEntityId++, ObstacleKind.HURDLE_LOW, startZ, laneA, 1, 0f, 1.05f))
                    obstacles.add(WorldObstacle(nextEntityId++, ObstacleKind.HURDLE_LOW, startZ + 6.5f, laneA + 1, 1, 0f, 1.05f))
                    7.5f
                }
            }
            2 -> {
                // Tall Barriers blocking 2 lanes, leaving 1 clear path + orb line!
                val openLane = rng.nextInt(-1, 2)
                for (l in -1..1) {
                    if (l != openLane) {
                        obstacles.add(
                            WorldObstacle(
                                id = nextEntityId++,
                                kind = ObstacleKind.BARRIER_TALL,
                                worldZ = startZ,
                                lane = l,
                                laneSpan = 1,
                                baseY = 0f,
                                height = 2.15f,
                                depth = 1.2f
                            )
                        )
                    }
                }
                spawnOrbLine(startZ - 1.5f, openLane, heightY = 0.55f, count = 3, spacingZ = 1.7f)
                3.0f
            }
            3 -> {
                // Spring Pad on a random lane launching over a full-track barrier!
                val padLane = rng.nextInt(-1, 2)
                obstacles.add(
                    WorldObstacle(
                        id = nextEntityId++,
                        kind = ObstacleKind.SPRING_PAD,
                        worldZ = startZ,
                        lane = padLane,
                        laneSpan = 1,
                        baseY = 0f,
                        height = 0.38f,
                        depth = 1.4f
                    )
                )
                spawnOrbArc(startZ + 4.8f, padLane, baseH = 3.2f, count = 4, spacingZ = 1.7f)
                if (rng.nextFloat() < 0.30f) {
                    collectibles.add(WorldCollectible(nextEntityId++, CollectibleKind.SHIELD_CORE, startZ + 7.5f, padLane, 3.6f))
                }
                7.5f
            }
            4 -> {
                // Full-width low hurdle -> Overhead beam rhythm combo!
                obstacles.add(WorldObstacle(nextEntityId++, ObstacleKind.HURDLE_LOW, startZ, -1, laneSpan = 3, baseY = 0f, height = 1.02f))
                obstacles.add(WorldObstacle(nextEntityId++, ObstacleKind.OVERHEAD_BEAM, startZ + 7.8f, -1, laneSpan = 3, baseY = 1.02f, height = 1.35f))
                spawnOrbLine(startZ + 6.4f, 0, heightY = 0.45f, count = 3, spacingZ = 1.6f)
                9.2f
            }
            5 -> {
                // Sweeping Patrol Drone moving laterally across the track!
                obstacles.add(
                    WorldObstacle(
                        id = nextEntityId++,
                        kind = ObstacleKind.MOVING_DRONE,
                        worldZ = startZ,
                        lane = 0,
                        laneSpan = 1,
                        baseY = 0.95f,
                        height = 0.9f,
                        depth = 0.9f,
                        swayAmplitude = LANE_SPACING * 1.05f,
                        swaySpeed = 2.6f,
                        phaseOffset = rng.nextFloat() * PI.toFloat() * 2f
                    )
                )
                spawnOrbLine(startZ - 1.5f, 0, heightY = 0.48f, count = 2, spacingZ = 1.6f)
                3.0f
            }
            else -> {
                // Slalom Double Barriers + Slide Beam
                val open1 = -1 + (chunkCounter % 3)
                for (l in -1..1) {
                    if (l != open1) {
                        obstacles.add(WorldObstacle(nextEntityId++, ObstacleKind.BARRIER_TALL, startZ, l, 1, 0f, 2.15f))
                    }
                }
                obstacles.add(WorldObstacle(nextEntityId++, ObstacleKind.OVERHEAD_BEAM, startZ + 7.4f, -1, laneSpan = 3, baseY = 1.02f, height = 1.35f))
                spawnOrbLine(startZ + 6.0f, open1, heightY = 0.45f, count = 3, spacingZ = 1.6f)
                9.0f
            }
        }
    }

    private fun spawnOrbArc(centerZ: Float, lane: Int, baseH: Float, count: Int, spacingZ: Float) {
        val mid = (count - 1) / 2f
        for (i in 0 until count) {
            val offsetZ = (i - mid) * spacingZ
            val normalized = if (mid > 0f) abs(i - mid) / mid else 0f
            val h = baseH + (1f - normalized * normalized) * 0.75f
            collectibles.add(WorldCollectible(nextEntityId++, CollectibleKind.ENERGY_ORB, centerZ + offsetZ, lane, h))
        }
    }

    private fun spawnOrbLine(startZ: Float, lane: Int, heightY: Float, count: Int, spacingZ: Float) {
        for (i in 0 until count) {
            collectibles.add(WorldCollectible(nextEntityId++, CollectibleKind.ENERGY_ORB, startZ + i * spacingZ, lane, heightY))
        }
    }

    private fun spawnBurst(wx: Float, wy: Float, wz: Float, count: Int, isAccent: Boolean) {
        for (i in 0 until count) {
            particles.add(
                SparkParticle3D(
                    x = wx + (rng.nextFloat() - 0.5f) * 0.35f,
                    y = wy + rng.nextFloat() * 0.25f,
                    z = wz + (rng.nextFloat() - 0.5f) * 0.25f,
                    vx = (rng.nextFloat() - 0.5f) * 3.2f,
                    vy = rng.nextFloat() * 3.5f + 0.8f,
                    vz = (rng.nextFloat() - 0.5f) * 2.4f,
                    life = 0.32f + rng.nextFloat() * 0.22f,
                    maxLife = 0.54f,
                    size = 0.09f + rng.nextFloat() * 0.08f,
                    isAccent = isAccent
                )
            )
        }
    }

    fun snapshot(): RunnerSnapshot {
        val distanceMeters = worldZ.toInt()
        val totalScore = scoreAccumulator.toInt() + bonusScore
        val stars = when {
            status == GameStatus.VICTORY -> {
                when {
                    totalScore >= level.starScore3Threshold && hearts >= 2 -> 3
                    totalScore >= level.starScore2Threshold || hearts >= 2 -> 2
                    else -> 1
                }
            }
            level.targetMeters == null -> {
                when {
                    totalScore >= level.starScore3Threshold -> 3
                    totalScore >= level.starScore2Threshold -> 2
                    totalScore >= 1000 -> 1
                    else -> 0
                }
            }
            else -> 0
        }

        return RunnerSnapshot(
            status = status,
            worldZ = worldZ,
            distanceMeters = distanceMeters,
            targetMeters = level.targetMeters,
            score = totalScore,
            combo = combo,
            maxCombo = maxCombo,
            orbsCollected = orbsCollected,
            hearts = hearts,
            maxHearts = maxHearts,
            hasShield = hasShield,
            speed = speed,
            targetLane = targetLane,
            runnerX = runnerX,
            runnerY = elevationY,
            runnerVelocityY = velocityY,
            laneBankTilt = laneBankTilt,
            isGrounded = isGrounded,
            isSliding = isGrounded && slideTimer > 0f,
            jumpsUsed = jumpsUsed,
            stridePhase = stridePhase,
            squashFactor = squashFactor,
            turboEnergy = turboEnergy,
            isTurboActive = turboTimer > 0f,
            hitInvulnTimer = hitInvulnTimer,
            elapsedTimeSec = elapsedSec,
            obstacles = obstacles.toList(),
            collectibles = collectibles.toList(),
            landmarks = landmarks.toList(),
            particles = particles.toList(),
            finishLineWorldZ = finishWorldZ,
            starsEarned = stars
        )
    }
}
