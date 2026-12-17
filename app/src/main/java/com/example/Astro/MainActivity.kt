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

data class Bullet(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float
)

// 드론 정보
data class Drone(
    val x: Float,
    val y: Float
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

    val maxAmmo = 5
    var currentAmmo by remember { mutableIntStateOf(maxAmmo) }
    var bullets by remember { mutableStateOf(emptyList<Bullet>()) }

    // 게임 시작 여부와 드론 상태
    var hasStarted by remember { mutableStateOf(false) }
    var drones by remember { mutableStateOf(emptyList<Drone>()) }
    var spawnTimerMs by remember { mutableIntStateOf(0) }

    val playerRadius = 40f
    val bulletRadius = 12f //총알 크기
    val droneRadius = 35f //드론 크기
    val bulletSpeed = 35f //총알 속도
    val droneSpeed = 5f //드론 속도
    val gravity = 0.8f //중력
    val groundHeight = 200f // 땅 높이
    val recoilPower = 24f //반동 세기
    val wallBounce = 0.8f //벽 반사 탄성




    // 코루틴 기반 게임 루프
    LaunchedEffect(Unit) {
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

                // 4. 첫 터치 이후부터 아래쪽에서 랜덤 간격으로 드론 생성
                if (hasStarted) {
                    spawnTimerMs -= 16
                    if (spawnTimerMs <= 0) {
                        val spawnX = Random.nextFloat() * (screenWidth - droneRadius * 2) + droneRadius
                        val spawnY = screenHeight + droneRadius
                        drones = drones + Drone(x = spawnX, y = spawnY)

                        // 다음 드론까지 1.5초 ~ 3초 랜덤 대기
                        spawnTimerMs = Random.nextInt(1500, 3000)
                    }
                }

                // 5. 드론이 플레이어를 향해 이동
                drones = drones.map { drone ->
                    val dx = playerX - drone.x
                    val dy = playerY - drone.y
                    val distance = hypot(dx, dy)
                    if (distance > 0f) {
                        drone.copy(
                            x = drone.x + (dx / distance) * droneSpeed,
                            y = drone.y + (dy / distance) * droneSpeed
                        )
                    } else {
                        drone
                    }
                }

                // 6. 총알 이동 및 화면 밖 총알 제거
                val movedBullets = bullets
                    .map { b -> b.copy(x = b.x + b.vx, y = b.y + b.vy) }
                    .filter { b ->
                        b.x in -bulletRadius..(screenWidth + bulletRadius) &&
                                b.y in -bulletRadius..(screenHeight + bulletRadius)
                    }

                // 7. 총알과 드론 충돌 판정
                val remainingBullets = mutableListOf<Bullet>()
                val remainingDrones = drones.toMutableList()
                var hitAnyDrone = false

                for (bullet in movedBullets) {
                    val hitIndex = remainingDrones.indexOfFirst { drone ->
                        hypot(bullet.x - drone.x, bullet.y - drone.y) <= bulletRadius + droneRadius
                    }

                    if (hitIndex != -1) {
                        // 명중하면 해당 드론과 총알 모두 제외
                        remainingDrones.removeAt(hitIndex)
                        hitAnyDrone = true
                    } else {
                        remainingBullets.add(bullet)
                    }
                }

                if (hitAnyDrone) {
                    currentAmmo = maxAmmo // 명중 시 탄약 최대치 재장전
                }
                bullets = remainingBullets
                drones = remainingDrones
            }
            delay(16L)
        }
    }

    // 화면 그리기
    // Box 사용 -> Canvas(게임 화면) 위에 Text(UI)를 겹침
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

                            val dx = touchOffset.x - playerX
                            val dy = touchOffset.y - playerY
                            val distance = hypot(dx, dy)

                            if (distance > 0f) {
                                // 첫 발사 시 드론 스폰 시작
                                if (!hasStarted) {
                                    hasStarted = true
                                    spawnTimerMs = Random.nextInt(1000, 2500)
                                }

                                val dirX = dx / distance
                                val dirY = dy / distance

                                // 캐릭터 반대 방향 반동
                                velocityX = -dirX * recoilPower
                                velocityY = -dirY * recoilPower

                                // 터치 방향으로 총알 발사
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
                topLeft = Offset(0f, groundTopY),
                size = Size(size.width, groundHeight)
            )

            // 2. 드론 그리기 (보라색 원)
            drones.forEach { drone ->
                drawCircle(
                    color = Color(0xFFBA68C8),
                    radius = droneRadius,
                    center = Offset(drone.x, drone.y)
                )
            }

            // 3. 총알 그리기
            bullets.forEach { bullet ->
                drawCircle(
                    color = Color(0xFFFF5252),
                    radius = bulletRadius,
                    center = Offset(bullet.x, bullet.y)
                )
            }

            // 4. 캐릭터 그리기
            if (screenWidth > 0f) {
                drawCircle(
                    color = Color(0xFFFFD54F),
                    radius = playerRadius,
                    center = Offset(playerX, playerY)
                )
            }
        }

        // 임시 탄약 UI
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
    }
}