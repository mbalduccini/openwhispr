package com.openwhispr.androidtest;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Separate-process, unsent fields for exercising the real Accessibility service. */
public class FixtureActivity extends Activity {
  private EditText primary;
  private EditText secondary;
  private CanvasEditor canvas;
  private CanvasEditor otherCanvas;

  // Like a document canvas, these have a real input connection but no editable accessibility
  // node. Both deliberately have NO_ID and identical EditorInfo. Test text stays observable.
  private class CanvasEditor extends EditText {
    boolean passwordNode;
    CanvasEditor() { super(FixtureActivity.this); }
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
      super.onInitializeAccessibilityNodeInfo(info);
      info.setClassName("android.view.View");
      info.setEditable(false);
      info.setInputType(InputType.TYPE_NULL);
      info.setPassword(passwordNode);
      info.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT);
      info.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_PASTE);
    }
  }
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    LinearLayout layout = new LinearLayout(this);
    layout.setOrientation(LinearLayout.VERTICAL);
    layout.setPadding(40, 180, 40, 40);
    TextView title = new TextView(this);
    title.setText("OpenWhispr insertion test — nothing is sent");
    title.setTextSize(22);
    layout.addView(title);
    primary = new EditText(this);
    primary.setContentDescription("primary test field");
    primary.setHint("Your message");
    secondary = new EditText(this);
    secondary.setContentDescription("secondary test field");
    secondary.setHint("Another message");
    layout.addView(primary);
    layout.addView(secondary);
    canvas = new CanvasEditor();
    canvas.setContentDescription("document test field");
    otherCanvas = new CanvasEditor();
    otherCanvas.setContentDescription("other document test field");
    layout.addView(canvas);
    layout.addView(otherCanvas);
    setContentView(layout);
    apply(getIntent());
  }
  @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); apply(intent); }
  private void apply(Intent intent) {
    if (intent.hasExtra("text")) {
      primary.setInputType(InputType.TYPE_CLASS_TEXT | (intent.getBooleanExtra("password", false)
        ? InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_TEXT_FLAG_MULTI_LINE));
      primary.setText(intent.getStringExtra("text"));
      primary.requestFocus();
      primary.setSelection(intent.getIntExtra("start", primary.length()), intent.getIntExtra("end", primary.length()));
    }
    if (intent.getBooleanExtra("other", false)) secondary.requestFocus();
    if (intent.hasExtra("document")) {
      CanvasEditor view = intent.getBooleanExtra("second", false) ? otherCanvas : canvas;
      view.passwordNode = intent.getBooleanExtra("nodePassword", false);
      view.setInputType(InputType.TYPE_CLASS_TEXT | (intent.getBooleanExtra("imePassword", false)
        ? InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_TEXT_FLAG_MULTI_LINE));
      view.setText(intent.getStringExtra("document"));
      view.requestFocus();
      view.setSelection(intent.getIntExtra("start", view.length()), intent.getIntExtra("end", view.length()));
      view.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
    }
  }
}
