package com.example.Astro

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.random.Random
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.atan2
import android.util.Log
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.withFrameNanos
// 전체 UI에서 공통으로 사용하는 폰트 (res/font/dunggeunmo.ttf)
val GameFont = FontFamily(Font(R.font.dunggeunmo))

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
// 장애물 종류
enum class ObstacleType {
    LEFT_WALL_SPIKE,  // 왼쪽 벽 가시 (leftspike)
    RIGHT_WALL_SPIKE, // 오른쪽 벽 가시 (rightspike)
    MOVING            // 좌우 왕복 가시 (movingspike)
}
// 가시 끝 투명 여백을 감안해 히트박스를 살짝 안쪽으로 줄여서 충돌 판정
private fun isCircleIntersectingObstacle(
    cx: Float,
    cy: Float,
    radius: Float,
    obstacle: Obstacle,
    paddingRatio: Float = 0.18f // 0.15 ~ 0.25 사이로 조절 (클수록 판정이 여유로워짐)
): Boolean {
    val padX = obstacle.width * paddingRatio
    val padY = obstacle.height * paddingRatio

    val (hitX, hitW) = when (obstacle.type) {
        // 왼쪽 벽 가시: 벽쪽(왼쪽)은 붙이고, 가시가 튀어나온 오른쪽 끝만 안쪽으로 축소
        ObstacleType.LEFT_WALL_SPIKE -> obstacle.x to (obstacle.width - padX)
        // 오른쪽 벽 가시: 벽쪽(오른쪽)은 붙이고, 가시가 튀어나온 왼쪽 끝만 안쪽으로 축소
        ObstacleType.RIGHT_WALL_SPIKE -> (obstacle.x + padX) to (obstacle.width - padX)
        // 왕복 가시: 양쪽 끝 모두 안쪽으로 축소
        ObstacleType.MOVING -> (obstacle.x + padX) to (obstacle.width - padX * 2f)
    }
    val hitY = obstacle.y + padY
    val hitH = obstacle.height - padY * 2f

    return isCircleIntersectingRect(
        cx = cx,
        cy = cy,
        radius = radius,
        rx = hitX,
        ry = hitY,
        rw = hitW.coerceAtLeast(1f),
        rh = hitH.coerceAtLeast(1f)
    )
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
// 드론 파괴 시 한 번 재생되고 사라지는 폭발 이펙트
data class Explosion(
    val x: Float,
    val y: Float,
    val elapsedMs: Int = 0
)

// 총알 발사 시 한 번 재생되고 사라지는 발사 이펙트
data class ShotEffect(
    val x: Float,
    val y: Float,
    val angleDegrees: Float,
    val elapsedMs: Int = 0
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
// 별도로 분리한 타이틀 화면 컴포저블
@Composable
fun TitleOverlay(
    bestHeight: Int,
    groundHeightPx: Float,
    onDismiss: () -> Unit
) {
    // TAP TO SHOT 투명도 깜빡임 애니메이션
    val infiniteTransition = rememberInfiniteTransition(label = "tapToShotBlink")
    val blinkAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blinkAlpha"
    )

    // 땅 영역 높이(px)를 dp로 변환해 플레이어 바로 아래 영역에 문구 배치
    val groundHeightDp = with(LocalDensity.current) { groundHeightPx.toDp() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // 첫 터치는 타이틀만 닫고 아래 Canvas(총알 발사)로 이벤트를 넘기지 않음
                detectTapGestures(
                    onPress = {
                        onDismiss()
                    }
                )
            }
    ) {
        // 상단: 화면 약 1/3 크기 로고 + 바로 아래 왼쪽 노란색 최고 기록
        Column(
            horizontalAlignment = Alignment.Start,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.logo),
                contentDescription = "AstroCat Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.33f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "BEST ${bestHeight}m",
                color = Color(0xFFFFD54F),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = GameFont
            )
        }

        // 하단(플레이어 아래 땅 영역): 깜빡이는 TAP TO SHOT 문구
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(groundHeightDp)
        ) {
            Text(
                text = "TAP TO SHOT",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = GameFont,
                modifier = Modifier.alpha(blinkAlpha)
            )
        }
    }
}
// 플레이 중 화면에 뜨는 인게임 HUD 컴포저블

@Composable
fun InGameHud(
    currentAmmo: Int,
    maxAmmo: Int,
    reachedHeight: Int,
    bestHeight: Int,
    onPauseClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 1. 현재 높이 & 최고 기록 (중앙 상단으로 이동)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 16.dp)
        ) {
            Text(
                text = "높이: ${reachedHeight}m",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = GameFont
            )
            Text(
                text = "최고: ${bestHeight}m",
                color = Color(0xFFFFD54F),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = GameFont
            )
        }

        // 2. 일시정지 버튼 (우측 상단, R.drawable.pausebutton)
        Image(
            painter = painterResource(id = R.drawable.pausebutton),
            contentDescription = "일시정지",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
                .size(44.dp)
                .clickable { onPauseClick() }
        )

        // 3. 탄약 스프라이트 5개 세로 배치 (우측 하단)
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 24.dp)
        ) {
            for (i in 0 until maxAmmo) {
                val isFilled = i >= (maxAmmo - currentAmmo)
                val bulletRes = if (isFilled) {
                    R.drawable.uibullet
                } else {
                    R.drawable.uibulletused
                }

                Image(
                    painter = painterResource(id = bulletRes),
                    contentDescription = if (isFilled) "남은 탄약" else "사용한 탄약",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
    }
}
// 모서리 비율은 유지하고 변과 중앙만 늘려주는 9-슬라이스 컨테이너
@Composable
fun NineSliceBox(
    resId: Int,
    modifier: Modifier = Modifier,
    cornerFraction: Float = 0.25f, // 원본 이미지에서 모서리가 차지하는 비율 (0.1 ~ 0.4 조절)
    cornerSize: Dp = 18.dp,        // 화면에 그려질 모서리 크기
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val bitmap = ImageBitmap.imageResource(id = resId)

    Box(
        contentAlignment = contentAlignment,
        modifier = modifier.drawBehind {
            val imgW = bitmap.width
            val imgH = bitmap.height
            val dstW = size.width.toInt()
            val dstH = size.height.toInt()
            if (imgW < 4 || imgH < 4 || dstW < 4 || dstH < 4) return@drawBehind

            val maxSrcC = (minOf(imgW, imgH) - 1) / 2
            val srcC = (minOf(imgW, imgH) * cornerFraction).toInt().coerceIn(1, maxSrcC)
            val dstC = cornerSize.toPx().toInt().coerceIn(1, minOf(dstW, dstH) / 2)

            val srcX = intArrayOf(0, srcC, imgW - srcC)
            val srcW = intArrayOf(srcC, imgW - srcC * 2, srcC)
            val srcY = intArrayOf(0, srcC, imgH - srcC)
            val srcH = intArrayOf(srcC, imgH - srcC * 2, srcC)

            val dstX = intArrayOf(0, dstC, dstW - dstC)
            val dstWArr = intArrayOf(dstC, dstW - dstC * 2, dstC)
            val dstY = intArrayOf(0, dstC, dstH - dstC)
            val dstHArr = intArrayOf(dstC, dstH - dstC * 2, dstC)

            // 이미지를 3x3(9조각)으로 나눠 모서리는 고정, 변과 중앙만 늘려서 그리기
            for (row in 0..2) {
                for (col in 0..2) {
                    if (srcW[col] > 0 && srcH[row] > 0 && dstWArr[col] > 0 && dstHArr[row] > 0) {
                        drawImage(
                            image = bitmap,
                            srcOffset = IntOffset(srcX[col], srcY[row]),
                            srcSize = IntSize(srcW[col], srcH[row]),
                            dstOffset = IntOffset(dstX[col], dstY[row]),
                            dstSize = IntSize(dstWArr[col], dstHArr[row])
                        )
                    }
                }
            }
        },
        content = content
    )
}

// 일시정지 화면 오버레이 컴포저블
@Composable
fun PauseOverlay(
    onResume: () -> Unit,
    onRestart: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            // 일시정지 중 배경을 눌러도 뒤쪽 Canvas(발사)로 터치가 넘어가지 않게 차단
            .pointerInput(Unit) {
                detectTapGestures { }
            }
    ) {
        // 화면 중앙의 넉넉한 사각형 패널 (R.drawable.panel)
        NineSliceBox(
            resId = R.drawable.panel,
            cornerFraction = 0.25f,
            cornerSize = 22.dp,
            modifier = Modifier.fillMaxWidth(0.78f)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 36.dp)
            ) {
                Text(
                    text = "PAUSED",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = GameFont
                )

                Spacer(modifier = Modifier.height(28.dp))

                // 계속하기 버튼 (R.drawable.button1)
                NineSliceBox(
                    resId = R.drawable.button1,
                    cornerFraction = 0.25f,
                    cornerSize = 14.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .clickable { onResume() }
                ) {
                    Text(
                        text = "계속하기",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = GameFont
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 다시하기 버튼 (타이틀 화면으로 복귀)
                NineSliceBox(
                    resId = R.drawable.button1,
                    cornerFraction = 0.25f,
                    cornerSize = 14.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .clickable { onRestart() }
                ) {
                    Text(
                        text = "처음부터",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = GameFont
                    )
                }
            }
        }
    }
}
// 게임 오버 화면 오버레이 컴포저블
@Composable
fun GameOverOverlay(
    reachedHeight: Int,
    bestHeight: Int,
    onRestart: () -> Unit
) {
    // 카운트 업 연출용 표시 높이 상태
    var displayedHeight by remember(reachedHeight) { mutableIntStateOf(0) }

    // 게임 오버 화면이 뜨면 0m부터 도달 높이까지 코루틴으로 카운트 업
    LaunchedEffect(reachedHeight) {
        displayedHeight = 0
        if (reachedHeight <= 0) return@LaunchedEffect

        Log.d("CoroutineTest", "[게임오버 카운트업] 시작 (target=${reachedHeight}m)")
        try {
            val totalDurationMs = 600L
            val steps = reachedHeight.coerceIn(1, 40)
            val stepDelay = (totalDurationMs / steps).coerceAtLeast(16L)

            for (step in 1..steps) {
                displayedHeight = (reachedHeight * step) / steps
                delay(stepDelay)
            }
            displayedHeight = reachedHeight
        } finally {
            Log.d("CoroutineTest", "[게임오버 카운트업] 종료/취소")
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            // 뒤쪽 Canvas(총알 발사) 및 HUD 버튼으로 터치가 넘어가지 않게 차단
            .pointerInput(Unit) {
                detectTapGestures { }
            }
    ) {
        // 일시정지 패널(0.78f)보다 조금 더 큰 패널 (R.drawable.panel)
        NineSliceBox(
            resId = R.drawable.panel,
            cornerFraction = 0.25f,
            cornerSize = 24.dp,
            modifier = Modifier.fillMaxWidth(0.86f)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 40.dp)
            ) {
                // 1. 상단 여백 살짝 + GAMEOVER 문구
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "GAMEOVER",
                    color = Color(0xFFFF5252),
                    fontSize = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = GameFont
                )

                // 2. 여백 + 이번 판 도달 높이 (카운트 업)
                Spacer(modifier = Modifier.height(32.dp))
                Text(
                    text = "${displayedHeight}m",
                    color = Color.White,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = GameFont
                )

                // 3. 그 밑에 작게 최고 기록 표시
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "best: ${bestHeight}m",
                    color = Color(0xFFFFD54F),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = GameFont
                )

                // 4. 하단 중앙 처음으로 버튼 (R.drawable.button1)
                Spacer(modifier = Modifier.height(40.dp))
                NineSliceBox(
                    resId = R.drawable.button1,
                    cornerFraction = 0.25f,
                    cornerSize = 14.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .height(60.dp)
                        .clickable { onRestart() }
                ) {
                    Text(
                        text = "처음으로",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = GameFont
                    )
                }
            }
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
    var reachedHeight by remember { mutableIntStateOf(0) } // 플레이어 시작 위치(0m) 기준 최고 도달 높이

    // 다음 왕복 드론이 생성될 목표 카메라 높이
    var nextPatrolSpawnCameraY by remember {
        mutableFloatStateOf(-Random.nextInt(450, 851).toFloat())
    }
    var nextObstacleSpawnCameraY by remember {
        mutableFloatStateOf(-Random.nextInt(650, 1151).toFloat())
    }

    val maxAmmo = 5
    var currentAmmo by remember { mutableIntStateOf(maxAmmo) }
    var bullets by remember { mutableStateOf(emptyList<Bullet>()) }

    // 게임 시작 여부와 드론 상태 (타이머 변수 제거)
    var showTitle by remember { mutableStateOf(true) } // 타이틀 화면 표시 여부
    var hasStarted by remember { mutableStateOf(false) }
    var isGameOver by remember { mutableStateOf(false) } // 게임 오버 상태 추가
    var isPaused by remember { mutableStateOf(false) } // 일시정지 상태

    // 플레이어 스프라이트 이미지 로드
    val playerGround1 = ImageBitmap.imageResource(id = R.drawable.player_ground1)
    val playerGround2 = ImageBitmap.imageResource(id = R.drawable.player_ground2)
    val playerGround3 = ImageBitmap.imageResource(id = R.drawable.player_ground3)
    val playerGroundFrames = remember(playerGround1, playerGround2, playerGround3) {
        listOf(playerGround1, playerGround2, playerGround3, playerGround2) // 1 - 2 - 3 - 2 순서
    }
    val playerIdleBitmap = ImageBitmap.imageResource(id = R.drawable.player_idle)
    val playerShootBitmap = ImageBitmap.imageResource(id = R.drawable.player_shoot)
    val playerDeadBitmap = ImageBitmap.imageResource(id = R.drawable.player_dead)

    // 플레이어 애니메이션 상태
    var isOnGround by remember { mutableStateOf(true) }
    var groundAnimStep by remember { mutableIntStateOf(0) }
    var shootAnimTimerMs by remember { mutableIntStateOf(0) }

    // 드론 & 파괴 이펙트 스프라이트 이미지 로드
    val redDroneFrames = remember {
        listOf(
            R.drawable.red_1,
            R.drawable.red_2,
            R.drawable.red_3,
            R.drawable.red_4
        )
    }.map { ImageBitmap.imageResource(id = it) }

    val flyingDroneFrames = remember {
        listOf(
            R.drawable.flying_1,
            R.drawable.flying_2,
            R.drawable.flying_3,
            R.drawable.flying_4
        )
    }.map { ImageBitmap.imageResource(id = it) }

    val deadEffectFrames = remember {
        listOf(
            R.drawable.dead_1,
            R.drawable.dead_2,
            R.drawable.dead_3,
            R.drawable.dead_4
        )
    }.map { ImageBitmap.imageResource(id = it) }

    // 드론 애니메이션 프레임 & 폭발 이펙트 목록
    var droneAnimStep by remember { mutableIntStateOf(0) }
    var explosions by remember { mutableStateOf(emptyList<Explosion>()) }

    var drones by remember { mutableStateOf(emptyList<Drone>()) }
    var obstacles by remember { mutableStateOf(emptyList<Obstacle>()) }

    // 총알 & 발사 이펙트 스프라이트 이미지 로드
    val bulletBitmap = ImageBitmap.imageResource(id = R.drawable.bullet)
    val shotEffectFrames = remember {
        listOf(
            R.drawable.shot_1,
            R.drawable.shot_2
        )
    }.map { ImageBitmap.imageResource(id = it) }

    // 장애물 스프라이트 이미지 로드 (낱개 PNG)
    val leftSpikeBitmap = ImageBitmap.imageResource(id = R.drawable.leftspike)
    val rightSpikeBitmap = ImageBitmap.imageResource(id = R.drawable.rightspike)
    val movingSpikeBitmap = ImageBitmap.imageResource(id = R.drawable.movingspike)
    // 발사 이펙트 목록
    var shotEffects by remember { mutableStateOf(emptyList<ShotEffect>()) }

    val playerRadius = 100f
    val playerSpriteSize = (playerRadius * 3f).toInt() // 실제 이미지 크기에 맞게 조절
    val bulletRadius = 12f //총알 크기
    val bulletSpriteHeight = 70    // 총알 세로 크기 (가로는 원본 비율 유지)
    val shotEffectHeight = 100     // 발사 이펙트 세로 크기
    val shotEffectOffset = 90f     // 플레이어 중심에서 발사 방향으로 띄울 거리
    val shotEffectFrameMs = 60     // 발사 이펙트 프레임당 시간
    val droneRadius = 50f //드론 크기
    val chaseDroneHeight = 140 // 추적 드론 세로 크기
    val bulletSpeed = 35f //총알 속도
    val chaseDroneSpeed = 10f   // 추적 드론 속도
    val patrolDroneSpeed = 7f  // 좌우 왕복 드론 속도
    val patrolDroneWidth = 180 // 왕복 드론 가로 크기
    val deadEffectSize = 150 // 파괴 이펙트 크기
    val deadEffectFrameMs = 80 // 파괴 이펙트 프레임당 시간
    val wallObstacleHeight = 260f
    val leftWallObstacleWidth =
        wallObstacleHeight * (leftSpikeBitmap.width.toFloat() / leftSpikeBitmap.height.toFloat())
    val rightWallObstacleWidth =
        wallObstacleHeight * (rightSpikeBitmap.width.toFloat() / rightSpikeBitmap.height.toFloat())
    val movingObstacleWidth = 220f
    val movingObstacleHeight =
        movingObstacleWidth / (movingSpikeBitmap.width.toFloat() / movingSpikeBitmap.height.toFloat())

    val obstacleHitboxPaddingRatio = 0.18f // 가시 끝 투명 여백 보정 비율
    val movingObstacleSpeed = 6f     // 왕복 장애물 이동 속도
    val minSpawnVerticalGap = 420f // 왕복 드론과 장애물 사이 최소 세로 간격
    val patrolSpawnChance = 0.65f    // 왕복 드론 생성 확률 (35% 확률로 빈 구간)
    val obstacleSpawnChance = 0.6f   // 장애물 생성 확률 (40% 확률로 빈 구간)
    val gravity = 0.8f //중력
    // 바닥 높이
    val groundHeight = 500f
    val heightPixelsPerMeter = 10f   // 1m당 픽셀 수
    val initialSpawnClearance = 450f // 초반 상단 스폰 시 플레이어 머리 위로 비워둘 안전 여백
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
    // 바닥 높이에 맞춘 플레이어 시작 Y 좌표 (0m 기준점)
    fun getStartPlayerY(): Float = screenHeight - groundHeight - playerRadius

    // 타이틀이 닫힐 때 플레이어 머리 위 안전 거리 바깥(화면 상단)에 드론·장애물을 미리 배치
    fun spawnInitialUpperEntities() {
        if (screenWidth <= 0f || screenHeight <= 0f) return

        val safeBottomY = getStartPlayerY() - playerRadius - initialSpawnClearance
        if (safeBottomY <= 0f) return

        val initialDrones = mutableListOf<Drone>()
        val initialObstacles = mutableListOf<Obstacle>()

        // 첫 2개는 왕복 드론과 장애물이 최소 1개씩 섞여 나오도록 랜덤 순서 지정
        val spawnOrder = mutableListOf(true, false).apply { shuffle() }
        var spawnIndex = 0
        var currentBottomY = safeBottomY

        while (currentBottomY > 0f) {
            // 첫 1개는 상단에 배치하고, 그 위는 40% 확률로 비워둠
            if (spawnIndex > 0 && Random.nextFloat() > 0.6f) {
                currentBottomY -= minSpawnVerticalGap
                spawnIndex++
                continue
            }

            val spawnPatrolDrone = if (spawnIndex < spawnOrder.size) {
                spawnOrder[spawnIndex]
            } else {
                Random.nextBoolean()
            }
            spawnIndex++

            if (spawnPatrolDrone) {
                val itemHeight = droneRadius * 2f
                val topY = currentBottomY - itemHeight
                if (topY < 0f) break

                val maxSpawnX = (screenWidth - droneRadius * 2f).coerceAtLeast(0f)
                val spawnX = Random.nextFloat() * maxSpawnX + droneRadius
                val direction = if (Random.nextBoolean()) 1f else -1f

                initialDrones.add(
                    Drone(
                        x = spawnX,
                        y = topY + droneRadius,
                        type = DroneType.PATROL,
                        vx = direction * patrolDroneSpeed
                    )
                )
                currentBottomY = topY - minSpawnVerticalGap - Random.nextInt(80, 221).toFloat()
            } else {
                val isWallSpike = Random.nextBoolean()
                val itemHeight = if (isWallSpike) wallObstacleHeight else movingObstacleHeight
                val topY = currentBottomY - itemHeight
                if (topY < 0f) break

                val obstacle = if (isWallSpike) {
                    if (Random.nextBoolean()) {
                        Obstacle(
                            x = 0f,
                            y = topY,
                            width = leftWallObstacleWidth,
                            height = wallObstacleHeight,
                            type = ObstacleType.LEFT_WALL_SPIKE
                        )
                    } else {
                        Obstacle(
                            x = screenWidth - rightWallObstacleWidth,
                            y = topY,
                            width = rightWallObstacleWidth,
                            height = wallObstacleHeight,
                            type = ObstacleType.RIGHT_WALL_SPIKE
                        )
                    }
                } else {
                    val maxSpawnX = (screenWidth - movingObstacleWidth).coerceAtLeast(0f)
                    val spawnX = Random.nextFloat() * maxSpawnX
                    val direction = if (Random.nextBoolean()) 1f else -1f
                    Obstacle(
                        x = spawnX,
                        y = topY,
                        width = movingObstacleWidth,
                        height = movingObstacleHeight,
                        type = ObstacleType.MOVING,
                        vx = direction * movingObstacleSpeed
                    )
                }

                initialObstacles.add(obstacle)
                currentBottomY = topY - minSpawnVerticalGap - Random.nextInt(80, 221).toFloat()
            }
        }

        drones = initialDrones
        obstacles = initialObstacles
    }
    //초기화 함수
    // 다시 시작 시 타이틀 화면이 켜진 초기 상태로 복귀
    fun resetGame() {
        playerX = screenWidth / 2f
        playerY = getStartPlayerY()
        velocityX = 0f
        velocityY = 0f
        cameraY = 0f
        reachedHeight = 0
        nextPatrolSpawnCameraY = -Random.nextInt(450, 851).toFloat()
        nextObstacleSpawnCameraY = -Random.nextInt(650, 1151).toFloat()
        currentAmmo = maxAmmo
        bullets = emptyList()
        drones = emptyList()
        obstacles = emptyList()
        showTitle = true
        hasStarted = false
        isGameOver = false
        isPaused = false
        isOnGround = true
        groundAnimStep = 0
        shootAnimTimerMs = 0
        explosions = emptyList()
        droneAnimStep = 0
        shotEffects = emptyList()
    }
    // 백그라운드 전환 / 화면 이탈(홈 버튼, 앱 전환, 화면 꺼짐 등) 시 자동 일시정지
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                // 플레이 중일 때만 일시정지 켜기 (타이틀·게임오버 화면과 겹침 방지)
                if (!showTitle && !isGameOver && !isPaused) {
                    Log.d("CoroutineTest", "[생명주기] 화면 이탈/백그라운드 전환 -> 자동 일시정지")
                    isPaused = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    //게임 물리 및 충돌 루프 (게임 오버 시 즉시 정지, 재시작 시 자동 재가동)
    LaunchedEffect(isGameOver, isPaused) {
        if (isGameOver || isPaused) return@LaunchedEffect

        Log.d("CoroutineTest", "[물리 루프] 시작")
        //실험
        var lastFrameNs = System.nanoTime()
        var frameCount = 0
        var sumMs = 0.0
        var minMs = Double.MAX_VALUE
        var maxMs = 0.0
        try {while (true) {
            val frameTimeNs = withFrameNanos { it }
            if (lastFrameNs != 0L) {
                val diffMs = (frameTimeNs - lastFrameNs) / 1_000_000.0
                frameCount++
                sumMs += diffMs
                if (diffMs < minMs) minMs = diffMs
                if (diffMs > maxMs) maxMs = diffMs

                if (frameCount == 100) {
                    val avgMs = sumMs / frameCount
                    val fps = if (avgMs > 0.0) 1000.0 / avgMs else 0.0
                    Log.d(
                        "FrameTest",
                        String.format(
                            "[withFrameNanos] 평균=%.2fms (min=%.2f, max=%.2f), FPS=%.1f",
                            avgMs, minMs, maxMs, fps
                        )
                    )
                    frameCount = 0
                    sumMs = 0.0
                    minMs = Double.MAX_VALUE
                    maxMs = 0.0
                }
            }
            lastFrameNs = frameTimeNs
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
                val floorY = getStartPlayerY()
                if (playerY >= floorY) {
                    playerY = floorY
                    velocityX = 0f
                    velocityY = 0f
                    currentAmmo = maxAmmo
                    isOnGround = true
                } else {
                    isOnGround = false
                }

                // 플레이어 시작 위치(floorY)를 0m로 두고 최고 도달 높이 실시간 갱신
                val currentHeight = ((floorY - playerY) / heightPixelsPerMeter)
                    .toInt()
                    .coerceAtLeast(0)
                if (currentHeight > reachedHeight) {
                    reachedHeight = currentHeight
                    updateBestHeight(reachedHeight)
                }

                // 발사 모션 유지 시간 감소 (일시정지 시 자동으로 함께 멈춤)
                if (shootAnimTimerMs > 0) {
                    shootAnimTimerMs = (shootAnimTimerMs - 16).coerceAtLeast(0)
                }

                // 4. 카메라 상승 + 최고 기록 갱신 + 왕복 드론 & 장애물 생성
                val targetCameraY = playerY - (screenHeight * cameraTriggerRatio)
                if (targetCameraY < cameraY) {
                    cameraY = targetCameraY

                    // 올라가는 도중 최고 기록을 넘기면 즉시 갱신 및 저장
                    //updateBestHeight((-cameraY / 10).toInt())

                    if (cameraY <= nextPatrolSpawnCameraY) {
                        if (Random.nextFloat() < patrolSpawnChance) {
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

                            nextPatrolSpawnCameraY = safeTopY - Random.nextInt(650, 1301).toFloat()
                        } else {
                            // 이번 구간은 생성하지 않고 빈 구간만큼 다음 체크 지점을 위로 미룸
                            nextPatrolSpawnCameraY = cameraY - Random.nextInt(500, 1001).toFloat()
                        }
                    }

                    // 4-2. 장애물 생성 (확률에 따라 건너뛰기 가능)
                    if (cameraY <= nextObstacleSpawnCameraY) {
                        if (Random.nextFloat() < obstacleSpawnChance) {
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
                                if (isLeftWall) {
                                    Obstacle(
                                        x = 0f,
                                        y = safeTopY,
                                        width = leftWallObstacleWidth,
                                        height = wallObstacleHeight,
                                        type = ObstacleType.LEFT_WALL_SPIKE
                                    )
                                } else {
                                    Obstacle(
                                        x = screenWidth - rightWallObstacleWidth,
                                        y = safeTopY,
                                        width = rightWallObstacleWidth,
                                        height = wallObstacleHeight,
                                        type = ObstacleType.RIGHT_WALL_SPIKE
                                    )
                                }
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
                            nextObstacleSpawnCameraY = safeTopY - Random.nextInt(800, 1501).toFloat()
                        } else {
                            // 이번 구간은 생성하지 않고 빈 구간만큼 다음 체크 지점을 위로 미룸
                            nextObstacleSpawnCameraY = cameraY - Random.nextInt(600, 1101).toFloat()
                        }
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
                // 발사 이펙트 재생 진행 및 완료된 이펙트 제거
                val totalShotEffectMs = shotEffectFrameMs * shotEffectFrames.size
                shotEffects = shotEffects
                    .map { it.copy(elapsedMs = it.elapsedMs + 16) }
                    .filter { it.elapsedMs < totalShotEffectMs }

                // 8. 기존 폭발 이펙트 재생 진행 및 완료된 이펙트 제거
                val totalDeadEffectMs = deadEffectFrameMs * deadEffectFrames.size
                val updatedExplosions = explosions
                    .map { it.copy(elapsedMs = it.elapsedMs + 16) }
                    .filter { it.elapsedMs < totalDeadEffectMs }
                    .toMutableList()

                // 총알 충돌 판정
                val remainingBullets = mutableListOf<Bullet>()
                val remainingDrones = drones.toMutableList()
                var hitAnyDrone = false

                for (bullet in movedBullets) {
                    val hitObstacle = obstacles.any { obstacle ->
                        isCircleIntersectingObstacle(
                            cx = bullet.x,
                            cy = bullet.y,
                            radius = bulletRadius,
                            obstacle = obstacle,
                            paddingRatio = obstacleHitboxPaddingRatio
                        )
                    }

                    if (hitObstacle) {
                        continue
                    }

                    val hitIndex = remainingDrones.indexOfFirst { drone ->
                        hypot(bullet.x - drone.x, bullet.y - drone.y) <= bulletRadius + droneRadius
                    }

                    if (hitIndex != -1) {
                        // 맞은 드론 위치에 파괴 이펙트 생성
                        val hitDrone = remainingDrones.removeAt(hitIndex)
                        updatedExplosions.add(Explosion(x = hitDrone.x, y = hitDrone.y))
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
                explosions = updatedExplosions

                // 9. 게임 오버 판정
                val fellOutOfScreen = (playerY - playerRadius) > (cameraY + screenHeight)
                val hitByDrone = drones.any { drone ->
                    hypot(playerX - drone.x, playerY - drone.y) <= playerRadius + droneRadius
                }
                val hitByObstacle = obstacles.any { obstacle ->
                    isCircleIntersectingObstacle(
                        cx = playerX,
                        cy = playerY,
                        radius = playerRadius,
                        obstacle = obstacle,
                        paddingRatio = obstacleHitboxPaddingRatio
                    )
                }

                if (fellOutOfScreen || hitByDrone || hitByObstacle) {
                    // 게임 오버 시점에도 최고 기록 한 번 더 확인 및 저장
                    if (fellOutOfScreen || hitByDrone || hitByObstacle) {
                        updateBestHeight(reachedHeight)
                        isGameOver = true
                        break
                    }
                    isGameOver = true
                    break
                }
            }
            delay(16L)

        }} finally {
            Log.d("CoroutineTest", "[물리 루프] 종료/취소 (isGameOver=$isGameOver, isPaused=$isPaused)")
        }

    }

    // 드론 생성 전용 루프 (게임 시작 전이거나 게임 오버면 정지)
    LaunchedEffect(hasStarted, isGameOver, isPaused) {
        if (!hasStarted || isGameOver || isPaused) return@LaunchedEffect
        Log.d("CoroutineTest", "[드론 스폰] 시작")
        try{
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
        } finally {
            Log.d("CoroutineTest", "[드론 스폰] 종료/취소 (hasStarted=$hasStarted, isGameOver=$isGameOver, isPaused=$isPaused)")
        }


    }
    // [코루틴 3] 플레이어 땅 대기 애니메이션 (1 -> 2 -> 3 -> 2 반복, 일시정지/게임오버 시 정지)
    LaunchedEffect(isOnGround, isPaused, isGameOver) {
        if (!isOnGround || isPaused || isGameOver) return@LaunchedEffect
        Log.d("CoroutineTest", "[땅 대기 애니] 시작")
        try{
            while (true) {
                delay(200L) // 애니메이션 속도 (숫자를 줄이면 더 빨라짐)
                groundAnimStep = (groundAnimStep + 1) % playerGroundFrames.size
            }
        } finally {
            Log.d("CoroutineTest", "[땅 대기 애니] 종료/취소 (hasStarted=$hasStarted, isGameOver=$isGameOver, isPaused=$isPaused)")
        }

    }

    // [코루틴 4] 드론 반복 애니메이션 (1 -> 2 -> 3 -> 4, 일시정지/게임오버 시 정지)
    LaunchedEffect(isPaused, isGameOver)
    {
        if (isPaused || isGameOver) return@LaunchedEffect
        Log.d("CoroutineTest", "[드론 애니] 시작")
        try {
            while (true) {
                delay(120L)
                droneAnimStep = (droneAnimStep + 1) % 4
            }
        } finally {
            Log.d("CoroutineTest", "[드론 애니] 종료/취소 (isPaused=$isPaused, isGameOver=$isGameOver)")
        }
    }

   // val reachedHeight = (-cameraY / 10).toInt()

    // 화면 그리기
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF1E1E2E))
                .onSizeChanged { size ->
                    val isFirstMeasure = screenWidth == 0f
                    screenWidth = size.width.toFloat()
                    screenHeight = size.height.toFloat()
                    if (isFirstMeasure) {
                        playerX = screenWidth / 2f
                        playerY = getStartPlayerY()
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = { touchOffset ->
                            // 타이틀이 떠 있거나, 게임 오버거나, 탄약이 없으면 발사하지 않음
                            if (showTitle || isGameOver || isPaused || currentAmmo <= 0) return@detectTapGestures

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
                                // 기본 이미지 앞쪽이 위(-90도)를 향하므로 +90도 보정
                                val shotAngle = Math.toDegrees(
                                    atan2(dirY.toDouble(), dirX.toDouble())
                                ).toFloat() + 90f

                                // 플레이어 중심에서 발사 방향 쪽으로 살짝 띄워서 생성
                                shotEffects = shotEffects + ShotEffect(
                                    x = playerX + dirX * shotEffectOffset,
                                    y = playerY + dirY * shotEffectOffset,
                                    angleDegrees = shotAngle
                                )

                                currentAmmo -= 1
                                shootAnimTimerMs = 150 // 약 0.15초 동안 player_shoot 표시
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

            // 2. 장애물 그리기 (원본 비율 유지 + 벽 가시는 화면 끝에 틈 없이 밀착)
            obstacles.forEach { obstacle ->
                val spikeBitmap = when (obstacle.type) {
                    ObstacleType.LEFT_WALL_SPIKE -> leftSpikeBitmap
                    ObstacleType.RIGHT_WALL_SPIKE -> rightSpikeBitmap
                    ObstacleType.MOVING -> movingSpikeBitmap
                }

                val drawWidth = obstacle.width.toInt()
                val drawHeight = obstacle.height.toInt()
                val dstX = when (obstacle.type) {
                    ObstacleType.LEFT_WALL_SPIKE -> 0
                    ObstacleType.RIGHT_WALL_SPIKE -> size.width.toInt() - drawWidth
                    ObstacleType.MOVING -> obstacle.x.toInt()
                }

                drawImage(
                    image = spikeBitmap,
                    dstOffset = IntOffset(
                        x = dstX,
                        y = (obstacle.y - cameraY).toInt()
                    ),
                    dstSize = IntSize(drawWidth, drawHeight),
                    filterQuality = FilterQuality.None
                )
            }


            // 3. 드론 그리기 (원본 비율 유지 + 방향에 따른 중심 기준 좌우 반전)
            drones.forEach { drone ->
                val currentDroneBitmap = when (drone.type) {
                    DroneType.CHASE -> redDroneFrames[droneAnimStep]
                    DroneType.PATROL -> flyingDroneFrames[droneAnimStep]
                }

                val aspectRatio = currentDroneBitmap.width.toFloat() / currentDroneBitmap.height.toFloat()
                val (drawWidth, drawHeight) = when (drone.type) {
                    DroneType.CHASE -> {
                        val h = chaseDroneHeight
                        val w = (h * aspectRatio).toInt()
                        w to h
                    }
                    DroneType.PATROL -> {
                        val w = patrolDroneWidth
                        val h = (w / aspectRatio).toInt()
                        w to h
                    }
                }

                val centerX = drone.x
                val centerY = drone.y - cameraY

                // 기본 이미지가 오른쪽을 보므로 왼쪽을 볼 조건일 때만 좌우 반전
                val shouldFlipLeft = when (drone.type) {
                    DroneType.CHASE -> playerX < drone.x
                    DroneType.PATROL -> drone.vx < 0f
                }

                scale(
                    scaleX = if (shouldFlipLeft) -1f else 1f,
                    scaleY = 1f,
                    pivot = Offset(centerX, centerY)
                ) {
                    drawImage(
                        image = currentDroneBitmap,
                        dstOffset = IntOffset(
                            x = (centerX - drawWidth / 2f).toInt(),
                            y = (centerY - drawHeight / 2f).toInt()
                        ),
                        dstSize = IntSize(drawWidth, drawHeight),
                        filterQuality = FilterQuality.None
                    )
                }
            }

            // 3-2. 드론 파괴 폭발 이펙트 그리기 (1 -> 2 -> 3 -> 4 후 자동 소멸)
            explosions.forEach { explosion ->
                val frameIndex = (explosion.elapsedMs / deadEffectFrameMs)
                    .coerceIn(0, deadEffectFrames.lastIndex)
                val effectBitmap = deadEffectFrames[frameIndex]
                val aspectRatio = effectBitmap.width.toFloat() / effectBitmap.height.toFloat()
                val drawHeight = deadEffectSize
                val drawWidth = (drawHeight * aspectRatio).toInt()

                drawImage(
                    image = effectBitmap,
                    dstOffset = IntOffset(
                        x = (explosion.x - drawWidth / 2f).toInt(),
                        y = (explosion.y - cameraY - drawHeight / 2f).toInt()
                    ),
                    dstSize = IntSize(drawWidth, drawHeight),
                    filterQuality = FilterQuality.None
                )
            }

            // 4. 총알 그리기  (날아가는 방향으로 회전)
            val bulletAspectRatio = bulletBitmap.width.toFloat() / bulletBitmap.height.toFloat()
            val bulletDrawHeight = bulletSpriteHeight
            val bulletDrawWidth = (bulletDrawHeight * bulletAspectRatio).toInt()

            bullets.forEach { bullet ->
                val centerX = bullet.x
                val centerY = bullet.y - cameraY
                val bulletAngle = Math.toDegrees(
                    atan2(bullet.vy.toDouble(), bullet.vx.toDouble())
                ).toFloat() + 90f

                rotate(
                    degrees = bulletAngle,
                    pivot = Offset(centerX, centerY)
                ) {
                    drawImage(
                        image = bulletBitmap,
                        dstOffset = IntOffset(
                            x = (centerX - bulletDrawWidth / 2f).toInt(),
                            y = (centerY - bulletDrawHeight / 2f).toInt()
                        ),
                        dstSize = IntSize(bulletDrawWidth, bulletDrawHeight),
                        filterQuality = FilterQuality.None
                    )
                }
            }

            // 5. 캐릭터 그리기 (우선순위: 사망 > 발사 > 땅 대기 > 공중 대기)
            if (screenWidth > 0f) {
                val currentPlayerBitmap = when {
                    isGameOver -> playerDeadBitmap
                    shootAnimTimerMs > 0 -> playerShootBitmap
                    isOnGround -> playerGroundFrames[groundAnimStep]
                    else -> playerIdleBitmap
                }

                val halfSize = playerSpriteSize / 2f
                drawImage(
                    image = currentPlayerBitmap,
                    dstOffset = IntOffset(
                        x = (playerX - halfSize).toInt(),
                        y = (playerY - cameraY - halfSize).toInt()
                    ),
                    dstSize = IntSize(playerSpriteSize, playerSpriteSize),
                    filterQuality = FilterQuality.None // 픽셀 아트 흐림 방지
                )
            }
            // 5-2. 발사 이펙트 그리기 (이펙트 중심 기준 회전 + 1 -> 2 후 자동 소멸)
            shotEffects.forEach { effect ->
                val frameIndex = (effect.elapsedMs / shotEffectFrameMs)
                    .coerceIn(0, shotEffectFrames.lastIndex)
                val effectBitmap = shotEffectFrames[frameIndex]
                val aspectRatio = effectBitmap.width.toFloat() / effectBitmap.height.toFloat()
                val drawHeight = shotEffectHeight
                val drawWidth = (drawHeight * aspectRatio).toInt()

                val centerX = effect.x
                val centerY = effect.y - cameraY

                rotate(
                    degrees = effect.angleDegrees,
                    pivot = Offset(centerX, centerY)
                ) {
                    drawImage(
                        image = effectBitmap,
                        dstOffset = IntOffset(
                            x = (centerX - drawWidth / 2f).toInt(),
                            y = (centerY - drawHeight / 2f).toInt()
                        ),
                        dstSize = IntSize(drawWidth, drawHeight),
                        filterQuality = FilterQuality.None
                    )
                }
            }
        }

        // 인게임 UI: 타이틀 화면이 닫힌 직후부터 표시
        if (!showTitle) {
            InGameHud(
                currentAmmo = currentAmmo,
                maxAmmo = maxAmmo,
                reachedHeight = reachedHeight,
                bestHeight = bestHeight,
                onPauseClick = {
                    if (!isGameOver) isPaused = true
                }
            )
        }

        // 타이틀 오버레이: 첫 터치 전까지 게임 화면 위에 표시
        if (showTitle) {
            TitleOverlay(
                bestHeight = bestHeight,
                groundHeightPx = groundHeight,
                onDismiss = {
                    showTitle = false
                    spawnInitialUpperEntities()
                }
            )
        }
        // 일시정지 오버레이
        if (isPaused && !isGameOver) {
            PauseOverlay(
                onResume = { isPaused = false },
                onRestart = { resetGame() }
            )
        }

        // 게임 오버 오버레이 UI
        if (isGameOver) {
            GameOverOverlay(
                reachedHeight = reachedHeight,
                bestHeight = bestHeight,
                onRestart = { resetGame() }
            )
        }
    }
}