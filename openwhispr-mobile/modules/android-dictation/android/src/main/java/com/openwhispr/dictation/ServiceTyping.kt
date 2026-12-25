package com.openwhispr.dictation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.InputMethod
import android.view.inputmethod.EditorInfo
import androidx.annotation.RequiresApi

/** Metadata for a focused editor seen through the service's input connection, without reading its text. */
internal data class FocusedEditor(val pkg: String, val key: Int, val search: Boolean)

/** A reading of the focused editor's surrounding text and caret/selection, for planning and verification. */
internal data class EditorSnapshot(val pkg: String, val key: Int, val field: Field, val offset: Int)

/**
 * Reaches and types into the focused field through the accessibility service's own input connection, as a
 * keyboard would (Android 13+, flagInputMethodEditor). Kept apart from [InsertionService] so its Android 13
 * types never reach the service's class on older Android.
 *
 * Also serves screens marked `accessibilityDataSensitive` (Gmail's compose opened from a `mailto:` link),
 * where Android 14+ hides the window's accessibility tree from services with `isAccessibilityTool="false"`
 * while still connecting `flagInputMethodEditor`.
 */
@RequiresApi(33)
internal object ServiceTyping {
  /** Only a restart continues the same input session. */
  fun createInputMethod(service: AccessibilityService, onChanged: (restarting: Boolean) -> Unit): InputMethod =
    object : InputMethod(service) {
      override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        onChanged(restarting)
      }

      override fun onFinishInput() {
        super.onFinishInput()
        onChanged(false)
      }
    }

  /**
   * The external app's editable, non-password field currently holding the service's input connection, or null.
   * Never matches [ownPackage], so OpenWhispr's own screens stay excluded.
   */
  fun focusedEditor(service: AccessibilityService, ownPackage: String): FocusedEditor? {
    val input = runCatching { service.inputMethod }.getOrNull() ?: return null
    if (!input.currentInputStarted || input.currentInputConnection == null) return null
    val info = input.currentInputEditorInfo ?: return null
    val pkg = info.packageName?.toString().orEmpty()
    if (pkg.isEmpty() || pkg == ownPackage || !BubblePolicy.canDictateInputType(info.inputType)) return null
    val key = BubblePolicy.editorFieldKey(pkg, info.fieldId, info.fieldName, info.hintText, info.inputType, info.imeOptions)
    val search = BubblePolicy.editorSearchField(info.imeOptions, listOf(info.fieldName, info.hintText, info.label))
    return FocusedEditor(pkg, key, search)
  }

  /** Reads the surrounding text and selection of the active external editor, or null when unavailable. */
  fun readEditor(service: AccessibilityService, editor: FocusedEditor): EditorSnapshot? {
    if (focusedEditor(service, service.packageName) != editor) return null
    val connection = runCatching { service.inputMethod?.currentInputConnection }.getOrNull() ?: return null
    val around = runCatching { connection.getSurroundingText(READ_CHARS, READ_CHARS, 0) }.getOrNull() ?: return null
    val text = around.text?.toString() ?: return null
    val start = minOf(around.selectionStart, around.selectionEnd)
    val end = maxOf(around.selectionStart, around.selectionEnd)
    if (start < 0 || end > text.length) return null
    return EditorSnapshot(editor.pkg, editor.key, Field(text, start, end), around.offset)
  }

  /** Whether the active external editor currently has text selected (for the hold menu's Edit selection). */
  fun hasSelection(service: AccessibilityService, editor: FocusedEditor): Boolean =
    readEditor(service, editor)?.field?.let { it.end > it.start } == true

  /**
   * Types [words] into an editor-only target ([pkg] and [key]) after re-checking its caret against [field],
   * optionally highlighting [highlightRange] (absolute document offsets) for Edit selection.
   */
  fun typeEditor(
    service: AccessibilityService,
    pkg: String,
    key: Int,
    field: Field,
    words: String,
    highlightRange: IntRange? = null,
  ): Int {
    val editor = focusedEditor(service, service.packageName) ?: return 0
    if (editor.pkg != pkg || editor.key != key) return 0
    val connection = runCatching { service.inputMethod?.currentInputConnection }.getOrNull() ?: return 0
    val around = runCatching { connection.getSurroundingText(CHECK_CHARS, CHECK_CHARS, 0) }.getOrNull() ?: return 0
    val text = around.text?.toString() ?: return 0
    val selStart = minOf(around.selectionStart, around.selectionEnd)
    val selEnd = maxOf(around.selectionStart, around.selectionEnd)
    if (selStart < 0 || selEnd > text.length) return 0
    if (!InsertionPlan.sameCaret(field, text.substring(0, selStart), text.substring(selStart, selEnd))) return 0
    var typed = 0
    runCatching {
      InsertionPlan.typingChunks(words).forEach { connection.commitText(it, 1, null); typed++ }
      if (typed > 0 && highlightRange != null) connection.setSelection(highlightRange.first, highlightRange.last)
    }
    return typed
  }

  /** Collapses an Edit selection highlight to its end unless the user already moved the cursor or switched fields. */
  fun settleHighlight(service: AccessibilityService, editor: FocusedEditor, start: Int, end: Int) {
    val snapshot = readEditor(service, editor) ?: return
    if (snapshot.offset < 0) return
    val docStart = snapshot.offset + snapshot.field.start
    val docEnd = snapshot.offset + snapshot.field.end
    if (docStart != start || docEnd != end) return
    runCatching { service.inputMethod?.currentInputConnection?.setSelection(end, end) }
  }

  /**
   * Types [words] over the selection or at the caret of the field holding the service's input connection, a
   * word at a time ([InsertionPlan.typingChunks]), and returns how many pieces went in. 0 when nothing was
   * typed: no connection to a field of [pkg], or one whose text around its caret isn't the [field] the words
   * were planned for (another window of the same app, a dialog, a caret elsewhere), so the caller can paste.
   */
  fun type(service: AccessibilityService, pkg: String, field: Field, words: String): Int {
    val input = runCatching { service.inputMethod }.getOrNull() ?: return 0
    if (!input.currentInputStarted || input.currentInputEditorInfo?.packageName != pkg) return 0
    val connection = input.currentInputConnection ?: return 0
    val around = runCatching { connection.getSurroundingText(CHECK_CHARS, CHECK_CHARS, 0) }.getOrNull() ?: return 0
    val text = around.text?.toString() ?: return 0
    val selStart = around.selectionStart.coerceIn(0, text.length)
    val selEnd = around.selectionEnd.coerceIn(selStart, text.length)
    if (!InsertionPlan.sameCaret(field, text.substring(0, selStart), text.substring(selStart, selEnd))) return 0
    var typed = 0
    runCatching { InsertionPlan.typingChunks(words).forEach { connection.commitText(it, 1, null); typed++ } }
    return typed
  }

  private const val CHECK_CHARS = 64
  private const val READ_CHARS = 2048
}
