package com.example.Astro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.delay
import kotlin.math.hypot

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

    val playerRadius = 40f
    val gravity = 0.8f //중력
    val groundHeight = 200f // 땅 높이
    val recoilPower = 24f //반동 세기
    val wallBounce = 0.8f //벽 반사 탄성



    // 코루틴 기반 게임 루프
    LaunchedEffect(Unit) {
        while (true) {
            if (screenWidth > 0f && screenHeight > 0f) {
                velocityY += gravity
                playerX += velocityX
                playerY += velocityY

                // 1. 좌우 벽 충돌 및 튕김 판정
                if (playerX < playerRadius) {
                    playerX = playerRadius
                    velocityX = -velocityX * wallBounce
                } else if (playerX > screenWidth - playerRadius) {
                    playerX = screenWidth - playerRadius
                    velocityX = -velocityX * wallBounce
                }

                // 2. 땅 충돌 판정
                val floorY = screenHeight - groundHeight - playerRadius
                if (playerY >= floorY) {
                    playerY = floorY
                    velocityY = 0f
                    velocityX = 0f
                }
            }
            delay(16L)
        }
    }

    // 화면 그리기
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1E1E2E))
            .onSizeChanged { size ->
                if (screenWidth == 0f) {
                    playerX = size.width / 2f
                    // 땅 위에 딱 붙어서 시작
                    playerY = size.height - groundHeight - playerRadius
                }
                screenWidth = size.width.toFloat()
                screenHeight = size.height.toFloat()
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { touchOffset ->
                        // 캐릭터 중심에서 터치 지점까지의 방향 벡터
                        val dx = touchOffset.x - playerX
                        val dy = touchOffset.y - playerY
                        val distance = hypot(dx, dy)

                        if (distance > 0f) {
                            // 거리로 나눠 방향만 남긴 뒤(정규화), 반대(-) 방향으로 반동 적용
                            velocityX = -(dx / distance) * recoilPower
                            velocityY = -(dy / distance) * recoilPower
                        }
                    }
                )
            }
    ) {
        //땅 그리기
        val groundTopY = size.height - groundHeight
        drawRect(
            color = Color(0xFF607D8B),
            topLeft = Offset(0f, groundTopY),
            size = Size(size.width, groundHeight)
        )

        //캐릭터 그리기
        if (screenWidth > 0f) {
            drawCircle(
                color = Color(0xFFFFD54F),
                radius = playerRadius,
                center = Offset(playerX, playerY)
            )
        }
    }
}