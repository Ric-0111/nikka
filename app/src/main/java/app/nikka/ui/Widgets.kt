package app.nikka.ui

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.nikka.ICON
import app.nikka.R

object C {
    val t = Color(0xFF2F362D)
    val s = Color(0xFF858A7F)
    val bg = Color(0xFFF8F7F2)
    val l = Color(0xFFECEBE4)
    val g = Color(0xFF77956C)
    val gd = Color(0xFF47663E)
    val gl = Color(0xFFCFDCC6)
    val white = Color.White
    val soft = Color(0xFFF1F3EB)
    val now = Color(0xFFEEF3EA)
    val cream = Color(0xFFFDF6E4)
    val icon = Color(0xFF7B838A)
    val doneText = Color(0xFFAAAAAA)
    val red = Color(0xFFA4554A)
}

val Zen = FontFamily(
    Font(R.font.zen_regular, FontWeight.Normal),
    Font(R.font.zen_medium, FontWeight.Medium),
    Font(R.font.zen_bold, FontWeight.Bold),
)

@OptIn(ExperimentalTextApi::class)
private fun jost(w: Int) =
    Font(R.font.jost, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** 日本語は Jost に無いので端末の書体になる（HTML と同じ） */
val Jost = FontFamily(jost(300), jost(400), jost(500), jost(600), jost(700))

@Composable
fun Txt(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 14.sp,
    color: Color = C.t,
    weight: FontWeight = FontWeight.Normal,
    font: FontFamily = Zen,
    align: TextAlign = TextAlign.Unspecified,
    spacing: Float = 0f,
    lineHeight: Float = 1.5f,
    maxLines: Int = Int.MAX_VALUE,
    tabular: Boolean = false,
) = BasicText(
    text, modifier,
    TextStyle(
        color = color, fontSize = size, fontWeight = weight, fontFamily = font, textAlign = align,
        letterSpacing = spacing.em, lineHeight = size * lineHeight,
        fontFeatureSettings = if (tabular) "tnum" else null,
    ),
    maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

/** 押すと少し縮むボタン */
@Composable
fun Modifier.tap(label: String? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    return this
        .scale(if (pressed) .96f else 1f)
        .clickable(source, indication = null, onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
}

/** CSS の box-shadow に近い、ぼかした影 */
fun Modifier.softShadow(color: Color, blur: Dp, dy: Dp, radius: Dp, spread: Dp = 0.dp) = drawBehind {
    drawIntoCanvas { canvas ->
        val paint = Paint()
        paint.asFrameworkPaint().apply {
            this.color = android.graphics.Color.TRANSPARENT
            setShadowLayer(blur.toPx() / 2, 0f, dy.toPx(), color.toArgb())
        }
        val s = spread.toPx()
        val r = radius.toPx()
        canvas.drawRoundRect(-s, -s, size.width + s, size.height + s, r, r, paint)
    }
}

private val paths = HashMap<String, androidx.compose.ui.graphics.Path>()
private fun path(d: String) = paths.getOrPut(d) { PathParser().parsePathString(d).toPath() }

@Composable
fun PathIcon(d: String, size: Dp, color: Color, stroke: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        scale(k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path(d), color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Ic(key: String, size: Dp = 26.dp, color: Color = C.icon, stroke: Float = 1.7f, modifier: Modifier = Modifier) =
    PathIcon(ICON[key] ?: ICON.getValue("book"), size, color, stroke, modifier)

/** 行の中の、角丸の下地つきアイコン */
@Composable
fun RowIc(key: String) = Box(
    Modifier.size(32.dp).background(C.soft, RoundedCornerShape(10.dp)),
    contentAlignment = Alignment.Center,
) { Ic(key, 20.dp, C.gd, 1.5f) }

@Composable
fun Card(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    bottom: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier
        .padding(bottom = bottom)
        .fillMaxWidth()
        .softShadow(Color(0x2247663E), 18.dp, 8.dp, 18.dp, (-4).dp)
        .background(C.white, RoundedCornerShape(18.dp))
        .padding(padding),
    content = content,
)

@Composable
fun ListRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    content = content,
)

@Composable
fun Divider(color: Color = Color(0xFFF0EFE9)) = Box(Modifier.fillMaxWidth().height(1.dp).background(color))

/** .b の丸ボタン */
@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    horizontal: Dp = 14.dp,
    vertical: Dp = 7.dp,
    onClick: () -> Unit,
) = Box(
    modifier.tap(onClick = onClick).background(if (primary) C.g else C.l, CircleShape)
        .padding(horizontal = horizontal, vertical = vertical),
    contentAlignment = Alignment.Center,
) { Txt(text, color = if (primary) C.white else C.t, font = Jost, spacing = .06f, maxLines = 1) }

@Composable
fun Wide(text: String, onClick: () -> Unit) = Box(
    Modifier.padding(bottom = 10.dp).fillMaxWidth().tap(onClick = onClick)
        .background(C.gl, CircleShape).padding(11.dp),
    contentAlignment = Alignment.Center,
) { Txt(text, font = Jost, spacing = .06f) }

@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit) = Box(
    Modifier.size(48.dp, 28.dp).clip(CircleShape).background(if (checked) C.g else Color(0xFFD8D6D1))
        .toggleable(checked, role = Role.Switch, onValueChange = onChange),
) {
    val x by animateDpAsState(if (checked) 23.dp else 3.dp, tween(150), label = "toggle")
    Box(Modifier.offset(x = x, y = 3.dp).size(22.dp).background(C.white, CircleShape))
}

/** ラベル全体を押せるスイッチ行 */
@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    icon: String? = null,
    sub: String? = null,
    onChange: (Boolean) -> Unit,
) = ListRow(Modifier.clickable(remember { MutableInteractionSource() }, null) { onChange(!checked) }) {
    if (icon != null) RowIc(icon)
    Column(Modifier.weight(1f)) {
        Txt(label)
        if (sub != null) Txt(sub, size = 11.sp, color = C.s)
    }
    Toggle(checked, onChange)
}

@Composable
fun Check(on: Boolean, label: String, onClick: () -> Unit) = Box(
    // 見た目は 22dp、押せる範囲は広め
    Modifier.size(22.dp).tap(label, onClick).semantics { this.selected = on }
        .background(if (on) C.g else Color.Transparent, CircleShape)
        .border(1.5.dp, if (on) C.g else Color(0xFFCDD3C6), CircleShape),
    contentAlignment = Alignment.Center,
) { if (on) Txt("✓", size = 12.sp, color = C.white) }
