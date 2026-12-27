package com.slatelauncher.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode

/**
 * Strict 1-bit monochrome palette for E Ink Carta.
 * Fast-changing surfaces (rail, scrub highlights, active rows) use Paper and Ink only.
 */
object SlateColors {
    val Paper = Color(0xFFFFFFFF)
    val Ink = Color(0xFF000000)
    val InkMuted = Color(0xFF383838)
    val RuleSoft = Color(0xFF888888)
}

/**
 * Explicit zero-ripple indication for e-ink displays.
 */
object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node(), DrawModifierNode {
            override fun ContentDrawScope.draw() {
                drawContent()
            }
        }

    override fun hashCode(): Int = 0
    override fun equals(other: Any?): Boolean = other === this
}

@Composable
fun SlateTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalIndication provides NoIndication,
        LocalOverscrollFactory provides null,
        content = content
    )
}
