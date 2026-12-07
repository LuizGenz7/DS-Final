package com.example.feature.ide.engine

import androidx.compose.ui.graphics.Color
import com.example.core.database.WorkspaceFileEntity
import java.util.Locale

enum class ExecutionCapability {
  WEB_PREVIEW,
  ON_DEVICE_JS,
  ON_DEVICE_SQLITE,
  ONLINE_RUNNER,
  STRUCTURED_PREVIEW,
  STATIC_ONLY,
}

enum class CommentStyle(val linePrefix: String, val blockStart: String? = null, val blockEnd: String? = null) {
  C_STYLE("//", "/*", "*/"),
  HASH("#"),
  SQL("--", "/*", "*/"),
  XML_STYLE("<!--", "<!--", "-->"),
  NONE("#"),
}

enum class IdeLanguage(
  val id: String,
  val displayName: String,
  val shortBadge: String,
  val badgeColorHex: Long,
  val extensions: Set<String>,
  val exactFilenames: Set<String> = emptySet(),
  val commentStyle: CommentStyle = CommentStyle.C_STYLE,
  val executionCapability: ExecutionCapability = ExecutionCapability.ONLINE_RUNNER,
  val remoteRuntimeId: String? = null,
  val keywords: Set<String> = emptySet(),
  val builtins: Set<String> = emptySet(),
) {
  HTML(
    id = "html",
    displayName = "HTML",
    shortBadge = "HTML",
    badgeColorHex = 0xFFE34F26,
    extensions = setOf("html", "htm"),
    commentStyle = CommentStyle.XML_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
    keywords = setOf("DOCTYPE", "html", "head", "body", "div", "span", "section", "header", "footer", "main", "nav", "script", "style", "link", "meta", "button", "input", "form", "label", "img", "a", "p", "h1", "h2", "h3", "ul", "li", "table", "canvas", "svg"),
    builtins = setOf("charset", "content", "href", "src", "class", "id", "type", "placeholder", "rel", "alt", "defer", "async"),
  ),
  CSS(
    id = "css",
    displayName = "CSS",
    shortBadge = "CSS",
    badgeColorHex = 0xFF2965F1,
    extensions = setOf("css"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
    keywords = setOf("@media", "@keyframes", "@import", "@layer", ":root", ":hover", ":focus", "!important"),
    builtins = setOf("display", "flex", "grid", "align-items", "justify-content", "gap", "padding", "margin", "background", "color", "border", "border-radius", "font-family", "font-size", "font-weight", "position", "width", "height", "transition", "transform", "box-shadow"),
  ),
  JAVASCRIPT(
    id = "javascript",
    displayName = "JavaScript",
    shortBadge = "JS",
    badgeColorHex = 0xFFF7DF1E,
    extensions = setOf("js", "mjs", "cjs"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ON_DEVICE_JS,
    remoteRuntimeId = "javascript",
    keywords = setOf("const", "let", "var", "function", "return", "if", "else", "for", "while", "do", "switch", "case", "break", "continue", "default", "try", "catch", "finally", "throw", "async", "await", "import", "export", "from", "class", "extends", "new", "this", "super", "typeof", "instanceof", "true", "false", "null", "undefined"),
    builtins = setOf("console", "document", "window", "Math", "JSON", "Array", "Object", "String", "Number", "Promise", "Map", "Set", "fetch", "setTimeout", "setInterval", "localStorage"),
  ),
  TYPESCRIPT(
    id = "typescript",
    displayName = "TypeScript",
    shortBadge = "TS",
    badgeColorHex = 0xFF3178C6,
    extensions = setOf("ts", "mts", "cts"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ON_DEVICE_JS,
    remoteRuntimeId = "typescript",
    keywords = setOf("const", "let", "var", "function", "return", "if", "else", "for", "while", "switch", "case", "try", "catch", "finally", "throw", "async", "await", "import", "export", "from", "class", "interface", "type", "enum", "implements", "extends", "public", "private", "protected", "readonly", "as", "keyof", "typeof", "true", "false", "null", "undefined", "void", "never", "unknown", "any"),
    builtins = setOf("console", "Promise", "Record", "Partial", "Pick", "Omit", "Readonly", "Array", "Map", "Set", "JSON", "Math", "fetch"),
  ),
  JSX(
    id = "jsx",
    displayName = "React / JSX",
    shortBadge = "JSX",
    badgeColorHex = 0xFF61DAFB,
    extensions = setOf("jsx"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
    keywords = setOf("import", "export", "default", "from", "const", "let", "function", "return", "if", "else", "async", "await", "className", "onClick", "onChange", "true", "false", "null"),
    builtins = setOf("React", "useState", "useEffect", "useMemo", "useCallback", "useRef", "useContext", "Fragment", "console", "map", "filter"),
  ),
  TSX(
    id = "tsx",
    displayName = "React / TSX",
    shortBadge = "TSX",
    badgeColorHex = 0xFF38BDF8,
    extensions = setOf("tsx"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
    keywords = setOf("import", "export", "default", "from", "const", "let", "function", "interface", "type", "return", "if", "else", "async", "await", "className", "onClick", "onChange", "React.FC"),
    builtins = setOf("React", "useState", "useEffect", "useMemo", "useCallback", "useRef", "useContext", "PropsWithChildren", "console"),
  ),
  VUE(
    id = "vue",
    displayName = "Vue",
    shortBadge = "VUE",
    badgeColorHex = 0xFF42B883,
    extensions = setOf("vue"),
    commentStyle = CommentStyle.XML_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
    keywords = setOf("template", "script", "style", "setup", "import", "export", "const", "let", "ref", "reactive", "computed", "watch", "onMounted", "v-if", "v-else", "v-for", "v-model", "v-bind", "v-on"),
    builtins = setOf("defineProps", "defineEmits", "ref", "reactive", "computed", "watch", "onMounted", "nextTick", "console"),
  ),
  SVELTE(
    id = "svelte",
    displayName = "Svelte",
    shortBadge = "SVLT",
    badgeColorHex = 0xFFFF3E00,
    extensions = setOf("svelte"),
    commentStyle = CommentStyle.XML_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
    keywords = setOf("script", "style", "let", "export", "const", "function", "#if", ":else", "/if", "#each", "/each", "#await", ":then", "on:click", "bind:value"),
    builtins = setOf("onMount", "onDestroy", "createEventDispatcher", "writable", "readable", "derived", "console"),
  ),
  PHP(
    id = "php",
    displayName = "PHP",
    shortBadge = "PHP",
    badgeColorHex = 0xFF777BB4,
    extensions = setOf("php", "phtml"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "php",
    keywords = setOf("php", "echo", "print", "function", "class", "interface", "trait", "public", "private", "protected", "static", "return", "if", "elseif", "else", "foreach", "for", "while", "switch", "case", "match", "use", "namespace", "try", "catch", "throw", "new", "array", "true", "false", "null"),
    builtins = setOf("strlen", "str_replace", "explode", "implode", "json_encode", "json_decode", "count", "array_map", "array_filter", "var_dump", "isset", "empty"),
  ),
  PYTHON(
    id = "python",
    displayName = "Python",
    shortBadge = "PY",
    badgeColorHex = 0xFF3776AB,
    extensions = setOf("py", "pyw"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "python",
    keywords = setOf("def", "class", "return", "if", "elif", "else", "for", "while", "break", "continue", "pass", "import", "from", "as", "with", "try", "except", "finally", "raise", "lambda", "yield", "async", "await", "in", "is", "not", "and", "or", "True", "False", "None", "self"),
    builtins = setOf("print", "len", "range", "enumerate", "zip", "map", "filter", "list", "dict", "set", "tuple", "str", "int", "float", "bool", "open", "isinstance", "sorted", "sum", "min", "max", "json"),
  ),
  C(
    id = "c",
    displayName = "C",
    shortBadge = "C",
    badgeColorHex = 0xFFA8B9CC,
    extensions = setOf("c", "h"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "c",
    keywords = setOf("int", "char", "float", "double", "void", "long", "short", "unsigned", "signed", "const", "static", "struct", "union", "enum", "typedef", "sizeof", "if", "else", "for", "while", "do", "switch", "case", "break", "continue", "return", "NULL"),
    builtins = setOf("printf", "scanf", "fprintf", "malloc", "calloc", "realloc", "free", "strlen", "strcpy", "strcmp", "memcpy", "memset"),
  ),
  CPP(
    id = "cpp",
    displayName = "C++",
    shortBadge = "C++",
    badgeColorHex = 0xFF00599C,
    extensions = setOf("cpp", "cc", "cxx", "hpp", "hh"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "cpp",
    keywords = setOf("int", "double", "float", "char", "bool", "void", "auto", "const", "constexpr", "class", "struct", "public", "private", "protected", "virtual", "override", "template", "typename", "namespace", "using", "return", "if", "else", "for", "while", "switch", "case", "try", "catch", "throw", "new", "delete", "nullptr", "true", "false"),
    builtins = setOf("std", "cout", "cin", "endl", "vector", "string", "map", "unordered_map", "set", "unique_ptr", "shared_ptr", "make_unique", "sort", "begin", "end"),
  ),
  JAVA(
    id = "java",
    displayName = "Java",
    shortBadge = "JAVA",
    badgeColorHex = 0xFFED8B00,
    extensions = setOf("java"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "java",
    keywords = setOf("package", "import", "public", "private", "protected", "class", "interface", "enum", "record", "extends", "implements", "static", "final", "abstract", "void", "int", "long", "double", "boolean", "new", "return", "if", "else", "for", "while", "switch", "case", "try", "catch", "finally", "throw", "throws", "this", "super", "true", "false", "null"),
    builtins = setOf("System", "String", "List", "ArrayList", "Map", "HashMap", "Set", "Optional", "Stream", "Collectors", "Math", "Integer", "Objects"),
  ),
  CSHARP(
    id = "csharp",
    displayName = "C#",
    shortBadge = "C#",
    badgeColorHex = 0xFF512BD4,
    extensions = setOf("cs"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "csharp",
    keywords = setOf("using", "namespace", "public", "private", "internal", "protected", "class", "struct", "interface", "record", "enum", "static", "readonly", "async", "await", "var", "void", "int", "string", "bool", "return", "if", "else", "foreach", "for", "while", "switch", "case", "try", "catch", "finally", "new", "null", "true", "false"),
    builtins = setOf("Console", "Task", "List", "Dictionary", "Enumerable", "StringBuilder", "JsonSerializer", "Math"),
  ),
  GO(
    id = "go",
    displayName = "Go",
    shortBadge = "GO",
    badgeColorHex = 0xFF00ADD8,
    extensions = setOf("go"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "go",
    keywords = setOf("package", "import", "func", "var", "const", "type", "struct", "interface", "map", "chan", "go", "defer", "select", "if", "else", "for", "range", "switch", "case", "default", "return", "break", "continue", "true", "false", "nil"),
    builtins = setOf("fmt", "strings", "errors", "context", "http", "json", "make", "len", "cap", "append", "copy", "panic", "recover"),
  ),
  RUST(
    id = "rust",
    displayName = "Rust",
    shortBadge = "RS",
    badgeColorHex = 0xFFDEA584,
    extensions = setOf("rs"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "rust",
    keywords = setOf("fn", "let", "mut", "const", "static", "pub", "mod", "use", "crate", "struct", "enum", "trait", "impl", "for", "in", "while", "loop", "if", "else", "match", "return", "async", "await", "move", "self", "Self", "Some", "None", "Ok", "Err", "true", "false"),
    builtins = setOf("println!", "format!", "vec!", "Vec", "String", "Option", "Result", "Box", "Rc", "Arc", "HashMap", "BTreeMap"),
  ),
  RUBY(
    id = "ruby",
    displayName = "Ruby",
    shortBadge = "RB",
    badgeColorHex = 0xFFCC342D,
    extensions = setOf("rb", "rake"),
    exactFilenames = setOf("Gemfile", "Rakefile"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "ruby",
    keywords = setOf("def", "end", "class", "module", "if", "elsif", "else", "unless", "while", "until", "for", "do", "begin", "rescue", "ensure", "return", "yield", "self", "true", "false", "nil", "require", "include"),
    builtins = setOf("puts", "print", "p", "gets", "Array", "Hash", "String", "Integer", "each", "map", "select", "reduce"),
  ),
  DART(
    id = "dart",
    displayName = "Dart",
    shortBadge = "DART",
    badgeColorHex = 0xFF0175C2,
    extensions = setOf("dart"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "dart",
    keywords = setOf("import", "export", "part", "library", "void", "var", "final", "const", "late", "class", "abstract", "mixin", "enum", "extends", "implements", "with", "async", "await", "Future", "Stream", "return", "if", "else", "for", "while", "switch", "case", "try", "catch", "finally", "throw", "true", "false", "null"),
    builtins = setOf("print", "List", "Map", "Set", "String", "int", "double", "bool", "Future", "Stream", "Widget", "BuildContext", "StatelessWidget", "StatefulWidget", "setState"),
  ),
  KOTLIN(
    id = "kotlin",
    displayName = "Kotlin",
    shortBadge = "KT",
    badgeColorHex = 0xFF7F52FF,
    extensions = setOf("kt", "kts"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "kotlin",
    keywords = setOf("package", "import", "fun", "val", "var", "class", "interface", "object", "enum", "sealed", "data", "open", "abstract", "override", "private", "public", "internal", "protected", "suspend", "inline", "companion", "return", "if", "else", "when", "for", "while", "do", "try", "catch", "finally", "throw", "in", "is", "as", "by", "this", "super", "true", "false", "null"),
    builtins = setOf("println", "print", "listOf", "mutableListOf", "mapOf", "setOf", "StateFlow", "MutableStateFlow", "Flow", "launch", "async", "remember", "Composable", "Modifier"),
  ),
  SWIFT(
    id = "swift",
    displayName = "Swift",
    shortBadge = "SWFT",
    badgeColorHex = 0xFFF05138,
    extensions = setOf("swift"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "swift",
    keywords = setOf("import", "func", "let", "var", "class", "struct", "enum", "protocol", "extension", "public", "private", "internal", "fileprivate", "async", "await", "throws", "try", "catch", "throw", "return", "if", "else", "guard", "switch", "case", "for", "in", "while", "self", "nil", "true", "false"),
    builtins = setOf("print", "Array", "Dictionary", "Set", "String", "Int", "Double", "Bool", "Optional", "Result", "Task"),
  ),
  SQL(
    id = "sql",
    displayName = "SQL",
    shortBadge = "SQL",
    badgeColorHex = 0xFF336791,
    extensions = setOf("sql", "sqlite", "psql"),
    commentStyle = CommentStyle.SQL,
    executionCapability = ExecutionCapability.ON_DEVICE_SQLITE,
    keywords = setOf("SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE", "TABLE", "ALTER", "DROP", "INDEX", "VIEW", "JOIN", "INNER", "LEFT", "RIGHT", "ON", "GROUP", "BY", "HAVING", "ORDER", "ASC", "DESC", "LIMIT", "OFFSET", "AND", "OR", "NOT", "NULL", "PRIMARY", "KEY", "AUTOINCREMENT", "REFERENCES", "UNIQUE", "DEFAULT", "AS", "DISTINCT", "UNION", "PRAGMA", "EXPLAIN"),
    builtins = setOf("COUNT", "SUM", "AVG", "MIN", "MAX", "COALESCE", "IFNULL", "LOWER", "UPPER", "LENGTH", "SUBSTR", "DATETIME", "CURRENT_TIMESTAMP", "INTEGER", "TEXT", "REAL", "BLOB", "BOOLEAN"),
  ),
  BASH(
    id = "bash",
    displayName = "Bash",
    shortBadge = "SH",
    badgeColorHex = 0xFF4EAA25,
    extensions = setOf("sh", "bash", "zsh"),
    exactFilenames = setOf(".bashrc", ".zshrc", ".profile", ".env"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "bash",
    keywords = setOf("if", "then", "else", "elif", "fi", "for", "in", "do", "done", "while", "case", "esac", "function", "return", "exit", "export", "local", "echo", "printf", "read", "cd", "pwd", "ls", "grep", "awk", "sed", "curl", "cat"),
    builtins = setOf("PATH", "HOME", "PWD", "USER", "set", "mkdir", "rm", "cp", "mv", "chmod", "find", "xargs"),
  ),
  POWERSHELL(
    id = "powershell",
    displayName = "PowerShell",
    shortBadge = "PS1",
    badgeColorHex = 0xFF5391FE,
    extensions = setOf("ps1", "psm1", "psd1"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "powershell",
    keywords = setOf("function", "param", "if", "elseif", "else", "foreach", "for", "while", "switch", "return", "try", "catch", "finally", "throw", "\$true", "\$false", "\$null"),
    builtins = setOf("Write-Host", "Write-Output", "Get-ChildItem", "Get-Content", "Set-Content", "Invoke-RestMethod", "Select-Object", "Where-Object", "ForEach-Object"),
  ),
  JSON(
    id = "json",
    displayName = "JSON",
    shortBadge = "JSON",
    badgeColorHex = 0xFFF59E0B,
    extensions = setOf("json", "jsonc", "arb"),
    exactFilenames = setOf(".prettierrc", ".eslintrc"),
    commentStyle = CommentStyle.NONE,
    executionCapability = ExecutionCapability.STRUCTURED_PREVIEW,
    keywords = setOf("true", "false", "null"),
  ),
  XML(
    id = "xml",
    displayName = "XML",
    shortBadge = "XML",
    badgeColorHex = 0xFFF97316,
    extensions = setOf("xml", "svg", "plist", "xsd"),
    commentStyle = CommentStyle.XML_STYLE,
    executionCapability = ExecutionCapability.STRUCTURED_PREVIEW,
  ),
  YAML(
    id = "yaml",
    displayName = "YAML",
    shortBadge = "YAML",
    badgeColorHex = 0xFFCB171E,
    extensions = setOf("yaml", "yml"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("true", "false", "null", "yes", "no", "on", "off"),
  ),
  TOML(
    id = "toml",
    displayName = "TOML",
    shortBadge = "TOML",
    badgeColorHex = 0xFF9C4221,
    extensions = setOf("toml"),
    exactFilenames = setOf("Cargo.toml", "pyproject.toml"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("true", "false"),
  ),
  MARKDOWN(
    id = "markdown",
    displayName = "Markdown",
    shortBadge = "MD",
    badgeColorHex = 0xFF64748B,
    extensions = setOf("md", "markdown"),
    commentStyle = CommentStyle.XML_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
  ),
  MDX(
    id = "mdx",
    displayName = "MDX",
    shortBadge = "MDX",
    badgeColorHex = 0xFFFCB32C,
    extensions = setOf("mdx"),
    commentStyle = CommentStyle.XML_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
    keywords = setOf("import", "export", "default", "from"),
  ),
  GRAPHQL(
    id = "graphql",
    displayName = "GraphQL",
    shortBadge = "GQL",
    badgeColorHex = 0xFFE10098,
    extensions = setOf("graphql", "gql"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("query", "mutation", "subscription", "fragment", "on", "type", "input", "interface", "enum", "union", "scalar", "schema", "extend", "implements", "directive"),
    builtins = setOf("Int", "Float", "String", "Boolean", "ID"),
  ),
  SCSS(
    id = "scss",
    displayName = "SCSS",
    shortBadge = "SCSS",
    badgeColorHex = 0xFFCD6799,
    extensions = setOf("scss"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
    keywords = setOf("@mixin", "@include", "@use", "@forward", "@extend", "@if", "@else", "@each", "@for", "@media"),
    builtins = CSS.builtins,
  ),
  SASS(
    id = "sass",
    displayName = "Sass",
    shortBadge = "SASS",
    badgeColorHex = 0xFFCD6799,
    extensions = setOf("sass"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
    keywords = SCSS.keywords,
    builtins = CSS.builtins,
  ),
  LESS(
    id = "less",
    displayName = "Less",
    shortBadge = "LESS",
    badgeColorHex = 0xFF1D365D,
    extensions = setOf("less"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.WEB_PREVIEW,
    keywords = setOf("@import", "@media", "@keyframes", "when", "and", "not"),
    builtins = CSS.builtins,
  ),
  DOCKERFILE(
    id = "dockerfile",
    displayName = "Dockerfile",
    shortBadge = "DCKR",
    badgeColorHex = 0xFF2496ED,
    extensions = setOf("dockerfile"),
    exactFilenames = setOf("Dockerfile", "Containerfile"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("FROM", "AS", "RUN", "CMD", "ENTRYPOINT", "COPY", "ADD", "WORKDIR", "ENV", "ARG", "EXPOSE", "VOLUME", "USER", "LABEL", "HEALTHCHECK"),
  ),
  MAKEFILE(
    id = "makefile",
    displayName = "Makefile",
    shortBadge = "MAKE",
    badgeColorHex = 0xFF427819,
    extensions = setOf("mk", "mak"),
    exactFilenames = setOf("Makefile", "GNUmakefile"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf(".PHONY", "all", "clean", "build", "test", "install", "ifeq", "ifneq", "else", "endif", "include"),
  ),
  INI(
    id = "ini",
    displayName = "INI",
    shortBadge = "INI",
    badgeColorHex = 0xFF94A3B8,
    extensions = setOf("ini", "cfg", "conf", "properties", "env"),
    exactFilenames = setOf(".gitignore", ".editorconfig"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.STATIC_ONLY,
  ),
  CSV(
    id = "csv",
    displayName = "CSV",
    shortBadge = "CSV",
    badgeColorHex = 0xFF10B981,
    extensions = setOf("csv", "tsv"),
    commentStyle = CommentStyle.NONE,
    executionCapability = ExecutionCapability.STRUCTURED_PREVIEW,
  ),
  SCALA(
    id = "scala",
    displayName = "Scala",
    shortBadge = "SCL",
    badgeColorHex = 0xFFDC322F,
    extensions = setOf("scala", "sc"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "scala",
    keywords = setOf("package", "import", "object", "class", "trait", "case", "def", "val", "var", "if", "else", "match", "for", "yield", "return", "extends", "with", "sealed", "implicit", "given", "using", "true", "false", "null"),
    builtins = setOf("println", "print", "List", "Seq", "Map", "Set", "Option", "Some", "None", "Either", "Future"),
  ),
  PERL(
    id = "perl",
    displayName = "Perl",
    shortBadge = "PL",
    badgeColorHex = 0xFF39457E,
    extensions = setOf("pl", "pm", "t"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "perl",
    keywords = setOf("use", "strict", "warnings", "my", "our", "sub", "return", "if", "elsif", "else", "unless", "foreach", "for", "while", "package", "require", "die", "undef"),
    builtins = setOf("print", "say", "printf", "chomp", "split", "join", "push", "pop", "shift", "unshift", "keys", "values", "length", "scalar"),
  ),
  LUA(
    id = "lua",
    displayName = "Lua",
    shortBadge = "LUA",
    badgeColorHex = 0xFF000080,
    extensions = setOf("lua"),
    commentStyle = CommentStyle.SQL,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "lua",
    keywords = setOf("local", "function", "end", "if", "then", "elseif", "else", "for", "in", "do", "while", "repeat", "until", "return", "break", "and", "or", "not", "true", "false", "nil"),
    builtins = setOf("print", "pairs", "ipairs", "table", "string", "math", "io", "os", "require", "type", "tostring", "tonumber"),
  ),
  R_LANG(
    id = "r",
    displayName = "R",
    shortBadge = "R",
    badgeColorHex = 0xFF276DC3,
    extensions = setOf("r", "rmd"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "r",
    keywords = setOf("function", "if", "else", "for", "in", "while", "repeat", "next", "break", "return", "library", "require", "TRUE", "FALSE", "NULL", "NA", "Inf", "NaN"),
    builtins = setOf("print", "cat", "c", "list", "data.frame", "matrix", "vector", "mean", "sum", "length", "nrow", "ncol", "summary", "plot", "ggplot"),
  ),
  HASKELL(
    id = "haskell",
    displayName = "Haskell",
    shortBadge = "HS",
    badgeColorHex = 0xFF5D4F85,
    extensions = setOf("hs", "lhs"),
    commentStyle = CommentStyle.SQL,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "haskell",
    keywords = setOf("module", "import", "qualified", "as", "where", "let", "in", "data", "type", "newtype", "class", "instance", "deriving", "if", "then", "else", "case", "of", "do", "return", "True", "False"),
    builtins = setOf("putStrLn", "print", "show", "map", "filter", "foldl", "foldr", "head", "tail", "length", "Maybe", "Just", "Nothing", "IO"),
  ),
  ELIXIR(
    id = "elixir",
    displayName = "Elixir",
    shortBadge = "EX",
    badgeColorHex = 0xFF6E4A7E,
    extensions = setOf("ex", "exs"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.ONLINE_RUNNER,
    remoteRuntimeId = "elixir",
    keywords = setOf("defmodule", "def", "defp", "do", "end", "if", "else", "unless", "case", "cond", "with", "for", "fn", "alias", "import", "require", "use", "true", "false", "nil"),
    builtins = setOf("IO", "Enum", "List", "Map", "String", "Task", "GenServer", "Agent", "Stream", "puts", "inspect"),
  ),
  ZIG(
    id = "zig",
    displayName = "Zig",
    shortBadge = "ZIG",
    badgeColorHex = 0xFFF7A41D,
    extensions = setOf("zig"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("const", "var", "fn", "pub", "struct", "enum", "union", "error", "try", "catch", "defer", "errdefer", "if", "else", "while", "for", "switch", "return", "comptime", "true", "false", "null", "undefined"),
    builtins = setOf("std", "print", "ArrayList", "StringHashMap", "Allocator"),
  ),
  GROOVY(
    id = "groovy",
    displayName = "Groovy",
    shortBadge = "GRVY",
    badgeColorHex = 0xFF4298B8,
    extensions = setOf("groovy", "gradle"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("def", "class", "interface", "trait", "import", "package", "if", "else", "for", "in", "while", "switch", "case", "return", "true", "false", "null"),
    builtins = setOf("println", "print", "each", "collect", "findAll", "plugins", "dependencies", "android", "implementation"),
  ),
  OBJECTIVE_C(
    id = "objc",
    displayName = "Objective-C",
    shortBadge = "OBJC",
    badgeColorHex = 0xFF438EFF,
    extensions = setOf("m", "mm"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("@interface", "@implementation", "@end", "@property", "@synthesize", "@protocol", "@selector", "id", "self", "super", "nil", "YES", "NO", "return", "if", "else", "for", "while"),
    builtins = setOf("NSLog", "NSString", "NSArray", "NSDictionary", "NSObject", "UIViewController", "alloc", "init"),
  ),
  SOLIDITY(
    id = "solidity",
    displayName = "Solidity",
    shortBadge = "SOL",
    badgeColorHex = 0xFF627EEA,
    extensions = setOf("sol"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("pragma", "solidity", "contract", "interface", "library", "function", "modifier", "event", "struct", "enum", "mapping", "address", "uint256", "bool", "string", "public", "private", "external", "internal", "view", "pure", "payable", "returns", "return", "require", "emit"),
    builtins = setOf("msg", "sender", "value", "block", "timestamp", "tx", "keccak256", "abi"),
  ),
  PRISMA(
    id = "prisma",
    displayName = "Prisma",
    shortBadge = "PRSM",
    badgeColorHex = 0xFF2D3748,
    extensions = setOf("prisma"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("datasource", "generator", "model", "enum", "type", "view", "Int", "String", "Boolean", "DateTime", "Float", "Json"),
    builtins = setOf("@id", "@default", "@unique", "@relation", "@map", "@@index", "@@unique", "autoincrement", "now", "uuid"),
  ),
  HCL(
    id = "hcl",
    displayName = "Terraform / HCL",
    shortBadge = "TF",
    badgeColorHex = 0xFF7B42BC,
    extensions = setOf("tf", "tfvars", "hcl"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("resource", "data", "variable", "output", "locals", "module", "provider", "terraform", "true", "false", "null"),
    builtins = setOf("string", "number", "bool", "list", "map", "object", "var", "local", "each"),
  ),
  PROTOBUF(
    id = "protobuf",
    displayName = "Protocol Buffers",
    shortBadge = "PROTO",
    badgeColorHex = 0xFF4285F4,
    extensions = setOf("proto"),
    commentStyle = CommentStyle.C_STYLE,
    executionCapability = ExecutionCapability.STATIC_ONLY,
    keywords = setOf("syntax", "package", "import", "option", "message", "enum", "service", "rpc", "returns", "repeated", "optional", "oneof", "map", "reserved"),
    builtins = setOf("string", "int32", "int64", "uint32", "uint64", "bool", "bytes", "double", "float", "google"),
  ),
  PLAINTEXT(
    id = "plaintext",
    displayName = "Plain Text",
    shortBadge = "TXT",
    badgeColorHex = 0xFF94A3B8,
    extensions = setOf("txt", "log"),
    commentStyle = CommentStyle.HASH,
    executionCapability = ExecutionCapability.STATIC_ONLY,
  );

  val badgeColor: Color
    get() = Color(badgeColorHex)

  companion object {
    fun byId(id: String?): IdeLanguage =
      entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: PLAINTEXT

    fun detectForPath(path: String): IdeLanguage {
      val name = path.substringAfterLast('/')
      val lowerName = name.lowercase(Locale.ROOT)
      entries.firstOrNull { lang ->
        lang.exactFilenames.any { it.equals(name, ignoreCase = true) }
      }?.let { return it }

      if (lowerName.startsWith("dockerfile")) return DOCKERFILE
      if (lowerName.startsWith(".env")) return INI

      val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
      if (ext.isBlank()) return PLAINTEXT
      return entries.firstOrNull { ext in it.extensions } ?: PLAINTEXT
    }

    fun detectProjectStack(files: List<WorkspaceFileEntity>): Pair<IdeLanguage, String?> {
      val nonDirs = files.filter { !it.isDirectory }
      if (nonDirs.isEmpty()) return HTML to null

      val byName = nonDirs.associateBy { it.name.lowercase(Locale.ROOT) }
      val packageJson = byName["package.json"]?.content.orEmpty()
      val pubspec = byName["pubspec.yaml"]?.content.orEmpty()
      val gradleContent = nonDirs
        .filter { it.name.equals("build.gradle.kts", true) || it.name.equals("build.gradle", true) || it.name.equals("libs.versions.toml", true) }
        .joinToString("\n") { it.content }
      val ktContent = nonDirs.filter { it.name.endsWith(".kt", true) }.take(8).joinToString("\n") { it.content }
      val hasExtension = { ext: String -> nonDirs.any { it.name.endsWith(".$ext", ignoreCase = true) } }
      val hasFile = { name: String -> nonDirs.any { it.name.equals(name, ignoreCase = true) } }

      return when {
        packageJson.contains("\"next\"", ignoreCase = true) ||
          hasFile("next.config.js") || hasFile("next.config.mjs") || hasFile("next.config.ts") -> {
          val lang = if (hasExtension("tsx") || hasExtension("ts")) TSX else JSX
          val isNext16 = Regex(""""next"\s*:\s*"[^"]*16\.""").containsMatchIn(packageJson)
          val isAppRouter = nonDirs.any { it.path.contains("app/page.", true) || it.path.startsWith("app/", true) }
          val label = when {
            isNext16 && isAppRouter -> "Next.js 16 (App Router)"
            isNext16 -> "Next.js 16"
            isAppRouter -> "Next.js (App Router)"
            else -> "Next.js"
          }
          lang to label
        }
        packageJson.contains("\"react\"", ignoreCase = true) || hasExtension("tsx") || hasExtension("jsx") -> {
          val lang = if (hasExtension("tsx") || hasExtension("ts")) TSX else JSX
          val isVite = hasFile("vite.config.js") || hasFile("vite.config.ts") || packageJson.contains("\"vite\"", true)
          lang to if (isVite) "React (Vite)" else "React"
        }
        hasExtension("vue") || packageJson.contains("\"vue\"", ignoreCase = true) -> VUE to "Vue"
        hasExtension("svelte") || packageJson.contains("\"svelte\"", ignoreCase = true) -> SVELTE to "Svelte"
        byName.containsKey("pubspec.yaml") && (pubspec.contains("flutter:", true) || pubspec.contains("material.dart", true)) -> {
          DART to "Flutter"
        }
        byName.containsKey("pubspec.yaml") || hasExtension("dart") -> DART to "Dart"
        (gradleContent.contains("compose", true) || ktContent.contains("@Composable")) && hasExtension("kt") -> {
          KOTLIN to "Jetpack Compose"
        }
        (byName.containsKey("androidmanifest.xml") || gradleContent.contains("com.android.", true)) && hasExtension("kt") -> {
          KOTLIN to "Android Kotlin"
        }
        byName.containsKey("cargo.toml") || hasExtension("rs") -> RUST to "Cargo / Rust"
        byName.containsKey("go.mod") || hasExtension("go") -> GO to "Go Module"
        byName.containsKey("build.gradle.kts") || byName.containsKey("build.gradle") || hasExtension("kt") -> KOTLIN to "Kotlin"
        byName.containsKey("requirements.txt") || byName.containsKey("pyproject.toml") || hasExtension("py") -> PYTHON to "Python"
        hasExtension("html") -> HTML to "Web (HTML/CSS/JS)"
        hasExtension("sql") -> SQL to "SQLite / SQL"
        hasExtension("ts") -> TYPESCRIPT to "TypeScript"
        hasExtension("js") -> JAVASCRIPT to "JavaScript"
        hasExtension("java") -> JAVA to "Java"
        hasExtension("cpp") || hasExtension("hpp") -> CPP to "C++"
        hasExtension("c") -> C to "C"
        hasExtension("cs") -> CSHARP to "C#"
        hasExtension("swift") -> SWIFT to "Swift"
        hasExtension("php") -> PHP to "PHP"
        hasExtension("rb") -> RUBY to "Ruby"
        hasExtension("scala") -> SCALA to "Scala"
        hasExtension("lua") -> LUA to "Lua"
        hasExtension("hs") -> HASKELL to "Haskell"
        hasExtension("ex") || hasExtension("exs") -> ELIXIR to "Elixir"
        hasExtension("zig") -> ZIG to "Zig"
        hasExtension("sol") -> SOLIDITY to "Solidity"
        else -> {
          val mostCommon = nonDirs
            .map { detectForPath(it.path) }
            .filter { it != PLAINTEXT && it != JSON && it != MARKDOWN }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key ?: detectForPath(nonDirs.first().path)
          mostCommon to mostCommon.displayName
        }
      }
    }
  }
}
