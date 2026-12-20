package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ReaderWoodDark = Color(0xFF4A2818)
private val ReaderWood = Color(0xFF8A512C)
private val ReaderWoodLight = Color(0xFFC28A50)
private val ReaderShelfBack = Color(0xFF17110E)

/**
 * Clean bookshelf landing page for the Nebula eBook Reader.
 * Book import and reader preferences will be exposed through Nebula's central settings,
 * not through controls placed on this screen.
 */
@Composable
fun NebulaEbookReaderScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05070B))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "MEINE BIBLIOTHEK",
                color = Color(0xFF69C9FF),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.4.sp
            )
            Text(
                text = "Bücherregal",
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // The shelf surface is intentionally free of buttons and settings controls.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(ReaderShelfBack, RoundedCornerShape(5.dp))
                .padding(horizontal = 7.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            repeat(3) { shelfIndex ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF241710), Color(0xFF120D0A))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (shelfIndex == 1) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "Deine Bücher finden hier ihren Platz",
                                color = Color(0xFFD8B995),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                "Bücher hinzufügen über die Nebula-Einstellungen",
                                color = Color(0xFF9D8A78),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(13.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(ReaderWoodLight, ReaderWood, ReaderWoodDark)
                                )
                            )
                    )
                }
            }
        }
        Text(
            text = "Wische nach links oder rechts, um zwischen deinen Regalen zu wechseln.",
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            color = Color(0xFF718092),
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
    }
}
