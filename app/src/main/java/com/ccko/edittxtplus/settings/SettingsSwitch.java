package com.ccko.edittxtplus.settings;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Checkable;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Switch;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import com.ccko.edittxtplus.R;
import com.google.android.material.switchmaterial.SwitchMaterial;
/**
 * A settings row combining a title, optional summary, and a Material switch
 * into a single {@link Checkable} component.
 *
 * The whole row is clickable and toggles the switch. For TalkBack, the row is
 * exposed as one "switch" node so title + summary + on/off state are announced
 * together.
 *
 * Usage in XML:
 *   <com.ccko.edittxtplus.settings.SettingsSwitch
 *       android:id="@+id/row_foo"
 *       android:layout_width="match_parent"
 *       android:layout_height="wrap_content"
 *       app:Title="@string/foo_title"
 *       app:Summary="@string/foo_summary" />
 */
public class SettingsSwitch extends ConstraintLayout implements Checkable {
  private final TextView titleView;
  private final TextView summaryView;
  // private final Switch switchView;
  private final SwitchMaterial switchView;

  public SettingsSwitch(@NonNull Context context) {
    this(context, null);
  }
  public SettingsSwitch(@NonNull Context context, @Nullable AttributeSet attrs) {
    this(context, attrs, 0);
  }
  public SettingsSwitch(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
    super(context, attrs, defStyleAttr);
    setClickable(true);
    setFocusable(true);
    // Ripple on tap
    TypedValue out = new TypedValue();
    context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true);
    setBackgroundResource(out.resourceId);
    // <merge> requires (parent, attachToRoot=true)
    LayoutInflater.from(context).inflate(R.layout.view_settings_switch, this, true);
    titleView = findViewById(R.id.text_title);
    summaryView = findViewById(R.id.text_summary);
    switchView = findViewById(R.id.switch_widget);
    // Accessibility: the row is the single focusable node.
    titleView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    summaryView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    switchView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    // Tapping anywhere on the row toggles. Tapping the switch directly is
    // consumed by the switch (does not bubble), so no double-fire.
    setOnClickListener(v -> toggle());
    // Read custom XML attributes.
    TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.SettingsSwitch);
    try {
      titleView.setText(a.getString(R.styleable.SettingsSwitch_switchTitle));
      setSummary(a.getString(R.styleable.SettingsSwitch_switchSummary));
      switchView.setChecked(a.getBoolean(R.styleable.SettingsSwitch_switchChecked, false));
    } finally {
      a.recycle();
    }
    // TalkBack: announce as a switch with on/off state.
    ViewCompat.setAccessibilityDelegate(this, new AccessibilityDelegateCompat() {
      @Override
      public void onInitializeAccessibilityNodeInfo(@NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        info.setClassName("android.widget.Switch");
        info.setCheckable(true);
        info.setChecked(isChecked());
      }
    });
    updateContentDescription();
  }
  // ===== Title / Summary =====
  public CharSequence getTitle() {
    return titleView.getText();
  }
  public void setTitle(CharSequence title) {
    titleView.setText(title);
    updateContentDescription();
  }
  public CharSequence getSummary() {
    return summaryView.getText();
  }
  public void setSummary(CharSequence summary) {
    summaryView.setText(summary);
    boolean visible = summary != null && summary.toString().trim().length() > 0;
    summaryView.setVisibility(visible ? View.VISIBLE : View.GONE);
    updateContentDescription();
  }
  // ===== Checkable =====
  @Override
  public boolean isChecked() {
    return switchView.isChecked();
  }
  @Override
  public void setChecked(boolean checked) {
    switchView.setChecked(checked);
  }
  @Override
  public void toggle() {
    switchView.toggle();
  }
  // ===== API compatible with CompoundButton / SwitchPreferenceCompat =====
  public void setOnCheckedChangeListener(@Nullable CompoundButton.OnCheckedChangeListener listener) {
    switchView.setOnCheckedChangeListener(listener);
  }
  /** Escape hatch: raw switch, e.g. for tints. */
  @NonNull
  public SwitchMaterial getSwitch() {
    // public Switch getSwitch() {
    return switchView;
  }
  // ===== Internals =====
  private void updateContentDescription() {
    StringBuilder sb = new StringBuilder();
    CharSequence title = titleView.getText();
    if (title != null && title.length() > 0)
      sb.append(title);
    CharSequence summary = summaryView.getText();
    if (summary != null && summary.length() > 0) {
      if (sb.length() > 0)
        sb.append(". ");
      sb.append(summary);
    }
    setContentDescription(sb.toString());
  }
}