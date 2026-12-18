package com.example.Astro

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.random.Random

//총알 정보
data class Bullet(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float
)
// 드론 종류
enum class DroneType {
    CHASE,  // 아래에서 올라오며 플레이어를 추적 (보라색)
    PATROL  // 위쪽에서 좌우 벽을 튕기며 왕복 (하늘색)
}

// 드론 정보
data class Drone(
    val x: Float,
    val y: Float,
    val type: DroneType = DroneType.CHASE,
    val vx: Float = 0f
)

// 장애물 종류
enum class ObstacleType {
    WALL_SPIKE, // 좌/우 벽에 붙은 세로 가시 장애물
    MOVING      // 좌우로 벽을 튕기며 왕복하는 장애물
}
// 장애물 정보 (사각형 기준 왼쪽 위 좌표 x, y와 크기 width, height)
data class Obstacle(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val type: ObstacleType,
    val vx: Float = 0f
)
// 원(총알, 플레이어)과 사각형(장애물) 충돌 판정 함수
private fun isCircleIntersectingRect(
    cx: Float,
    cy: Float,
    radius: Float,
    rx: Float,
    ry: Float,
    rw: Float,
    rh: Float
): Boolean {
    val closestX = cx.coerceIn(rx, rx + rw)
    val closestY = cy.coerceIn(ry, ry + rh)
    return hypot(cx - closestX, cy - closestY) <= radius
}
// 기존 왕복 드론/장애물과 최소 세로 간격(minGap)이 확보되도록 생성 위치(상단 Y)를 위로 조정
private fun findSafeSpawnTopY(
    initialTopY: Float,
    height: Float,
    drones: List<Drone>,
    obstacles: List<Obstacle>,
    droneRadius: Float,
    minGap: Float
): Float {
    // 이미 생성된 왕복 드론과 장애물의 (윗면 Y, 아랫면 Y) 범위 목록
    val existingRanges = mutableListOf<Pair<Float, Float>>()
    drones.forEach { drone ->
        if (drone.type == DroneType.PATROL) {
            existingRanges.add((drone.y - droneRadius) to (drone.y + droneRadius))
        }
    }
    obstacles.forEach { obstacle ->
        existingRanges.add(obstacle.y to (obstacle.y + obstacle.height))
    }

    var candidateTopY = initialTopY
    while (true) {
        val candidateBottomY = candidateTopY + height

        // 세로 간격이 minGap보다 좁거나 겹치는 기존 오브젝트 찾기
        val overlapping = existingRanges.firstOrNull { (otherTop, otherBottom) ->
            candidateTopY < otherBottom + minGap && candidateBottomY + minGap > otherTop
        } ?: break

        // 겹치는 오브젝트보다 minGap만큼 더 위쪽(Y가 작은 쪽)으로 밀어 올림
        candidateTopY = overlapping.first - minGap - height - 1f
    }

    return candidateTopY
}
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AstroCatGame()
        }
    }
}


@Composable
fun AstroCatGame() {
    // 최고 기록 저장용 SharedPreferences
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("astro_cat_prefs", Context.MODE_PRIVATE)
    }
    var bestHeight by remember {
        mutableIntStateOf(prefs.getInt("BestHeight", 0))
    }
    var screenWidth by remember { mutableFloatStateOf(0f) }
    var screenHeight by remember { mutableFloatStateOf(0f) }

    var playerX by remember { mutableFloatStateOf(0f) }
    var playerY by remember { mutableFloatStateOf(0f) }
    var velocityX by remember {mutableFloatStateOf(0f)}
    var velocityY by remember { mutableFloatStateOf(0f) }

    // 카메라의 현재 Y 위치 (위로 올라갈수록 음수로 작아짐)
    var cameraY by remember { mutableFloatStateOf(0f) }

    // 다음 왕복 드론이 생성될 목표 카메라 높이
    var nextPatrolSpawnCameraY by remember {
        mutableFloatStateOf(-Random.nextInt(250, 501).toFloat())
    }
    var nextObstacleSpawnCameraY by remember {
        mutableFloatStateOf(-Random.nextInt(450, 751).toFloat())
    }

    val maxAmmo = 5
    var currentAmmo by remember { mutableIntStateOf(maxAmmo) }
    var bullets by remember { mutableStateOf(emptyList<Bullet>()) }

    // 게임 시작 여부와 드론 상태 (타이머 변수 제거)
    var hasStarted by remember { mutableStateOf(false) }
    var isGameOver by remember { mutableStateOf(false) } // 게임 오버 상태 추가
    var drones by remember { mutableStateOf(emptyList<Drone>()) }
    var obstacles by remember { mutableStateOf(emptyList<Obstacle>()) }

    val playerRadius = 40f
    val bulletRadius = 12f //총알 크기
    val droneRadius = 35f //드론 크기
    val bulletSpeed = 35f //총알 속도
    val chaseDroneSpeed = 10f   // 추적 드론 속도
    val patrolDroneSpeed = 7f  // 좌우 왕복 드론 속도
    val wallObstacleWidth = 50f      // 벽 가시 가로 폭 (나중에 이미지 크기에 맞춰 수정)
    val wallObstacleHeight = 180f    // 벽 가시 세로 길이
    val movingObstacleWidth = 110f   // 왕복 장애물 가로 폭
    val movingObstacleHeight = 60f   // 왕복 장애물 세로 높이
    val movingObstacleSpeed = 6f     // 왕복 장애물 이동 속도
    val minSpawnVerticalGap = 280f // 왕복 드론과 장애물 사이 최소 세로 간격
    val gravity = 0.8f //중력
    val groundHeight = 200f // 땅 높이
    val recoilPower = 24f //반동 세기
    val wallBounce = 0.8f //벽 반사 탄성

    val cameraTriggerRatio = 0.4f //카메라가 올라가는 기준점 (중앙 보다 살짝 위)
    // 현재 높이가 최고 기록을 넘으면 상태 갱신 + 기기 저장
    fun updateBestHeight(currentHeight: Int) {
        if (currentHeight > bestHeight) {
            bestHeight = currentHeight
            prefs.edit().putInt("BestHeight", bestHeight).apply()
        }
    }

    //초기화 함수
    fun resetGame() {
        playerX = screenWidth / 2f
        playerY = screenHeight - groundHeight - playerRadius
        velocityX = 0f
        velocityY = 0f
        cameraY = 0f
        nextPatrolSpawnCameraY = -Random.nextInt(250, 501).toFloat()
        nextObstacleSpawnCameraY = -Random.nextInt(450, 751).toFloat()
        currentAmmo = maxAmmo
        bullets = emptyList()
        drones = emptyList()
        obstacles = emptyList()
        hasStarted = false
        isGameOver = false
    }

    //게임 물리 및 충돌 루프 (게임 오버 시 즉시 정지, 재시작 시 자동 재가동)
    LaunchedEffect(isGameOver) {
        if (isGameOver) return@LaunchedEffect

        while (true) {
            if (screenWidth > 0f && screenHeight > 0f) {
                // 1. 캐릭터 이동
                velocityY += gravity
                playerX += velocityX
                playerY += velocityY

                // 2. 좌우 벽 튕김
                if (playerX < playerRadius) {
                    playerX = playerRadius
                    velocityX = -velocityX * wallBounce
                } else if (playerX > screenWidth - playerRadius) {
                    playerX = screenWidth - playerRadius
                    velocityX = -velocityX * wallBounce
                }

                // 3. 땅 충돌 및 임시 재장전
                val floorY = screenHeight - groundHeight - playerRadius
                if (playerY >= floorY) {
                    playerY = floorY
                    velocityX = 0f
                    velocityY = 0f
                    currentAmmo = maxAmmo
                }

                // 4. 카메라 상승 + 최고 기록 갱신 + 왕복 드론 & 장애물 생성
                val targetCameraY = playerY - (screenHeight * cameraTriggerRatio)
                if (targetCameraY < cameraY) {
                    cameraY = targetCameraY

                    // 올라가는 도중 최고 기록을 넘기면 즉시 갱신 및 저장
                    updateBestHeight((-cameraY / 10).toInt())

                    // 4-1. 왕복 드론 생성
                    if (cameraY <= nextPatrolSpawnCameraY) {
                        val droneHeight = droneRadius * 2f
                        val safeTopY = findSafeSpawnTopY(
                            initialTopY = cameraY - droneHeight,
                            height = droneHeight,
                            drones = drones,
                            obstacles = obstacles,
                            droneRadius = droneRadius,
                            minGap = minSpawnVerticalGap
                        )

                        val spawnX = Random.nextFloat() * (screenWidth - droneRadius * 2) + droneRadius
                        val direction = if (Random.nextBoolean()) 1f else -1f

                        drones = drones + Drone(
                            x = spawnX,
                            y = safeTopY + droneRadius,
                            type = DroneType.PATROL,
                            vx = direction * patrolDroneSpeed
                        )

                        nextPatrolSpawnCameraY = safeTopY - Random.nextInt(400, 901).toFloat()
                    }

                    // 4-2. 장애물 생성
                    if (cameraY <= nextObstacleSpawnCameraY) {
                        val isWallSpike = Random.nextBoolean()
                        val obstacleHeight = if (isWallSpike) wallObstacleHeight else movingObstacleHeight
                        val safeTopY = findSafeSpawnTopY(
                            initialTopY = cameraY - obstacleHeight,
                            height = obstacleHeight,
                            drones = drones,
                            obstacles = obstacles,
                            droneRadius = droneRadius,
                            minGap = minSpawnVerticalGap
                        )

                        val newObstacle = if (isWallSpike) {
                            val isLeftWall = Random.nextBoolean()
                            val spawnX = if (isLeftWall) 0f else screenWidth - wallObstacleWidth
                            Obstacle(
                                x = spawnX,
                                y = safeTopY,
                                width = wallObstacleWidth,
                                height = wallObstacleHeight,
                                type = ObstacleType.WALL_SPIKE
                            )
                        } else {
                            val maxSpawnX = (screenWidth - movingObstacleWidth).coerceAtLeast(0f)
                            val spawnX = Random.nextFloat() * maxSpawnX
                            val direction = if (Random.nextBoolean()) 1f else -1f
                            Obstacle(
                                x = spawnX,
                                y = safeTopY,
                                width = movingObstacleWidth,
                                height = movingObstacleHeight,
                                type = ObstacleType.MOVING,
                                vx = direction * movingObstacleSpeed
                            )
                        }

                        obstacles = obstacles + newObstacle
                        nextObstacleSpawnCameraY = safeTopY - Random.nextInt(550, 1051).toFloat()
                    }
                }

                // 5. 드론 이동 + 지나간 왕복 드론 정리
                drones = drones
                    .map { drone ->
                        when (drone.type) {
                            DroneType.CHASE -> {
                                val dx = playerX - drone.x
                                val dy = playerY - drone.y
                                val distance = hypot(dx, dy)
                                if (distance > 0f) {
                                    drone.copy(
                                        x = drone.x + (dx / distance) * chaseDroneSpeed,
                                        y = drone.y + (dy / distance) * chaseDroneSpeed
                                    )
                                } else {
                                    drone
                                }
                            }
                            DroneType.PATROL -> {
                                var nextX = drone.x + drone.vx
                                var nextVx = drone.vx

                                if (nextX < droneRadius) {
                                    nextX = droneRadius
                                    nextVx = -nextVx
                                } else if (nextX > screenWidth - droneRadius) {
                                    nextX = screenWidth - droneRadius
                                    nextVx = -nextVx
                                }

                                drone.copy(x = nextX, vx = nextVx)
                            }
                        }
                    }
                    .filter { drone ->
                        drone.type == DroneType.CHASE ||
                                drone.y <= cameraY + screenHeight + droneRadius * 2
                    }

                // 6. 장애물 이동 + 지나간 장애물 정리
                obstacles = obstacles
                    .map { obstacle ->
                        if (obstacle.type == ObstacleType.MOVING) {
                            var nextX = obstacle.x + obstacle.vx
                            var nextVx = obstacle.vx

                            if (nextX < 0f) {
                                nextX = 0f
                                nextVx = -nextVx
                            } else if (nextX > screenWidth - obstacle.width) {
                                nextX = screenWidth - obstacle.width
                                nextVx = -nextVx
                            }

                            obstacle.copy(x = nextX, vx = nextVx)
                        } else {
                            obstacle
                        }
                    }
                    .filter { obstacle ->
                        obstacle.y <= cameraY + screenHeight + 100f
                    }

                // 7. 총알 이동 및 현재 카메라 화면 밖 총알 제거
                val movedBullets = bullets
                    .map { b -> b.copy(x = b.x + b.vx, y = b.y + b.vy) }
                    .filter { b ->
                        b.x in -bulletRadius..(screenWidth + bulletRadius) &&
                                b.y in (cameraY - bulletRadius)..(cameraY + screenHeight + bulletRadius)
                    }

                // 8. 총알 충돌 판정
                val remainingBullets = mutableListOf<Bullet>()
                val remainingDrones = drones.toMutableList()
                var hitAnyDrone = false

                for (bullet in movedBullets) {
                    val hitObstacle = obstacles.any { obstacle ->
                        isCircleIntersectingRect(
                            cx = bullet.x,
                            cy = bullet.y,
                            radius = bulletRadius,
                            rx = obstacle.x,
                            ry = obstacle.y,
                            rw = obstacle.width,
                            rh = obstacle.height
                        )
                    }

                    if (hitObstacle) {
                        continue
                    }

                    val hitIndex = remainingDrones.indexOfFirst { drone ->
                        hypot(bullet.x - drone.x, bullet.y - drone.y) <= bulletRadius + droneRadius
                    }

                    if (hitIndex != -1) {
                        remainingDrones.removeAt(hitIndex)
                        hitAnyDrone = true
                    } else {
                        remainingBullets.add(bullet)
                    }
                }

                if (hitAnyDrone) {
                    currentAmmo = maxAmmo
                }
                bullets = remainingBullets
                drones = remainingDrones

                // 9. 게임 오버 판정
                val fellOutOfScreen = (playerY - playerRadius) > (cameraY + screenHeight)
                val hitByDrone = drones.any { drone ->
                    hypot(playerX - drone.x, playerY - drone.y) <= playerRadius + droneRadius
                }
                val hitByObstacle = obstacles.any { obstacle ->
                    isCircleIntersectingRect(
                        cx = playerX,
                        cy = playerY,
                        radius = playerRadius,
                        rx = obstacle.x,
                        ry = obstacle.y,
                        rw = obstacle.width,
                        rh = obstacle.height
                    )
                }

                if (fellOutOfScreen || hitByDrone || hitByObstacle) {
                    // 게임 오버 시점에도 최고 기록 한 번 더 확인 및 저장
                    updateBestHeight((-cameraY / 10).toInt())
                    isGameOver = true
                    break
                }
            }
            delay(16L)
        }
    }

    // 드론 생성 전용 루프 (게임 시작 전이거나 게임 오버면 정지)
    LaunchedEffect(hasStarted, isGameOver) {
        if (!hasStarted || isGameOver) return@LaunchedEffect

        while (true) {
            delay(Random.nextLong(500L, 1001L)) //스폰 간격 수정 시
            if (screenWidth > 0f && screenHeight > 0f) {
                val spawnX = Random.nextFloat() * (screenWidth - droneRadius * 2) + droneRadius
                val spawnY = cameraY + screenHeight + droneRadius
                drones = drones + Drone(
                    x = spawnX,
                    y = spawnY,
                    type = DroneType.CHASE
                )
            }
        }
    }

    val reachedHeight = (-cameraY / 10).toInt()
    // 화면 그리기
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF1E1E2E))
                .onSizeChanged { size ->
                    if (screenWidth == 0f) {
                        playerX = size.width / 2f
                        playerY = size.height - groundHeight - playerRadius
                    }
                    screenWidth = size.width.toFloat()
                    screenHeight = size.height.toFloat()
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = { touchOffset ->
                            if (isGameOver || currentAmmo <= 0) return@detectTapGestures

                            val touchWorldY = touchOffset.y + cameraY
                            val dx = touchOffset.x - playerX
                            val dy = touchWorldY - playerY
                            val distance = hypot(dx, dy)

                            if (distance > 0f) {
                                if (!hasStarted) {
                                    hasStarted = true
                                }

                                val dirX = dx / distance
                                val dirY = dy / distance

                                velocityX = -dirX * recoilPower
                                velocityY = -dirY * recoilPower

                                bullets = bullets + Bullet(
                                    x = playerX,
                                    y = playerY,
                                    vx = dirX * bulletSpeed,
                                    vy = dirY * bulletSpeed
                                )

                                currentAmmo -= 1
                            }
                        }
                    )
                }
        ) {
            // 1. 땅 그리기
            val groundTopY = size.height - groundHeight
            drawRect(
                color = Color(0xFF607D8B),
                topLeft = Offset(0f, groundTopY - cameraY),
                size = Size(size.width, groundHeight)
            )

            // 2. 장애물 그리기
            obstacles.forEach { obstacle ->
                drawRect(
                    color = Color(0xFF9E9E9E),
                    topLeft = Offset(obstacle.x, obstacle.y - cameraY),
                    size = Size(obstacle.width, obstacle.height)
                )
            }

            // 3. 드론 그리기
            drones.forEach { drone ->
                val droneColor = when (drone.type) {
                    DroneType.CHASE -> Color(0xFFBA68C8)
                    DroneType.PATROL -> Color(0xFF4FC3F7)
                }
                drawCircle(
                    color = droneColor,
                    radius = droneRadius,
                    center = Offset(drone.x, drone.y - cameraY)
                )
            }

            // 4. 총알 그리기
            bullets.forEach { bullet ->
                drawCircle(
                    color = Color(0xFFFF5252),
                    radius = bulletRadius,
                    center = Offset(bullet.x, bullet.y - cameraY)
                )
            }

            // 5. 캐릭터 그리기
            if (screenWidth > 0f) {
                drawCircle(
                    color = Color(0xFFFFD54F),
                    radius = playerRadius,
                    center = Offset(playerX, playerY - cameraY)
                )
            }
        }

        // 임시 탄약 UI (왼쪽 상단)
        Text(
            text = "탄약: $currentAmmo / $maxAmmo",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(16.dp)
        )

        // 임시 현재 높이 & 최고 기록 UI (오른쪽 상단)
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            Text(
                text = "높이: ${reachedHeight}m",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "최고: ${bestHeight}m",
                color = Color(0xFFFFD54F),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // 게임 오버 오버레이 UI
        if (isGameOver) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "GAME OVER",
                        color = Color(0xFFFF5252),
                        fontSize = 42.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "도달 높이: ${reachedHeight}m",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "최고 기록: ${bestHeight}m",
                        color = Color(0xFFFFD54F),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(32.dp))
                    Button(onClick = { resetGame() }) {
                        Text(
                            text = "다시 시작",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}