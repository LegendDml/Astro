package com.example.Astro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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

    val maxAmmo = 5
    var currentAmmo by remember { mutableIntStateOf(maxAmmo) }
    var bullets by remember { mutableStateOf(emptyList<Bullet>()) }

    // 게임 시작 여부와 드론 상태 (타이머 변수 제거)
    var hasStarted by remember { mutableStateOf(false) }
    var drones by remember { mutableStateOf(emptyList<Drone>()) }

    val playerRadius = 40f
    val bulletRadius = 12f //총알 크기
    val droneRadius = 35f //드론 크기
    val bulletSpeed = 35f //총알 속도
    val chaseDroneSpeed = 10f   // 추적 드론 속도
    val patrolDroneSpeed = 7f  // 좌우 왕복 드론 속도
    val gravity = 0.8f //중력
    val groundHeight = 200f // 땅 높이
    val recoilPower = 24f //반동 세기
    val wallBounce = 0.8f //벽 반사 탄성

    val cameraTriggerRatio = 0.4f //카메라가 올라가는 기준점 (중앙 보다 살짝 위)






    // [코루틴 1] 게임 물리 및 충돌 루프 (약 60 FPS)
    LaunchedEffect(Unit) {
        while (true) {
            if (screenWidth > 0f && screenHeight > 0f) {
                //캐릭터 이동
                velocityY += gravity
                playerX += velocityX
                playerY += velocityY

                //좌우 벽 튕김
                if (playerX < playerRadius) {
                    playerX = playerRadius
                    velocityX = -velocityX * wallBounce
                } else if (playerX > screenWidth - playerRadius) {
                    playerX = screenWidth - playerRadius
                    velocityX = -velocityX * wallBounce
                }

                //땅 충돌 및 임시 재장전
                val floorY = screenHeight - groundHeight - playerRadius
                if (playerY >= floorY) {
                    playerY = floorY
                    velocityX = 0f
                    velocityY = 0f
                    currentAmmo = maxAmmo
                }

                //  카메라 상승 + 올라갈 때마다 위쪽에 왕복 드론 생성
                val targetCameraY = playerY - (screenHeight * cameraTriggerRatio)
                if (targetCameraY < cameraY) {
                    cameraY = targetCameraY

                    if (cameraY <= nextPatrolSpawnCameraY) {
                        val spawnX = Random.nextFloat() * (screenWidth - droneRadius * 2) + droneRadius
                        val spawnY = cameraY - droneRadius // 화면 맨 위 바로 바깥에서 등장
                        val direction = if (Random.nextBoolean()) 1f else -1f

                        drones = drones + Drone(
                            x = spawnX,
                            y = spawnY,
                            type = DroneType.PATROL,
                            vx = direction * patrolDroneSpeed
                        )

                        // 다음 왕복 드론까지 400 ~ 900px 랜덤 높이 간격 설정
                        nextPatrolSpawnCameraY = cameraY - Random.nextInt(400, 901).toFloat()
                    }
                }

                //드론 이동 (종류에 따라 추적 / 좌우 왕복) + 지나간 왕복 드론 정리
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

                                // 좌우 벽에 닿으면 방향 반전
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
                        // 왕복 드론이 화면 아래로 완전히 지나가면 메모리 정리
                        drone.type == DroneType.CHASE ||
                                drone.y <= cameraY + screenHeight + droneRadius * 2
                    }

                //총알 이동 및 현재 카메라 화면 밖 총알 제거
                val movedBullets = bullets
                    .map { b -> b.copy(x = b.x + b.vx, y = b.y + b.vy) }
                    .filter { b ->
                        b.x in -bulletRadius..(screenWidth + bulletRadius) &&
                                b.y in (cameraY - bulletRadius)..(cameraY + screenHeight + bulletRadius)
                    }

                //총알과 드론 충돌 판정 (추적/왕복 드론 모두 동일하게 명중 시 재장전)
                val remainingBullets = mutableListOf<Bullet>()
                val remainingDrones = drones.toMutableList()
                var hitAnyDrone = false

                for (bullet in movedBullets) {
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
            }
            delay(16L)
        }
    }

    // 드론 생성 전용 루프 (첫 터치 후 0.5초 ~ 1초 랜덤 간격)
    LaunchedEffect(hasStarted) {
        if (!hasStarted) return@LaunchedEffect

        while (true) {
            delay(Random.nextLong(800L, 1301L))
            if (screenWidth > 0f && screenHeight > 0f) {
                val spawnX = Random.nextFloat() * (screenWidth - droneRadius * 2) + droneRadius
                val spawnY = cameraY + screenHeight + droneRadius
                drones = drones + Drone(x = spawnX, y = spawnY)
            }
        }
    }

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
                            if (currentAmmo <= 0) return@detectTapGestures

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
            //땅 그리기
            val groundTopY = size.height - groundHeight
            drawRect(
                color = Color(0xFF607D8B),
                topLeft = Offset(0f, groundTopY - cameraY),
                size = Size(size.width, groundHeight)
            )

            //드론 그리기 (종류별 색상 구분)
            drones.forEach { drone ->
                val droneColor = when (drone.type) {
                    DroneType.CHASE -> Color(0xFFBA68C8)  // 보라색 (추적)
                    DroneType.PATROL -> Color(0xFF4FC3F7) // 하늘색 (좌우 왕복)
                }
                drawCircle(
                    color = droneColor,
                    radius = droneRadius,
                    center = Offset(drone.x, drone.y - cameraY)
                )
            }

            //총알 그리기
            bullets.forEach { bullet ->
                drawCircle(
                    color = Color(0xFFFF5252),
                    radius = bulletRadius,
                    center = Offset(bullet.x, bullet.y - cameraY)
                )
            }

            //캐릭터 그리기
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

        // 임시 높이 UI (오른쪽 상단)
        Text(
            text = "높이: ${(-cameraY / 10).toInt()}m",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
        )
    }
}