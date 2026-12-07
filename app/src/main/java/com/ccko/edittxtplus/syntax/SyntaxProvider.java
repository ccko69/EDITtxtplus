package com.ccko.edittxtplus.syntax;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class SyntaxProvider {
  private static final Map<String, LanguageDefinition> BY_NAME = new HashMap<>();
  private static final Map<String, LanguageDefinition> BY_EXTENSION = new HashMap<>();
  public static final LanguageDefinition PLAIN_TEXT;
  static {
    PLAIN_TEXT = LanguageDefinition.builder("Plain Text").extensions("txt", "text", "log").build();
    register(LanguageDefinition.builder("Kotlin").extensions("kt", "kts")
        .keywords("abstract", "actual", "annotation", "as", "break", "by", "catch", "class", "companion", "const", "constructor", "continue",
            "crossinline", "data", "do", "dynamic", "else", "enum", "expect", "external", "false", "field", "final", "finally", "for", "fun", "get",
            "if", "import", "in", "infix", "init", "inline", "inner", "interface", "internal", "is", "it", "lateinit", "noinline", "null", "object",
            "open", "operator", "out", "override", "package", "param", "private", "property", "protected", "public", "receiver", "reified", "return",
            "sealed", "set", "setparam", "super", "suspend", "tailrec", "this", "throw", "true", "try", "typealias", "typeof", "val", "var", "vararg",
            "when", "where", "while")
        .lineComment("//").blockComment("/*", "*/").build());
    register(LanguageDefinition.builder("Java").extensions("java")
        .keywords("abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue", "default", "do", "double",
            "else", "enum", "extends", "final", "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int", "interface",
            "long", "native", "new", "null", "package", "private", "protected", "public", "return", "short", "static", "strictfp", "super", "switch",
            "synchronized", "this", "throw", "throws", "transient", "try", "var", "void", "volatile", "while", "true", "false", "record", "sealed",
            "permits", "yield")
        .lineComment("//").blockComment("/*", "*/").build());
    register(LanguageDefinition.builder("Python").extensions("py", "pyw", "pyi")
        .keywords("False", "None", "True", "and", "as", "assert", "async", "await", "break", "class", "continue", "def", "del", "elif", "else",
            "except", "finally", "for", "from", "global", "if", "import", "in", "is", "lambda", "nonlocal", "not", "or", "pass", "raise", "return",
            "try", "while", "with", "yield", "match", "case")
        .lineComment("#").build());
    register(LanguageDefinition.builder("JavaScript").extensions("js", "mjs", "cjs", "jsx")
        .keywords("abstract", "arguments", "async", "await", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
            "debugger", "default", "delete", "do", "double", "else", "enum", "export", "extends", "false", "final", "finally", "float", "for",
            "function", "get", "goto", "if", "implements", "import", "in", "instanceof", "int", "interface", "let", "long", "native", "new", "null",
            "of", "package", "private", "protected", "public", "return", "set", "short", "static", "super", "switch", "synchronized", "this", "throw",
            "throws", "transient", "true", "try", "typeof", "undefined", "var", "void", "volatile", "while", "with", "yield")
        .lineComment("//").blockComment("/*", "*/").build());
    register(LanguageDefinition.builder("TypeScript").extensions("ts", "tsx")
        .keywords("abstract", "any", "as", "async", "await", "boolean", "break", "case", "catch", "class", "const", "continue", "debugger", "declare",
            "default", "delete", "do", "else", "enum", "export", "extends", "false", "finally", "for", "from", "function", "get", "if", "implements",
            "import", "in", "infer", "instanceof", "interface", "is", "keyof", "let", "module", "namespace", "never", "new", "null", "number",
            "object", "of", "private", "protected", "public", "readonly", "return", "set", "static", "string", "super", "switch", "symbol", "this",
            "throw", "true", "try", "type", "typeof", "undefined", "unique", "unknown", "var", "void", "while", "with", "yield")
        .lineComment("//").blockComment("/*", "*/").build());
    register(LanguageDefinition.builder("HTML").extensions("html", "htm", "xhtml")
        .keywords("html", "head", "body", "div", "span", "p", "a", "img", "ul", "ol", "li", "table", "tr", "td", "th", "thead", "tbody", "form",
            "input", "button", "select", "option", "textarea", "label", "h1", "h2", "h3", "h4", "h5", "h6", "header", "footer", "nav", "main",
            "section", "article", "aside", "script", "style", "link", "meta", "title", "DOCTYPE", "br", "hr", "pre", "code", "strong", "em", "b", "i",
            "u")
        .blockComment("<!--", "-->").build());
    register(LanguageDefinition.builder("XML").extensions("xml", "xsd", "xsl", "xslt", "svg", "plist", "layout")
        .keywords("xml", "version", "encoding", "xmlns", "xsd", "xsl").blockComment("<!--", "-->").build());
    register(LanguageDefinition.builder("JSON").extensions("json", "jsonc").keywords("true", "false", "null").build());
    register(LanguageDefinition.builder("Markdown").extensions("md", "markdown", "mdown").keywords("TODO", "FIXME", "NOTE", "IMPORTANT", "WARNING")
        .build());
    register(LanguageDefinition.builder("C/C++").extensions("c", "h", "cpp", "cc", "cxx", "hpp", "hxx")
        .keywords("auto", "bool", "break", "case", "catch", "char", "class", "const", "constexpr", "continue", "default", "delete", "do", "double",
            "else", "enum", "explicit", "export", "extern", "false", "float", "for", "friend", "goto", "if", "inline", "int", "long", "mutable",
            "namespace", "new", "noexcept", "nullptr", "operator", "private", "protected", "public", "register", "return", "short", "signed",
            "sizeof", "static", "struct", "switch", "template", "this", "throw", "true", "try", "typedef", "typeid", "typename", "union", "unsigned",
            "using", "virtual", "void", "volatile", "wchar_t", "while", "include", "define", "ifdef", "ifndef", "endif", "pragma")
        .lineComment("//").blockComment("/*", "*/").build());
    register(LanguageDefinition.builder("Shell").extensions("sh", "bash", "zsh", "ksh")
        .keywords("if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done", "case", "esac", "in", "function", "select", "time",
            "break", "continue", "exit", "return", "local", "declare", "export", "readonly", "unset", "echo", "printf", "read", "cd", "pwd", "test",
            "true", "false", "set", "shift", "trap", "eval", "exec", "source", "alias")
        .lineComment("#").build());
    register(LanguageDefinition.builder("YAML").extensions("yaml", "yml").keywords("true", "false", "null", "yes", "no", "on", "off").lineComment("#")
        .build());
    register(PLAIN_TEXT);
  }

  private SyntaxProvider() {
  }
  private static void register(@NonNull LanguageDefinition def) {
    BY_NAME.put(def.name.toLowerCase(Locale.ROOT), def);
    for (String ext : def.extensions) {
      BY_EXTENSION.put(ext.toLowerCase(Locale.ROOT), def);
    }
  }
  @Nullable
  public static LanguageDefinition getByName(@NonNull String name) {
    return BY_NAME.get(name.toLowerCase(Locale.ROOT));
  }
  @Nullable
  public static LanguageDefinition getByExtension(@NonNull String extension) {
    return BY_EXTENSION.get(extension.toLowerCase(Locale.ROOT));
  }
  @NonNull
  public static LanguageDefinition detectByFileName(@NonNull String fileName) {
    int dotIndex = fileName.lastIndexOf('.');
    if (dotIndex >= 0 && dotIndex < fileName.length() - 1) {
      String ext = fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
      LanguageDefinition def = BY_EXTENSION.get(ext);
      if (def != null)
        return def;
    }
    return PLAIN_TEXT;
  }
  @NonNull
  public static LanguageDefinition[] getAllLanguages() {
    return BY_NAME.values().toArray(new LanguageDefinition[0]);
  }
}