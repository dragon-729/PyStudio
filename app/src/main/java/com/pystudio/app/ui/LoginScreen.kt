package com.pystudio.app.ui

import android.util.Patterns
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pystudio.app.data.Auth
import com.pystudio.app.data.Prefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val OTP_LENGTH = 6
private val Ink = Color(0xFF0F1B2A)
private val Panel = Color(0xFF17283D)
private val Blue = Color(0xFF5A9FD4)
private val Yellow = Color(0xFFFFD43B)
private val Soft = Color(0xFF9DB0C7)

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun LoginScreen(prefs: Prefs) {
    var email by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var vid by rememberSaveable { mutableStateOf("") }   // empty = email step
    var wait by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var done by rememberSaveable { mutableStateOf("") }   // set on success, plays the tick
    val enter = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    val mainTap = remember { MutableInteractionSource() }
    val guestTap = remember { MutableInteractionSource() }
    val emailOk = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()

    fun request(action: String) {
        if (busy || done.isNotEmpty()) return
        busy = true
        error = ""
        scope.launch {
            try {
                val body = JSONObject().put("email", email.trim())
                if (action == "verify") body.put("otp", code).put("verification_id", vid)
                val data = Auth.call(action, body)
                if (action == "verify") {
                    done = email.trim()
                } else {
                    vid = data.optString("verification_id", vid)
                    code = ""
                    wait = 30
                }
            } catch (e: Exception) {
                error = e.message ?: "No connection. Check your internet."
            } finally {
                busy = false
            }
        }
    }

    if (done.isNotEmpty()) {
        Success(done == "guest") { prefs.userEmail = done }
        return
    }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    LaunchedEffect(error) {
        if (error.isNotEmpty()) for (x in listOf(28f, -22f, 16f, -8f, 0f)) shake.animateTo(x, tween(55))
    }
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait-- } }
    BackHandler(vid.isNotEmpty()) { vid = ""; code = ""; error = "" }

    Column(
        Modifier.fillMaxSize().background(Ink)
            .graphicsLayer { alpha = enter.value; translationY = (1f - enter.value) * 80f }
            .systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Shell(if (vid.isEmpty()) "pystudio.login()" else "pystudio.verify(code)")
        Spacer(Modifier.height(32.dp))
        AnimatedContent(
            targetState = vid.isNotEmpty(), label = "step",
            modifier = Modifier.graphicsLayer { translationX = shake.value },
            transitionSpec = {
                val dir = if (targetState) 1 else -1
                (slideInHorizontally(tween(400)) { it * dir } + fadeIn(tween(400))) togetherWith
                    (slideOutHorizontally(tween(400)) { -it * dir } + fadeOut(tween(250)))
            }
        ) { codeStep ->
          Column(Modifier.fillMaxWidth()) {
            Text(if (!codeStep) "Sign in to PyStudio" else "Check your email",
                color = Color.White, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(if (!codeStep) "We’ll email you a one-time code. No password needed."
                else "Enter the code sent to ${email.trim()}", color = Soft, fontSize = 15.sp)
            Spacer(Modifier.height(24.dp))

            if (!codeStep) {
                OutlinedTextField(
                    value = email, onValueChange = { email = it; error = "" },
                    label = { Text("Email address") }, singleLine = true, enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (emailOk) request("send") }),
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = Blue, unfocusedBorderColor = Soft.copy(alpha = .4f),
                        focusedLabelColor = Blue, unfocusedLabelColor = Soft, cursorColor = Yellow
                    )
                )
            } else {
                BasicTextField(
                    value = code, enabled = !busy,
                    onValueChange = { v ->
                        code = v.filter { it.isDigit() }.take(OTP_LENGTH)
                        error = ""
                        if (code.length == OTP_LENGTH) request("verify")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    decorationBox = {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(OTP_LENGTH) { i ->
                                val filled = i < code.length
                                val pop by animateFloatAsState(if (filled) 1.08f else 1f, spring(Spring.DampingRatioHighBouncy), label = "box")
                                val edge by animateColorAsState(if (i == code.length) Yellow else if (filled) Blue else Color.Transparent, label = "edge")
                                Box(
                                    Modifier.weight(1f).height(56.dp).graphicsLayer { scaleX = pop; scaleY = pop }
                                        .background(Panel, RoundedCornerShape(10.dp))
                                        .border(2.dp, edge, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(code.getOrNull(i)?.toString() ?: "", color = Color.White,
                                        fontSize = 22.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                )
            }

          }
        }

        AnimatedVisibility(error.isNotEmpty()) {
            Text(error, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 12.dp))
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { request(if (vid.isEmpty()) "send" else "verify") },
            enabled = !busy && if (vid.isEmpty()) emailOk else code.length == OTP_LENGTH,
            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(52.dp).bounce(mainTap), interactionSource = mainTap,
            colors = ButtonDefaults.buttonColors(
                containerColor = Yellow, contentColor = Ink,
                disabledContainerColor = Panel, disabledContentColor = Soft
            )
        ) {
            if (busy) LoadingDots()
            else Text(if (vid.isEmpty()) "Send code" else "Verify and sign in", fontWeight = FontWeight.Bold)
        }

        if (vid.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { done = "guest" }, enabled = !busy, interactionSource = guestTap,
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(52.dp).bounce(guestTap),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Blue)
            ) { Text("Continue as guest") }
        }

        if (vid.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { vid = ""; code = ""; error = "" }, enabled = !busy) {
                    Text("Change email", color = Blue)
                }
                TextButton(onClick = { request("resend") }, enabled = !busy && wait == 0) {
                    Text(if (wait > 0) "Resend in ${wait}s" else "Resend code", color = if (wait > 0) Soft else Blue)
                }
            }
        }
    }
}

@Composable
private fun Modifier.bounce(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) .93f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "press")
    return graphicsLayer { scaleX = k; scaleY = k }
}

@Composable
private fun Shell(command: String) {
    var n by remember(command) { mutableIntStateOf(0) }
    LaunchedEffect(command) { while (n < command.length) { delay(45); n++ } }
    val blink by rememberInfiniteTransition(label = "cursor")
        .animateFloat(1f, 0f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "blink")
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(16.dp)) {
        Text(">>> import pystudio", color = Soft, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        Row {
            Text(">>> " + command.take(n), color = Yellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
            Text("▌", Modifier.alpha(blink), color = Yellow, fontSize = 13.sp)
        }
    }
}

@Composable
private fun LoadingDots() {
    val t = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(3) { i ->
            val a by t.animateFloat(0f, 1f,
                infiniteRepeatable(tween(400), RepeatMode.Reverse, StartOffset(i * 130)), label = "dot")
            Box(Modifier.size(9.dp)
                .graphicsLayer { translationY = (3f - 6f * a) * density; alpha = .4f + .6f * a }
                .background(Blue, CircleShape))
        }
    }
}

@Composable
private fun Success(guest: Boolean, onEnd: () -> Unit) {
    val ring = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    val end by rememberUpdatedState(onEnd)
    LaunchedEffect(Unit) {
        ring.animateTo(1f, tween(650))
        tick.animateTo(1f, tween(350))
        delay(600)
        end()
    }
    Column(
        Modifier.fillMaxSize().background(Ink),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(Modifier.size(120.dp).graphicsLayer { val k = .6f + .4f * ring.value; scaleX = k; scaleY = k }) {
            val w = 8.dp.toPx()
            drawArc(Yellow, -90f, 360f * ring.value, false, style = Stroke(w, cap = StrokeCap.Round))
            val a = Offset(size.width * .28f, size.height * .52f)
            val b = Offset(size.width * .44f, size.height * .68f)
            val c = Offset(size.width * .73f, size.height * .36f)
            val p = tick.value
            if (p > 0f) drawLine(Yellow, a, lerp(a, b, (p * 2f).coerceAtMost(1f)), w, StrokeCap.Round)
            if (p > .5f) drawLine(Yellow, b, lerp(b, c, (p - .5f) * 2f), w, StrokeCap.Round)
        }
        Spacer(Modifier.height(24.dp))
        Text(if (guest) "Welcome, guest" else "You’re signed in", Modifier.alpha(tick.value),
            color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}
