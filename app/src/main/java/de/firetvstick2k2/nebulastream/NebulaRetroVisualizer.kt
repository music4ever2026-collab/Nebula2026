package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import android.content.ContextWrapper
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

@Composable
internal fun rememberRetroForeground(): Boolean {
    val context = LocalContext.current
    val owner = remember(context) {
        var current = context
        var found: LifecycleOwner? = null
        while (true) {
            if (current is LifecycleOwner) { found = current; break }
            val next = (current as? ContextWrapper)?.baseContext ?: break
            if (next === current) break
            current = next
        }
        found
    }
    var active by remember(owner) { mutableStateOf(owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) ?: true) }
    DisposableEffect(owner) {
        val lifecycle = owner?.lifecycle
        val observer = LifecycleEventObserver { _, _ ->
            active = lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) ?: true
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    return active
}

@Composable
fun NebulaRetroVisualizer(mode: RetroMode, frame: RetroFrame?, modifier: Modifier = Modifier) {
    val background = when(mode) {
        RetroMode.RETRO_LCD -> Color(0xFF161D09)
        RetroMode.ANALOG_RMS -> Color(0xFF251A10)
        RetroMode.CRT_SCOPE -> Color(0xFF03150E)
    }
    val foreground = when(mode) {
        RetroMode.RETRO_LCD -> Color(0xFFE2F59A)
        RetroMode.ANALOG_RMS -> Color(0xFFFFE6B8)
        RetroMode.CRT_SCOPE -> Color(0xFF80F3A1)
    }
    val actual = when(mode) {
        RetroMode.RETRO_LCD -> frame?.hasSpectrum == true
        RetroMode.ANALOG_RMS -> (frame?.channels ?: 0) > 0
        RetroMode.CRT_SCOPE -> (frame?.waveform?.size ?: 0) > 0
    }
    Column(modifier.background(background).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(mode.label, color = foreground, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            val w = size.width
            val h = size.height
            if (w <= 2 || h <= 2) return@Canvas
            when(mode) {
                RetroMode.RETRO_LCD -> {
                    val margin = w*.04f
                    val gap = (w/150f).coerceIn(1f, 6f)
                    val barWidth = ((w-margin*2-gap*23)/24).coerceAtLeast(0f)
                    val bottom = h*.92f
                    val usable = h*.84f
                    val segment = usable/14
                    for(i in 0 until 24) {
                        val value = if(actual) frame?.bands?.getOrNull(i)?.takeIf { it.isFinite() }?.coerceIn(0f,1f) ?: 0f else 0f
                        for(level in 0 until 14) {
                            val fill = if(value >= (level+1)/14f) Color(0xFFA8CE36) else Color(0xFF34401A)
                            drawRect(fill, topLeft = Offset(margin+i*(barWidth+gap), bottom-(level+1)*segment),
                                size = Size(barWidth,(segment-2f).coerceAtLeast(0f)))
                        }
                    }
                }
                RetroMode.ANALOG_RMS -> {
                    val panels = if(actual && (frame?.channels ?: 0) > 1 && frame?.mixed != true) 2 else 1
                    for(i in 0 until panels) {
                        val center = Offset(w*(i+.5f)/panels, h*.85f)
                        val r = minOf(w/(panels*2.35f),h*.73f)
                        for(tick in 0..6) {
                            val a = (-150+tick*20)*PI/180
                            val from = center+Offset((cos(a)*r*.83).toFloat(),(sin(a)*r*.83).toFloat())
                            val to = center+Offset((cos(a)*r).toFloat(),(sin(a)*r).toFloat())
                            drawLine(if(tick>=5) Color(0xFFFF7755) else Color(0xFFE3C38F), from, to, strokeWidth=2.dp.toPx())
                        }
                        val rms = if(actual) (if(i==0)frame?.firstRms else frame?.secondRms)?.takeIf { it.isFinite() }?.coerceIn(0f,1f) ?: 0f else 0f
                        val f = if(rms>0) ((20*log10(rms.toDouble())+48)/48).coerceIn(0.0,1.0) else 0.0
                        val a = (-150+f*120)*PI/180
                        val tip = center+Offset((cos(a)*r*.80).toFloat(),(sin(a)*r*.80).toFloat())
                        drawLine(Color(0xFFF5AE42), center, tip, strokeWidth=3.dp.toPx())
                        drawCircle(Color(0xFFF5AE42), radius=4.dp.toPx(),center=center)
                    }
                }
                RetroMode.CRT_SCOPE -> {
                    val x0 = w*.05f; val x1 = w*.95f
                    val y0 = h*.08f; val y1 = h*.92f; val center = (y0+y1)/2f
                    for(i in 0..7) {
                        val x = x0+(x1-x0)*i/7f
                        drawLine(Color(0xFF17402B),Offset(x,y0),Offset(x,y1))
                    }
                    for(i in 0..6) {
                        val y = y0+(y1-y0)*i/6f
                        drawLine(Color(0xFF17402B),Offset(x0,y),Offset(x1,y))
                    }
                    val wave = frame?.waveform
                    if (!actual || wave == null || wave.size < 2) {
                        drawLine(foreground,Offset(x0,center),Offset(x1,center),strokeWidth=1.dp.toPx())
                    } else {
                        val path = Path()
                        wave.forEachIndexed { i,v ->
                            val sample = if(v.isFinite()) v.coerceIn(-1f,1f) else 0f
                            val x=x0+(x1-x0)*i/(wave.size-1)
                            val y=center-sample*(y1-y0)*.46f
                            if(i==0) path.moveTo(x,y) else path.lineTo(x,y)
                        }
                        drawPath(path,foreground,style=Stroke(width=2.dp.toPx()))
                    }
                }
            }
        }
        if(!actual) Text(stringResource(R.string.retro_no_pcm), color = foreground, fontSize = 11.sp)
        else if(mode == RetroMode.ANALOG_RMS) {
            if(frame?.mixed == true) Text("MIX RMS · dBFS", color = foreground, fontSize = 12.sp)
            else if((frame?.channels ?: 0)>1) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceAround) {
                Text("CH 1 RMS",color=foreground,fontSize=12.sp);Text("CH 2 RMS",color=foreground,fontSize=12.sp)
            } else Text("MONO RMS · dBFS",color=foreground,fontSize=12.sp)
        }
    }
}
