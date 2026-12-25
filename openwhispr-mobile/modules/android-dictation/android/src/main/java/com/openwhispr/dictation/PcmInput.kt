package com.openwhispr.dictation

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord

/** The microphone boundary; WavRecorder owns framing, persistence and lifecycle. */
internal interface PcmInput {
  val bufferSize: Int
  val initialized: Boolean
  val recording: Boolean
  fun start()
  fun read(buffer: ShortArray): Int
  fun stop()
  fun release()
}

internal class MicrophoneInput(context: Context, sampleRate: Int, owner: String) : PcmInput {
  private val choice = DictationMicrophone.get(context, owner)
  private val preferred = choice.device(context)
  override val bufferSize = maxOf(4096, AudioRecord.getMinBufferSize(sampleRate,
    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT))
  private val audio = AudioRecord(choice.source, sampleRate,
    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize)
  override val initialized get() = audio.state == AudioRecord.STATE_INITIALIZED
  override val recording get() = audio.recordingState == AudioRecord.RECORDSTATE_RECORDING
  val route: AudioDeviceInfo? get() = audio.routedDevice
  private fun verifyRoute() {
    if (preferred == null) return
    val actual = route ?: throw MicrophoneUnavailable()
    if (!choice.matches(actual.type) || (choice == DictationMicrophone.USB && actual.id != preferred.id))
      throw MicrophoneUnavailable()
  }
  override fun start() {
    if (preferred != null && !audio.setPreferredDevice(preferred)) throw MicrophoneUnavailable()
    audio.startRecording()
    verifyRoute()
    DebugLog.event('I', "mic", "input", "mode" to choice.wire, "route" to route?.type, "source" to choice.source)
  }
  fun readAvailable(buffer: ShortArray) = audio.read(buffer, 0, buffer.size, AudioRecord.READ_NON_BLOCKING)
  override fun read(buffer: ShortArray) = audio.read(buffer, 0, buffer.size)
  override fun stop() = audio.stop()
  override fun release() = audio.release()
}
