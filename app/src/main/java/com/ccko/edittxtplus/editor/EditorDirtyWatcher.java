package com.ccko.edittxtplus.editor;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import androidx.annotation.NonNull;
import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.widget.CodeEditor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Locale;
/**
 * Stage 1 compatibility watcher for dirty-state tracking.
 * This exists because Sora Editor's exact text-change listener API can differ slightly between versions.
 * This watcher tries safe, compile-stable approaches:
 * 1. If editor.getText() returns an Editable, attach a TextWatcher.
 * 2. If the editor exposes public add* text/content/document listener methods, attach a dynamic proxy listener.
 * 3. If neither works, fall back to key events
 * This can later be replaced with the exact Sora text-change listener API.
 */
public final class EditorDirtyWatcher {
  public interface SuppressionProvider {
    boolean isSuppressed();
  }

  public interface OnDirtyListener {
    void onPossibleDirty();
  }

  private EditorDirtyWatcher() {
  }
  public static void attach(@NonNull Object editor, @NonNull SuppressionProvider suppressionProvider, @NonNull OnDirtyListener listener) {
    boolean attached = attachEditable(editor, suppressionProvider, listener);
    if (!attached) {
      attached = attachReflectiveListeners(editor, suppressionProvider, listener);
    }
    if (!attached) {
      attachKeyListenerFallback(editor, suppressionProvider, listener);
    }
  }
  private static boolean attachEditable(@NonNull Object editor, @NonNull SuppressionProvider suppressionProvider, @NonNull OnDirtyListener listener) {
    // Check if this is a Sora CodeEditor
    if (!(editor instanceof CodeEditor)) {
      return false;
    }
    CodeEditor codeEditor = (CodeEditor) editor;
    // The event is fired for both user input and programmatic setText().
    codeEditor.subscribeEvent(ContentChangeEvent.class, (event, unsubscribe) -> {
      if (!suppressionProvider.isSuppressed()) {
        listener.onPossibleDirty();
      }
    });
    
    // comment this
    codeEditor.subscribeAlways(ContentChangeEvent.class, (event) -> {
      if (!suppressionProvider.isSuppressed()) {
        listener.onPossibleDirty();
      }
    });
    return true;
  }
  private static boolean attachReflectiveListeners(@NonNull Object editor, @NonNull SuppressionProvider suppressionProvider,
    @NonNull OnDirtyListener listener) {
    boolean attached = false;
    for (Method method : editor.getClass().getMethods()) {
      if (!isLikelyTextChangeRegistration(method)) {
        continue;
      }
      Class<?> listenerType = method.getParameterTypes()[0];
      if (!listenerType.isInterface()) {
        continue;
      }
      try {
        ClassLoader loader = listenerType.getClassLoader();
        if (loader == null) {
          loader = EditorDirtyWatcher.class.getClassLoader();
        }
        Object proxy = Proxy.newProxyInstance(loader, new Class<?>[] { listenerType }, new DirtyInvocationHandler(suppressionProvider, listener));
        method.invoke(editor, proxy);
        attached = true;
      } catch (Throwable ignored) {
      }
    }
    return attached;
  }
  private static boolean isLikelyTextChangeRegistration(@NonNull Method method) {
    if (method.getParameterCount() != 1) {
      return false;
    }
    String name = method.getName().toLowerCase(Locale.ROOT);
    if (!name.startsWith("add")) {
      return false;
    }
    return name.contains("text") || name.contains("content") || name.contains("document");
  }
  private static boolean attachKeyListenerFallback(@NonNull Object editor, @NonNull SuppressionProvider suppressionProvider,
    @NonNull OnDirtyListener listener) {
    if (!(editor instanceof View)) {
      return false;
    }
    View view = (View) editor;
    view.setOnKeyListener((v, keyCode, event) -> {
      if (event != null && event.getAction() == KeyEvent.ACTION_DOWN && !suppressionProvider.isSuppressed()) {
        listener.onPossibleDirty();
      }
      return false;
    });
    return true;
  }

  private static final class DirtyInvocationHandler implements InvocationHandler {
    private final SuppressionProvider suppressionProvider;
    private final OnDirtyListener listener;

    private DirtyInvocationHandler(@NonNull SuppressionProvider suppressionProvider, @NonNull OnDirtyListener listener) {
      this.suppressionProvider = suppressionProvider;
      this.listener = listener;
    }
    @Override
    public Object invoke(Object proxy, Method method, Object[] args) {
      String methodName = method.getName();
      if ("equals".equals(methodName)) {
        return proxy == args[0];
      }
      if ("hashCode".equals(methodName)) {
        return System.identityHashCode(proxy);
      }
      if ("toString".equals(methodName)) {
        return "EditorDirtyWatcherProxy";
      }
      String lowerName = methodName.toLowerCase(Locale.ROOT);
      boolean looksLikeChangeCallback = lowerName.contains("change") || lowerName.contains("changed") || lowerName.contains("textchanged")
        || lowerName.contains("contentchanged");
      if (looksLikeChangeCallback && !suppressionProvider.isSuppressed()) {
        listener.onPossibleDirty();
      }
      return defaultValue(method.getReturnType());
    }
    private static Object defaultValue(@NonNull Class<?> type) {
      if (!type.isPrimitive()) {
        return null;
      }
      if (type == boolean.class) {
        return false;
      }
      if (type == int.class) {
        return 0;
      }
      if (type == long.class) {
        return 0L;
      }
      if (type == float.class) {
        return 0f;
      }
      if (type == double.class) {
        return 0d;
      }
      if (type == short.class) {
        return (short) 0;
      }
      if (type == byte.class) {
        return (byte) 0;
      }
      if (type == char.class) {
        return (char) 0;
      }
      return null;
    }
  }
}
