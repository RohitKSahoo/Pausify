package com.rohit.voicepause.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import kotlinx.coroutines.delay
import kotlin.random.Random

@Composable
fun ScrambledText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    durationMillis: Int = 800
) {
    var displayText by remember { mutableStateOf(text) }
    var hasMounted by remember { mutableStateOf(false) }
    val characters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789@#$%"

    LaunchedEffect(text) {
        // Avoid showing gibberish on initial composition; animate only real text transitions.
        if (!hasMounted) {
            hasMounted = true
            displayText = text
            return@LaunchedEffect
        }

        val frames = 15
        val delayPerFrame = (durationMillis / frames).toLong().coerceAtLeast(16L)

        repeat(frames) { frame ->
            val scrambled = StringBuilder(text.length)
            val threshold = frame.toFloat() / frames
            for (ch in text) {
                if (ch.isWhitespace() || Random.nextFloat() < threshold) {
                    scrambled.append(ch)
                } else {
                    scrambled.append(characters[Random.nextInt(characters.length)])
                }
            }
            displayText = scrambled.toString()
            delay(delayPerFrame)
        }
        displayText = text
    }

    Text(
        text = displayText,
        modifier = modifier,
        style = style,
        color = color,
        fontSize = fontSize
    )
}
