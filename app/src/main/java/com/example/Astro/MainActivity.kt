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
    //화면 크기와 캐릭터 상태
    var screenWidth by remember { mutableFloatStateOf(0f) }
    var screenHeight by remember { mutableFloatStateOf(0f) }

    var playerX by remember { mutableFloatStateOf(0f) }
    var playerY by remember { mutableFloatStateOf(0f) }
    var velocityY by remember { mutableFloatStateOf(0f) }

    val playerRadius = 40f
    val gravity = 0.8f

    //코루틴 기반 게임 루프
    LaunchedEffect(Unit) {
        while (true) {
            if (screenHeight > 0f) {
                velocityY += gravity
                playerY += velocityY

                // 바닥에 닿으면 멈추기
                val floorY = screenHeight - playerRadius
                if (playerY >= floorY) {
                    playerY = floorY
                    velocityY = 0f
                }
            }
            delay(16L)
        }
    }

    //화면에 그리기
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1E1E2E))
            .onSizeChanged { size ->
                //캐릭터 시작 위치 지정
                if (screenWidth == 0f) {
                    playerX = size.width / 2f
                    playerY = size.height / 3f
                }
                screenWidth = size.width.toFloat()
                screenHeight = size.height.toFloat()
            }
    ) {
        // 캐릭터
        drawCircle(
            color = Color(0xFFFFD54F),
            radius = playerRadius,
            center = Offset(playerX, playerY)
        )
    }
}