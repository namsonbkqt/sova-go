package dev.personal.sovago.overlay

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Màn hình HUD hắt kính lái OLED nền đen tuyền, hỗ trợ lật gương ngang. */
@Composable
fun HudScreen(
    snapshot: OverlaySnapshot,
    mirrored: Boolean,
    onToggleMirror: () -> Unit,
    onExitHud: () -> Unit,
) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer { scaleX = if (mirrored) -1f else 1f },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = snapshot.speedKmh.toString(),
                color = if (snapshot.isOverspeed) Color(0xFFFF4D4F) else Color(0xFF38BDF8),
                fontSize = 112.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = "km/h • ${snapshot.profile.displayNameVi}",
                color = Color(0xFFCBD5E1),
                fontSize = 20.sp,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .background(Color.White, CircleShape)
                        .border(10.dp, Color(0xFFDC2626), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = snapshot.limitKmh?.toString() ?: "--",
                        color = Color.Black,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
                if (snapshot.upcomingTitle != null) {
                    Column {
                        Text(
                            text = snapshot.upcomingTitle,
                            color = Color(0xFFFACC15),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${snapshot.upcomingDistanceMeters ?: 0} m",
                            color = Color.White,
                            fontSize = 22.sp,
                        )
                    }
                }
            }
            if (!snapshot.nextTurnText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = snapshot.nextTurnText,
                    color = Color(0xFF4ADE80),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Button(
                onClick = onToggleMirror,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
            ) {
                Text(if (mirrored) "Tắt lật gương" else "Lật gương HUD", color = Color.White)
            }
            Button(
                onClick = onExitHud,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            ) {
                Text("Thoát HUD", color = Color.White)
            }
        }
    }
}
