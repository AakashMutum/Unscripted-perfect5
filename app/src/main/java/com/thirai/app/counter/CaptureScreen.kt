package com.thirai.app.counter

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.thirai.app.R
import com.thirai.app.imaging.QualityGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min

@Composable
fun CaptureScreen(vm: CounterViewModel, what: Capture) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val pill = what is Capture.Pill
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var refused by remember { mutableStateOf<QualityGate.Result?>(null) }
    var working by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val shutter = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    val line = (what as? Capture.Pill)?.let { vm.line(it.lineId) }

    fun deliver(b: Bitmap) {
        working = false
        when (what) {
            Capture.Rx -> { vm.capture = null; vm.rxPhoto(b) }
            Capture.Bag -> { vm.capture = null; vm.bagPhoto(b) }
            is Capture.Pill -> refused = vm.pillPhoto(what.lineId, b).takeIf { it.verdict != QualityGate.Verdict.OK }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { working = true; scope.launch { val b = loadUri(context, uri); if (b != null) deliver(b) else { working = false; problem = true } } }
    }
    BackHandler { vm.capture = null }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (allowed) {
            val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
            AndroidView({ view }, Modifier.fillMaxSize())
            DisposableEffect(owner) {
                val future = ProcessCameraProvider.getInstance(context)
                var provider: ProcessCameraProvider? = null
                var gone = false
                // Bind after layout: only then does the preview know its shape, and the saved photo must match what was framed.
                view.post {
                    future.addListener({
                        if (gone) return@addListener
                        runCatching {
                            provider = future.get()
                            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                            val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(shutter).apply { view.viewPort?.let { setViewPort(it) } }.build()
                            provider!!.unbindAll()
                            provider!!.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group)
                        }.onFailure { problem = true }
                    }, ContextCompat.getMainExecutor(context))
                }
                onDispose { gone = true; provider?.unbindAll() }
            }
            Canvas(Modifier.fillMaxSize()) {
                val shape = Path().apply {
                    if (pill) { val r = min(size.width, size.height) * QualityGate.RETICLE / 2; addOval(Rect(center, r)) }
                    else addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset(size.width * 0.06f, size.height * 0.15f), Size(size.width * 0.88f, size.height * 0.60f)), CornerRadius(36f)))
                }
                clipPath(shape, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.55f)) }
                drawPath(shape, if (refused != null) Ink.Red else Color.White, style = Stroke(5f, pathEffect = if (pill) null else PathEffect.dashPathEffect(floatArrayOf(34f, 22f))))
            }
        } else Column(Modifier.align(Alignment.Center).padding(32.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            Text(tr("The camera is switched off for THIRAI. Allow it, or choose a photo from the gallery.", "THIRAI-க்கு கேமரா அனுமதி இல்லை. அனுமதிக்கவும், அல்லது கேலரியில் இருந்து தேர்ந்தெடுக்கவும்."), color = Color.White)
            Primary(tr("Allow camera", "கேமராவை அனுமதி")) { ask.launch(Manifest.permission.CAMERA) }
        }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ vm.capture = null }) { Icon(Icons.Default.Close, tr("Close", "மூடு"), tint = Color.White) }
            Text(when (what) {
                Capture.Rx -> tr("Prescription, flat and in full", "மருந்துச் சீட்டு முழுவதும் தெரியட்டும்")
                Capture.Bag -> tr("All strips, side by side", "எல்லா அட்டைகளும் அருகருகே")
                is Capture.Pill -> line?.drug?.name ?: tr("One tablet", "ஒரு மாத்திரை")
            }, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleLarge)
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            val r = refused
            if (problem) Notice(tr("The camera or photo could not be opened. Try again, or use the gallery.", "கேமரா அல்லது படத்தைத் திறக்க முடியவில்லை. மீண்டும் முயலவும்."), Tone.RED)
            if (pill && r == null) Text(tr("One loose tablet on a plain, darker surface. Fill the ring.", "ஒரு மாத்திரையை வெறுமையான, கருமையான இடத்தில் வைக்கவும். வட்டத்தை நிரப்பவும்."), color = Color.White, style = MaterialTheme.typography.bodyMedium)
            if (r != null && line != null) {
                val n = line.photoAttempts
                Notice(
                    if (r.verdict == QualityGate.Verdict.BLURRY) tr("Too blurry. Hold still and tap again.", "மங்கலாக உள்ளது. அசையாமல் மீண்டும் எடுக்கவும்.")
                    else tr("Foil glare detected. Tilt the strip away from the light.", "பளபளப்பு தெரிகிறது. வெளிச்சத்திலிருந்து சாய்த்து எடுக்கவும்."), Tone.RED
                ) {
                    Text(tr("Try $n of ${QualityGate.MAX_ATTEMPTS} · sharpness ${r.sharpness.toInt()} (needs ${QualityGate.MIN_SHARPNESS.toInt()}) · glare ${(r.glare * 100).toInt()}% (limit ${(QualityGate.MAX_GLARE * 100).toInt()}%)",
                        "முயற்சி $n / ${QualityGate.MAX_ATTEMPTS} · கூர்மை ${r.sharpness.toInt()} · பளபளப்பு ${(r.glare * 100).toInt()}%"), style = MaterialTheme.typography.bodySmall, color = Ink.RedDeep)
                    if (n >= QualityGate.MAX_ATTEMPTS) Primary(tr("Use the picture from the drug list", "பட்டியலில் உள்ள படத்தைப் பயன்படுத்து")) { vm.useDrawing(line.id) }
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                IconButton({ pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.size(56.dp)) {
                    Icon(painterResource(R.drawable.ic_image), tr("Gallery", "கேலரி"), Modifier.size(30.dp), Color.White)
                }
                val label = tr("Take photo", "படமெடு")
                Box(Modifier.size(78.dp).clip(CircleShape).background(Color.White).padding(5.dp).clip(CircleShape).background(if (working) Color.Gray else Ink.Leaf)
                    .clickable(enabled = allowed && !working) {
                        working = true; problem = false
                        scope.launch { val b = take(context, shutter); if (b != null) deliver(b) else { working = false; problem = true } }
                    }.semantics { contentDescription = label }, Alignment.Center) {
                    if (working) CircularProgressIndicator(Modifier.size(32.dp), Color.White) else Icon(painterResource(R.drawable.ic_camera), null, Modifier.size(32.dp), Color.White)
                }
                if (pill && vm.draft.isDemo) IconButton({ line?.let { vm.useDrawing(it.id) } }, Modifier.size(56.dp)) { Icon(painterResource(R.drawable.ic_bolt), tr("Use demo tablet", "டெமோ மாத்திரை"), Modifier.size(30.dp), Color(0xFFFFD34D)) }
                else Box(Modifier.size(56.dp))
            }
        }
    }
}

private suspend fun take(context: Context, shutter: ImageCapture): Bitmap? = suspendCancellableCoroutine { k ->
    shutter.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
        override fun onCaptureSuccess(image: ImageProxy) {
            val b = runCatching {
                val full = image.toBitmap(); val c = image.cropRect
                val scale = min(1f, 2400f / max(c.width(), c.height()))
                Bitmap.createBitmap(full, c.left, c.top, c.width(), c.height(), Matrix().apply { postScale(scale, scale); postRotate(image.imageInfo.rotationDegrees.toFloat()) }, true)
            }.getOrNull()
            image.close()
            if (k.isActive) k.resume(b)
        }
        override fun onError(e: ImageCaptureException) { if (k.isActive) k.resume(null) }
    })
}

internal suspend fun loadUri(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        val real = BitmapFactory.Options().apply { inSampleSize = max(1, max(o.outWidth, o.outHeight) / 2400) }
        val b = context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, real) }!!
        val turn = context.contentResolver.openInputStream(uri)!!.use { ExifInterface(it).rotationDegrees }
        if (turn == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
    }.getOrNull()
}
