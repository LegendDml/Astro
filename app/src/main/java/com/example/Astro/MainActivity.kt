package com.example.Astro 

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size // 사각형 크기를 지정하기 위해 추가
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.delay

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
    var velocityY by remember { mutableFloatStateOf(0f) }

    val playerRadius = 40f
    val gravity = 0.8f
    val groundHeight = 200f // 땅 높이

    // 코루틴 기반 게임 루프
    LaunchedEffect(Unit) {
        while (true) {
            if (screenHeight > 0f) {
                velocityY += gravity
                playerY += velocityY

                // 땅 윗면 좌표에서 캐릭터 반지름만큼 뺀 곳이 멈출 위치
                val groundTopY = screenHeight - groundHeight
                val floorY = groundTopY - playerRadius

                if (playerY >= floorY) {
                    playerY = floorY
                    velocityY = 0f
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
                    // 처음부터 땅 위에 딱 붙어서 시작
                    playerY = size.height - groundHeight - playerRadius
                }
                screenWidth = size.width.toFloat()
                screenHeight = size.height.toFloat()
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