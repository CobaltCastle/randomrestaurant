package com.randomrestaurant.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** The two colors of a button named [buttonText], each opening a color wheel. Null is the default. */
@Composable
fun ButtonColorPickers(
    buttonText: String,
    buttonColor: Int?,
    textColor: Int?,
    /** What the button looks like with these colors, so defaults can be shown. */
    colors: @Composable (buttonColor: Int?, textColor: Int?) -> ButtonColors =
        { button, text -> buttonColors(button, text) },
    onButtonColor: (Int?) -> Unit,
    onTextColor: (Int?) -> Unit,
) {
    val shown = colors(buttonColor, textColor)
    ColorRow(
        label = "Button color",
        color = shown.containerColor.toArgb(),
        isDefault = buttonColor == null,
        onSelect = onButtonColor,
        preview = { PreviewButton(buttonText, colors(it, textColor)) },
    )
    ColorRow(
        label = "Text color",
        color = shown.contentColor.toArgb(),
        isDefault = textColor == null,
        onSelect = onTextColor,
        preview = { PreviewButton(buttonText, colors(buttonColor, it)) },
    )
}

@Composable
private fun PreviewButton(text: String, colors: ButtonColors) {
    Button(onClick = {}, colors = colors, modifier = Modifier.fillMaxWidth()) { Text(text) }
}

/** A color's name, value and swatch. Tapping it opens the wheel. */
@Composable
private fun ColorRow(
    label: String,
    color: Int,
    isDefault: Boolean,
    onSelect: (Int?) -> Unit,
    preview: @Composable (Int) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.small)
                .clickable(onClickLabel = "Change", role = Role.Button) { picking = true }
                .heightIn(min = 56.dp),
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
            Column {
                Text(label, style = MaterialTheme.typography.labelLarge)
                Text(
                    if (isDefault) "Default" else "#${hexOf(color)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!isDefault) {
            TextButton(onClick = { onSelect(null) }) { Text("Use default") }
        }
    }
    if (picking) {
        ColorWheelDialog(
            title = label,
            initial = color,
            preview = preview,
            onDismiss = { picking = false },
            onPick = {
                picking = false
                // Leaving a default color as it was keeps it the default.
                if (it != color) onSelect(it)
            },
        )
    }
}

private val HsvSaver = listSaver<Hsv, Float>(
    save = { listOf(it.hue, it.saturation, it.value) },
    restore = { Hsv(it[0], it[1], it[2]) },
)

/** Picks a color on a wheel, or by typing its hex or RGB values. */
@Composable
private fun ColorWheelDialog(
    title: String,
    initial: Int,
    preview: @Composable (Int) -> Unit,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    var color by rememberSaveable(stateSaver = HsvSaver) { mutableStateOf(Hsv.of(initial)) }
    var hex by rememberSaveable { mutableStateOf(hexOf(initial)) }
    var red by rememberSaveable { mutableStateOf(initial.red.toString()) }
    var green by rememberSaveable { mutableStateOf(initial.green.toString()) }
    var blue by rememberSaveable { mutableStateOf(initial.blue.toString()) }

    fun showHex(argb: Int) {
        hex = hexOf(argb)
    }

    fun showRgb(argb: Int) {
        red = argb.red.toString()
        green = argb.green.toString()
        blue = argb.blue.toString()
    }

    // Typing moves the wheel and fills in the other fields once it's a whole color.
    fun rgbTyped() {
        parseRgb(red, green, blue)?.let {
            color = color.changedTo(it)
            showHex(it)
        }
    }

    val hexValid = parseHex(hex) != null
    val rgbValid = parseRgb(red, green, blue) != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                ColorWheel(
                    color = color,
                    onChange = {
                        color = it
                        showHex(it.toArgb())
                        showRgb(it.toArgb())
                    },
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                preview(color.toArgb())
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = hex,
                    onValueChange = { text ->
                        // Room for a pasted "#7446C4"; the # is shown in front already.
                        hex = text.trim().removePrefix("#").take(6).uppercase(java.util.Locale.ROOT)
                        parseHex(hex)?.let {
                            color = color.changedTo(it)
                            showRgb(it)
                        }
                    },
                    label = { Text("Hex") },
                    prefix = { Text("#") },
                    singleLine = true,
                    isError = !hexValid,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    ChannelField("Red", red, ImeAction.Next, Modifier.weight(1f)) { red = it; rgbTyped() }
                    ChannelField("Green", green, ImeAction.Next, Modifier.weight(1f)) { green = it; rgbTyped() }
                    ChannelField("Blue", blue, ImeAction.Done, Modifier.weight(1f)) { blue = it; rgbTyped() }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(color.toArgb()) }, enabled = hexValid && rgbValid) { Text("Done") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/** One of the RGB values, 0 to 255. */
@Composable
private fun ChannelField(
    label: String,
    value: String,
    imeAction: ImeAction,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onChange(text.filter { it in '0'..'9' }.take(3)) },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        isError = value.toIntOrNull()?.let { it in 0..255 } != true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        modifier = modifier,
    )
}

private val HueRing = Brush.sweepGradient((0..6).map { Color(Hsv(it * 60f % 360f, 1f, 1f).toArgb()) })

/** A ring that sets the hue, around a triangle that sets the shade, with a handle on each. */
@Composable
private fun ColorWheel(color: Hsv, onChange: (Hsv) -> Unit, modifier: Modifier = Modifier) {
    val currentColor by rememberUpdatedState(color)
    val currentOnChange by rememberUpdatedState(onChange)
    Canvas(
        modifier
            .aspectRatio(1f)
            .semantics {
                contentDescription = "Color wheel, #${hexOf(color.toArgb())}. You can also type a color below."
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val wheel = WheelGeometry(size.width.toFloat())
                    val down = awaitFirstDown()
                    val part = wheel.partAt(down.position, currentColor) ?: return@awaitEachGesture

                    fun moveTo(point: Offset) = currentOnChange(
                        when (part) {
                            WheelPart.HUE -> currentColor.copy(hue = wheel.hueAt(point))
                            WheelPart.SHADE -> wheel.shadeAt(point, currentColor)
                        }
                    )
                    // Consumed, so dragging a handle doesn't scroll the dialog.
                    down.consume()
                    moveTo(down.position)
                    drag(down.id) {
                        it.consume()
                        moveTo(it.position)
                    }
                }
            },
    ) {
        val wheel = WheelGeometry(size.width)
        val pureHue = Color(color.copy(saturation = 1f, value = 1f).toArgb())
        drawCircle(HueRing, radius = wheel.outerRadius - wheel.ringWidth / 2f, style = Stroke(wheel.ringWidth))

        // Each corner's color fades to black at the opposite side, and the two add up to the mix.
        val triangle = Path().apply {
            moveTo(wheel.hueCorner.x, wheel.hueCorner.y)
            lineTo(wheel.whiteCorner.x, wheel.whiteCorner.y)
            lineTo(wheel.blackCorner.x, wheel.blackCorner.y)
            close()
        }
        drawPath(
            triangle,
            Brush.linearGradient(
                listOf(Color.Black, pureHue),
                start = (wheel.whiteCorner + wheel.blackCorner) / 2f,
                end = wheel.hueCorner,
            ),
        )
        drawPath(
            triangle,
            Brush.linearGradient(
                listOf(Color.Black, Color.White),
                start = (wheel.hueCorner + wheel.blackCorner) / 2f,
                end = wheel.whiteCorner,
            ),
            blendMode = BlendMode.Plus,
        )

        drawHandle(wheel.hueHandle(color), wheel.ringHandleRadius, pureHue)
        drawHandle(wheel.shadeHandle(color), wheel.shadeHandleRadius, Color(color.toArgb()))
    }
}

private fun DrawScope.drawHandle(at: Offset, radius: Float, fill: Color) {
    drawCircle(fill, radius, at)
    // A thin dark edge keeps the white outline visible on light colors.
    drawCircle(Color.Black.copy(alpha = 0.5f), radius + 1.dp.toPx(), at, style = Stroke(1.dp.toPx()))
    drawCircle(Color.White, radius - 1.dp.toPx(), at, style = Stroke(3.dp.toPx()))
}
