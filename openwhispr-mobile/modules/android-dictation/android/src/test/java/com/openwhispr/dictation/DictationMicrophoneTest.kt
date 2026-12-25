package com.openwhispr.dictation

import android.media.AudioDeviceInfo
import android.media.MediaRecorder
import org.junit.Assert.*
import org.junit.Test

class DictationMicrophoneTest {
  @Test fun dictationPrefersPhoneUntilTheUserChoosesAnotherInput() {
    for (owner in listOf("bubble", "practice", "in_app")) {
      assertEquals(DictationMicrophone.PHONE, DictationMicrophone.choice(null, owner))
      assertEquals(DictationMicrophone.PHONE, DictationMicrophone.choice("unknown", owner))
      for (choice in DictationMicrophone.entries) assertEquals(choice, DictationMicrophone.choice(choice.wire, owner))
    }
  }

  @Test fun meetingRouteIsIndependentOfDictation() {
    for (choice in DictationMicrophone.entries)
      assertEquals(DictationMicrophone.DEFAULT, DictationMicrophone.choice(choice.wire, "meeting"))
    assertEquals(MediaRecorder.AudioSource.VOICE_RECOGNITION, DictationMicrophone.DEFAULT.source)
  }

  @Test fun usbAndPhoneSelectDifferentInputs() {
    assertTrue(DictationMicrophone.PHONE.matches(AudioDeviceInfo.TYPE_BUILTIN_MIC))
    assertFalse(DictationMicrophone.PHONE.matches(AudioDeviceInfo.TYPE_USB_DEVICE))
    assertTrue(DictationMicrophone.USB.matches(AudioDeviceInfo.TYPE_USB_DEVICE))
    assertFalse(DictationMicrophone.USB.matches(AudioDeviceInfo.TYPE_BUILTIN_MIC))
    assertEquals(MediaRecorder.AudioSource.MIC, DictationMicrophone.USB.source)
  }

  @Test fun theLevelCheckDistinguishesNoFramesDigitalSilenceAndTheDictationThreshold() {
    assertEquals("interrupted", MicrophoneCheck.signal(0, 0))
    assertEquals("silent", MicrophoneCheck.signal(48000, 0))
    assertEquals("quiet", MicrophoneCheck.signal(48000, 179))
    assertEquals("sound", MicrophoneCheck.signal(48000, 180))
  }
}
