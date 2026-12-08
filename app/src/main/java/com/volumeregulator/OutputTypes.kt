package com.volumeregulator

/**
 * Which audio device types count as real outputs for rebuilding effects (pure, unit
 * tested). Values are AudioDeviceInfo.TYPE_* constants.
 */
object OutputTypes {
    private val AUDIO_OUTPUTS = setOf(
        2,  // BUILTIN_SPEAKER
        3,  // WIRED_HEADSET
        4,  // WIRED_HEADPHONES
        5,  // LINE_ANALOG
        6,  // LINE_DIGITAL
        8,  // BLUETOOTH_A2DP
        9,  // HDMI
        10, // HDMI_ARC
        11, // USB_DEVICE
        12, // USB_ACCESSORY
        13, // DOCK
        19, // AUX_LINE
        22, // USB_HEADSET
        23, // HEARING_AID
        26, // BLE_HEADSET
        27, // BLE_SPEAKER
        29, // HDMI_EARC
        30, // BLE_BROADCAST
    )

    /** Remote submix, telephony, earpiece, buses etc. do not need an effect rebuild. */
    fun isAudioOutput(type: Int): Boolean = type in AUDIO_OUTPUTS
}
