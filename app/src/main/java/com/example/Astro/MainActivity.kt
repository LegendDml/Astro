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

data class Bullet(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float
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

    val playerRadius = 40f
    val bulletRadius = 12f
    val bulletSpeed = 35f
    val gravity = 0.8f //중력
    val groundHeight = 200f // 땅 높이
    val recoilPower = 24f //반동 세기
    val wallBounce = 0.8f //벽 반사 탄성



    // 코루틴 기반 게임 루프
    // 코루틴 기반 게임 루프
    LaunchedEffect(Unit) {
        while (true) {
            if (screenWidth > 0f && screenHeight > 0f) {
                // 캐릭터 이동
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

                // 땅 충돌 및 재장전
                val floorY = screenHeight - groundHeight - playerRadius
                if (playerY >= floorY) {
                    playerY = floorY
                    velocityX = 0f
                    velocityY = 0f
                    currentAmmo = maxAmmo // 땅에 닿으면 최대치로 재장전
                }

                // 총알 이동 및 화면 밖 총알 제거
                bullets = bullets
                    .map { b -> b.copy(x = b.x + b.vx, y = b.y + b.vy) }
                    .filter { b ->
                        b.x in -bulletRadius..(screenWidth + bulletRadius) &&
                                b.y in -bulletRadius..(screenHeight + bulletRadius)
                    }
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
                            // 탄약이 0이면 아무 일도 일어나지 않음
                            if (currentAmmo <= 0) return@detectTapGestures

                            val dx = touchOffset.x - playerX
                            val dy = touchOffset.y - playerY
                            val distance = hypot(dx, dy)

                            if (distance > 0f) {
                                val dirX = dx / distance
                                val dirY = dy / distance

                                // 캐릭터는 터치 반대 방향으로 반동
                                velocityX = -dirX * recoilPower
                                velocityY = -dirY * recoilPower

                                // 총알은 터치한 방향으로 발사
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

            // 2. 총알 그리기
            bullets.forEach { bullet ->
                drawCircle(
                    color = Color(0xFFFF5252),
                    radius = bulletRadius,
                    center = Offset(bullet.x, bullet.y)
                )
            }

            // 3. 캐릭터 그리기
            if (screenWidth > 0f) {
                drawCircle(
                    color = Color(0xFFFFD54F),
                    radius = playerRadius,
                    center = Offset(playerX, playerY)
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
    }
}