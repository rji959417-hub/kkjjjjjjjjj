package com.example.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.data.model.GameLevel
import com.example.data.model.RunnerSkin
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private data class Camera3D(
    val camX: Float,
    val camY: Float,
    val worldZ: Float,
    val centerX: Float,
    val horizonY: Float,
    val projScale: Float
) {
    fun project(wx: Float, wy: Float, wz: Float): Offset? {
        val depth = wz - worldZ
        if (depth <= 0.45f) return null
        val curveX = RunnerEngine.mapCurveX(wz) - RunnerEngine.mapCurveX(worldZ + RunnerEngine.RUNNER_Z_OFFSET)
        val hillY = RunnerEngine.mapHillY(wz) - RunnerEngine.mapHillY(worldZ + RunnerEngine.RUNNER_Z_OFFSET)
        val invZ = projScale / depth
        val sx = centerX + (wx + curveX - camX) * invZ
        val sy = horizonY + (camY - (wy + hillY)) * invZ
        return Offset(sx, sy)
    }

    fun scaleAt(wz: Float): Float {
        val depth = (wz - worldZ).coerceAtLeast(0.45f)
        return projScale / depth
    }
}

private sealed class Renderable3D(val sortZ: Float) {
    class LandmarkItem(val landmark: MapLandmark) : Renderable3D(landmark.worldZ)
    class ObstacleItem(val obs: WorldObstacle) : Renderable3D(obs.worldZ)
    class CollectibleItem(val item: WorldCollectible) : Renderable3D(item.worldZ)
    class FinishGateItem(val wz: Float) : Renderable3D(wz)
    class RunnerItem : Renderable3D(0f) // assigned runnerWorldZ
    class ParticleItem(val p: SparkParticle3D) : Renderable3D(p.z)
}

@Composable
fun RunnerCanvas(
    snapshot: RunnerSnapshot,
    level: GameLevel,
    skin: RunnerSkin,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var dragX = 0f
                var dragY = 0f
                var triggered = false
                detectDragGestures(
                    onDragStart = {
                        dragX = 0f
                        dragY = 0f
                        triggered = false
                    },
                    onDrag = { _, dragAmount ->
                        dragX += dragAmount.x
                        dragY += dragAmount.y
                        if (!triggered) {
                            val threshold = 30f
                            if (abs(dragX) > abs(dragY) && abs(dragX) > threshold) {
                                triggered = true
                                if (dragX < 0f) onSwipeLeft() else onSwipeRight()
                            } else if (abs(dragY) >= abs(dragX) && abs(dragY) > threshold) {
                                triggered = true
                                if (dragY < 0f) onSwipeUp() else onSwipeDown()
                            }
                        }
                    }
                )
            }
    ) {
        val isLandscape = size.width > size.height
        val horizonY = size.height * if (isLandscape) 0.30f else 0.34f
        val projScale = min(size.width, size.height) * if (isLandscape) 1.05f else 0.92f
        val cam = Camera3D(
            camX = snapshot.runnerX * 0.42f,
            camY = 2.45f + snapshot.runnerY * 0.42f,
            worldZ = snapshot.worldZ,
            centerX = size.width * 0.5f,
            horizonY = horizonY,
            projScale = projScale
        )

        // 1. 3D Sky & Distant Horizon Glow
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(level.skyTop, level.skyBottom, Color(0xFF0A0E1B)),
                startY = 0f,
                endY = size.height
            ),
            size = size
        )

        // Horizon atmospheric glow behind vanishing point
        val horizonPointX = cam.centerX + (RunnerEngine.mapCurveX(snapshot.worldZ + RunnerEngine.DRAW_DISTANCE_Z) - RunnerEngine.mapCurveX(snapshot.worldZ + RunnerEngine.RUNNER_Z_OFFSET)) * (projScale / RunnerEngine.DRAW_DISTANCE_Z)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(level.trackAccent.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(horizonPointX, horizonY),
                radius = size.width * 0.45f
            ),
            radius = size.width * 0.45f,
            center = Offset(horizonPointX, horizonY)
        )

        // Distant wireframe city silhouette along horizon
        drawHorizonSilhouette(horizonY, level.trackAccent)

        // 2. Sweeping 3D Road & Lanes Map (segmented strips from far to near)
        draw3DRoadSurface(cam, snapshot, level)

        // 3. Speed lines when Turbo or high speed
        if (snapshot.isTurboActive || snapshot.speed > 18f) {
            drawPerspectiveSpeedLines(cam, snapshot.elapsedTimeSec, skin.secondaryColor)
        }

        // 4. Painter-Sort all 3D world entities back-to-front by Z
        val runnerWorldZ = snapshot.worldZ + RunnerEngine.RUNNER_Z_OFFSET
        val renderQueue = ArrayList<Pair<Float, Renderable3D>>(
            snapshot.landmarks.size + snapshot.obstacles.size + snapshot.collectibles.size + snapshot.particles.size + 2
        )

        for (lm in snapshot.landmarks) {
            if (lm.worldZ > snapshot.worldZ + 0.5f && lm.worldZ < snapshot.worldZ + RunnerEngine.DRAW_DISTANCE_Z) {
                renderQueue.add(lm.worldZ to Renderable3D.LandmarkItem(lm))
            }
        }
        snapshot.finishLineWorldZ?.let { fz ->
            if (fz > snapshot.worldZ + 0.5f && fz < snapshot.worldZ + RunnerEngine.DRAW_DISTANCE_Z) {
                renderQueue.add(fz to Renderable3D.FinishGateItem(fz))
            }
        }
        for (obs in snapshot.obstacles) {
            if (obs.worldZ > snapshot.worldZ + 0.5f && obs.worldZ < snapshot.worldZ + RunnerEngine.DRAW_DISTANCE_Z) {
                renderQueue.add(obs.worldZ to Renderable3D.ObstacleItem(obs))
            }
        }
        for (item in snapshot.collectibles) {
            if (!item.collected && item.worldZ > snapshot.worldZ + 0.5f && item.worldZ < snapshot.worldZ + RunnerEngine.DRAW_DISTANCE_Z) {
                renderQueue.add(item.worldZ to Renderable3D.CollectibleItem(item))
            }
        }
        for (p in snapshot.particles) {
            if (p.z > snapshot.worldZ + 0.5f) {
                renderQueue.add(p.z to Renderable3D.ParticleItem(p))
            }
        }
        renderQueue.add(runnerWorldZ to Renderable3D.RunnerItem())

        renderQueue.sortByDescending { it.first }

        for ((_, item) in renderQueue) {
            when (item) {
                is Renderable3D.LandmarkItem -> draw3DLandmark(cam, item.landmark, level)
                is Renderable3D.FinishGateItem -> draw3DFinishGate(cam, item.wz, level.trackAccent, snapshot.elapsedTimeSec)
                is Renderable3D.ObstacleItem -> draw3DObstacle(cam, item.obs, snapshot.elapsedTimeSec, level)
                is Renderable3D.CollectibleItem -> draw3DCollectible(cam, item.item, snapshot.elapsedTimeSec, skin.secondaryColor)
                is Renderable3D.ParticleItem -> draw3DParticle(cam, item.p, skin.secondaryColor)
                is Renderable3D.RunnerItem -> {
                    val blinkInvisible = snapshot.hitInvulnTimer > 0f && ((snapshot.hitInvulnTimer * 18f).toInt() % 2 == 1)
                    if (!blinkInvisible) {
                        draw3DArticulatedRunner(cam, snapshot, skin)
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawHorizonSilhouette(horizonY: Float, accent: Color) {
    val count = 18
    val step = size.width / count
    for (i in 0 until count) {
        val h = ((i * 37 + 13) % 7) * 12f + 18f
        val x = i * step
        drawRect(
            color = Color(0xFF101830).copy(alpha = 0.78f),
            topLeft = Offset(x, horizonY - h),
            size = Size(step * 0.86f, h + 4f)
        )
        drawLine(
            color = accent.copy(alpha = 0.20f),
            start = Offset(x, horizonY - h),
            end = Offset(x + step * 0.86f, horizonY - h),
            strokeWidth = 1.5f
        )
    }
}

private fun DrawScope.draw3DRoadSurface(
    cam: Camera3D,
    snapshot: RunnerSnapshot,
    level: GameLevel
) {
    val segLen = 2.0f
    val startSeg = kotlin.math.floor(snapshot.worldZ / segLen).toInt()
    val numSegs = (RunnerEngine.DRAW_DISTANCE_Z / segLen).toInt()
    val halfW = RunnerEngine.TRACK_HALF_WIDTH
    val laneDiv = RunnerEngine.LANE_SPACING * 0.5f

    for (i in numSegs downTo 0) {
        val z0 = max(snapshot.worldZ + 0.6f, (startSeg + i) * segLen)
        val z1 = (startSeg + i + 1) * segLen
        if (z1 <= z0) continue

        val l0 = cam.project(-halfW, 0f, z0) ?: continue
        val r0 = cam.project(halfW, 0f, z0) ?: continue
        val l1 = cam.project(-halfW, 0f, z1) ?: continue
        val r1 = cam.project(halfW, 0f, z1) ?: continue

        val isEven = (startSeg + i) % 2 == 0
        val fog = (1f - ((z0 - snapshot.worldZ) / RunnerEngine.DRAW_DISTANCE_Z)).coerceIn(0.15f, 1f)

        // Road deck polygon
        val roadPath = Path().apply {
            moveTo(l0.x, l0.y)
            lineTo(r0.x, r0.y)
            lineTo(r1.x, r1.y)
            lineTo(l1.x, l1.y)
            close()
        }
        drawPath(
            path = roadPath,
            color = if (isEven) Color(0xFF141D38) else Color(0xFF192444)
        )

        // Shoulder / side ground strips for 3D map depth
        val shoulderW = halfW + 14f
        val sl0 = cam.project(-shoulderW, -0.05f, z0)
        val sr0 = cam.project(shoulderW, -0.05f, z0)
        val sl1 = cam.project(-shoulderW, -0.05f, z1)
        val sr1 = cam.project(shoulderW, -0.05f, z1)
        if (sl0 != null && sl1 != null) {
            val leftGround = Path().apply {
                moveTo(sl0.x, sl0.y); lineTo(l0.x, l0.y); lineTo(l1.x, l1.y); lineTo(sl1.x, sl1.y); close()
            }
            drawPath(leftGround, color = if (isEven) Color(0xFF0C1224) else Color(0xFF0E152B))
        }
        if (sr0 != null && sr1 != null) {
            val rightGround = Path().apply {
                moveTo(r0.x, r0.y); lineTo(sr0.x, sr0.y); lineTo(sr1.x, sr1.y); lineTo(r1.x, r1.y); close()
            }
            drawPath(rightGround, color = if (isEven) Color(0xFF0C1224) else Color(0xFF0E152B))
        }

        // Neon outer track rails
        drawLine(
            color = level.trackAccent.copy(alpha = 0.85f * fog),
            start = l0,
            end = l1,
            strokeWidth = max(1.5f, cam.scaleAt(z0) * 0.08f)
        )
        drawLine(
            color = level.trackAccent.copy(alpha = 0.85f * fog),
            start = r0,
            end = r1,
            strokeWidth = max(1.5f, cam.scaleAt(z0) * 0.08f)
        )

        // Dashed 3-lane dividers
        if (isEven) {
            for (divX in listOf(-laneDiv, laneDiv)) {
                val d0 = cam.project(divX, 0.01f, z0)
                val d1 = cam.project(divX, 0.01f, z0 + segLen * 0.65f)
                if (d0 != null && d1 != null) {
                    drawLine(
                        color = level.trackAccent.copy(alpha = 0.42f * fog),
                        start = d0,
                        end = d1,
                        strokeWidth = max(1f, cam.scaleAt(z0) * 0.05f),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawPerspectiveSpeedLines(
    cam: Camera3D,
    timeSec: Float,
    color: Color
) {
    for (i in 0 until 8) {
        val angle = (i / 8f) * PI.toFloat() * 2f + 0.3f
        val cycle = (timeSec * 2.4f + i * 0.23f) % 1f
        val rInner = 110f + cycle * 260f
        val rOuter = rInner + 75f
        val cx = cam.centerX
        val cy = cam.horizonY + 40f
        drawLine(
            color = color.copy(alpha = 0.22f * (1f - cycle)),
            start = Offset(cx + cos(angle) * rInner, cy + sin(angle) * rInner * 0.65f),
            end = Offset(cx + cos(angle) * rOuter, cy + sin(angle) * rOuter * 0.65f),
            strokeWidth = 2.5f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.draw3DLandmark(
    cam: Camera3D,
    lm: MapLandmark,
    level: GameLevel
) {
    val fog = (1f - ((lm.worldZ - cam.worldZ) / RunnerEngine.DRAW_DISTANCE_Z)).coerceIn(0.18f, 1f)
    when (lm.kind) {
        LandmarkKind.ARCH_GATE -> {
            val halfW = lm.width * 0.5f
            draw3DBox(cam, -halfW, -halfW + 0.55f, 0f, lm.height, lm.worldZ, lm.worldZ + lm.depth, Color(0xFF1D284D), level.trackAccent.copy(alpha = 0.7f * fog))
            draw3DBox(cam, halfW - 0.55f, halfW, 0f, lm.height, lm.worldZ, lm.worldZ + lm.depth, Color(0xFF1D284D), level.trackAccent.copy(alpha = 0.7f * fog))
            draw3DBox(cam, -halfW, halfW, lm.height - 0.75f, lm.height, lm.worldZ, lm.worldZ + lm.depth, Color(0xFF23305C), level.trackAccent.copy(alpha = 0.9f * fog))
        }
        LandmarkKind.METRO_PYLON -> {
            val innerX = lm.side * (RunnerEngine.TRACK_HALF_WIDTH + 0.65f)
            val outerX = lm.side * (RunnerEngine.TRACK_HALF_WIDTH + 0.65f + lm.width * 0.45f)
            val minX = min(innerX, outerX)
            val maxX = max(innerX, outerX)
            draw3DBox(
                cam = cam,
                minX = minX,
                maxX = maxX,
                minY = 0f,
                maxY = lm.height * 0.75f,
                minZ = lm.worldZ,
                maxZ = lm.worldZ + lm.depth * 0.6f,
                fillColor = Color(0xFF1A2340).copy(alpha = 0.92f),
                edgeColor = level.trackAccent.copy(alpha = 0.42f * fog)
            )
        }
        LandmarkKind.NEON_TOWER -> {
            val innerX = lm.side * (RunnerEngine.TRACK_HALF_WIDTH + 1.0f)
            val outerX = lm.side * (RunnerEngine.TRACK_HALF_WIDTH + 1.0f + lm.width)
            val minX = min(innerX, outerX)
            val maxX = max(innerX, outerX)
            draw3DBox(
                cam = cam,
                minX = minX,
                maxX = maxX,
                minY = 0f,
                maxY = lm.height,
                minZ = lm.worldZ,
                maxZ = lm.worldZ + lm.depth,
                fillColor = Color(0xFF151E3B).copy(alpha = 0.94f),
                edgeColor = level.trackAccent.copy(alpha = 0.36f * fog)
            )
        }
    }
}

private fun DrawScope.draw3DFinishGate(
    cam: Camera3D,
    wz: Float,
    accent: Color,
    timeSec: Float
) {
    val halfW = RunnerEngine.TRACK_HALF_WIDTH + 0.2f
    val pulse = 0.75f + 0.25f * sin(timeSec * 8f)
    val green = Color(0xFF00E676)
    draw3DBox(cam, -halfW, -halfW + 0.45f, 0f, 3.8f, wz, wz + 0.5f, green.copy(alpha = 0.85f), Color.White)
    draw3DBox(cam, halfW - 0.45f, halfW, 0f, 3.8f, wz, wz + 0.5f, green.copy(alpha = 0.85f), Color.White)
    draw3DBox(cam, -halfW, halfW, 3.2f, 4.1f, wz, wz + 0.5f, accent.copy(alpha = 0.9f * pulse), Color.White)
}

private fun DrawScope.draw3DCollectible(
    cam: Camera3D,
    item: WorldCollectible,
    timeSec: Float,
    orbColor: Color
) {
    val cx = item.lane * RunnerEngine.LANE_SPACING
    val bob = sin(timeSec * 5f + item.id) * 0.14f
    val pos = cam.project(cx, item.heightY + bob, item.worldZ) ?: return
    val shadowPos = cam.project(cx, 0.02f, item.worldZ)
    val s = cam.scaleAt(item.worldZ)
    val r = item.radius * s

    if (shadowPos != null) {
        drawOval(
            color = Color.Black.copy(alpha = 0.28f),
            topLeft = Offset(shadowPos.x - r * 0.9f, shadowPos.y - r * 0.3f),
            size = Size(r * 1.8f, r * 0.6f)
        )
    }

    when (item.kind) {
        CollectibleKind.ENERGY_ORB -> {
            drawCircle(color = orbColor.copy(alpha = 0.26f), radius = r * 1.45f, center = pos)
            drawCircle(color = orbColor, radius = r, center = pos)
            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = r * 0.4f, center = Offset(pos.x - r * 0.22f, pos.y - r * 0.22f))
        }
        CollectibleKind.SHIELD_CORE -> {
            val green = Color(0xFF00E676)
            drawCircle(color = green.copy(alpha = 0.25f), radius = r * 1.6f, center = pos)
            drawCircle(color = green, radius = r * 1.1f, center = pos, style = Stroke(width = max(2f, r * 0.24f)))
            drawCircle(color = Color(0xFFB9F6CA), radius = r * 0.48f, center = pos)
        }
    }
}

private fun DrawScope.draw3DObstacle(
    cam: Camera3D,
    obs: WorldObstacle,
    timeSec: Float,
    level: GameLevel
) {
    val cx = obs.centerX(timeSec, RunnerEngine.LANE_SPACING)
    val hw = obs.halfWidth(RunnerEngine.LANE_SPACING)
    val minX = cx - hw
    val maxX = cx + hw
    val minZ = obs.worldZ - obs.depth * 0.5f
    val maxZ = obs.worldZ + obs.depth * 0.5f
    val fog = (1f - ((obs.worldZ - cam.worldZ) / RunnerEngine.DRAW_DISTANCE_Z)).coerceIn(0.25f, 1f)

    when (obs.kind) {
        ObstacleKind.HURDLE_LOW -> {
            val legW = 0.14f
            // Left & Right hurdle posts
            draw3DBox(cam, minX, minX + legW, 0f, obs.height, minZ, maxZ, Color(0xFF28355C), level.obstacleAccent.copy(alpha = fog))
            draw3DBox(cam, maxX - legW, maxX, 0f, obs.height, minZ, maxZ, Color(0xFF28355C), level.obstacleAccent.copy(alpha = fog))
            // Glowing top crossbar
            draw3DBox(cam, minX, maxX, obs.height * 0.62f, obs.height, minZ, maxZ, level.obstacleAccent.copy(alpha = 0.94f), Color.White.copy(alpha = 0.7f * fog))
        }
        ObstacleKind.BARRIER_TALL -> {
            draw3DBox(
                cam = cam,
                minX = minX,
                maxX = maxX,
                minY = 0f,
                maxY = obs.height,
                minZ = minZ,
                maxZ = maxZ,
                fillColor = Color(0xFF1F2A4A),
                edgeColor = level.obstacleAccent.copy(alpha = 0.95f * fog)
            )
            // Front hazard band
            val b1 = cam.project(minX + 0.08f, obs.height * 0.55f, minZ)
            val b2 = cam.project(maxX - 0.08f, obs.height * 0.72f, minZ)
            if (b1 != null && b2 != null) {
                drawLine(
                    color = level.obstacleAccent.copy(alpha = 0.85f * fog),
                    start = b1,
                    end = b2,
                    strokeWidth = max(2f, cam.scaleAt(minZ) * 0.09f),
                    cap = StrokeCap.Round
                )
            }
        }
        ObstacleKind.OVERHEAD_BEAM -> {
            // Side support pillars + suspended glowing laser barrier (signals SLIDE!)
            val postW = 0.14f
            val topY = obs.baseY + obs.height
            draw3DBox(cam, minX, minX + postW, 0f, topY, minZ, maxZ, Color(0xFF33416E), Color(0xFFFF3D57).copy(alpha = 0.75f * fog))
            draw3DBox(cam, maxX - postW, maxX, 0f, topY, minZ, maxZ, Color(0xFF33416E), Color(0xFFFF3D57).copy(alpha = 0.75f * fog))
            draw3DBox(cam, minX, maxX, obs.baseY, topY, minZ, maxZ, Color(0xFF421428), Color(0xFFFF3D57).copy(alpha = fog))
            // Glowing bottom laser bar
            val l0 = cam.project(minX, obs.baseY + 0.04f, minZ)
            val r0 = cam.project(maxX, obs.baseY + 0.04f, minZ)
            if (l0 != null && r0 != null) {
                drawLine(
                    color = Color(0xFFFF80AB),
                    start = l0,
                    end = r0,
                    strokeWidth = max(2.5f, cam.scaleAt(minZ) * 0.1f),
                    cap = StrokeCap.Round
                )
            }
        }
        ObstacleKind.MOVING_DRONE -> {
            val pos = cam.project(cx, obs.baseY + obs.height * 0.5f, obs.worldZ)
            val shadow = cam.project(cx, 0.03f, obs.worldZ)
            val s = cam.scaleAt(obs.worldZ)
            if (shadow != null) {
                drawOval(
                    color = Color.Black.copy(alpha = 0.35f),
                    topLeft = Offset(shadow.x - s * 0.45f, shadow.y - s * 0.12f),
                    size = Size(s * 0.9f, s * 0.24f)
                )
            }
            if (pos != null) {
                drawCircle(color = level.obstacleAccent.copy(alpha = 0.25f), radius = s * 0.65f, center = pos)
            }
            draw3DBox(cam, minX, maxX, obs.baseY, obs.baseY + obs.height, minZ, maxZ, Color(0xFF202C4F), level.obstacleAccent)
            if (pos != null) {
                drawCircle(color = Color(0xFFFFD54F), radius = max(3f, s * 0.14f), center = pos)
            }
        }
        ObstacleKind.SPRING_PAD -> {
            draw3DBox(cam, minX, maxX, 0f, obs.height, minZ, maxZ, Color(0xFF172742), level.trackAccent)
            val p0 = cam.project(cx, obs.height + 0.05f, minZ)
            val p1 = cam.project(cx, obs.height + 0.25f, maxZ)
            if (p0 != null && p1 != null) {
                drawLine(
                    color = Color.White,
                    start = p0,
                    end = p1,
                    strokeWidth = max(2f, cam.scaleAt(obs.worldZ) * 0.08f),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private fun DrawScope.draw3DBox(
    cam: Camera3D,
    minX: Float,
    maxX: Float,
    minY: Float,
    maxY: Float,
    minZ: Float,
    maxZ: Float,
    fillColor: Color,
    edgeColor: Color
) {
    // Front face (closest to camera at minZ) and Top face (at maxY) + visible Side face
    val fbl = cam.project(minX, minY, minZ) ?: return
    val fbr = cam.project(maxX, minY, minZ) ?: return
    val ftl = cam.project(minX, maxY, minZ) ?: return
    val ftr = cam.project(maxX, maxY, minZ) ?: return

    val bbl = cam.project(minX, minY, maxZ)
    val bbr = cam.project(maxX, minY, maxZ)
    val btl = cam.project(minX, maxY, maxZ)
    val btr = cam.project(maxX, maxY, maxZ)

    val strokeW = max(1.2f, cam.scaleAt(minZ) * 0.032f)

    // Side face (whichever side faces camera)
    if (cam.camX < minX && bbl != null && btl != null) {
        val sidePath = Path().apply {
            moveTo(fbl.x, fbl.y); lineTo(bbl.x, bbl.y); lineTo(btl.x, btl.y); lineTo(ftl.x, ftl.y); close()
        }
        drawPath(sidePath, color = fillColor.copy(alpha = 0.85f))
        drawPath(sidePath, color = edgeColor.copy(alpha = 0.55f), style = Stroke(width = strokeW))
    } else if (cam.camX > maxX && bbr != null && btr != null) {
        val sidePath = Path().apply {
            moveTo(fbr.x, fbr.y); lineTo(bbr.x, bbr.y); lineTo(btr.x, btr.y); lineTo(ftr.x, ftr.y); close()
        }
        drawPath(sidePath, color = fillColor.copy(alpha = 0.85f))
        drawPath(sidePath, color = edgeColor.copy(alpha = 0.55f), style = Stroke(width = strokeW))
    }

    // Top face
    if (cam.camY > maxY && btl != null && btr != null) {
        val topPath = Path().apply {
            moveTo(ftl.x, ftl.y); lineTo(ftr.x, ftr.y); lineTo(btr.x, btr.y); lineTo(btl.x, btl.y); close()
        }
        drawPath(topPath, color = fillColor.copy(alpha = 0.95f))
        drawPath(topPath, color = edgeColor.copy(alpha = 0.75f), style = Stroke(width = strokeW))
    }

    // Front face
    val frontPath = Path().apply {
        moveTo(fbl.x, fbl.y); lineTo(fbr.x, fbr.y); lineTo(ftr.x, ftr.y); lineTo(ftl.x, ftl.y); close()
    }
    drawPath(frontPath, color = fillColor)
    drawPath(frontPath, color = edgeColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
}

private fun DrawScope.draw3DParticle(
    cam: Camera3D,
    p: SparkParticle3D,
    accentColor: Color
) {
    val pos = cam.project(p.x, p.y, p.z) ?: return
    val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
    val radius = max(1.5f, p.size * cam.scaleAt(p.z) * alpha)
    drawCircle(
        color = if (p.isAccent) accentColor.copy(alpha = alpha) else Color.White.copy(alpha = alpha * 0.65f),
        radius = radius,
        center = pos
    )
}

private fun DrawScope.draw3DArticulatedRunner(
    cam: Camera3D,
    snapshot: RunnerSnapshot,
    skin: RunnerSkin
) {
    val rx = snapshot.runnerX
    val ry = snapshot.runnerY
    val rz = snapshot.worldZ + RunnerEngine.RUNNER_Z_OFFSET
    val s = cam.scaleAt(rz)

    // Ground contact shadow on 3D track
    val shadowCenter = cam.project(rx, 0.02f, rz)
    if (shadowCenter != null) {
        val shadowScale = (1f - (ry / 4.2f)).coerceIn(0.3f, 1f)
        drawOval(
            color = Color.Black.copy(alpha = 0.42f * shadowScale),
            topLeft = Offset(shadowCenter.x - s * 0.42f * shadowScale, shadowCenter.y - s * 0.13f * shadowScale),
            size = Size(s * 0.84f * shadowScale, s * 0.26f * shadowScale)
        )
    }

    // Shield or Turbo aura
    val auraPos = cam.project(rx, ry + 0.82f, rz)
    if (auraPos != null) {
        if (snapshot.isTurboActive) {
            drawCircle(color = skin.secondaryColor.copy(alpha = 0.26f), radius = s * 0.95f, center = auraPos)
        } else if (snapshot.hasShield) {
            drawCircle(color = Color(0xFF00E676).copy(alpha = 0.20f), radius = s * 0.90f, center = auraPos)
            drawCircle(color = Color(0xFF00E676).copy(alpha = 0.82f), radius = s * 0.90f, center = auraPos, style = Stroke(width = max(2f, s * 0.05f)))
        }
    }

    val limbW = max(4f, s * 0.145f)
    val torsoW = max(7f, s * 0.24f)
    val bankX = snapshot.laneBankTilt * 0.18f

    if (snapshot.isSliding) {
        // Low 3D Parkour Slide pose
        val hip = cam.project(rx, ry + 0.24f, rz - 0.15f) ?: return
        val shoulder = cam.project(rx - bankX * 0.5f, ry + 0.44f, rz - 0.55f) ?: return
        val head = cam.project(rx - bankX * 0.5f, ry + 0.66f, rz - 0.55f) ?: return
        val leadFoot = cam.project(rx + 0.18f, ry + 0.14f, rz + 0.58f) ?: return
        val trailFoot = cam.project(rx - 0.22f, ry + 0.12f, rz - 0.35f) ?: return
        val braceHand = cam.project(rx - 0.34f, ry + 0.14f, rz - 0.65f) ?: return

        drawLine(skin.primaryColor.copy(alpha = 0.72f), hip, trailFoot, limbW, StrokeCap.Round)
        drawLine(skin.primaryColor, hip, leadFoot, limbW, StrokeCap.Round)
        drawLine(skin.secondaryColor, leadFoot, Offset(leadFoot.x + limbW * 0.4f, leadFoot.y), limbW * 0.95f, StrokeCap.Round)
        drawLine(skin.primaryColor, shoulder, braceHand, limbW * 0.85f, StrokeCap.Round)
        drawLine(skin.primaryColor, hip, shoulder, torsoW, StrokeCap.Round)
        drawRunnerHead3D(head, s, skin, snapshot.elapsedTimeSec)
        return
    }

    // Articulated 3D Stride Cycle (viewed from behind-above camera)
    val squash = snapshot.squashFactor
    val bounce = if (snapshot.isGrounded) abs(sin(snapshot.stridePhase)) * 0.11f else 0f

    val hipY = ry + 0.84f * squash + bounce
    val shY = ry + 1.40f * squash + bounce
    val headY = ry + 1.66f * squash + bounce

    val hip = cam.project(rx, hipY, rz) ?: return
    val shoulder = cam.project(rx + bankX, shY, rz + 0.16f) ?: return
    val head = cam.project(rx + bankX * 1.15f, headY, rz + 0.22f) ?: return

    val leftPhase = snapshot.stridePhase
    val rightPhase = snapshot.stridePhase + PI.toFloat()

    data class Limb3D(val knee: Offset, val foot: Offset, val sortZ: Float, val isRight: Boolean)

    fun buildLeg(sideSign: Float, phase: Float): Limb3D? {
        val hipX = rx + sideSign * 0.14f
        val swingZ: Float
        val kneeLiftY: Float
        val footLiftY: Float
        if (!snapshot.isGrounded) {
            swingZ = if (sideSign < 0f) 0.36f else -0.22f
            kneeLiftY = if (sideSign < 0f) 0.18f else 0.05f
            footLiftY = if (sideSign < 0f) 0.14f else 0.24f
        } else {
            swingZ = sin(phase) * 0.44f
            kneeLiftY = max(0f, sin(phase)) * 0.22f
            footLiftY = max(0f, -cos(phase)) * 0.26f
        }
        val kneeZ = rz + swingZ * 0.65f
        val footZ = rz + swingZ
        val kneePos = cam.project(hipX, ry + 0.44f * squash + kneeLiftY, kneeZ) ?: return null
        val footPos = cam.project(hipX, ry + 0.08f + footLiftY, footZ) ?: return null
        return Limb3D(kneePos, footPos, footZ, sideSign > 0f)
    }

    fun buildArm(sideSign: Float, oppPhase: Float): Pair<Offset, Offset>? {
        val shX = rx + bankX + sideSign * 0.23f
        val swingZ = if (!snapshot.isGrounded) -0.25f else sin(oppPhase) * 0.36f
        val elbow = cam.project(shX + sideSign * 0.06f, shY - 0.22f, rz + 0.08f + swingZ * 0.4f) ?: return null
        val hand = cam.project(shX + sideSign * 0.04f, shY - 0.08f + max(0f, swingZ) * 0.22f, rz + 0.24f + swingZ) ?: return null
        return elbow to hand
    }

    val leftLeg = buildLeg(-1f, leftPhase)
    val rightLeg = buildLeg(1f, rightPhase)
    val leftArm = buildArm(-1f, rightPhase)
    val rightArm = buildArm(1f, leftPhase)

    // Draw legs sorted by depth (further leg first)
    val legs = listOfNotNull(leftLeg, rightLeg).sortedByDescending { it.sortZ }
    for (leg in legs) {
        val isForward = leg.sortZ >= rz
        val col = if (isForward) skin.primaryColor.copy(alpha = 0.85f) else skin.primaryColor
        drawLine(col, hip, leg.knee, limbW, StrokeCap.Round)
        drawLine(col, leg.knee, leg.foot, limbW * 0.9f, StrokeCap.Round)
        drawCircle(skin.secondaryColor, radius = limbW * 0.56f, center = leg.foot)
    }

    // Draw torso & athletic jersey stripe
    drawLine(skin.primaryColor, hip, shoulder, torsoW, StrokeCap.Round)
    drawLine(skin.secondaryColor, Offset(hip.x, hip.y - (hip.y - shoulder.y) * 0.25f), Offset(shoulder.x, shoulder.y + (hip.y - shoulder.y) * 0.15f), torsoW * 0.35f, StrokeCap.Round)

    // Draw arms
    listOfNotNull(leftArm, rightArm).forEach { (elbow, hand) ->
        drawLine(skin.primaryColor, shoulder, elbow, limbW * 0.82f, StrokeCap.Round)
        drawLine(skin.primaryColor, elbow, hand, limbW * 0.78f, StrokeCap.Round)
    }

    // Head & trailing headband
    drawRunnerHead3D(head, s, skin, snapshot.elapsedTimeSec)
}

private fun DrawScope.drawRunnerHead3D(
    headCenter: Offset,
    scaleAtRunner: Float,
    skin: RunnerSkin,
    timeSec: Float
) {
    val headR = max(6f, scaleAtRunner * 0.17f)
    drawCircle(color = skin.primaryColor, radius = headR, center = headCenter)
    // Athletic visor band around back/sides
    drawLine(
        color = skin.visorColor,
        start = Offset(headCenter.x - headR * 0.88f, headCenter.y - headR * 0.12f),
        end = Offset(headCenter.x + headR * 0.88f, headCenter.y - headR * 0.12f),
        strokeWidth = headR * 0.36f,
        cap = StrokeCap.Round
    )
    // Flowing headband ribbons streaming toward camera
    val wave1 = sin(timeSec * 15f) * headR * 0.45f
    val wave2 = cos(timeSec * 17f) * headR * 0.55f
    val ribbonPath = Path().apply {
        moveTo(headCenter.x, headCenter.y - headR * 0.1f)
        lineTo(headCenter.x - headR * 0.6f + wave1, headCenter.y + headR * 0.75f)
        lineTo(headCenter.x - headR * 0.9f + wave2, headCenter.y + headR * 1.45f)
    }
    drawPath(
        path = ribbonPath,
        color = skin.secondaryColor,
        style = Stroke(width = max(2.5f, headR * 0.28f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}
