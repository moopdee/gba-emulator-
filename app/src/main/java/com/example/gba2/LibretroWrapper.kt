package com.example.gba2

import android.view.Surface

object LibretroWrapper {

    // Corresponds to RETRO_DEVICE_ID_JOYPAD constants in libretro.h
    const val BUTTON_B = 0
    const val BUTTON_Y = 1
    const val BUTTON_SELECT = 2
    const val BUTTON_START = 3
    const val BUTTON_UP = 4
    const val BUTTON_DOWN = 5
    const val BUTTON_LEFT = 6
    const val BUTTON_RIGHT = 7
    const val BUTTON_A = 8
    const val BUTTON_X = 9
    const val BUTTON_L = 10
    const val BUTTON_R = 11
    const val BUTTON_L2 = 12
    const val BUTTON_R2 = 13
    const val BUTTON_L3 = 14
    const val BUTTON_R3 = 15

    init {
        System.loadLibrary("native-lib")
    }

    external fun nativeInit(): Boolean
    external fun nativeLoadRom(romPath: String): Boolean
    external fun nativeRunFrame()
    external fun nativeSetSurface(surface: Surface)
    external fun nativeSetButtonState(port: Int, button: Int, isPressed: Boolean)
    external fun nativeSaveState(path: String): Boolean
    external fun nativeLoadState(path: String): Boolean

    // Callbacks from C++
    @JvmStatic
    fun onVideoRefresh(buffer: Any, width: Int, height: Int, pitch: Int) {
        // TODO: Handle video frame
    }

    @JvmStatic
    fun onAudioSample(left: Short, right: Short) {
        // TODO: Handle audio sample
    }
}