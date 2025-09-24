package com.example.gba2

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.gba2.ui.theme.GBA2Theme
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    private var gameThread: Thread? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GBA2Theme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(onGameThreadStart = { gameThread = it }, onGameThreadStop = { gameThread?.interrupt() })
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        gameThread?.interrupt()
    }
}

@Composable
fun MainScreen(modifier: Modifier = Modifier, onGameThreadStart: (Thread) -> Unit, onGameThreadStop: () -> Unit) {
    val context = LocalContext.current
    var gameRunning by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? ->
            uri?.let {
                val romPath = getPathFromUri(context, it)
                if (romPath != null) {
                    if (LibretroWrapper.nativeLoadRom(romPath)) {
                        val gameThread = Thread {
                            while (!Thread.currentThread().isInterrupted) {
                                LibretroWrapper.nativeRunFrame()
                                try {
                                    Thread.sleep(16) // ~60fps
                                } catch (e: InterruptedException) {
                                    break
                                }
                            }
                        }
                        gameThread.start()
                        onGameThreadStart(gameThread)
                        gameRunning = true
                    }
                }
            }
        }
    )

    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val screenHeight = configuration.screenHeightDp.dp
    val gbaAspectRatio = 1.5f

    val viewWidth: Dp
    val viewHeight: Dp

    if ((screenWidth / screenHeight) > gbaAspectRatio) {
        viewHeight = screenHeight
        viewWidth = viewHeight * gbaAspectRatio
    } else {
        viewWidth = screenWidth
        viewHeight = viewWidth / gbaAspectRatio
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.size(width = viewWidth, height = viewHeight),
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            LibretroWrapper.nativeSetSurface(holder.surface)
                            LibretroWrapper.nativeInit()
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            onGameThreadStop()
                        }
                    })
                }
            }
        )

        if (gameRunning) {
            ControllerOverlay()
        } else {
            Button(onClick = { launcher.launch(arrayOf("application/octet-stream", "application/x-gba-rom")) }) {
                Text("Select ROM")
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ControllerButton(text: String, buttonId: Int, modifier: Modifier = Modifier) {
    Button(
        onClick = { /* Do nothing, handled by pointerInteropFilter */ },
        modifier = modifier.pointerInteropFilter {
            when (it.action) {
                MotionEvent.ACTION_DOWN -> LibretroWrapper.nativeSetButtonState(0, buttonId, true)
                MotionEvent.ACTION_UP -> LibretroWrapper.nativeSetButtonState(0, buttonId, false)
            }
            true
        }
    ) {
        Text(text)
    }
}

@Composable
fun ControllerOverlay() {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    if (isLandscape) {
        LandscapeControllerLayout()
    } else {
        PortraitControllerLayout()
    }
}

@Composable
fun PortraitControllerLayout() {
    val context = LocalContext.current
    val saveStatePath = File(context.cacheDir, "savestate.state").absolutePath

    Box(modifier = Modifier.fillMaxSize()) {
        // Top Row
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControllerButton("L", LibretroWrapper.BUTTON_L, Modifier.padding(10.dp))
            Row {
                Button(onClick = { 
                    if(LibretroWrapper.nativeSaveState(saveStatePath)) {
                        Toast.makeText(context, "State Saved", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Save")
                }
                Spacer(modifier = Modifier.width(10.dp))
                Button(onClick = { 
                    if(LibretroWrapper.nativeLoadState(saveStatePath)) {
                        Toast.makeText(context, "State Loaded", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Load")
                }
            }
            ControllerButton("R", LibretroWrapper.BUTTON_R, Modifier.padding(10.dp))
        }

        // D-Pad
        Box(modifier = Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            Column {
                Row {
                    Spacer(modifier = Modifier.width(50.dp))
                    ControllerButton("U", LibretroWrapper.BUTTON_UP, Modifier.size(50.dp))
                }
                Row {
                    ControllerButton("L", LibretroWrapper.BUTTON_LEFT, Modifier.size(50.dp))
                    Spacer(modifier = Modifier.width(50.dp))
                    ControllerButton("R", LibretroWrapper.BUTTON_RIGHT, Modifier.size(50.dp))
                }
                Row {
                    Spacer(modifier = Modifier.width(50.dp))
                    ControllerButton("D", LibretroWrapper.BUTTON_DOWN, Modifier.size(50.dp))
                }
            }
        }

        // Action Buttons (A, B, Start, Select)
        Box(modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    ControllerButton("Sel", LibretroWrapper.BUTTON_SELECT)
                    Spacer(modifier = Modifier.width(10.dp))
                    ControllerButton("Start", LibretroWrapper.BUTTON_START)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row {
                    ControllerButton("B", LibretroWrapper.BUTTON_B, Modifier.size(70.dp))
                    Spacer(modifier = Modifier.width(20.dp))
                    ControllerButton("A", LibretroWrapper.BUTTON_A, Modifier.size(70.dp))
                }
            }
        }
    }
}

@Composable
fun LandscapeControllerLayout() {
    val context = LocalContext.current
    val saveStatePath = File(context.cacheDir, "savestate.state").absolutePath

    Box(modifier = Modifier.fillMaxSize()) {
        // Top Row
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControllerButton("L", LibretroWrapper.BUTTON_L, Modifier.padding(10.dp))
            Row {
                Button(onClick = { 
                    if(LibretroWrapper.nativeSaveState(saveStatePath)) {
                        Toast.makeText(context, "State Saved", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Save")
                }
                Spacer(modifier = Modifier.width(10.dp))
                Button(onClick = { 
                    if(LibretroWrapper.nativeLoadState(saveStatePath)) {
                        Toast.makeText(context, "State Loaded", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Load")
                }
            }
            ControllerButton("R", LibretroWrapper.BUTTON_R, Modifier.padding(10.dp))
        }

        // Left Side Controls
        Box(modifier = Modifier.align(Alignment.CenterStart).padding(20.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // D-Pad
                Column {
                    Row {
                        Spacer(modifier = Modifier.width(50.dp))
                        ControllerButton("U", LibretroWrapper.BUTTON_UP, Modifier.size(50.dp))
                    }
                    Row {
                        ControllerButton("L", LibretroWrapper.BUTTON_LEFT, Modifier.size(50.dp))
                        Spacer(modifier = Modifier.width(50.dp))
                        ControllerButton("R", LibretroWrapper.BUTTON_RIGHT, Modifier.size(50.dp))
                    }
                    Row {
                        Spacer(modifier = Modifier.width(50.dp))
                        ControllerButton("D", LibretroWrapper.BUTTON_DOWN, Modifier.size(50.dp))
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                // Select Button
                ControllerButton("Sel", LibretroWrapper.BUTTON_SELECT)
            }
        }

        // Right Side Controls
        Box(modifier = Modifier.align(Alignment.CenterEnd).padding(20.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // A/B Buttons
                Row {
                    ControllerButton("B", LibretroWrapper.BUTTON_B, Modifier.size(70.dp))
                    Spacer(modifier = Modifier.width(20.dp))
                    ControllerButton("A", LibretroWrapper.BUTTON_A, Modifier.size(70.dp))
                }
                Spacer(modifier = Modifier.height(10.dp))
                // Start Button
                ControllerButton("Start", LibretroWrapper.BUTTON_START)
            }
        }
    }
}

fun getPathFromUri(context: Context, uri: Uri): String? {
    try {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return null
        val file = File(context.cacheDir, "current_rom.gba")
        if (file.exists()) {
            file.delete()
        }
        val outputStream = FileOutputStream(file)
        val buffer = ByteArray(4 * 1024)
        var read: Int
        while (inputStream.read(buffer).also { read = it } != -1) {
            outputStream.write(buffer, 0, read)
        }
        outputStream.flush()
        outputStream.close()
        inputStream.close()
        return file.absolutePath
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return null
}